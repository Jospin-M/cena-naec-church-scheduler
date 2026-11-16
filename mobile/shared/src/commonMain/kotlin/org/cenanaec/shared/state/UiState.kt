package org.cenanaec.shared.state

import org.cenanaec.shared.repository.RepositoryError

/**
 * Presentation-safe error classification shared by reads and mutations.
 *
 * These values contain neither localized messages nor raw exceptions. Screens choose
 * localized presentation; cancellation does not become a UiError.
 */
sealed interface UiError {
    /**
     * An expected domain failure that the screen can handle by category.
     *
     * @property error Repository failure category preserved without transport details.
     */
    data class Repository(val error: RepositoryError) : UiError
    /**
     * A non-cancellation Exception or missing initial snapshot ended an operation unexpectedly.
     *
     * Exception details are deliberately absent from presentation state.
     */
    data object Unexpected : UiError
}

/**
 * Immutable observation state, including retained data during refresh or failure.
 * A successful empty list is data. Success clears both loading and error, while failure
 * ends loading and preserves the previous snapshot. Values are emitted through read-only StateFlow.
 *
 * @param T Non-null snapshot type.
 * @property data Last successful snapshot, or null before any success.
 * @property isLoading True initially and during an explicit refresh until its first result.
 * @property error Current read failure, or null initially, during refresh, and after success.
 */
data class UiState<T : Any>(
    val data: T? = null,
    val isLoading: Boolean = true,
    val error: UiError? = null,
)

/**
 * Lifecycle of a single submitted UI mutation, independent from observation state.
 *
 * Only one mutation may run per holder. Completion indicators persist until acknowledged
 * or another action begins; observer updates, not optimistic edits, supply changed data.
 */
sealed interface MutationState {
    /**
     * No unacknowledged mutation result is shown; also used after cancellation or close.
     */
    data object Idle : MutationState
    /**
     * A write has been accepted and has not completed; duplicate submissions are rejected.
     */
    data object Running : MutationState
    /**
     * The repository returned success; observation may publish its updated snapshot separately.
     */
    data object Succeeded : MutationState
    /**
     * The accepted mutation completed with an expected or unexpected presentation error.
     *
     * @property error Presentation-safe error; no read data is discarded.
     */
    data class Failed(val error: UiError) : MutationState
}
