package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.Position
import org.cenanaec.shared.model.PositionId
import org.cenanaec.shared.model.TeamId

/** Scheduling positions are distinct from member/leader permissions. See docs/repository-contracts.md. */
interface PositionRepository {
    fun observePositions(teamId: TeamId): Flow<RepositoryResult<List<Position>>>

    /** Creates or replaces by ID; the owning team cannot change after creation. */
    suspend fun savePosition(position: Position): RepositoryResult<Position>

    /** Returns CONFLICT if an assignment references the position. */
    suspend fun removePosition(id: PositionId): RepositoryResult<Unit>
}
