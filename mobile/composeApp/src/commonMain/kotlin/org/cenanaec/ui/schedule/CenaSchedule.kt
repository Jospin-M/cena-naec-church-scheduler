package org.cenanaec.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import org.cenanaec.shared.model.AvailabilityStatus
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.state.*
import org.cenanaec.ui.components.*
import org.cenanaec.ui.home.homeTimeRange
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu28_settings_calendar
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

/**
 * Renders the member's Schedule with independent scroll positions for Upcoming and Past.
 * The app retains the observation and submitted writes across navigation and closes it on session exit.
 * @param holder Session-owned assignment and declaration state.
 * @param refreshScheduling Invalidates the secured transport cache before a manual retry.
 * @param staleSince Last update of the oldest cached response in use.
 * @param onDetails Opens the selected event through the navigation guard.
 */
@Composable
internal fun CenaSchedule(
    holder: ScheduleStateHolder,
    refreshScheduling: (() -> Unit)? = null,
    staleSince: Instant? = null,
    onDetails: (Event) -> Unit,
) {
    val read by holder.state.collectAsState()
    val write by holder.mutation.collectAsState()
    var past by rememberSaveable { mutableStateOf(false) }
    var menuEventId by remember { mutableStateOf<String?>(null) }
    val upcomingScroll = rememberLazyListState()
    val pastScroll = rememberLazyListState()
    val retry: () -> Unit = { refreshScheduling?.invoke(); holder.refresh() }
    val tabs: @Composable () -> Unit = {
        ScheduleTabs(past) {
            menuEventId = null
            past = it
        }
    }

    CenaReadContent(
        read.toReadPresentation(),
        loading = {
            CenaScreen(topBar = tabs) {
                Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
                    CenaLoadingSpinner(Modifier.semantics { contentDescription = "Loading schedule" })
                }
            }
        },
        error = {
            CenaScreen(topBar = tabs, contentPadding = PaddingValues(16.dp)) {
                Text(read.error.message("Could not load schedule"), Modifier.cenaReadStatus())
                CenaSecondaryButton("Retry", retry)
            }
        },
        content = { data, status ->
            val rows = if (past) data.past else data.upcoming
            val unassigned = if (past) emptyList() else data.unassigned
            val enabled = staleSince == null && !past && write != MutationState.Running && status == SnapshotStatus.Current
            CenaLazyScreen(topBar = tabs, listState = if (past) pastScroll else upcomingScroll) {
                if (staleSince != null) {
                    item("stale") {
                        Column(Modifier.padding(16.dp)) {
                            Text(staleScheduleMessage(staleSince), Modifier.cenaReadStatus())
                            CenaSecondaryButton("Retry", retry)
                        }
                    }
                }
                if (status is SnapshotStatus.Failed) {
                    item("read-error") {
                        Column(Modifier.padding(16.dp)) {
                            Text(status.error.message("Could not refresh schedule"), Modifier.cenaReadStatus())
                            CenaSecondaryButton("Retry", retry)
                        }
                    }
                }
                if (write is MutationState.Failed) {
                    item("write-error") {
                        Text((write as MutationState.Failed).error.message("Could not save availability. Try again."),
                            Modifier.padding(16.dp).cenaReadStatus())
                    }
                }
                if (refreshScheduling != null && staleSince == null && status == SnapshotStatus.Current) {
                    item("refresh") { CenaSecondaryButton("Refresh", retry, Modifier.padding(horizontal = 16.dp)) }
                }
                if (rows.isEmpty() && unassigned.isEmpty()) {
                    item("empty") { ScheduleEmptyState(past, assignments = true) }
                }
                items(rows + unassigned, key = { "event:${it.event.id}" }) { row ->
                    if (row == unassigned.firstOrNull()) {
                        Text("Team events open for availability",
                            Modifier.padding(16.dp).semantics { heading() },
                            style = CenaTheme.typography.bold16)
                    }
                    ScheduleRow(row, enabled, menuEventId == row.event.id, { menuEventId = row.event.id },
                        { menuEventId = null }, { choice ->
                            menuEventId = null
                            holder.setAvailability(row.event.id, choice)
                        }, { onDetails(row.event) })
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEBEBEB)))
                }
            }
        },
    )
}

/**
 * Shares the same tab geometry and selection treatment between both Schedule views.
 * @param past Whether Past is selected.
 * @param onSelect Selects Upcoming (false) or Past (true).
 */
