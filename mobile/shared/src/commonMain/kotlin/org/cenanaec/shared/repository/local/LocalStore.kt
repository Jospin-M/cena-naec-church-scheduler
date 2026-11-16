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

/**
 * Private immutable snapshot shared by all six in-memory repositories.
 * All maps are replaced on write, never edited in place. The membership index uses a
 * team/user pair so roles are scoped to a team and duplicate relationships cannot coexist.
 *
 * @property users Profiles keyed by user ID.
 * @property teams Teams keyed by team ID.
 * @property memberships Memberships keyed by team ID and user ID.
 * @property events Occurrences keyed by event ID.
 * @property positions Responsibilities keyed by position ID.
 * @property availability Declarations keyed by availability ID.
 * @property assignments Slots keyed by assignment ID.
 * @property unavailable Whether reads and writes should report a simulated outage.
 */
internal data class LocalState(
    val users: Map<String, User>,
    val teams: Map<String, Team>,
    val memberships: Map<Pair<String, String>, TeamMembership>,
    val events: Map<String, Event>,
    val positions: Map<String, Position>,
    val availability: Map<String, Availability>,
    val assignments: Map<String, Assignment>,
    val unavailable: Boolean = false,
    val allowedEmails: Map<String, Set<String>> = emptyMap(),
) {
    /**
     * Tests the composite membership key in this immutable snapshot.
     * It does not query another snapshot or interpret the stored role.
     *
     * @param teamId Team scope to inspect.
     * @param userId User expected to participate.
     * @return True when this team/user pair is indexed.
     */
    fun hasMembership(teamId: String, userId: String) = (teamId to userId) in memberships
}

/**
 * A mutation decision returned while the store mutex is held.
 * A rejected mutation pairs Failure with the original state. Successful decisions
 * carry a replacement state; constructing this value alone commits nothing.
 *
 * @param T Successful return type.
 * @property result Outcome returned to the operation caller.
 * @property state Snapshot to publish if this decision is installed.
 */
internal data class Change<out T>(val result: RepositoryResult<T>, val state: LocalState)

/**
 * Builds a successful mutation description without publishing it.
 * Only LocalStore.write installs the supplied next snapshot.
 *
 * @param T Successful operation value type.
 * @param value Value returned to the repository caller.
 * @param next Replacement immutable store snapshot.
 * @return The success result paired with its candidate committed state.
 */
internal fun <T> LocalState.saved(value: T, next: LocalState) = Change(RepositoryResult.Success(value), next)
/**
 * Describes a rejected mutation while retaining this exact store snapshot.
 * No records change and the state flow does not receive a different state.
 *
 * @param error Expected rejection category.
 * @return A failure paired with the unchanged receiver state.
 */
internal fun LocalState.failed(error: RepositoryError) = Change(RepositoryResult.Failure(error), this)
/**
 * Converts a nullable map lookup into the repository missing-record convention.
 *
 * @param T Type of the looked-up domain value.
 * @param value Located value, or null if no key matched.
 * @return Success(value) for a present record, otherwise NOT_FOUND.
 */
internal fun <T> found(value: T?): RepositoryResult<T> =
    if (value == null) RepositoryResult.Failure(RepositoryError.NOT_FOUND) else RepositoryResult.Success(value)

/**
 * Concurrency and observation engine for one isolated in-memory repository bundle.
 * A coroutine mutex serializes writes and StateFlow publishes immutable snapshots.
 * No disk IO, network calls, owned background scopes, or persistent storage are used.
 *
 * @throws IllegalArgumentException when the seed has duplicate keys or invalid references.
 *
 * @param seed Input graph copied and validated during construction.
 */
internal class LocalStore(seed: LocalRepositoryData) {
    private val mutex = Mutex()
    private val state = MutableStateFlow(seed.toState())

    /**
     * Projects current immutable snapshots into a cancellable observation.
     * An outage bypasses the query with UNAVAILABLE. Equal query results are suppressed, and
     * StateFlow may conflate rapid writes for slow collectors. Neither query exceptions nor
     * downstream collector failures are caught; no background scope is allocated.
     *
     * @param T Projected result type.
     * @param identifiers Raw query keys; blank keys emit INVALID_INPUT without invoking query.
     * @param query Side-effect-free query evaluated on each relevant store snapshot.
     * @return A flow emitting the current query result and later distinct results.
     */
    fun <T> observe(vararg identifiers: String, query: LocalState.() -> RepositoryResult<T>) = state.map {
        when {
            it.unavailable -> RepositoryResult.Failure(RepositoryError.UNAVAILABLE)
            !identifiers.all(::isValidIdentifier) -> RepositoryResult.Failure(RepositoryError.INVALID_INPUT)
            else -> it.query()
        }
    }.distinctUntilChanged()

