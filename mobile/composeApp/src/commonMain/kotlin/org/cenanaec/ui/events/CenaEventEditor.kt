package org.cenanaec.ui.events

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.*
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.EventAssignmentSelection
import org.cenanaec.shared.state.TeamRosterStateHolder
import org.cenanaec.ui.components.CenaTextField
import org.cenanaec.ui.home.homeDate
import org.cenanaec.ui.home.homeTime
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.resources.*
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** Fields edited in a dialog, with their input format shown independently of the summary. */
private enum class EventInput(val label: String, val hint: String, val invalid: String) {
    Date("Date", "YYYY-MM-DD", "Enter a date in YYYY-MM-DD format"),
    Start("Start Time", "HH:mm", "Enter a time in 24-hour HH:mm format"),
    End("End Time", "HH:mm", "Enter a time in 24-hour HH:mm format"),
}

private val eventTypes = listOf("Church Service", "Tuesday of Impact", "Thursday of Transformation")

/**
 * Creates a draft in the device zone or edits an existing event in its saved zone.
 * Dialog changes stay local until confirmed. A failed save retains the form and its ID for retry.
 * The screen scope cancels pending work when the route is disposed.
 * @param dependencies Local event repository and clock.
 * @param session Active viewer and owning team. Only team leaders can save.
 * @param original Current event snapshot for editing, or null for creation.
 * @param onClose Pops the current editor after cancellation or a successful save.
 */
