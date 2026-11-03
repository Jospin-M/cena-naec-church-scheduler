package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.Position
import org.cenanaec.shared.model.PositionId
import org.cenanaec.shared.model.TeamId
import org.cenanaec.shared.repository.PositionRepository

class PositionsStateHolder(
    private val teamId: TeamId,
    private val repository: PositionRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Position>>(scope, { repository.observePositions(teamId) }) {
    fun save(position: Position) = guardedMutation(position.teamId == teamId) { repository.savePosition(position) }
    fun remove(id: PositionId) = guardedMutation(state.value.data?.any { it.id == id } == true) {
        repository.removePosition(id)
    }
}
