package org.cenanaec.shared.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import org.cenanaec.shared.repository.RepositoryError

/** Exercises first-read and retained-snapshot presentation independently of Compose. */
class ReadPresentationTest {
    private val failure = UiError.Repository(RepositoryError.UNAVAILABLE)

    /** Initial loading is distinct from failure and does not call a list's emptiness predicate. */
    @Test
    fun noSnapshotIsLoadingOrBlockingFailure() {
        assertSame(ReadPresentation.Loading, UiState<List<String>>().toReadPresentation { error("No data") })
        assertEquals(ReadPresentation.Error(failure), UiState<String>(isLoading = false, error = failure).toReadPresentation())
    }

    /** Only the screen decides which successful data is empty, including filtered results. */
    @Test
    fun successfulEmptyDataIsNotAnErrorOrImplicitlyEmpty() {
        val data = listOf("hidden")
        val state = UiState(data, isLoading = false)
        assertEquals(ReadPresentation.Content(data, SnapshotStatus.Current), state.toReadPresentation())
        assertEquals(ReadPresentation.Empty(data, SnapshotStatus.Current), state.toReadPresentation { it.none { value -> value == "visible" } })
    }

    /** Refresh and failure preserve the same successful content instance and its typed error. */
    @Test
    fun refreshAndFailureKeepUsableData() {
        val data = listOf("Published event")
        assertEquals(ReadPresentation.Content(data, SnapshotStatus.Refreshing), UiState(data).toReadPresentation())
        val failed = UiState(data, isLoading = false, error = failure).toReadPresentation() as ReadPresentation.Content
        assertSame(data, failed.data)
        assertEquals(SnapshotStatus.Failed(failure), failed.status)
    }

    /** An empty success stays empty through a refresh or failed retry instead of becoming a blocking state. */
    @Test
    fun retainedEmptySnapshotKeepsItsReadStatus() {
        val data = emptyList<String>()
        assertEquals(ReadPresentation.Empty(data, SnapshotStatus.Refreshing), UiState(data).toReadPresentation(List<String>::isEmpty))
        assertEquals(ReadPresentation.Empty(data, SnapshotStatus.Failed(failure)),
            UiState(data, isLoading = false, error = failure).toReadPresentation(List<String>::isEmpty))
    }

    /** An inconsistent idle read cannot masquerade as empty and an explicit error takes precedence. */
    @Test
    fun ambiguousFlagsFailClosedWithoutInventingSuccess() {
        assertEquals(ReadPresentation.Error(UiError.Unexpected), UiState<String>(isLoading = false).toReadPresentation())
        assertEquals(ReadPresentation.Error(failure), UiState<String>(error = failure).toReadPresentation())
        assertEquals(ReadPresentation.Content("cached", SnapshotStatus.Failed(failure)),
            UiState("cached", error = failure).toReadPresentation())
    }
}
