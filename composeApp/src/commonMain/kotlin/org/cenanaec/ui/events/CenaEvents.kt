package org.cenanaec.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.datetime.toLocalDateTime
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.model.EventStatus
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.state.SnapshotStatus
import org.cenanaec.shared.state.toReadPresentation
import org.cenanaec.ui.components.*
import org.cenanaec.ui.home.homeTimeRange
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.theme.CenaTheme

/**
 * Observes the active team's event list until this screen is disposed. Each time tab retains its
 * own scroll position. Events starting at the current instant belong to Upcoming.
 * @param dependencies Team event repository bindings and clock.
 * @param session Active viewer whose role determines draft visibility.
 * @param onDetails Opens a visible event through the caller's navigation guard.
 * @param newEvent Optional guarded editor action supplied by a host with an editor destination.
 */
@Composable
fun CenaEvents(
    dependencies: ClientDependencies,
    session: FakeNavigationSession,
    onDetails: (Event) -> Unit,
    newEvent: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val holder = remember(dependencies, session, scope) { dependencies.events(session.teamId, scope) }
    DisposableEffect(holder) { onDispose { holder.close() } }
    val read by holder.state.collectAsState()
    var past by rememberSaveable { mutableStateOf(false) }
    val upcomingScroll = rememberLazyListState()
    val pastScroll = rememberLazyListState()
    val header: @Composable () -> Unit = {
        Column {
            CenaEventsAppBar {
                if (session.canManage() && newEvent != null) {
                    Text(
                        "+ New Event",
                        Modifier.clip(CenaTheme.shapes.r8).background(CenaTheme.colors.eventsActive)
                            .clickable(role = Role.Button, onClick = newEvent)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        color = Color.White,
                        style = CenaTheme.typography.bold16,
                    )
                }
            }
            EventTabs(past) { past = it }
        }
    }

    CenaReadContent(
        read.toReadPresentation(),
        loading = {
            CenaScreen(topBar = header) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CenaLoadingSpinner(Modifier.semantics { contentDescription = "Loading events" })
                }
            }
        },
        error = {
            CenaScreen(topBar = header) {
                EventReadFailure("Could not load events") { holder.refresh() }
            }
        },
        content = { events, status ->
            val now = dependencies.environment.now()
            val rows = events.filter { session.canView(it) && (it.startsAt < now) == past }
                .sortedWith(compareBy(Event::startsAt, Event::id))
            CenaLazyScreen(topBar = header, listState = if (past) pastScroll else upcomingScroll) {
                if (status is SnapshotStatus.Failed) {
                    item("read-error") {
                        EventReadFailure("Could not refresh events") { holder.refresh() }
                    }
                }
                if (rows.isEmpty()) {
                    item("empty") {
                        Text(if (past) "No past events" else "No upcoming events", Modifier.padding(16.dp))
                    }
                }
                items(if (past) rows.asReversed() else rows, key = { "event:${it.id}" }) { event ->
                    val date = event.startsAt.toLocalDateTime(event.timeZone)
                    val published = event.status == EventStatus.PUBLISHED
                    CenaEventListItem(
                        date = CenaDateLabels(
                            date.month.name.take(3),
                            date.day.toString(),
                            date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercaseChar() },
                        ),
                        title = event.title,
                        timeLabel = homeTimeRange(event),
                        locationLabel = event.location.orEmpty(),
                        publication = if (published) CenaEventPublication.Published else CenaEventPublication.Draft,
                        publicationLabel = if (published) "Published" else "Draft",
                        onClick = { onDetails(event) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF3F4F6)))
                }
            }
        },
    )
}

/**
 * Displays the source tab selector with a selected underline and accessible tab semantics.
 * @param past Whether Past is selected.
 * @param onSelect Selects Past when true and Upcoming when false.
 */
@Composable
private fun EventTabs(past: Boolean, onSelect: (Boolean) -> Unit) {
    val divider = Color(0xFFE5E7EB)
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        listOf(false to "Upcoming", true to "Past").forEach { (isPast, label) ->
            val selected = past == isPast
            Column(
                Modifier.weight(1f).heightIn(min = 44.dp)
                    .selectable(selected, role = Role.Tab, onClick = { onSelect(isPast) }),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(
                    label, Modifier.padding(top = 8.dp, bottom = 16.dp),
                    color = if (selected) CenaTheme.colors.eventsActive else CenaTheme.colors.mutedText,
                    style = if (selected) CenaTheme.typography.semiBold15 else CenaTheme.typography.regular15,
                )
                Box(Modifier.fillMaxWidth().height(2.dp)
                    .background(if (selected) CenaTheme.colors.eventsActive else divider))
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(divider))
}

/**
 * Announces a failed read and offers a retry while retaining any previously loaded events.
 * @param message User-facing explanation of the failed load or refresh.
 * @param retry Restarts the screen's event observation.
 */
@Composable
private fun EventReadFailure(message: String, retry: () -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Text(message, Modifier.cenaReadStatus())
        CenaSecondaryButton("Retry", retry)
    }
}
