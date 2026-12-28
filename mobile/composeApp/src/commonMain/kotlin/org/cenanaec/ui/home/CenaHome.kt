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
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toLocalDateTime
import org.cenanaec.shared.model.AvailabilityStatus
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.state.*
import org.cenanaec.ui.components.CenaNextAssignmentCard
import org.cenanaec.ui.components.CenaLoadingSpinner
import org.cenanaec.ui.components.CenaSecondaryButton
import org.cenanaec.ui.components.CenaUpcomingAssignmentRow
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu32_home_logo
import org.cenanaec.ui.schedule.ScheduleEmptyState
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

/**
 * Shows the session's retained Home snapshot without restarting its reads after navigation.
 * @param holder Session-owned observation, closed by the app when the session changes.
 * @param onDetails Guarded navigation callback for the selected event.
 * @param onViewAll Opens the Schedule tab.
 * @param useServerResponse Whether confirmation must reflect the actual assignment response.
 */
@Composable
internal fun CenaHome(
    holder: HomeStateHolder, onDetails: (Event) -> Unit, onViewAll: () -> Unit,
    useServerResponse: Boolean = false,
) {
    val state by holder.state.collectAsState()
    CenaHomeContent(state, { holder.refresh() }, onDetails, onViewAll, useServerResponse = useServerResponse)
}

/**
 * Renders the source Home body with the supplied brand, assignment card and upcoming rows.
 * Read failures preserve successful data. An empty schedule replaces the assignment preview,
 * while a lone next assignment keeps its card and shows an inline message below it.
 * The host owns the bottom navigation.
 * @param state Current read snapshot, including retained data during refresh.
 * @param onRetry Requests a new observation.
 * @param onDetails Receives the exact event attached to the activated card or row.
 * @param onViewAll Requests the full Schedule.
 * @param modifier Layout for the full Home screen.
 * @param windowInsets Safe drawing insets; the navigation host reserves the root bottom inset.
 * @param useServerResponse Whether the assignment response is authoritative for the confirmation label.
 */
@Composable
fun CenaHomeContent(
    state: UiState<HomeSnapshot>,
    onRetry: () -> Unit,
    onDetails: (Event) -> Unit,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets.safeDrawing,
    useServerResponse: Boolean = false,
) {
    CenaScreen(modifier, CenaScreenPadding.Home, windowInsets = windowInsets) {
        Column(verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s14)) {
            Box(Modifier.fillMaxWidth().height(46.dp), contentAlignment = Alignment.Center) {
                // The 3× export has 38 more transparent pixels on the right than on the left.
                Image(
                    painterResource(Res.drawable.chu32_home_logo), "CENA | NAEC",
                    Modifier.absoluteOffset(x = (19f / 3).dp).size(178.dp, 46.dp),
                )
            }
            CenaReadContent(
                state.toReadPresentation(),
                loading = { HomePendingRead() },
                error = { HomeReadMessage("Could not load assignments", onRetry = onRetry) },
                content = { snapshot, status ->
                    when (status) {
                        SnapshotStatus.Current, SnapshotStatus.Refreshing -> Unit
                        is SnapshotStatus.Failed -> HomeReadMessage("Could not refresh assignments", onRetry = onRetry)
                    }
                    val next = snapshot.next
                    if (next == null && snapshot.upcoming.isEmpty()) {
                        ScheduleEmptyState(past = false, assignments = true)
                        return@CenaReadContent
                    }
                    if (next != null) {
                        val event = next.event
                        val start = event.startsAt.toLocalDateTime(event.timeZone)
                        val (label, color) = when {
                            next.selfConfirmed ||
                                useServerResponse && next.response == org.cenanaec.shared.model.AssignmentResponse.ACCEPTED ||
                                !useServerResponse && next.availability == AvailabilityStatus.AVAILABLE ->
                                "Confirmed" to Color(0xFF44B77C)
                            next.availability == AvailabilityStatus.UNAVAILABLE -> "Unavailable" to Color(0xFFFF7676)
                            else -> "Pending" to Color(0xFFFFC75A)
                        }
                        CenaNextAssignmentCard("NEXT ASSIGNMENT", homeDate(start, long = true), next.position.name,
                            homeTimeRange(event), event.location.orEmpty(), label,
                            "View Details", { onDetails(event) }, Modifier.fillMaxWidth(), statusColor = color)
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
                        if (snapshot.upcoming.isEmpty()) {
                            HomeReadMessage("No other upcoming assignments")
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

/** Centers the shared delayed indicator in Home's pending slot. */
@Composable
private fun HomePendingRead() {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CenaLoadingSpinner(Modifier.semantics { contentDescription = "Loading assignments" })
    }
}

/**
 * Formats the current English Home date in the event's local time.
 * @param date Already zone-converted start time.
 * @param long Whether to include the full month and weekday.
 * @return Source-style full or abbreviated date label.
 */
internal fun homeDate(date: LocalDateTime, long: Boolean): String {
    val month = date.month.name.lowercase().replaceFirstChar { it.uppercaseChar() }
    val weekday = date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercaseChar() }
    return if (long) "$weekday, $month ${date.day}, ${date.year}" else "${month.take(3)} ${date.day}, ${date.year}"
}

/**
 * Formats the current English Home clock label.
 * @param date Already zone-converted time.
 * @return 12-hour hour/minute label including AM or PM.
 */
internal fun homeTime(date: LocalDateTime): String =
    "${(date.hour + 11) % 12 + 1}:${date.minute.toString().padStart(2, '0')} ${if (date.hour < 12) "AM" else "PM"}"

/**
 * Formats both endpoints in the event's own display zone.
 * @param event Event whose timestamps and zone are used.
 * @return Source-style time range.
 */
internal fun homeTimeRange(event: Event): String =
    "${homeTime(event.startsAt.toLocalDateTime(event.timeZone))} – ${homeTime(event.endsAt.toLocalDateTime(event.timeZone))}"
