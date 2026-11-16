package org.cenanaec.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import org.cenanaec.shared.state.ReadPresentation
import org.cenanaec.shared.state.SnapshotStatus
import org.cenanaec.shared.state.UiError

/**
 * Composes one read-state slot without wrapping it in another layout or scroller.
 *
 * Snapshot refresh/failure updates keep the same content or empty slot composed so scroll and
 * input state need not reset. Callers place non-blocking read status inside those slots. This
 * renderer does not collect flows, launch work, retry, or turn mutation results into read errors.
 * The Figma draft does not specify missing-state visuals; callers supply localized content and
 * controls that fit each screen.
 *
 * @param T Snapshot type.
 * @param presentation Classification of the current read snapshot.
 * @param loading Initial read with no successful data.
 * @param error Blocking read failure; caller supplies localized text and any retry action.
 * @param content Normal or retained content, with its current read status.
 * @param empty Successful empty snapshot, including its refresh/failure status; defaults to
 * the content slot when the screen does not need a separate empty presentation.
 */
@Composable
fun <T : Any> CenaReadContent(
    presentation: ReadPresentation<T>,
    loading: @Composable () -> Unit,
    error: @Composable (UiError) -> Unit,
    content: @Composable (T, SnapshotStatus) -> Unit,
    empty: @Composable (T, SnapshotStatus) -> Unit = content,
) {
    when (presentation) {
        ReadPresentation.Loading -> loading()
        is ReadPresentation.Error -> error(presentation.error)
        is ReadPresentation.Empty -> empty(presentation.data, presentation.status)
        is ReadPresentation.Content -> content(presentation.data, presentation.status)
    }
}

/**
 * Marks localized status text for polite accessibility announcements without changing its visuals.
 * Apply to the status message, not the surrounding screen or retry button. The caller provides
 * the spoken text; this adds indeterminate progress semantics only while work is active.
 *
 * @param loading Whether the message represents an ongoing read.
 * @return The original modifier with read-status semantics appended.
 */
fun Modifier.cenaReadStatus(loading: Boolean = false): Modifier = semantics {
    liveRegion = LiveRegionMode.Polite
    if (loading) progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
}
