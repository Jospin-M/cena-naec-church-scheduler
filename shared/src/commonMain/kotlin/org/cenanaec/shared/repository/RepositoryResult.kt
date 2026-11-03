package org.cenanaec.shared.repository

/** Expected failures, independent of HTTP codes, databases, and localized UI messages. */
enum class RepositoryError {
    NOT_FOUND,
    INVALID_INPUT,
    INVALID_REFERENCE,
    CONFLICT,
    UNAVAILABLE,
}

/** Cancellation and unexpected programming errors propagate as exceptions, never as [Failure]. */
sealed interface RepositoryResult<out T> {
    data class Success<T>(val value: T) : RepositoryResult<T>
    data class Failure(val error: RepositoryError) : RepositoryResult<Nothing>
}

/** Transforms successful data without catching exceptions from the caller's transformation. */
inline fun <T, R> RepositoryResult<T>.map(transform: (T) -> R): RepositoryResult<R> = when (this) {
    is RepositoryResult.Success -> RepositoryResult.Success(transform(value))
    is RepositoryResult.Failure -> this
}
