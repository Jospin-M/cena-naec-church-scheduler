package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.Position

/**
 * Storage boundary for scheduling responsibilities, distinct from membership permissions.
 *
 * Implementations return domain models and typed expected failures, not transport DTOs.
 * Observations supply current snapshots; writes validate references atomically and preserve
 * data on failure. List results have deterministic raw-ID order and previously emitted
 * lists must not be mutated. Cancellation and programming defects are not domain failures.
 * These client consistency rules do not replace server-side authorization.
 *
 * @see org.cenanaec.shared.repository.RepositoryResult
 */
interface PositionRepository {
    /**
     * Observes scheduling responsibilities owned by one team, sorted by raw position ID.
     * Each subscription receives an initial result and later changed snapshots. Missing parents
     * produce NOT_FOUND; existing parents without matches produce a successful empty list.
     * Expected failures are values and may recover on the same subscription. Collection
     * is cancellable; collector failures and cancellation are not converted to domain errors.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param teamId Owning team whose positions are observed.
     * @return Complete position snapshots or expected repository failures.
     */
    fun observePositions(teamId: String): Flow<RepositoryResult<List<Position>>>

    /**
     * Creates or replaces a scheduling position by ID.
     * Its team and any default assignee's membership must exist (INVALID_REFERENCE).
     * Changing an existing position's owning team is CONFLICT.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * @param position Responsibility snapshot to store.
     * @return The stored position, or an expected failure.
     */
    suspend fun savePosition(position: Position): RepositoryResult<Position>

    /**
     * Removes an existing scheduling position without cascading assignment deletions.
     * Missing positions produce NOT_FOUND; positions referenced by any slot produce CONFLICT.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param id Position to remove after dependent assignments have been removed.
     * @return Success(Unit) after removal, or an expected failure.
     */
    suspend fun removePosition(id: String): RepositoryResult<Unit>
}
