package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.User

/**
 * Profile read/write boundary, separate from credentials, authentication, and team roles.
 *
 * Implementations return domain models and typed expected failures, not transport DTOs.
 * Observations supply current snapshots; writes validate references atomically and preserve
 * data on failure. List results have deterministic raw-ID order and previously emitted
 * lists must not be mutated. Cancellation and programming defects are not domain failures.
 * These client consistency rules do not replace server-side authorization.
 *
 * @see org.cenanaec.shared.repository.RepositoryResult
 */
interface UserRepository {
    /**
     * Observes the latest profile, reporting NOT_FOUND until the user exists.
     * Expected failures are emitted as values, not null profiles. A later profile creation
     * or recovery may emit success without resubscribing. Cancellation and downstream
     * collector exceptions propagate; no localized error messages are supplied here.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param id User profile to observe.
     * @return A cancellable stream of profile snapshots or expected repository failures.
     */
    fun observeUser(id: String): Flow<RepositoryResult<User>>

    /**
     * Reads one profile snapshot without establishing an observation.
     * A missing ID produces NOT_FOUND and a temporary storage failure produces
     * UNAVAILABLE. The suspending read is non-blocking and propagates cancellation.
     *
     * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
     *
     * @param id Stable identity of the requested profile.
     * @return The current profile, or an expected failure.
     */
    suspend fun getUser(id: String): RepositoryResult<User>

    /**
     * Creates or replaces a profile by its existing caller-supplied ID.
     * This stores profile data only; it neither authenticates a user nor changes membership roles.
     * The operation is suspending and must not block the caller thread. Expected storage failures
     * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
     * propagates; it does not roll back a write already committed before cancellation.
     *
     * @param user Validated profile snapshot to store.
     * @return The stored profile on success, or an expected failure.
     */
    suspend fun saveUser(user: User): RepositoryResult<User>
}
