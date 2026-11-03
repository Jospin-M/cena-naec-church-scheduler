package org.cenanaec.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.resources.*
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Renders all five source bottom-navigation variants with a caller-owned selected destination.
 *
 * Members and leaders share Home, Schedule, Events, Team and Settings. Each selected destination
 * preserves its observed label colors/metrics, border, padding and 68/82/73dp baseline.
 * Events always uses the dotted calendar at 24dp, gray when inactive and red when selected.
 * Source column proportions adapt to available width and labels can wrap or grow with font scaling.
 * Tab targets are at least 48dp tall, with the original visible content alignment retained.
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
    val settings = activeDestination == CenaDestination.Settings
    val events = activeDestination == CenaDestination.Events
    val team = activeDestination == CenaDestination.Team
    val smallLabels = events || settings
    val topPadding = when {
        settings -> 0.dp
        events || team -> CenaTheme.spacing.s8
        else -> CenaTheme.spacing.s10
    }
    val bottomPadding = if (events || settings) 0.dp else CenaTheme.spacing.s10
    val baseline = when {
        settings -> CenaTheme.dimensions.navigationSettingsHeight
        events -> CenaTheme.dimensions.navigationEventsHeight
        else -> CenaTheme.dimensions.navigationDefaultHeight
    }
    val gapWeight = when {
        settings -> 8.25f
        team -> 0.75f
        else -> 0f
    }
    val inactiveColor = when (activeDestination) {
        CenaDestination.Home -> Color(0xFF545454)
        CenaDestination.Schedule -> Color(0xFF888888)
        CenaDestination.Events -> CenaTheme.colors.mutedText
        CenaDestination.Team -> CenaTheme.colors.secondaryText
        CenaDestination.Settings -> Color(0xFF4A4A4A)
    }
    val activeColor = when (activeDestination) {
        CenaDestination.Home -> CenaTheme.colors.homeActive
        CenaDestination.Schedule -> CenaTheme.colors.scheduleActive
        CenaDestination.Events -> CenaTheme.colors.eventsActive
        CenaDestination.Team -> CenaTheme.colors.teamActive
        CenaDestination.Settings -> CenaTheme.colors.settingsActive
    }
    val borderColor = when (activeDestination) {
        CenaDestination.Home, CenaDestination.Schedule -> Color(0xFFE5E5E5)
        CenaDestination.Team -> CenaTheme.colors.divider
        CenaDestination.Events -> Color(0xFFE5E7EB)
        CenaDestination.Settings -> Color(0xFFECEDEF)
    }
    val artwork = navigationArtwork(activeDestination)
    Box(modifier.fillMaxWidth().background(CenaTheme.colors.screen).windowInsetsPadding(windowInsets)) {
        Box {
            Row(
                Modifier.fillMaxWidth().selectableGroup().heightIn(min = baseline)
                    .padding(start = if (settings) CenaTheme.spacing.s10 else 0.dp,
                        end = if (settings) CenaTheme.spacing.s10 else 0.dp, top = topPadding, bottom = bottomPadding),
                verticalAlignment = if (settings) Alignment.CenterVertically else Alignment.Top,
            ) {
                CenaDestination.entries.forEachIndexed { index, destination ->
                    key(destination) {
                        if (index > 0 && gapWeight > 0f) Spacer(Modifier.weight(gapWeight))
                        val selected = destination == activeDestination
                        val weight = when {
                            settings -> 68f
                            team -> 78f
                            events -> 1f
                            index == 4 -> 77f
                            else -> 79f
                        }
                        Column(
                            Modifier.weight(weight).selectable(selected = selected, role = Role.Tab, onClick = {
                                if (!selected) onDestinationSelected(destination)
                            }).heightIn(min = if (settings) 56.dp else if (events) 50.dp else 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = if (settings || events) androidx.compose.foundation.layout.Arrangement.Center
                                else androidx.compose.foundation.layout.Arrangement.Top,
                        ) {
                            val activeEventsIcon = events && selected
                            val iconSize = when {
                                destination == CenaDestination.Events -> CenaTheme.dimensions.iconNavigationDefault
                                settings -> CenaTheme.dimensions.iconNavigationSmall
                                else -> CenaTheme.dimensions.iconNavigationDefault
                            }
                            Box(
                                Modifier.size(if (activeEventsIcon) 32.dp else iconSize, if (activeEventsIcon) 28.dp else iconSize),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painterResource(artwork[index]), null, Modifier.size(iconSize),
                                    colorFilter = if (destination == CenaDestination.Events) ColorFilter.tint(
                                        if (selected) CenaTheme.colors.eventsActive else Color(0xFF545454),
                                    ) else null,
                                )
                            }
                            Spacer(Modifier.height(CenaTheme.spacing.s4))
                            Text(
                                labelFor(destination, labels),
                                color = if (selected) activeColor else inactiveColor,
                                style = when {
                                    smallLabels && selected -> CenaTheme.typography.semiBold11
                                    smallLabels -> CenaTheme.typography.regular11
                                    selected -> CenaTheme.typography.semiBold12
                                    else -> CenaTheme.typography.regular12
                                },
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(borderColor).align(Alignment.TopCenter))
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
    CenaDestination.Events -> labels.events
    CenaDestination.Team -> labels.team
    CenaDestination.Settings -> labels.settings
}

/**
 * Selects original local artwork for one source variant in the approved tab order.
 *
 * Events deliberately reuses the Home dotted calendar in every variant, per the user's correction;
 * its stroke is tinted red only when selected. Other PNGs preserve their original source colors.
 *
 * @param active Source variant selected by the caller's current destination.
 * @return Five local drawable resources in Home/Schedule/Events/Team/Settings order; no network access occurs.
 */
private fun navigationArtwork(active: CenaDestination): List<DrawableResource> = when (active) {
    CenaDestination.Home -> listOf(Res.drawable.chu28_home_home, Res.drawable.chu28_home_schedule,
        Res.drawable.chu28_home_events, Res.drawable.chu28_home_team, Res.drawable.chu28_home_settings)
    CenaDestination.Schedule -> listOf(Res.drawable.chu28_schedule_home, Res.drawable.chu28_schedule_schedule,
        Res.drawable.chu28_home_events, Res.drawable.chu28_schedule_team, Res.drawable.chu28_schedule_settings)
    CenaDestination.Events -> listOf(Res.drawable.chu28_events_home, Res.drawable.chu28_events_schedule,
        Res.drawable.chu28_home_events, Res.drawable.chu28_events_team, Res.drawable.chu28_events_settings)
    CenaDestination.Team -> listOf(Res.drawable.chu28_team_home, Res.drawable.chu28_team_schedule,
        Res.drawable.chu28_home_events, Res.drawable.chu28_team_team, Res.drawable.chu28_team_settings)
    CenaDestination.Settings -> listOf(Res.drawable.chu28_settings_home, Res.drawable.chu28_settings_calendar,
        Res.drawable.chu28_home_events, Res.drawable.chu28_settings_team, Res.drawable.chu28_settings_settings)
}
