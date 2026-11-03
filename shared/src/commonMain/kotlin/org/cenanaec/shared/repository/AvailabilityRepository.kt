package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.Availability
import org.cenanaec.shared.model.AvailabilityId
import org.cenanaec.shared.model.TeamId
import org.cenanaec.shared.model.UserId

/** Explicit declarations, not an inferred availability verdict. See docs/repository-contracts.md. */
interface AvailabilityRepository {
    fun observeAvailability(teamId: TeamId, userId: UserId): Flow<RepositoryResult<List<Availability>>>

    /** Creates or replaces by ID. Overlapping declarations are retained for later policy resolution. */
    suspend fun saveAvailability(availability: Availability): RepositoryResult<Availability>

    suspend fun removeAvailability(id: AvailabilityId): RepositoryResult<Unit>
}
