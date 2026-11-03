package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.Availability
import org.cenanaec.shared.model.AvailabilityId
import org.cenanaec.shared.model.TeamId
import org.cenanaec.shared.model.UserId
import org.cenanaec.shared.repository.AvailabilityRepository

class AvailabilityStateHolder(
    private val teamId: TeamId,
    private val userId: UserId,
    private val repository: AvailabilityRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Availability>>(scope, { repository.observeAvailability(teamId, userId) }) {
    fun save(availability: Availability) = guardedMutation(availability.teamId == teamId && availability.userId == userId) {
        repository.saveAvailability(availability)
    }

    fun remove(id: AvailabilityId) = guardedMutation(state.value.data?.any { it.id == id } == true) {
        repository.removeAvailability(id)
    }
}
