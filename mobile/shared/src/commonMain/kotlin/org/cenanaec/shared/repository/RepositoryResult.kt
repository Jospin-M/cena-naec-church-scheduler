package org.cenanaec.shared.repository

/**
 * Expected failure categories independent of HTTP, SQL, localized text, and credentials.
 * Callers may handle these explicitly. Validation ordering is not part of the contract;
 * when several rules fail, implementations may report the first applicable category.
 */
enum class RepositoryError {
    /**
     * The requested record, deletion target, or queried parent does not exist.
     */
    NOT_FOUND,
    /**
     * Arguments violate the operation rules, such as submitting PENDING as a member response.
     */
    INVALID_INPUT,
    /**
     * Referenced records or required memberships are missing, or related records belong to different teams.
     */
    INVALID_REFERENCE,
    /**
     * Current ownership, allocation, or dependent records prevent the requested operation.
     */
    CONFLICT,
    /**
     * The acting member's current team role does not permit the operation.
     */
    FORBIDDEN,
    /** The authenticated session is missing or no longer accepted. */
    SIGN_IN_REQUIRED,
    /** No connection could be established or kept open. */
    OFFLINE,
    /** The operation did not complete before the request deadline. */
    TIMEOUT,
    /** The service responded with an unexpected server error. */
    SERVER_ERROR,
    /** A successful response could not be interpreted according to the API contract. */
    INVALID_RESPONSE,
    /**
     * A temporary service/storage failure or simulated local outage prevents the operation.
     */
    UNAVAILABLE,
}

/**
 * Outcome of a repository read or write.
 * Covariance lets the same failure be returned for any result type. Missing entities
 * are explicit failures rather than nullable successes. Cancellation and programming
 * defects propagate as exceptions and must not be wrapped in Failure.
 *
 * @param T Successful domain value, snapshot list, or Unit for deletion.
 */
sealed interface RepositoryResult<out T> {
    /**
     * A completed operation with its actual stored or observed domain value.
     *
     * @param T Type of the successful value.
     * @property value Successful data; Unit denotes a completed deletion.
     */
    data class Success<T>(val value: T) : RepositoryResult<T>
    /**
     * An expected operation failure containing no transport or UI-specific details.
     *
     * @property error Category callers can handle or present with localized UI text.
     */
    data class Failure(val error: RepositoryError) : RepositoryResult<Nothing>
}

/**
 * Transforms successful repository data without changing the underlying repository.
 * Failure is returned unchanged and does not invoke the transformation. Exceptions from
 * caller code, including cancellation, propagate rather than being converted into Failure.
 *
 * @param T Source success type.
 * @param R Mapped success type.
 * @param transform Projection invoked exactly once for a successful value.
 * @return A success containing the projected value, or the original failure instance.
 */
inline fun <T, R> RepositoryResult<T>.map(transform: (T) -> R): RepositoryResult<R> = when (this) {
    is RepositoryResult.Success -> RepositoryResult.Success(transform(value))
    is RepositoryResult.Failure -> this
}
