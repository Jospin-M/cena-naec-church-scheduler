package org.cenanaec.ui.events

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.*
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.model.RestrictedEventType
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

/** Fields edited in a dialog. */
private enum class EventInput(val label: String) {
    Date("Date"), Start("Start Time"), End("End Time"),
}

private val eventTypes = listOf("Church Service", "Tuesday of Impact")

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
    val editorRole = roster.data?.takeIf { roster.error == null }
        ?.firstOrNull { it.profile.id == session.userId }?.role
    val restrictedType = RestrictedEventType.forTitle(title)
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
    val startsAt = start.resolveEditorTime(zone, original?.startsAt)
    val endsAt = end.resolveEditorTime(zone, original?.endsAt)
    val editable = session.canManage(teamId) && !saving
    val canSave = editable && defaultsLoaded && restrictedType?.isAllowed(teamId, editorRole) != false

    CenaScreen(
        contentPadding = CenaScreenPadding.EventEditor,
        topBar = {
            CenaEditorAppBar(
                if (original == null) "Create Event" else "Edit Event",
                CenaBarAction("Cancel", onClose, enabled = !saving),
                CenaBarAction(
                    "Save", enabled = canSave && startsAt != null && endsAt != null && startsAt < endsAt,
                    onClick = {
                        if (canSave && !saving && startsAt != null && endsAt != null && startsAt < endsAt) {
                            failure = null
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
                                        restrictedType != null || selections.isNotEmpty() ->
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
                                            RepositoryError.FORBIDDEN -> "Your team role does not allow this event type"
                                            else -> "Could not save event. Try again."
                                        }
                                    }
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    },
                ),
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
                    val availableTypes = eventTypes + RestrictedEventType.entries
                        .filter { it.isAllowed(teamId, editorRole) }
                        .map { it.title }
                    availableTypes.forEach { eventType ->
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

    val dismissInput = { input = null }
    when (input) {
        EventInput.Date -> EventDateDialog(
            date, onDismiss = dismissInput,
            isAllowed = { selectedDate ->
                val candidateStart = LocalDateTime(selectedDate, start.time).resolveEditorTime(zone, original?.startsAt)
                val candidateEnd = LocalDateTime(selectedDate.plus(endDayOffset, DateTimeUnit.DAY), end.time)
                    .resolveEditorTime(zone, original?.endsAt)
                candidateStart != null && candidateEnd != null && candidateStart < candidateEnd
            },
            onConfirm = {
                dateText = it.toString()
                failure = null
                dismissInput()
            },
        )
        EventInput.Start -> EventTimeDialog(
            EventInput.Start.label, start.time, "End time: ${homeTime(end)}", dismissInput,
            isAllowed = { time ->
                val candidate = LocalDateTime(date, time).resolveEditorTime(zone, original?.startsAt)
                candidate != null && endsAt != null && candidate < endsAt
            },
            onConfirm = {
                startText = it.toString()
                failure = null
                dismissInput()
            },
        )
        EventInput.End -> EventTimeDialog(
            EventInput.End.label, end.time, "Start time: ${homeTime(start)}", dismissInput,
            isAllowed = { time ->
                val candidate = LocalDateTime(end.date, time).resolveEditorTime(zone, original?.endsAt)
                candidate != null && startsAt != null && candidate > startsAt
            },
            onConfirm = {
                endText = it.toString()
                failure = null
                dismissInput()
            },
        )
        null -> Unit
    }
}

/**
 * Resolves a wall-clock date and time in an event's zone and rejects daylight-saving gaps.
 * @param zone Event time zone used for edited values.
 * @param original Saved instant, reused for an unchanged wall time to preserve overlap offsets.
 * @return The resolved instant, or null when that local time does not exist.
 */
private fun LocalDateTime.resolveEditorTime(zone: TimeZone, original: Instant?): Instant? =
    original?.takeIf { it.toLocalDateTime(zone) == this }
        ?: toInstant(zone).takeIf { it.toLocalDateTime(zone) == this }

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
 * Edits the date without committing a change that would invalidate the current time range.
 * @param initial Previously confirmed date.
 * @param onDismiss Closes the dialog and discards unconfirmed edits.
 * @param isAllowed Checks that the selected date supports the current times.
 * @param onConfirm Receives the validated date.
 */
@Composable
private fun EventDateDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    isAllowed: (LocalDate) -> Boolean,
    onConfirm: (LocalDate) -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial.toString()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(EventInput.Date.label) },
        text = {
            CenaTextField(value, {
                value = it
                error = null
            }, "YYYY-MM-DD", modifier = Modifier.fillMaxWidth(), errorText = error)
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton({
                val selected = runCatching { LocalDate.parse(value.trim()) }.getOrNull()
                when {
                    selected == null || selected.year !in 1..9999 -> error = "Enter a date in YYYY-MM-DD format"
                    !isAllowed(selected) -> error = "The selected times are unavailable on this date"
                    else -> onConfirm(selected)
                }
            }) { Text("Done") }
        },
    )
}

/**
 * Shows a clock picker with a confirmation button enabled only for a valid event time.
 * @param title Field name displayed in the dialog.
 * @param initial Time used to initialize the clock.
 * @param context The other endpoint of the event range, shown for reference.
 * @param onDismiss Closes the picker without changing the form.
 * @param isAllowed Checks chronological ordering and whether the selected wall time exists.
 * @param onConfirm Receives the valid time. An unchanged hour and minute preserve saved seconds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventTimeDialog(
    title: String,
    initial: LocalTime,
    context: String,
    onDismiss: () -> Unit,
    isAllowed: (LocalTime) -> Boolean,
    onConfirm: (LocalTime) -> Unit,
) {
    val clock = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = false)
    val selected = if (clock.hour == initial.hour && clock.minute == initial.minute) initial
        else LocalTime(clock.hour, clock.minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(context, style = CenaTheme.typography.regular14)
                TimePicker(
                    state = clock,
                    colors = TimePickerDefaults.colors(
                        periodSelectorSelectedContainerColor = CenaTheme.colors.divider,
                        periodSelectorSelectedContentColor = CenaTheme.colors.inputText,
                    ),
                )
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }, enabled = isAllowed(selected)) { Text("Done") }
        },
    )
}
