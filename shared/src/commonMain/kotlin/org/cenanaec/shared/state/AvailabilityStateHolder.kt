package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.Availability
import org.cenanaec.shared.model.AvailabilityId
import org.cenanaec.shared.model.TeamId
import org.cenanaec.shared.model.UserId
import org.cenanaec.shared.repository.AvailabilityRepository

/**
 * Observed declarations and mutations for one user within one team.
 *
 * Observation starts during construction. Close the holder when its owning screen is
 * disposed, or let cancellation of the supplied parent scope stop all child work.
 * A new bound identity requires a new holder. Scope guards are not authorization.
 *
 * @param teamId Team scope of the declarations.
 * @param userId User whose explicit declarations are observed and edited.
 * @param repository Availability observation and write boundary.
 * @param scope Lifecycle-bound parent scope with a Job and the intended UI dispatcher.
 */
class AvailabilityStateHolder(
    private val teamId: TeamId,
    private val userId: UserId,
    private val repository: AvailabilityRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Availability>>(scope, { repository.observeAvailability(teamId, userId) }) {
    /**
     * Requests storage of an availability snapshot after checking that both its team and user equal this holder's bindings.
     * New IDs are allowed. A scope mismatch becomes INVALID_INPUT without a repository
     * call; repository validation still determines reference and conflict failures. Successful
     * writes reach read state through observation rather than optimistic snapshot editing.
     *
     * @param availability Validated domain snapshot to create or update.
     * @return The mutation Job, or null when another write is active or this holder is closed.
     */
    fun save(availability: Availability) = guardedMutation(availability.teamId == teamId && availability.userId == userId) {
        repository.saveAvailability(availability)
    }

    /**
     * Requests removal of an item present in the latest retained scoped list.
     * Missing local content or an unknown ID produces INVALID_INPUT without a repository
     * call. The repository still checks current references and deletion conflicts; no dependent
     * records are removed implicitly. Observation supplies the resulting list.
     *
     * @param id Identity of the currently displayed item or membership to remove.
     * @return The accepted mutation Job, or null when busy or closed.
     */
    fun remove(id: AvailabilityId) = guardedMutation(state.value.data?.any { it.id == id } == true) {
        repository.removeAvailability(id)
    }
}
