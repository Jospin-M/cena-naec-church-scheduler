package org.cenanaec.ui.events

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.datetime.*
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.model.RestrictedEventType
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.EventAssignmentSelection
import org.cenanaec.shared.repository.EventAddressSuggestion
import org.cenanaec.shared.state.TeamRosterStateHolder
import org.cenanaec.ui.components.CenaLoadingSpinner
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
 * @param onClose Pops the current editor after cancellation.
 * @param onSaved Receives the persisted event only after the repository confirms the write.
 */
@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun CenaEventEditor(
    dependencies: ClientDependencies,
    session: FakeNavigationSession,
    original: Event?,
    onClose: () -> Unit,
    onSaved: (Event) -> Unit,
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
    val today = environment.now().toLocalDateTime(zone).date
    val editable = !saving && (original?.let(session::canEdit) ?: session.canManage(teamId))
    var createNeedsReconciliation by rememberSaveable { mutableStateOf(false) }
    val canSave = editable && defaultsLoaded && !createNeedsReconciliation &&
        restrictedType?.isAllowed(teamId, editorRole) != false

    val addressLookup = dependencies.eventAddresses
    var addressFocused by remember { mutableStateOf(false) }
    var addressSearch by remember { mutableStateOf<String?>(null) }
    var addressSession by remember { mutableStateOf<String?>(null) }
    var addressSuggestions by remember { mutableStateOf(emptyList<EventAddressSuggestion>()) }
    var addressError by remember { mutableStateOf(false) }
    var resolvingAddress by remember { mutableStateOf(false) }
    var addressResolution by remember { mutableStateOf<Job?>(null) }
    val search = addressSearch?.takeIf { editable && addressFocused && it.length in 7..256 }
    val suggestionPending = remember(addressLookup, search, addressSession) { mutableStateOf(false) }
    LaunchedEffect(suggestionPending) {
        val token = addressSession
        if (addressLookup != null && search != null && token != null) {
            delay(300)
            suggestionPending.value = true
            try {
                val result = addressLookup.suggest(search, token)
                ensureActive()
                if (addressSearch != search || addressSession != token || !addressFocused || saving) return@LaunchedEffect
                when (result) {
                    is RepositoryResult.Success -> addressSuggestions = result.value.take(5)
                    is RepositoryResult.Failure -> addressError = true
                }
            } finally {
                suggestionPending.value = false
            }
        }
    }

    val scheduleUnchanged = original != null && startsAt == original.startsAt && endsAt == original.endsAt
    val saveEnabled = canSave && !resolvingAddress && startsAt != null && endsAt != null && startsAt < endsAt &&
        (date >= today || scheduleUnchanged)
    CenaScreen(
        contentPadding = CenaScreenPadding.EventEditor,
        topBar = {
            CenaEditorAppBar(
                if (original == null) "Create Event" else "Edit Event",
                CenaBarAction("Cancel", onClose, enabled = !saving),
                CenaBarAction(
                    "Save", enabled = saveEnabled,
                    onClick = {
                        if (saveEnabled && !saving && !resolvingAddress) {
                            if (!scheduleUnchanged && date < environment.now().toLocalDateTime(zone).date) {
                                failure = "Choose a date of today or later."
                                return@CenaBarAction
                            }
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
                                        is RepositoryResult.Success -> onSaved(result.value)
                                        is RepositoryResult.Failure -> failure = when (result.error) {
                                            RepositoryError.NOT_FOUND -> "This event is no longer available"
                                            RepositoryError.CONFLICT -> "Could not save your edits. Review the latest event details and try again."
                                            RepositoryError.INVALID_REFERENCE -> "An assignment option is no longer available"
                                            RepositoryError.FORBIDDEN -> "Your team role does not allow this event type"
                                            RepositoryError.TIMEOUT, RepositoryError.OFFLINE, RepositoryError.SERVER_ERROR,
                                            RepositoryError.INVALID_RESPONSE -> {
                                                if (original == null && dependencies.securedTeam != null &&
                                                    result.error != RepositoryError.OFFLINE
                                                ) {
                                                    createNeedsReconciliation = true
                                                    "The server may have created this event. Return to Events and refresh before creating it again."
                                                } else org.cenanaec.shared.state.UiError.Repository(result.error)
                                                    .message("Could not save event. Try again.")
                                            }
                                            else -> org.cenanaec.shared.state.UiError.Repository(result.error)
                                                .message("Could not save event. Try again.")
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
                CenaTextField(location, onValueChange = { value ->
                    location = value
                    addressResolution?.cancel()
                    resolvingAddress = false
                    val trimmed = value.trim()
                    if (trimmed != addressSearch) {
                        addressSuggestions = emptyList()
                        addressError = false
                        addressSearch = trimmed
                        if (trimmed.length < 7) addressSession = null
                        else if (addressSession == null) addressSession = Uuid.random().toString()
                    }
                }, "Location", Modifier.fillMaxWidth().onFocusChanged {
                    addressFocused = it.hasFocus
                    if (!it.hasFocus) {
                        addressSuggestions = emptyList()
                        addressError = false
                        addressSession = null
                        addressSearch = null
                    }
                },
                    placeholder = "Search for an address", enabled = editable, minHeight = 36.dp,
                    leadingIcon = {
                        Image(painterResource(Res.drawable.chu39_pin), null, Modifier.size(14.dp, 16.dp))
                    },
                    trailingIcon = if (suggestionPending.value || resolvingAddress) {
                        {
                            CenaLoadingSpinner(
                                Modifier.size(16.dp).semantics { contentDescription = "Looking up address" },
                                delayMillis = 0,
                            )
                        }
                    } else null,
                )
                val token = addressSession
                if (addressLookup != null && search != null && token != null && addressSuggestions.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().border(1.dp, CenaTheme.colors.divider, CenaTheme.shapes.r5)) {
                        addressSuggestions.forEach { suggestion ->
                            Text(
                                suggestion.label,
                                Modifier.fillMaxWidth().clickable(role = Role.Button) {
                                    if (addressSession != token) return@clickable
                                    addressSearch = null
                                    addressSession = null
                                    addressSuggestions = emptyList()
                                    resolvingAddress = true
                                    addressResolution = scope.launch {
                                        val result = addressLookup.resolve(suggestion.placeId, token)
                                        ensureActive()
                                        when (result) {
                                            is RepositoryResult.Success -> location = result.value
                                            is RepositoryResult.Failure -> addressError = true
                                        }
                                        resolvingAddress = false
                                    }
                                }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                                style = CenaTheme.typography.regular13,
                            )
                        }
                        Text(
                            "Google Maps",
                            Modifier.align(Alignment.End).padding(horizontal = 12.dp, vertical = 6.dp),
                            color = Color(0xFF5E5E5E), fontSize = 12.sp,
                            fontFamily = FontFamily.SansSerif, softWrap = false,
                        )
                    }
                }
                if (addressError && !resolvingAddress) {
                    Text("Address lookup unavailable. You can enter the address manually.",
                        style = CenaTheme.typography.regular13)
                }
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
            date, today, onDismiss = dismissInput,
            isAllowed = { selectedDate ->
                val candidateStart = LocalDateTime(selectedDate, start.time).resolveEditorTime(zone, original?.startsAt)
                val candidateEnd = LocalDateTime(selectedDate.plus(endDayOffset, DateTimeUnit.DAY), end.time)
                    .resolveEditorTime(zone, original?.endsAt)
                selectedDate >= environment.now().toLocalDateTime(zone).date &&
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
                candidate != null && endsAt != null && candidate < endsAt &&
                    (date >= environment.now().toLocalDateTime(zone).date || candidate == original?.startsAt)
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
                candidate != null && startsAt != null && candidate > startsAt &&
                    (date >= environment.now().toLocalDateTime(zone).date || candidate == original?.endsAt)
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