@Composable
internal fun ScheduleTabs(past: Boolean, onSelect: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 7.dp).selectableGroup()) {
        listOf(false to "Upcoming", true to "Past").forEach { (isPast, label) ->
            val selected = past == isPast
            Box(
                Modifier.weight(1f).heightIn(min = 70.dp)
                    .selectable(selected, role = Role.Tab, onClick = { onSelect(isPast) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, Modifier.padding(vertical = 12.dp), color = if (selected) CenaTheme.colors.scheduleActive else Color(0xFF888888),
                    style = if (selected) CenaTheme.typography.semiBold15 else CenaTheme.typography.medium15)
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (selected) 2.dp else 1.dp)
                    .background(if (selected) CenaTheme.colors.scheduleActive else Color(0xFFE5E5E5)))
            }
        }
    }
}

/**
 * Explains an empty Schedule period with a calendar icon and contextual guidance.
 * @param past Whether the empty period is Past.
 * @param assignments Whether this Schedule lists personal assignments or team events.
 */
@Composable
internal fun ScheduleEmptyState(past: Boolean, assignments: Boolean) {
    val item = if (assignments) "assignments" else "events"
    val period = if (past) "past" else "upcoming"
    val detail = when {
        assignments && past -> "Your previous assignments will appear here."
        assignments -> "When you’re scheduled for an event, it will appear here."
        past -> "Your team’s past events will appear here."
        else -> "Create an event to add it to your team’s schedule."
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(48.dp).background(CenaTheme.colors.divider, CenaTheme.shapes.r8),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(Res.drawable.chu28_settings_calendar), null, Modifier.size(22.dp),
                colorFilter = ColorFilter.tint(CenaTheme.colors.secondaryText))
        }
        Text("No $period $item", Modifier.semantics { heading() }, style = CenaTheme.typography.bold16,
            textAlign = TextAlign.Center)
        Text(detail, color = CenaTheme.colors.secondaryText, style = CenaTheme.typography.regular14,
            textAlign = TextAlign.Center)
    }
}

/**
 * Binds the existing row to its event and anchors a menu at the availability control.
 * @param row Event and observed availability.
 * @param enabled Whether the declaration may be edited.
 * @param expanded Whether this event's menu is open.
 * @param onExpand Opens this event's menu.
 * @param onDismiss Closes the menu without writing.
 * @param onChoice Writes the selected declaration, or clears it for Pending.
 * @param onDetails Opens event details separately from the selector.
 */
@Composable
private fun ScheduleRow(
    row: ScheduleEntry, enabled: Boolean, expanded: Boolean, onExpand: () -> Unit,
    onDismiss: () -> Unit, onChoice: (AvailabilityStatus?) -> Unit, onDetails: () -> Unit,
) {
    val event = row.event
    val date = event.startsAt.toLocalDateTime(event.timeZone)
    CenaScheduleAssignmentRow(
        date = CenaDateLabels(date.month.name.take(3), date.day.toString(),
            date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercaseChar() }),
        title = event.title,
        timeLabel = homeTimeRange(event),
        locationLabel = event.location.orEmpty(),
        statusLabel = availabilityLabel(row.availability),
        onStatusClick = onExpand,
        modifier = Modifier.fillMaxWidth(),
        statusActionLabel = "Change availability for ${event.title}",
        onDetails = onDetails,
        statusEnabled = enabled,
        statusMenu = {
            DropdownMenu(expanded = enabled && expanded, onDismissRequest = onDismiss,
                shape = CenaTheme.shapes.r4, containerColor = CenaTheme.colors.screen) {
                listOf(AvailabilityStatus.AVAILABLE, null, AvailabilityStatus.UNAVAILABLE).forEach { status ->
                    DropdownMenuItem(
                        text = { Text(availabilityLabel(status), style = CenaTheme.typography.medium12) },
                        onClick = { onChoice(status) },
                    )
                }
            }
        },
    )
}

/**
 * Formats the current English availability label.
 * @param status Explicit declaration, or null when the member has not declared availability.
 * @return Label used in the row and its menu.
 */
private fun availabilityLabel(status: AvailabilityStatus?): String = when (status) {
    AvailabilityStatus.AVAILABLE -> "Available"
    AvailabilityStatus.UNAVAILABLE -> "Unavailable"
    null -> "Pending"
}