    /**
     * Queries one coherent snapshot without holding a mutation lock.
     * Cancellation is checked before reading. Simulated outages return UNAVAILABLE without
     * invoking the query; query defects propagate unchanged.
     *
     * @param T Read result type.
     * @param identifiers Raw lookup keys; blank keys produce INVALID_INPUT without querying.
     * @param query Side-effect-free lookup applied to the selected snapshot.
     * @return The query result, or UNAVAILABLE during a simulated outage.
     */
    suspend fun <T> read(vararg identifiers: String, query: LocalState.() -> RepositoryResult<T>): RepositoryResult<T> {
        currentCoroutineContext().ensureActive()
        val snapshot = state.value
        return when {
            snapshot.unavailable -> RepositoryResult.Failure(RepositoryError.UNAVAILABLE)
            !identifiers.all(::isValidIdentifier) -> RepositoryResult.Failure(RepositoryError.INVALID_INPUT)
            else -> snapshot.query()
        }
    }

    /**
     * Serializes validation and commit across all repository interfaces.
     * Cancellation is checked before waiting and after acquiring the coroutine mutex. The
     * non-suspending change callback must not mutate the current snapshot. Outages reject
     * the write with UNAVAILABLE; otherwise its candidate snapshot is published atomically.
     * A cancellation after a completed commit does not undo that commit.
     *
     * @param T Successful mutation result type.
     * @param identifiers Raw operation keys; blank keys reject the write with INVALID_INPUT.
     * @param change Validation and candidate-state builder running under the shared mutex.
     * @return The mutation result, or UNAVAILABLE without invoking change.
     */
    suspend fun <T> write(vararg identifiers: String, change: LocalState.() -> Change<T>): RepositoryResult<T> {
        currentCoroutineContext().ensureActive()
        return mutex.withLock {
            currentCoroutineContext().ensureActive()
            val snapshot = state.value
            if (snapshot.unavailable) return@withLock RepositoryResult.Failure(RepositoryError.UNAVAILABLE)
            if (!identifiers.all(::isValidIdentifier)) return@withLock RepositoryResult.Failure(RepositoryError.INVALID_INPUT)
            val update = snapshot.change()
            state.value = update.state
            update.result
        }
    }

    /**
     * Toggles a simulated outage without deleting or resetting records.
     * Existing observers emit UNAVAILABLE and recover when the flag is cleared. Reads and
     * writes fail while unavailable. Cancellation propagates; toggling is serialized with writes.
     *
     * @param unavailable True to reject data operations, false to restore access.
     */
    suspend fun setUnavailable(unavailable: Boolean) {
        currentCoroutineContext().ensureActive()
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            state.value = state.value.copy(unavailable = unavailable)
        }
    }
}

/**
 * Copies a seed collection into an identifier-keyed map and checks uniqueness.
 *
 * @throws IllegalArgumentException when two records have the same selected key.
 *
 * @param K Identifier or composite-key type.
 * @param V Seed value type.
 * @param key Pure key selector evaluated for each input record.
 * @return A new map containing all input records.
 */
private fun <K, V> List<V>.index(key: (V) -> K): Map<K, V> {
    val indexed = associateBy(key)
    require(indexed.size == size) { "Duplicate seed identifier" }
    return indexed
}

/**
 * Copies and validates the complete seed graph before it can be observed.
 * Checks unique IDs, membership keys, parent existence, event/position team consistency,
 * and membership for declarations and assignees. Existing seed responses may be accepted
 * or declined: loading a snapshot is not the same operation as creating a new request.
 *
 * @throws IllegalArgumentException for duplicate IDs or invalid cross-record references.
 *
 * @return An isolated immutable store snapshot with simulated outages disabled.
 */
private fun LocalRepositoryData.toState(): LocalState {
    val state = LocalState(
        users.index { it.id }, teams.index { it.id }, memberships.index { it.teamId to it.userId },
        events.index { it.id }, positions.index { it.id }, availability.index { it.id }, assignments.index { it.id },
    )
    with(state) {
        require(memberships.values.all { it.teamId in teams && it.userId in users }) { "Invalid seed membership" }
        require(events.values.all { it.teamId in teams }) { "Invalid seed event" }
        require(positions.values.all { position ->
            position.teamId in teams &&
                position.defaultUserId?.let { (position.teamId to it) in memberships } != false
        }) { "Invalid seed position" }
        require(availability.values.all { hasMembership(it.teamId, it.userId) }) { "Invalid seed availability" }
        require(assignments.values.all {
            val event = events[it.eventId]
            event != null && positions[it.positionId]?.teamId == event.teamId &&
                (it.userId == null || hasMembership(event.teamId, it.userId))
        }) { "Invalid seed assignment" }
    }
    return state
}
