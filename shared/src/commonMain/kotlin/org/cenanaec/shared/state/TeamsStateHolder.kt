package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.Team
import org.cenanaec.shared.model.TeamId
import org.cenanaec.shared.model.TeamMembership
import org.cenanaec.shared.model.UserId
import org.cenanaec.shared.repository.TeamRepository

/**
 * Read-only team list for one user, driven by membership changes.
 *
 * Observation starts during construction. Close the holder when its owning screen is
 * disposed, or let cancellation of the supplied parent scope stop all child work.
 * A new bound identity requires a new holder. Scope guards are not authorization.
 *
 * @param userId User whose participating teams are observed.
 * @param repository Team/membership observation boundary.
 * @param scope Lifecycle-bound parent scope with a Job and the intended UI dispatcher.
 */
class TeamsStateHolder(
    userId: UserId,
    repository: TeamRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Team>>(scope, { repository.observeTeams(userId) })

/**
 * Observed membership roster and role mutations scoped to one team.
 *
 * Observation starts during construction. Close the holder when its owning screen is
 * disposed, or let cancellation of the supplied parent scope stop all child work.
 * A new bound identity requires a new holder. Scope guards are not authorization.
 *
 * @param teamId Team whose roster is observed and modified.
 * @param repository Team/membership read-write boundary.
 * @param scope Lifecycle-bound parent scope with a Job and the intended UI dispatcher.
 */
class RosterStateHolder(
    private val teamId: TeamId,
    private val repository: TeamRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<TeamMembership>>(scope, { repository.observeMembers(teamId) }) {
    /**
     * Requests storage of a membership snapshot after checking that the membership belongs to the bound team.
     * New IDs are allowed. A scope mismatch becomes INVALID_INPUT without a repository
     * call; repository validation still determines reference and conflict failures. Successful
     * writes reach read state through observation rather than optimistic snapshot editing.
     *
     * @param membership Validated domain snapshot to create or update.
     * @return The mutation Job, or null when another write is active or this holder is closed.
     */
    fun save(membership: TeamMembership) = guardedMutation(membership.teamId == teamId) {
        repository.saveMembership(membership)
    }

    /**
     * Requests removal of an item present in the latest retained scoped list.
     * Missing local content or an unknown ID produces INVALID_INPUT without a repository
     * call. The repository still checks current references and deletion conflicts; no dependent
     * records are removed implicitly. Observation supplies the resulting list.
     *
     * @param userId Identity of the currently displayed item or membership to remove.
     * @return The accepted mutation Job, or null when busy or closed.
     */
    fun remove(userId: UserId) = guardedMutation(state.value.data?.any { it.userId == userId } == true) {
        repository.removeMembership(teamId, userId)
    }
}
