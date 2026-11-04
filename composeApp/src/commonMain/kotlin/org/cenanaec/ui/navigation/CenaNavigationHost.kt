package org.cenanaec.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import org.cenanaec.shared.navigation.FakeNavigationSession

/**
 * Remembers one navigation owner and reconciles fake context before composing its screens.
 * Updating the same owner also revokes previously emitted callbacks; replacing the owner would
 * leave callbacks referencing an obsolete leader session. Equal contexts do not reset history.
 * @param session Local member/leader context; no authentication or global container is created.
 * @return Main-thread navigation owner retained through recomposition, not process death.
 */
@Composable
fun rememberCenaNavigationState(session: FakeNavigationSession): CenaNavigationState {
    val state = remember { CenaNavigationState(session) }
    state.updateSession(session)
    return state
}

/**
 * Hosts caller-supplied product screens with guarded navigation and per-entry saveable UI state.
 *
 * Both roles see all five source tabs at roots. Details/edit/preferences screens omit the bottom
 * bar as in Figma. Screens use rememberSaveable/rememberScrollState to retain local state across
 * tab switches and nested routes. Popped/cancelled entries and replaced sessions are evicted.
 * Callers handle Back with state.back(), root exit, persistence and product-screen composition.
 * This foundation does not fabricate screens assigned to subsequent product issues.
 *
 * @param state Explicit UI-thread-owned navigation state.
 * @param labels Caller-localized tab names.
 * @param modifier Complete host layout; normally fills the application content area.
 * @param windowInsets Bottom bar safe areas. At a root, the bar reserves the bottom inset and the
 * screen slot consumes that same inset without adding padding. Nested screens own all their insets.
 * @param content Product screen for the current typed entry; route changes never run mutation callbacks.
 */
@Composable
fun CenaNavigationHost(
    state: CenaNavigationState,
    labels: CenaNavigationLabels,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
    content: @Composable (CenaNavigationEntry) -> Unit,
) {
    key(state) {
        val holder = rememberSaveableStateHolder()
        val previousIds = remember { mutableSetOf<Long>() }
        val liveIds = state.entries.map { it.id }.toSet()
        val entry = state.currentEntry
        val showBottomBar = entry.route is CenaRoute.Root
        Column(modifier.fillMaxSize()) {
            val body = Modifier.weight(1f).fillMaxWidth()
            Box(if (showBottomBar) body.consumeWindowInsets(windowInsets.only(WindowInsetsSides.Bottom)) else body) {
                holder.SaveableStateProvider(entry.id) { content(entry) }
            }
            if (showBottomBar) {
                CenaBottomNavigation(state.activeDestination, labels, state::selectTab,
                    windowInsets = windowInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            }
        }
        SideEffect {
            (previousIds - liveIds).forEach(holder::removeState)
            previousIds.clear()
            previousIds.addAll(liveIds)
        }
    }
}

/**
 * Emits a leader-only control only when currently allowed, and supplies an activation-time guard.
 * @param state Live navigation owner; both session and originating entry are rechecked on activation.
 * @param action Requested capability and source-route constraint.
 * @param onAllowed Screen-owned synchronous callback; owns mutations, errors and coroutine lifecycle.
 * @param content Existing source-matched component receiving a guarded click callback.
 */
@Composable
fun CenaLeaderControl(
    state: CenaNavigationState,
    action: CenaLeaderAction,
    onAllowed: () -> Unit,
    content: @Composable (onClick: () -> Unit) -> Unit,
) {
    val entryId = state.currentEntry.id
    if (state.isAvailable(action)) content {
        if (state.currentEntry.id == entryId) state.perform(action, onAllowed)
    }
}
