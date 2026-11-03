package org.cenanaec.shared.repository.local

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.cenanaec.shared.model.*
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.RepositoryResult

internal data class LocalState(
    val users: Map<UserId, User>,
    val teams: Map<TeamId, Team>,
    val memberships: Map<Pair<TeamId, UserId>, TeamMembership>,
    val events: Map<EventId, Event>,
    val positions: Map<PositionId, Position>,
    val availability: Map<AvailabilityId, Availability>,
    val assignments: Map<AssignmentId, Assignment>,
    val unavailable: Boolean = false,
) {
    fun hasMembership(teamId: TeamId, userId: UserId) = (teamId to userId) in memberships
}

internal data class Change<out T>(val result: RepositoryResult<T>, val state: LocalState)

internal fun <T> LocalState.saved(value: T, next: LocalState) = Change(RepositoryResult.Success(value), next)
internal fun LocalState.failed(error: RepositoryError) = Change(RepositoryResult.Failure(error), this)
internal fun <T> found(value: T?): RepositoryResult<T> =
    if (value == null) RepositoryResult.Failure(RepositoryError.NOT_FOUND) else RepositoryResult.Success(value)

internal class LocalStore(seed: LocalRepositoryData) {
    private val mutex = Mutex()
    private val state = MutableStateFlow(seed.toState())

    fun <T> observe(query: LocalState.() -> RepositoryResult<T>) = state.map {
        if (it.unavailable) RepositoryResult.Failure(RepositoryError.UNAVAILABLE) else it.query()
    }.distinctUntilChanged()

    suspend fun <T> read(query: LocalState.() -> RepositoryResult<T>): RepositoryResult<T> {
        currentCoroutineContext().ensureActive()
        val snapshot = state.value
        return if (snapshot.unavailable) RepositoryResult.Failure(RepositoryError.UNAVAILABLE) else snapshot.query()
    }

    suspend fun <T> write(change: LocalState.() -> Change<T>): RepositoryResult<T> {
        currentCoroutineContext().ensureActive()
        return mutex.withLock {
            currentCoroutineContext().ensureActive()
            val snapshot = state.value
            if (snapshot.unavailable) return@withLock RepositoryResult.Failure(RepositoryError.UNAVAILABLE)
            val update = snapshot.change()
            state.value = update.state
            update.result
        }
    }

    suspend fun setUnavailable(unavailable: Boolean) {
        currentCoroutineContext().ensureActive()
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            state.value = state.value.copy(unavailable = unavailable)
        }
    }
}

private fun <K, V> List<V>.index(key: (V) -> K): Map<K, V> {
    val indexed = associateBy(key)
    require(indexed.size == size) { "Duplicate seed identifier" }
    return indexed
}

private fun LocalRepositoryData.toState(): LocalState {
    val state = LocalState(
        users.index { it.id }, teams.index { it.id }, memberships.index { it.teamId to it.userId },
        events.index { it.id }, positions.index { it.id }, availability.index { it.id }, assignments.index { it.id },
    )
    with(state) {
        require(memberships.values.all { it.teamId in teams && it.userId in users }) { "Invalid seed membership" }
        require(events.values.all { it.teamId in teams }) { "Invalid seed event" }
        require(positions.values.all { it.teamId in teams }) { "Invalid seed position" }
        require(availability.values.all { hasMembership(it.teamId, it.userId) }) { "Invalid seed availability" }
        require(assignments.values.all {
            val event = events[it.eventId]
            event != null && positions[it.positionId]?.teamId == event.teamId &&
                (it.userId == null || hasMembership(event.teamId, it.userId))
        }) { "Invalid seed assignment" }
    }
    return state
}
