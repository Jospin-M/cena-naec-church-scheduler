package org.cenanaec.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.resources.*
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Renders the shared four-tab bottom bar with a caller-owned selected destination.
 *
 * Members and leaders share Home, Schedule, Team and Settings. The bar uses a single
 * 73dp baseline, and selection changes color without changing icon or label geometry.
 * Every inactive icon and label uses the reference's neutral gray, independent of selection.
 * Icons use the Settings reference's 22dp artwork and 1.5dp strokes in every selection state.
 * Source column proportions adapt to available width and labels can wrap or grow with font scaling.
 * Pointer taps activate only the 22dp icon bounds. Labels and surrounding space do not navigate.
 * The whole tab remains named, focusable and actionable for assistive technology and keyboards.
 *
 * The bar emits only requests for a different tab. Reselecting the current tab is a no-op, so it
 * cannot reset a caller-owned stack or scroll position. No route, role, user, back-stack or coroutine
 * state is constructed here; callers own destination state, routing, permissions and lifecycle.
 * Selectable tab semantics expose one selected item and support normal focus/keyboard activation.
 *
 * @param activeDestination Current top-level destination, supplied by the screen/router.
 * @param labels Caller-localized visible labels and accessible tab names.
 * @param onDestinationSelected Synchronous request callback for a different destination; caller updates state.
 * @param modifier Layout/semantics for the complete bar including the requested platform insets.
 * @param windowInsets Safe horizontal/bottom insets, applied outside the source visual baseline.
 * Pass WindowInsets(0) if an ancestor already consumes them or for a source-sized visual preview.
 */
@Composable
fun CenaBottomNavigation(
    activeDestination: CenaDestination,
    labels: CenaNavigationLabels,
    onDestinationSelected: (CenaDestination) -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
) {
    val inactiveColor = Color(0xFF4A4A4A)
    val activeColor = when (activeDestination) {
        CenaDestination.Home -> CenaTheme.colors.homeActive
        CenaDestination.Schedule -> CenaTheme.colors.scheduleActive
        CenaDestination.Team -> CenaTheme.colors.teamActive
        CenaDestination.Settings -> CenaTheme.colors.settingsActive
    }
    val artwork = navigationArtwork()
    Box(modifier.fillMaxWidth().background(CenaTheme.colors.screen).windowInsetsPadding(windowInsets)) {
        Box {
            Row(
                Modifier.fillMaxWidth().selectableGroup().heightIn(min = CenaTheme.dimensions.navigationSettingsHeight)
                    .padding(horizontal = CenaTheme.spacing.s10, vertical = CenaTheme.spacing.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CenaDestination.entries.forEachIndexed { index, destination ->
                    key(destination) {
                        val selected = destination == activeDestination
                        val activate = { if (!selected) onDestinationSelected(destination) }
                        Column(
                            Modifier.weight(1f).semantics(mergeDescendants = true) {
                                this.selected = selected
                                role = Role.Tab
                                onClick { activate(); true }
                            }.onKeyEvent {
                                if (it.type == KeyEventType.KeyUp && (it.key == Key.Enter || it.key == Key.Spacebar)) {
                                    activate()
                                    true
                                } else false
                            }.focusable().heightIn(min = 56.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Image(
                                painterResource(artwork[index]), null,
                                Modifier.size(CenaTheme.dimensions.iconNavigationSmall)
                                    .pointerInput(destination, selected) {
                                        detectTapGestures { point ->
                                            if (point.x >= 0 && point.x < size.width &&
                                                point.y >= 0 && point.y < size.height
                                            ) activate()
                                        }
                                    },
                                colorFilter = ColorFilter.tint(if (selected) activeColor else inactiveColor),
                            )
                            Spacer(Modifier.height(CenaTheme.spacing.s4))
                            Text(
                                labelFor(destination, labels),
                                color = if (selected) activeColor else inactiveColor,
                                style = CenaTheme.typography.regular11,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFECEDEF)).align(Alignment.TopCenter))
        }
    }
}

/**
 * Resolves labels by stable typed identity, never by display text or a mutable list position.
 * @param destination Approved destination identity.
 * @param labels Caller-owned localized names.
 * @return Label corresponding to the destination, including after localization changes.
 */
private fun labelFor(destination: CenaDestination, labels: CenaNavigationLabels): String = when (destination) {
    CenaDestination.Home -> labels.home
    CenaDestination.Schedule -> labels.schedule
    CenaDestination.Team -> labels.team
    CenaDestination.Settings -> labels.settings
}

/**
 * Supplies fixed local artwork in the approved tab order, independent of selection.
 *
 * The Settings reference supplies the four 22dp icons with 1.5dp strokes.
 *
 * @return Four local drawable resources in Home/Schedule/Team/Settings order.
 */
private fun navigationArtwork(): List<DrawableResource> = listOf(
    Res.drawable.chu28_settings_home, Res.drawable.chu28_settings_calendar,
    Res.drawable.chu28_settings_team, Res.drawable.chu28_settings_settings,
)
