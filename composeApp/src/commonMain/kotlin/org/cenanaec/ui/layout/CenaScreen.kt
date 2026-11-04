package org.cenanaec.ui.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.theme.CenaSpacing
import org.cenanaec.ui.theme.CenaTheme

/** Source gutters applied once, to scrollable content only. Full-width rows keep their own insets. */
object CenaScreenPadding {
    val EdgeToEdge = PaddingValues(0.dp)
    val Home = CenaSpacing.homeContent
    val EventDetails = PaddingValues(horizontal = CenaSpacing.s20)
    val EventEditor = PaddingValues(start = CenaSpacing.s16, top = CenaSpacing.s10,
        end = CenaSpacing.s16, bottom = CenaSpacing.s20)
    val Authentication = CenaSpacing.authGutter
}

/**
 * Lays out a bounded screen with fixed bars and a scrolling body for forms or short content.
 * The default scroll state is saveable inside CenaNavigationHost. Do not nest another vertical
 * scroller in the body; use CenaLazyScreen for long or paged lists.
 *
 * @param modifier Constraints for the whole screen, including safe areas.
 * @param contentPadding Insets inside the scroller; defaults to edge-to-edge for self-padded rows.
 * @param scrollState Body scroll position; never reset by header or footer updates.
 * @param windowInsets Safe drawing insets (including the keyboard); consumed ancestors are respected.
 * @param topBar Optional pinned header, outside body padding.
 * @param footer Optional pinned actions, outside body padding and above the keyboard.
 * @param content Scrollable body; callers own content spacing, state and callbacks.
 */
@Composable
fun CenaScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = CenaScreenPadding.EdgeToEdge,
    scrollState: ScrollState = rememberScrollState(),
    windowInsets: WindowInsets = WindowInsets.safeDrawing,
    topBar: @Composable () -> Unit = {},
    footer: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    CenaScreenFrame(modifier, windowInsets, topBar, footer) { body ->
        Column(body.verticalScroll(scrollState).padding(contentPadding), content = content)
    }
}

/**
 * Lays out a bounded screen with a lazy scrolling list between optional fixed bars.
 * Item keys and list state belong to the caller; the default state is saveable across tab switches.
 *
 * @param modifier Constraints for the whole screen, including safe areas.
 * @param contentPadding Insets included in the lazy list, not around the fixed bars.
 * @param listState List scroll position; supply an existing state when coordinating list behavior.
 * @param windowInsets Safe drawing insets (including the keyboard); consumed ancestors are respected.
 * @param topBar Optional pinned header.
 * @param footer Optional pinned actions.
 * @param content Lazy items, including caller-owned keys, separators and list sections.
 */
@Composable
fun CenaLazyScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = CenaScreenPadding.EdgeToEdge,
    listState: LazyListState = rememberLazyListState(),
    windowInsets: WindowInsets = WindowInsets.safeDrawing,
    topBar: @Composable () -> Unit = {},
    footer: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    CenaScreenFrame(modifier, windowInsets, topBar, footer) { body ->
        LazyColumn(body, state = listState, contentPadding = contentPadding, content = content)
    }
}

/**
 * Reserves safe areas once, then gives the body all bounded space between header and footer.
 * @param modifier Outer screen constraints.
 * @param windowInsets Insets for the complete screen.
 * @param topBar Pinned content before the body.
 * @param footer Pinned content after the body.
 * @param body Scrollable content accepting the weighted, full-width modifier.
 */
@Composable
private fun CenaScreenFrame(
    modifier: Modifier,
    windowInsets: WindowInsets,
    topBar: @Composable () -> Unit,
    footer: @Composable () -> Unit,
    body: @Composable (Modifier) -> Unit,
) {
    Column(modifier.fillMaxSize().background(CenaTheme.colors.screen).windowInsetsPadding(windowInsets)) {
        topBar()
        body(Modifier.weight(1f).fillMaxWidth())
        footer()
    }
}
