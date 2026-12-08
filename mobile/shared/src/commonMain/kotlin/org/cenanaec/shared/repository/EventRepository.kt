package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.Event

/**
 * One pending change to the assignee of an event position.
 * @property positionId Position within the event's team.
 * @property slotId Existing assignment ID, or null when filling a position without a slot.
 * @property previousUserId Assignee observed when editing began, or null for an empty position.
 * @property userId New assignee, or null to clear the existing slot.
 */
data class EventAssignmentSelection(
    val positionId: String,
    val slotId: String?,
    val previousUserId: String?,
    val userId: String?,
)

/**
 * Team-event storage boundary, including explicit publication and non-cascading deletion.
 *
 * Implementations return domain models and typed expected failures, not transport DTOs.
 * Observations supply current snapshots; writes validate references atomically and preserve
 * data on failure. List results have deterministic raw-ID order and previously emitted
 * lists must not be mutated. Cancellation and programming defects are not domain failures.
 * These client consistency rules do not replace server-side authorization.
 *
 * @see org.cenanaec.shared.repository.RepositoryResult
 */
interface EventRepository {
    /**
     * Observes all events in one team, sorted by raw event ID.
     * Both draft and published events are included; member visibility filtering belongs to callers.
     * Each subscription receives an initial result and later changed snapshots. Missing parents
     * produce NOT_FOUND; existing parents without matches produce a successful empty list.
     * Expected failures are values and may recover on the same subscription. Collection
     * is cancellable; collector failures and cancellation are not converted to domain errors.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param teamId Owning team whose events are observed.
     * @return Complete event snapshots or expected repository failures.
     */
    fun observeEvents(teamId: String): Flow<RepositoryResult<List<Event>>>

    /**
     * Reads one event snapshot without establishing an observation.
     * A missing ID produces NOT_FOUND and a temporary storage failure produces
     * UNAVAILABLE. The suspending read is non-blocking and propagates cancellation.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param id Stable identity of the requested event.
     * @return The current event, or an expected failure.
     */
    suspend fun getEvent(id: String): RepositoryResult<Event>

    /**
     * Creates or replaces an event by ID without sending notifications.
     * Restricted event types require the editor save with an eligible team leader identity.
     * The team must exist (INVALID_REFERENCE), and an existing event cannot change teams (CONFLICT).
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * @param event Validated occurrence snapshot, including its desired publication status.
     * @return The stored event, or an expected failure.
     */
    suspend fun saveEvent(event: Event): RepositoryResult<Event>

    /**
     * Replaces event details only if the stored event still matches the editor's baseline.
     * The check and write are atomic. Missing records return NOT_FOUND and changed records
     * return CONFLICT. Changing identity, ownership, or publication state returns INVALID_INPUT.
     * Restricted event types require the editor save with an eligible team leader identity.
     * Expected storage failures leave data intact. Cancellation propagates without rolling back a committed write.
     * @param expected Snapshot loaded when the editor opened.
     * @param event Validated replacement details for that snapshot.
     * @return The updated event or an expected failure.
     */
    suspend fun updateEvent(expected: Event, event: Event): RepositoryResult<Event>

    /**
     * Saves event details and the selected assignment changes in one transaction.
     * Validates team membership and position ownership. Rejects stale events and assignees,
     * and leaves both event and assignments intact on failure. Changed assignees start pending
     * except when the editing team leader assigns a slot to themselves.
     * Cancellation propagates and does not roll back an already committed save.
     * @param expected Existing editor baseline, or null when creating a new event.
     * @param event Event details to store.
     * @param selections Only the positions or slots whose assignee changed.
     * @param editorUserId Editing identity required for restricted types and checked for local self-confirmation.
     * @return The stored event or a typed failure.
     */
    suspend fun saveEventWithAssignments(
        expected: Event?, event: Event, selections: List<EventAssignmentSelection>, editorUserId: String? = null,
    ): RepositoryResult<Event>

    /**
     * Atomically marks an existing event PUBLISHED without sending notifications.
     * Missing events produce NOT_FOUND. Publishing an already published event succeeds unchanged.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param id Existing event to publish.
     * @return The published event snapshot, or an expected failure.
     */
    suspend fun publishEvent(id: String): RepositoryResult<Event>

    /**
     * Atomically marks an existing event DRAFT without modifying its assignments.
     * Repeating the action is safe. Blank IDs return INVALID_INPUT, absent events return
     * NOT_FOUND, and unavailable storage returns UNAVAILABLE. Cancellation propagates.
     * @param id Existing event to unpublish.
     * @return The draft event or a typed failure.
     */
    suspend fun unpublishEvent(id: String): RepositoryResult<Event>

    /**
     * Removes an upcoming event and its assignment slots and event-specific availability.
     * Missing events produce NOT_FOUND; events that have started produce CONFLICT.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param id Upcoming event to remove.
     * @return Success(Unit) after removal, or an expected failure.
     */
    suspend fun removeEvent(id: String): RepositoryResult<Unit>
}
