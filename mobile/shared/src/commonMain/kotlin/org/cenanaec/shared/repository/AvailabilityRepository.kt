package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.cenanaec.shared.model.Availability
import org.cenanaec.shared.model.AvailabilityStatus
import org.cenanaec.shared.model.Event

/**
 * Storage boundary for explicit availability declarations rather than computed eligibility.
 *
 * Implementations return domain models and typed expected failures, not transport DTOs.
 * Observations supply current snapshots; writes validate references atomically and preserve
 * data on failure. List results have deterministic raw-ID order and previously emitted
 * lists must not be mutated. Cancellation and programming defects are not domain failures.
 * These client consistency rules do not replace server-side authorization.
 *
 * @see org.cenanaec.shared.repository.RepositoryResult
 */
interface AvailabilityRepository {
    /**
     * Observes explicit declarations for a user within a team, sorted by declaration ID.
     * Overlapping records are preserved; no implicit availability verdict is computed. A missing
     * membership is INVALID_REFERENCE, while a missing user or team is NOT_FOUND.
     * Each subscription receives an initial result and later changed snapshots. Missing parents
     * produce NOT_FOUND; existing parents without matches produce a successful empty list.
     * Expected failures are values and may recover on the same subscription. Collection
     * is cancellable; collector failures and cancellation are not converted to domain errors.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param teamId Team scope of the declarations.
     * @param userId User whose declarations are observed.
     * @return Complete declaration snapshots or expected failures.
     */
    fun observeAvailability(teamId: String, userId: String): Flow<RepositoryResult<List<Availability>>>

    /**
     * Observes a member's declaration for one occurrence.
     * @param event Visible occurrence defining the scope.
     * @param userId Member whose declaration is requested.
     * @return The current choice or null if the member has no declaration.
     */
    fun observeEventAvailability(event: Event, userId: String): Flow<RepositoryResult<AvailabilityStatus?>> =
        observeAvailability(event.teamId, userId).map { result ->
            result.map { rows -> rows.firstOrNull { it.eventId == event.id }?.status }
        }

    /**
     * Creates or replaces an explicit availability declaration by ID.
     * A valid team/user membership is required (INVALID_REFERENCE). Existing declarations cannot
     * move to another team or user (CONFLICT). Overlapping declarations remain separate records.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * @param availability Validated interval and availability status to store.
     * @return The stored declaration, or an expected failure.
     */
    suspend fun saveAvailability(availability: Availability): RepositoryResult<Availability>

    /**
     * Removes one explicit availability declaration by ID.
     * A missing declaration produces NOT_FOUND; removal does not infer an opposite declaration.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param id Declaration to remove.
     * @return Success(Unit) after removal, or an expected failure.
     */
    suspend fun removeAvailability(id: String): RepositoryResult<Unit>
}
