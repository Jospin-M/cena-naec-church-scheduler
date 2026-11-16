package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.Assignment
import org.cenanaec.shared.model.AssignmentResponse

/**
 * Storage boundary for event slots, allocation changes, and current-member responses.
 *
 * Implementations return domain models and typed expected failures, not transport DTOs.
 * Observations supply current snapshots; writes validate references atomically and preserve
 * data on failure. List results have deterministic raw-ID order and previously emitted
 * lists must not be mutated. Cancellation and programming defects are not domain failures.
 * These client consistency rules do not replace server-side authorization.
 *
 * @see org.cenanaec.shared.repository.RepositoryResult
 */
interface AssignmentRepository {
    /**
     * Observes filled and unfilled slots in one event, sorted by raw assignment ID.
     * Pending, accepted, and declined responses are all included.
     * Each subscription receives an initial result and later changed snapshots. Missing parents
     * produce NOT_FOUND; existing parents without matches produce a successful empty list.
     * Expected failures are values and may recover on the same subscription. Collection
     * is cancellable; collector failures and cancellation are not converted to domain errors.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param eventId Parent event whose slots are observed.
     * @return Complete assignment snapshots or expected repository failures.
     */
    fun observeAssignments(eventId: String): Flow<RepositoryResult<List<Assignment>>>

    /**
     * Observes assignments currently allocated to one user across their teams.
     * All response states are retained and records are sorted by raw assignment ID. Unfilled
     * slots and assignments allocated to other users are excluded.
     * Each subscription receives an initial result and later changed snapshots. Missing parents
     * produce NOT_FOUND; existing parents without matches produce a successful empty list.
     * Expected failures are values and may recover on the same subscription. Collection
     * is cancellable; collector failures and cancellation are not converted to domain errors.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param userId Current assignee used to select assignments.
     * @return Complete user-assignment snapshots or expected repository failures.
     */
    fun observeAssignmentsForUser(userId: String): Flow<RepositoryResult<List<Assignment>>>

    /**
     * Creates a pending slot or updates an existing slot without bypassing response rules.
     * The event and position must share a team; an assignee must be a member (INVALID_REFERENCE).
     * Existing event/position IDs cannot change (CONFLICT). New slots must be PENDING. Changing
     * assignee resets the response; for the same assignee, save may preserve or reset a response
     * but cannot introduce acceptance/decline (INVALID_INPUT). Use respond for member responses.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * @param assignment Slot snapshot to create or update; the returned response may be reset to PENDING.
     * @return The actual stored assignment, or an expected failure.
     */
    suspend fun saveAssignment(assignment: Assignment): RepositoryResult<Assignment>

    /**
     * Atomically records ACCEPTED or DECLINED for the current assignee.
     * PENDING is INVALID_INPUT; an absent or different assignee is CONFLICT, and a missing slot
     * is NOT_FOUND. A conflicting response to a leader's self-confirmed slot is rejected.
     * Repeating the same response succeeds unchanged. userId identifies the
     * responding member for consistency checking; it is not an authentication credential.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * @param id Existing assignment receiving the response.
     * @param userId User expected to be the current assignee.
     * @param response ACCEPTED or DECLINED choice to record.
     * @return The updated assignment snapshot, or an expected failure.
     */
    suspend fun respond(
        id: String,
        userId: String,
        response: AssignmentResponse,
    ): RepositoryResult<Assignment>

    /**
     * Removes an existing assignment slot, including its recorded response.
     * A missing slot produces NOT_FOUND. The parent event and position are retained.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param id Slot to remove.
     * @return Success(Unit) after removal, or an expected failure.
     */
    suspend fun removeAssignment(id: String): RepositoryResult<Unit>
}
