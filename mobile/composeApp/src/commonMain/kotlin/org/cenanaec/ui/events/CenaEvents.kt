package org.cenanaec.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import org.cenanaec.shared.state.EventsStateHolder
import org.cenanaec.shared.state.toReadPresentation
import org.cenanaec.ui.components.*
import org.cenanaec.ui.home.homeTimeRange
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.schedule.ScheduleEmptyState
import org.cenanaec.ui.schedule.ScheduleTabs
import org.cenanaec.ui.theme.CenaTheme

/**
 * Displays the active team's retained event list. Each time tab retains its
 * own scroll position. Events starting at the current instant belong to Upcoming.
 * @param dependencies Team event repository bindings and clock.
 * @param session Active viewer whose role determines draft visibility.
 * @param holder Session-owned event observation, closed when the app changes session.
 * @param onDetails Opens a visible event through the caller's navigation guard.
 * @param newEvent Optional guarded editor action supplied by a host with an editor destination.
 */
@Composable
internal fun CenaEvents(
    dependencies: ClientDependencies,
    session: FakeNavigationSession,
    holder: EventsStateHolder,
    onDetails: (Event) -> Unit,
    newEvent: (() -> Unit)? = null,
) {
    val read by holder.state.collectAsState()
    var past by rememberSaveable { mutableStateOf(false) }
    val upcomingScroll = rememberLazyListState()
    val pastScroll = rememberLazyListState()
    val header: @Composable () -> Unit = {
        Column {
            ScheduleTabs(past) { past = it }
            if (session.canManage() && newEvent != null) {
                CenaEventsAppBar {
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
                    item("empty") { ScheduleEmptyState(past, assignments = false) }
                }
                items(if (past) rows.asReversed() else rows, key = { "event:${it.id}" }) { event ->
                    val date = event.startsAt.toLocalDateTime(event.timeZone)
                    val (publication, publicationLabel) = when (event.status) {
                        EventStatus.DRAFT -> CenaEventPublication.Draft to "Draft"
                        EventStatus.PUBLISHED -> CenaEventPublication.Published to "Published"
                        EventStatus.CANCELLED -> CenaEventPublication.Cancelled to "Cancelled"
                    }
                    CenaEventListItem(
                        date = CenaDateLabels(
                            date.month.name.take(3),
                            date.day.toString(),
                            date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercaseChar() },
                        ),
                        title = event.title,
                        timeLabel = homeTimeRange(event),
                        locationLabel = event.location.orEmpty(),
                        publication = publication,
                        publicationLabel = publicationLabel,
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
