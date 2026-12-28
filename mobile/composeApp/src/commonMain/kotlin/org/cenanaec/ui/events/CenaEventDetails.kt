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
import org.cenanaec.shared.model.AvailabilityStatus
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.model.EventStatus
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
 * @param eventId Occurrence identity selected from Home or Schedule.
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
    LaunchedEffect(holder) { dependencies.refreshScheduling?.invoke() }
    val state by holder.state.collectAsState()
    val staleSince by dependencies.staleSchedulingSince.collectAsState(null)
    val mutation by holder.mutation.collectAsState()
    val ownDetails = dependencies.securedTeam != null && !session.canManage()
    val retry: () -> Unit = { dependencies.refreshScheduling?.invoke(); holder.refresh() }
    val presentation = state.toReadPresentation()
    CenaScreen(topBar = {
        val event = if (presentation is ReadPresentation.Content) presentation.data.event else null
        val edit = if (onEdit != null && event != null && session.canEdit(event)) {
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
            error = { EventReadMessage(state.error.message("Could not load event details"), retry) },
            content = { snapshot, status ->
                val event = snapshot.event
                if (event == null) {
                    EventReadMessage("This event is no longer available")
                } else {
                    EventHeader(event)
                    staleSince?.let { EventReadMessage(staleScheduleMessage(it), retry) }
                    if (event.status == EventStatus.CANCELLED) EventReadMessage("Cancelled event")
                    if (status is SnapshotStatus.Failed) {
                        EventReadMessage(status.error.message("Could not refresh event details"), retry)
                    }
                    if (ownDetails) {
                        EventReadMessage("Your availability · " + when (snapshot.ownAvailability) {
                            AvailabilityStatus.AVAILABLE -> "Available"
                            AvailabilityStatus.UNAVAILABLE -> "Unavailable"
                            null -> "No declaration"
                        })
                    }
                    Text("Assignments", Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)
                        .semantics { heading() }, color = CenaTheme.colors.rosterText, style = CenaTheme.typography.bold16)
                    if (snapshot.assignments.isEmpty()) EventReadMessage("No assignments")
                    snapshot.assignments.forEach { row ->
                        val confirmed = row.assignment.response == AssignmentResponse.ACCEPTED
                        val availability = if (confirmed) {
                            CenaAssignmentAvailability.Available
                        } else when (row.availability) {
                            AvailabilityStatus.AVAILABLE -> CenaAssignmentAvailability.Available
                            AvailabilityStatus.UNAVAILABLE -> CenaAssignmentAvailability.Unavailable
                            null -> null
                        }
                        CenaAssignmentSummaryRow(
                            row.position.name, if (ownDetails) "You" else row.member?.displayName,
                            "Unassigned", Modifier.fillMaxWidth(),
                            availability, when (row.assignment.response) {
                                AssignmentResponse.ACCEPTED -> "Confirmed"
                                AssignmentResponse.DECLINED -> "Declined"
                                AssignmentResponse.PENDING -> availability?.name
                            },
                        )
                        if (ownDetails && row.assignment.response == AssignmentResponse.PENDING) {
                            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                val enabled = staleSince == null && status == SnapshotStatus.Current &&
                                    mutation != MutationState.Running
                                CenaSecondaryButton("Confirm", { holder.respond(row.assignment.id, AssignmentResponse.ACCEPTED) },
                                    enabled = enabled)
                                CenaSecondaryButton("Decline", { holder.respond(row.assignment.id, AssignmentResponse.DECLINED) },
                                    enabled = enabled)
                            }
                        }
                    }
                    (mutation as? MutationState.Failed)?.let {
                        EventReadMessage(it.error.message("Could not save your response. Try again."))
                    }
                    if (dependencies.securedTeam?.canManage == true && snapshot.teamAvailability.isNotEmpty()) {
                        Text("Team availability", Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                            .semantics { heading() }, style = CenaTheme.typography.bold16)
                        snapshot.teamAvailability.forEach { (name, choice) ->
                            EventReadMessage("$name · " + when (choice) {
                                AvailabilityStatus.AVAILABLE -> "Available"
                                AvailabilityStatus.UNAVAILABLE -> "Unavailable"
                                null -> "No declaration"
                            })
                        }
                    }
                    event.description?.takeIf { it.isNotBlank() }?.let { notes ->
                        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Notes", Modifier.semantics { heading() }, color = CenaTheme.colors.rosterText,
                                style = CenaTheme.typography.bold16)
                            Text(notes, color = Color(0xFF4A4A4A), style = CenaTheme.typography.regular14)
                        }
                    }
                    if (session.canEdit(event)) {
                        CenaEventPublicationActions(
                            event, dependencies.events, status is SnapshotStatus.Current,
                            canDelete = event.startsAt >= dependencies.environment.now(), onDeleted = onBack,
                        )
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
