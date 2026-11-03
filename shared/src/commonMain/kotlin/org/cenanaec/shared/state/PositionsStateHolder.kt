package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.Position
import org.cenanaec.shared.model.PositionId
import org.cenanaec.shared.model.TeamId
import org.cenanaec.shared.repository.PositionRepository

/**
 * Observed scheduling responsibilities and mutations for one team.
 *
 * Observation starts during construction. Close the holder when its owning screen is
 * disposed, or let cancellation of the supplied parent scope stop all child work.
 * A new bound identity requires a new holder. Scope guards are not authorization.
 *
 * @param teamId Owning team bound for observation and writes.
 * @param repository Position observation and write boundary.
 * @param scope Lifecycle-bound parent scope with a Job and the intended UI dispatcher.
 */
class PositionsStateHolder(
    private val teamId: TeamId,
    private val repository: PositionRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Position>>(scope, { repository.observePositions(teamId) }) {
    /**
     * Requests storage of a position snapshot after checking that the position belongs to the bound team.
     * New IDs are allowed. A scope mismatch becomes INVALID_INPUT without a repository
     * call; repository validation still determines reference and conflict failures. Successful
     * writes reach read state through observation rather than optimistic snapshot editing.
     *
     * @param position Validated domain snapshot to create or update.
     * @return The mutation Job, or null when another write is active or this holder is closed.
     */
    fun save(position: Position) = guardedMutation(position.teamId == teamId) { repository.savePosition(position) }
    /**
     * Requests removal of an item present in the latest retained scoped list.
     * Missing local content or an unknown ID produces INVALID_INPUT without a repository
     * call. The repository still checks current references and deletion conflicts; no dependent
     * records are removed implicitly. Observation supplies the resulting list.
     *
     * @param id Identity of the currently displayed item or membership to remove.
     * @return The accepted mutation Job, or null when busy or closed.
     */
    fun remove(id: PositionId) = guardedMutation(state.value.data?.any { it.id == id } == true) {
        repository.removePosition(id)
    }
}
