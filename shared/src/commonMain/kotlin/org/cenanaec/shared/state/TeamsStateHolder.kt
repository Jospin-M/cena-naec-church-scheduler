package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.Team
import org.cenanaec.shared.model.TeamId
import org.cenanaec.shared.model.TeamMembership
import org.cenanaec.shared.model.UserId
import org.cenanaec.shared.repository.TeamRepository

class TeamsStateHolder(
    userId: UserId,
    repository: TeamRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Team>>(scope, { repository.observeTeams(userId) })

class RosterStateHolder(
    private val teamId: TeamId,
    private val repository: TeamRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<TeamMembership>>(scope, { repository.observeMembers(teamId) }) {
    fun save(membership: TeamMembership) = guardedMutation(membership.teamId == teamId) {
        repository.saveMembership(membership)
    }

    fun remove(userId: UserId) = guardedMutation(state.value.data?.any { it.userId == userId } == true) {
        repository.removeMembership(teamId, userId)
    }
}
