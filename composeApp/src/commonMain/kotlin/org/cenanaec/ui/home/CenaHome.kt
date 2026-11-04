package org.cenanaec.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toLocalDateTime
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.state.*
import org.cenanaec.ui.components.CenaNextAssignmentCard
import org.cenanaec.ui.components.CenaLoadingSpinner
import org.cenanaec.ui.components.CenaSecondaryButton
import org.cenanaec.ui.components.CenaUpcomingAssignmentRow
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu32_home_logo
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

/**
 * Owns the Home observation for the current fake user/team and closes it on disposal.
 * @param dependencies Existing platform-owned repository graph.
 * @param session Explicit local user/team used to filter the preview.
 * @param onDetails Guarded navigation callback for the selected event.
 * @param onViewAll Opens the Schedule tab.
 */
@Composable
fun CenaHome(dependencies: ClientDependencies, session: FakeNavigationSession, onDetails: (Event) -> Unit, onViewAll: () -> Unit) {
    val scope = rememberCoroutineScope()
    val holder = remember(dependencies, session, scope) { HomeStateHolder(dependencies, session, scope) }
    DisposableEffect(holder) { onDispose { holder.close() } }
    val state by holder.state.collectAsState()
    CenaHomeContent(state, { holder.refresh() }, onDetails, onViewAll)
}

/**
 * Renders the source Home body with the supplied brand, assignment card and upcoming rows.
 * Read failures preserve successful data. Missing-state messages are neutral screen-owned copy
 * because the draft does not specify their appearance. The host owns the bottom navigation.
 * @param state Current read snapshot, including retained data during refresh.
 * @param onRetry Requests a new observation.
 * @param onDetails Receives the exact event attached to the activated card or row.
 * @param onViewAll Requests the full Schedule.
 * @param modifier Layout for the full Home screen.
 * @param windowInsets Safe drawing insets; the navigation host reserves the root bottom inset.
 */
@Composable
fun CenaHomeContent(
    state: UiState<HomeSnapshot>,
    onRetry: () -> Unit,
    onDetails: (Event) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets.safeDrawing,
) {
    CenaScreen(modifier, CenaScreenPadding.Home, windowInsets = windowInsets) {
        Column(verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s14)) {
            Box(Modifier.fillMaxWidth().height(46.dp), contentAlignment = Alignment.Center) {
                Image(painterResource(Res.drawable.chu32_home_logo), "CENA | NAEC", Modifier.size(178.dp, 46.dp))
            }
            CenaReadContent(
                state.toReadPresentation(),
                loading = { HomePendingRead() },
                error = { HomeReadMessage("Could not load assignments", onRetry = onRetry) },
                content = { snapshot, status ->
                    val firstName = snapshot.user.displayName.trim().substringBefore(' ')
                    Text("Good morning, $firstName!", Modifier.semantics { heading() },
                        color = CenaTheme.colors.homeText, style = CenaTheme.typography.homeGreeting)
                    when (status) {
                        SnapshotStatus.Current, SnapshotStatus.Refreshing -> Unit
                        is SnapshotStatus.Failed -> HomeReadMessage("Could not refresh assignments", onRetry = onRetry)
                    }
                    val next = snapshot.next
                    if (next == null) {
                        HomeReadMessage("No upcoming assignments")
                    } else {
                        val event = next.event
                        val start = event.startsAt.toLocalDateTime(event.timeZone)
                        val accepted = next.response == AssignmentResponse.ACCEPTED
                        CenaNextAssignmentCard("NEXT ASSIGNMENT", homeDate(start, long = true), next.position.name,
                            homeTimeRange(event), event.location.orEmpty(), if (accepted) "Confirmed" else "Pending",
                            "View Details", { onDetails(event) }, Modifier.fillMaxWidth(), confirmed = accepted)
                    }
                    Column {
                        Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("UPCOMING", Modifier.semantics { heading() }, color = CenaTheme.colors.homeText,
                                style = CenaTheme.typography.bold13)
                            Box(Modifier.heightIn(min = 42.dp).clickable(role = Role.Button, onClick = onViewAll),
                                contentAlignment = Alignment.CenterEnd) {
                                Text("View all", color = Color(0xFFF51B22), style = CenaTheme.typography.semiBold13)
                            }
                        }
                        snapshot.upcoming.forEach { item ->
                            val event = item.event
                            val start = event.startsAt.toLocalDateTime(event.timeZone)
                            CenaUpcomingAssignmentRow(homeDate(start, long = false), homeTime(start), event.title,
                                homeTimeRange(event), event.location.orEmpty(), { onDetails(event) }, Modifier.fillMaxWidth(),
                                actionLabel = "View details for ${event.title}")
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEAEAEA)))
                        }
                    }
                },
            )
        }
    }
}

/**
 * Shows neutral read-state copy with optional screen-owned Retry.
 * @param message English Home status text.
 * @param onRetry Optional action to retry the read.
 */
@Composable
private fun HomeReadMessage(message: String, onRetry: (() -> Unit)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s8)) {
        Text(message, Modifier.cenaReadStatus(), color = CenaTheme.colors.homeText,
            style = CenaTheme.typography.semiBold14)
        if (onRetry != null) CenaSecondaryButton("Retry", onRetry)
    }
}

/** Delays the inline indicator so fast reads simply fill Home. Leaving the pending slot cancels the delay. */
@Composable
private fun HomePendingRead() {
    var showIndicator by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(200)
        showIndicator = true
    }
    if (showIndicator) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CenaLoadingSpinner(Modifier.semantics { contentDescription = "Loading assignments" })
        }
    }
}

/**
 * Formats the current English Home date in the event's local time.
 * @param date Already zone-converted start time.
 * @param long Whether to include the full month and weekday.
 * @return Source-style full or abbreviated date label.
 */
private fun homeDate(date: LocalDateTime, long: Boolean): String {
    val month = date.month.name.lowercase().replaceFirstChar { it.uppercaseChar() }
    val weekday = date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercaseChar() }
    return if (long) "$weekday, $month ${date.day}, ${date.year}" else "${month.take(3)} ${date.day}, ${date.year}"
}

/**
 * Formats the current English Home clock label.
 * @param date Already zone-converted time.
 * @return 12-hour hour/minute label including AM or PM.
 */
private fun homeTime(date: LocalDateTime): String =
    "${(date.hour + 11) % 12 + 1}:${date.minute.toString().padStart(2, '0')} ${if (date.hour < 12) "AM" else "PM"}"

/**
 * Formats both endpoints in the event's own display zone.
 * @param event Event whose timestamps and zone are used.
 * @return Source-style time range.
 */
private fun homeTimeRange(event: Event): String =
    "${homeTime(event.startsAt.toLocalDateTime(event.timeZone))} – ${homeTime(event.endsAt.toLocalDateTime(event.timeZone))}"
