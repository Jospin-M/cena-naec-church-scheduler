package org.cenanaec.shared.state

/** Read status accompanying a previously successful snapshot, without replacing its content. */
sealed interface SnapshotStatus {
    /** No refresh or read failure is pending. */
    data object Current : SnapshotStatus
    /** A refresh is running while the last successful snapshot stays visible. */
    data object Refreshing : SnapshotStatus
    /** A read failed after success; the last successful snapshot remains usable. */
    data class Failed(val error: UiError) : SnapshotStatus
}

/**
 * Renderable read states derived from [UiState]; mutation progress is independent.
 * @param T Non-null repository snapshot type, including successful empty collections.
 */
sealed interface ReadPresentation<out T : Any> {
    /** No data has loaded yet and the initial read is running. */
    data object Loading : ReadPresentation<Nothing>
    /** No successful snapshot exists, so the screen can show a blocking error and retry. */
    data class Error(val error: UiError) : ReadPresentation<Nothing>
    /** A successful snapshot contains no visible items under the screen's emptiness rule. */
    data class Empty<T : Any>(val data: T, val status: SnapshotStatus) : ReadPresentation<T>
    /** A successful snapshot renders as normal content, even during refresh or a read failure. */
    data class Content<T : Any>(val data: T, val status: SnapshotStatus) : ReadPresentation<T>
}

/**
 * Classifies a read without starting work, throwing repository errors, or discarding a snapshot.
 * An explicit error takes precedence over loading if both flags are set. No data, no error,
 * and no active read is treated as unexpected, never as a successful empty result.
 *
 * @param T Snapshot type.
 * @param isEmpty Pure screen-specific emptiness test, invoked only for non-null snapshots.
 * Defaults to false for screens that do not have an empty state; predicate exceptions propagate.
 * @return Loading or a blocking error before success; otherwise the retained snapshot and read status.
 */
fun <T : Any> UiState<T>.toReadPresentation(isEmpty: (T) -> Boolean = { false }): ReadPresentation<T> {
    val snapshot = data
    if (snapshot == null) {
        return when {
            error != null -> ReadPresentation.Error(error)
            isLoading -> ReadPresentation.Loading
            else -> ReadPresentation.Error(UiError.Unexpected)
        }
    }
    val status = when {
        error != null -> SnapshotStatus.Failed(error)
        isLoading -> SnapshotStatus.Refreshing
        else -> SnapshotStatus.Current
    }
    return if (isEmpty(snapshot)) ReadPresentation.Empty(snapshot, status)
    else ReadPresentation.Content(snapshot, status)
}
