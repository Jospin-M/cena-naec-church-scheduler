package org.cenanaec.ui.events

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.datetime.toLocalDateTime
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.model.AvailabilityStatus
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.state.*
import org.cenanaec.ui.components.CenaAssignmentAvailability
import org.cenanaec.ui.components.CenaAssignmentSummaryRow
import org.cenanaec.ui.components.CenaLoadingSpinner
import org.cenanaec.ui.components.CenaSecondaryButton
import org.cenanaec.ui.home.homeDate
import org.cenanaec.ui.home.homeTimeRange
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu35_details_pin
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

/**
 * Shows the selected occurrence and its assignments to members and leaders.
 * The observer is closed on disposal and rechecks session visibility on every event update.
 * @param dependencies Local repository graph.
 * @param session Active user and team.
 * @param eventId Occurrence identity selected from Home, Schedule, or Events.
 * @param onEdit Optional guarded editor navigation receiving the currently displayed event.
 * @param onBack Returns to the originating tab.
 */
@Composable
fun CenaEventDetails(
    dependencies: ClientDependencies,
    session: FakeNavigationSession,
    eventId: String,
    onEdit: ((Event) -> Unit)? = null,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val holder = remember(dependencies, session, eventId, scope) {
        MemberEventStateHolder(dependencies, session, eventId, scope)
    }
    DisposableEffect(holder) { onDispose { holder.close() } }
    val state by holder.state.collectAsState()
    val presentation = state.toReadPresentation()
    CenaScreen(topBar = {
        val event = if (presentation is ReadPresentation.Content) presentation.data.event else null
        val edit = if (onEdit != null && event != null && session.canManage(event.teamId)) {
            CenaBarAction("Edit", { onEdit(event) })
        } else {
            null
        }
        CenaBackAppBar(CenaBarAction("Back", onBack), CenaBackBarStyle.EventDetails, trailingAction = edit)
    }) {
        Spacer(Modifier.height(1.dp))
        CenaReadContent(
            presentation,
            loading = {
                Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
                    CenaLoadingSpinner(Modifier.semantics { contentDescription = "Loading event details" })
                }
            },
            error = { EventReadMessage("Could not load event details") { holder.refresh() } },
            content = { snapshot, status ->
                val event = snapshot.event
                if (event == null) {
                    EventReadMessage("This event is no longer available")
                } else {
                    EventHeader(event)
                    if (status is SnapshotStatus.Failed) EventReadMessage("Could not refresh event details") { holder.refresh() }
                    Text("Assignments", Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)
                        .semantics { heading() }, color = CenaTheme.colors.rosterText, style = CenaTheme.typography.bold16)
                    if (snapshot.assignments.isEmpty()) EventReadMessage("No assignments")
                    snapshot.assignments.forEach { row ->
                        val showResponse = session.canManage(event.teamId)
                        val availability = if (showResponse) null else when (row.availability) {
                            AvailabilityStatus.AVAILABLE -> CenaAssignmentAvailability.Available
                            AvailabilityStatus.UNAVAILABLE -> CenaAssignmentAvailability.Unavailable
                            null -> null
                        }
                        val response = row.assignment.response.takeIf { showResponse && row.member != null }
                        CenaAssignmentSummaryRow(
                            row.position.name, row.member?.displayName, "Unassigned", Modifier.fillMaxWidth(),
                            availability, availability?.name,
                            responseLabel = when (response) {
                                AssignmentResponse.ACCEPTED -> "Accepted"
                                AssignmentResponse.DECLINED -> "Declined"
                                AssignmentResponse.PENDING, null -> null
                            },
                            responseAccepted = response == AssignmentResponse.ACCEPTED,
                        )
                    }
                    event.description?.takeIf { it.isNotBlank() }?.let { notes ->
                        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Notes", Modifier.semantics { heading() }, color = CenaTheme.colors.rosterText,
                                style = CenaTheme.typography.bold16)
                            Text(notes, color = Color(0xFF4A4A4A), style = CenaTheme.typography.regular14)
                        }
                    }
                    if (session.canManage(event.teamId)) {
                        CenaEventPublicationActions(event, dependencies.events, status is SnapshotStatus.Current)
                    }
                }
            },
        )
    }
}

/**
 * Renders the occurrence's title, local date, time range and optional location.
 * @param event Visible event snapshot with its display zone.
 */
@Composable
private fun EventHeader(event: Event) {
    val detail = Color(0xFF4A4A4A)
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(event.title, Modifier.semantics { heading() }, color = CenaTheme.colors.rosterText,
            style = CenaTheme.typography.eventHeading)
        Text(homeDate(event.startsAt.toLocalDateTime(event.timeZone), long = true), color = detail,
            style = CenaTheme.typography.regular14)
        Text(homeTimeRange(event), color = detail, style = CenaTheme.typography.regular14)
        event.location?.takeIf { it.isNotBlank() }?.let { location ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(Res.drawable.chu35_details_pin), null, Modifier.size(14.dp, 16.dp))
                Text(location, color = detail, style = CenaTheme.typography.regular14)
            }
        }
    }
}

/**
 * Shows a read status and offers Retry when a read failed.
 * @param message Screen status copy.
 * @param onRetry Optional screen-owned refresh action.
 */
@Composable
private fun EventReadMessage(message: String, onRetry: (() -> Unit)? = null) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(message, Modifier.cenaReadStatus(), style = CenaTheme.typography.regular14)
        if (onRetry != null) CenaSecondaryButton("Retry", onRetry)
    }
}