@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun CenaEventEditor(
    dependencies: ClientDependencies,
    session: FakeNavigationSession,
    original: Event?,
    onClose: () -> Unit,
) {
    val environment = dependencies.environment
    val zoneId = rememberSaveable { original?.timeZone?.id ?: environment.currentTimeZone().id }
    val zone = remember(zoneId) { TimeZone.of(zoneId) }
    val id = rememberSaveable { original?.id ?: Uuid.random().toString() }
    val originalStart = original?.startsAt?.toLocalDateTime(zone)
    val originalEnd = original?.endsAt?.toLocalDateTime(zone)
    val endDayOffset = if (originalStart != null && originalEnd != null) {
        originalStart.date.daysUntil(originalEnd.date)
    } else {
        0
    }
    var title by rememberSaveable { mutableStateOf(original?.title ?: eventTypes.first()) }
    var eventTypeExpanded by remember { mutableStateOf(false) }
    var dateText by rememberSaveable {
        val initialDate = originalStart?.date ?: environment.now().toLocalDateTime(zone).date.plus(1, DateTimeUnit.DAY)
        mutableStateOf(initialDate.toString())
    }
    var startText by rememberSaveable { mutableStateOf(originalStart?.time?.toString() ?: "10:00") }
    var endText by rememberSaveable { mutableStateOf(originalEnd?.time?.toString() ?: "12:00") }
    var location by rememberSaveable { mutableStateOf(original?.location.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(original?.description.orEmpty()) }
    var input by remember { mutableStateOf<EventInput?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var selections by rememberSaveable(stateSaver = eventAssignmentSelectionsSaver) {
        mutableStateOf(emptyList<EventAssignmentSelection>())
    }
    val teamId = original?.teamId ?: session.teamId
    val rosterHolder = remember(dependencies, teamId, scope) { TeamRosterStateHolder(dependencies, teamId, scope) }
    DisposableEffect(rosterHolder) { onDispose { rosterHolder.close() } }
    val roster by rosterHolder.state.collectAsState()
    val positions by remember(dependencies, teamId) { dependencies.positions.observePositions(teamId) }
        .collectAsState(initial = null)
    var defaultsLoaded by rememberSaveable { mutableStateOf(original != null) }
    val availablePositions = (positions as? RepositoryResult.Success)?.value
    LaunchedEffect(availablePositions, defaultsLoaded) {
        if (!defaultsLoaded && availablePositions != null) {
            selections = availablePositions.mapNotNull { position ->
                position.defaultUserId?.let { EventAssignmentSelection(position.id, null, null, it) }
            }
            defaultsLoaded = true
        }
    }
    val slots by remember(dependencies, original?.id) {
        if (original == null) flowOf(RepositoryResult.Success(emptyList()))
        else dependencies.assignments.observeAssignments(original.id)
    }.collectAsState(initial = null)
    val date = LocalDate.parse(dateText)
    val start = LocalDateTime(date, LocalTime.parse(startText))
    val end = LocalDateTime(date.plus(endDayOffset, DateTimeUnit.DAY), LocalTime.parse(endText))
    val startsAt = original?.startsAt?.takeIf { start == originalStart } ?: start.toInstant(zone)
    val endsAt = original?.endsAt?.takeIf { end == originalEnd } ?: end.toInstant(zone)
    val canSave = session.canManage(teamId)
    val editable = canSave && !saving

    CenaScreen(
        contentPadding = CenaScreenPadding.EventEditor,
        topBar = {
            CenaEditorAppBar(
                if (original == null) "Create Event" else "Edit Event",
                CenaBarAction("Cancel", onClose, enabled = !saving),
                CenaBarAction("Save", enabled = editable && defaultsLoaded, onClick = {
                    if (canSave && !saving && defaultsLoaded) {
                        failure = when {
                            startsAt >= endsAt -> "End time must be after start time"
                            startsAt.toLocalDateTime(zone) != start || endsAt.toLocalDateTime(zone) != end ->
                                "Choose times that exist on this date in your time zone"
                            else -> null
                        }
                        if (failure == null) {
                            val description = if (original != null && notes == original.description.orEmpty()) {
                                original.description
                            } else notes.trim().takeIf { it.isNotEmpty() }
                            val address = if (original != null && location == original.location.orEmpty()) {
                                original.location
                            } else location.trim().takeIf { it.isNotEmpty() }
                            val event = original?.copy(
                                title = title, startsAt = startsAt, endsAt = endsAt,
                                description = description, location = address,
                            ) ?: Event(
                                id, session.teamId, title, startsAt, endsAt, zone,
                                description = description, location = address,
                            )
                            saving = true
                            scope.launch {
                                try {
                                    val result = when {
                                        selections.isNotEmpty() ->
                                            dependencies.events.saveEventWithAssignments(original, event, selections, session.userId)
                                        original == null -> dependencies.events.saveEvent(event)
                                        else -> dependencies.events.updateEvent(original, event)
                                    }
                                    when (result) {
                                        is RepositoryResult.Success -> onClose()
                                        is RepositoryResult.Failure -> failure = when (result.error) {
                                            RepositoryError.NOT_FOUND -> "This event is no longer available"
                                            RepositoryError.CONFLICT -> "This event changed. Reopen it to make edits."
                                            RepositoryError.INVALID_REFERENCE -> "An assignment option is no longer available"
                                            else -> "Could not save event. Try again."
                                        }
                                    }
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    }
                }),
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box {
                EventFormSelection("Event Type", title, Res.drawable.chu39_chevron, editable,
                    { eventTypeExpanded = true }, Modifier.fillMaxWidth(), iconWidth = 18, textSize = 15)
                DropdownMenu(
                    expanded = editable && eventTypeExpanded,
                    onDismissRequest = { eventTypeExpanded = false },
                ) {
                    eventTypes.forEach { eventType ->
                        DropdownMenuItem(
                            text = { Text(eventType, style = CenaTheme.typography.regular14) },
                            onClick = {
                                title = eventType
                                failure = null
                                eventTypeExpanded = false
                            },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EventFormSelection(EventInput.Date.label, homeDate(start, long = false),
                    Res.drawable.chu39_calendar, editable, { input = EventInput.Date }, Modifier.weight(139f))
                EventFormSelection(EventInput.Start.label, homeTime(start),
                    Res.drawable.chu39_clock, editable, { input = EventInput.Start }, Modifier.weight(103f))
                EventFormSelection(EventInput.End.label, homeTime(end),
                    Res.drawable.chu39_clock, editable, { input = EventInput.End }, Modifier.weight(103f))
            }
            if (endDayOffset != 0) {
                Text("Ends ${homeDate(end, long = false)}", style = CenaTheme.typography.regular13)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EventFormCaption("Location")
                CenaTextField(location, { location = it }, "Location", Modifier.fillMaxWidth(),
                    placeholder = "Search for an address", enabled = editable, minHeight = 36.dp,
                    leadingIcon = {
                        Image(painterResource(Res.drawable.chu39_pin), null, Modifier.size(14.dp, 16.dp))
                    })
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EventFormCaption("Notes (optional)")
                CenaTextField(notes, { notes = it }, "Notes", Modifier.fillMaxWidth(),
                    placeholder = "Add any additional details...", enabled = editable, singleLine = false,
                    minHeight = 44.dp)
            }
            CenaEventAssignments(
                availablePositions,
                (slots as? RepositoryResult.Success)?.value,
                roster.data?.map { it.profile },
                roster.error != null || positions is RepositoryResult.Failure || slots is RepositoryResult.Failure,
                selections,
                onChange = { selections = it },
                enabled = editable && defaultsLoaded,
            )
            failure?.let { Text(it, Modifier.cenaReadStatus(), style = CenaTheme.typography.regular14) }
        }
    }

    input?.let { field ->
        val value = when (field) {
            EventInput.Date -> dateText
            EventInput.Start -> startText
            EventInput.End -> endText
        }
        EventInputDialog(field, value, onDismiss = { input = null }) {
            when (field) {
                EventInput.Date -> dateText = it
                EventInput.Start -> startText = it
                EventInput.End -> endText = it
            }
            failure = null
            input = null
        }
    }
}

/**
 * Renders a compact source selector with its visible caption and decorative artwork.
 * @param label Field caption.
 * @param value Current formatted selection.
 * @param icon Source drawable shown beside the value.
 * @param enabled Whether the selector can open.
 * @param onClick Opens the field editor.
 * @param modifier Controls the field width within its parent.
 * @param iconWidth Source square icon size in dp.
 * @param textSize Source text size in sp.
 */
@Composable
private fun EventFormSelection(
    label: String,
    value: String,
    icon: DrawableResource,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    iconWidth: Int = 16,
    textSize: Int = 14,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EventFormCaption(label)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 36.dp)
                .border(1.dp, CenaTheme.colors.divider, CenaTheme.shapes.r5)
                .clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick)
                .padding(horizontal = if (textSize == 15) 12.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value, Modifier.weight(1f), color = CenaTheme.colors.inputText, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = if (textSize == 15) CenaTheme.typography.medium15 else CenaTheme.typography.medium14)
            Image(painterResource(icon), null, Modifier.size(iconWidth.dp))
        }
    }
}

/**
 * Displays the source caption above an editor control.
 * @param label Visible field name.
 */
@Composable
private fun EventFormCaption(label: String) {
    Text(label, color = CenaTheme.colors.inputText, style = CenaTheme.typography.medium13)
}

/**
 * Edits one field without changing the form until a valid value is confirmed.
 * @param field Selects the label, input format, and validation rule.
 * @param initial Previously confirmed value.
 * @param onDismiss Closes the dialog and discards unconfirmed edits.
 * @param onConfirm Receives the trimmed, validated field value.
 */
@Composable
private fun EventInputDialog(
    field: EventInput,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    var invalid by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(field.label) },
        text = {
            CenaTextField(value, {
                value = it
                invalid = false
            }, field.hint,
                modifier = Modifier.fillMaxWidth(), errorText = field.invalid.takeIf { invalid })
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton({
                val trimmed = value.trim()
                val valid = when (field) {
                    EventInput.Date -> runCatching { LocalDate.parse(trimmed).year in 1..9999 }.getOrDefault(false)
                    EventInput.Start, EventInput.End ->
                        (trimmed == initial || trimmed.length == 5) &&
                            runCatching { LocalTime.parse(trimmed) }.isSuccess
                }
                if (valid) onConfirm(trimmed) else invalid = true
            }) { Text("Done") }
        },
    )
}
