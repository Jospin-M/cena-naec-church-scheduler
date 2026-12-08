package org.cenanaec.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalTime
import org.cenanaec.ui.theme.CenaTheme

private val hourLabels = (1..12).map(Int::toString)
private val minuteLabels = (0..59).map { it.toString().padStart(2, '0') }
private val periodLabels = listOf("AM", "PM")
private val wheelRowHeight = 44.dp

/**
 * Edits hours, minutes and period with snapping wheels. Only a valid, settled selection can be confirmed.
 * @param title Field name displayed in the dialog.
 * @param initial Time used to position the wheels.
 * @param context The other endpoint of the event range, shown for reference.
 * @param onDismiss Closes the picker without changing the form.
 * @param isAllowed Checks chronological ordering and whether the selected wall time exists.
 * @param onConfirm Receives the valid time. Keeping the same hour and minute preserves saved seconds.
 */
@Composable
internal fun EventTimeDialog(
    title: String,
    initial: LocalTime,
    context: String,
    onDismiss: () -> Unit,
    isAllowed: (LocalTime) -> Boolean,
    onConfirm: (LocalTime) -> Unit,
) {
    val initialHour = (initial.hour + 11) % 12
    val initialPeriod = initial.hour / 12
    val hours = rememberLazyListState(initialHour)
    val minutes = rememberLazyListState(initial.minute)
    val periods = rememberLazyListState(initialPeriod)
    val hourIndex = centeredIndex(hours, initialHour)
    val minute = centeredIndex(minutes, initial.minute)
    val period = centeredIndex(periods, initialPeriod)
    val hour = (hourIndex + 1) % 12 + period * 12
    val selected = if (hour == initial.hour && minute == initial.minute) initial else LocalTime(hour, minute)
    val settling = hours.isScrollInProgress || minutes.isScrollInProgress || periods.isScrollInProgress

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(context, style = CenaTheme.typography.regular14)
                EventPickerWheels(listOf("Hour", "Minute", "AM/PM")) {
                    EventPickerWheel("Hour", hourLabels, hours, hourIndex, Modifier.weight(1f))
                    EventPickerWheel("Minute", minuteLabels, minutes, minute, Modifier.weight(1f))
                    EventPickerWheel("AM/PM", periodLabels, periods, period, Modifier.weight(1f))
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }, enabled = !settling && isAllowed(selected)) { Text("Done") }
        },
    )
}

/**
 * Aligns wheel captions with their columns and draws the shared center selection band.
 * @param labels Captions in the same order as the wheel columns.
 * @param wheels Weighted wheel content in the selection band.
 */
@Composable
internal fun EventPickerWheels(labels: List<String>, wheels: @Composable RowScope.() -> Unit) {
    Row {
        labels.forEach { label ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(label, color = CenaTheme.colors.secondaryText, style = CenaTheme.typography.medium13)
            }
        }
    }
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth().height(wheelRowHeight)
                .background(CenaTheme.colors.divider, CenaTheme.shapes.r8),
        )
        Row(content = wheels)
    }
}

/**
 * Displays one scrollable picker column. A fling or tap centers an item in the shared selection band.
 * @param label Screen-reader name of the wheel.
 * @param labels Ordered choices.
 * @param state Scroll position retained for the lifetime of the dialog.
 * @param selectedIndex Index currently closest to the center.
 * @param modifier Width allocation in the picker row.
 */
@Composable
internal fun EventPickerWheel(
    label: String,
    labels: List<String>,
    state: LazyListState,
    selectedIndex: Int,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    LazyColumn(
        modifier.height(wheelRowHeight * 3).semantics {
            contentDescription = label
            stateDescription = labels[selectedIndex]
        },
        state = state,
        contentPadding = PaddingValues(vertical = wheelRowHeight),
        flingBehavior = rememberSnapFlingBehavior(lazyListState = state, snapPosition = SnapPosition.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(labels) { value ->
            val isSelected = value == labels[selectedIndex]
            Box(
                Modifier.fillMaxWidth().height(wheelRowHeight).selectable(isSelected, role = Role.RadioButton) {
                    scope.launch { state.animateScrollToItem(labels.indexOf(value)) }
                },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    value,
                    color = if (isSelected) CenaTheme.colors.inputText else CenaTheme.colors.secondaryText,
                    style = if (isSelected) CenaTheme.typography.semiBold24 else CenaTheme.typography.regular17,
                )
            }
        }
    }
}

/**
 * Reads the index nearest the center, including while a wheel is in motion.
 * @param state Scroll layout supplying the visible item offsets.
 * @param initialIndex Selection to display before the list has been measured.
 * @return The nearest visible item's index, or the initial index before layout.
 */
@Composable
internal fun centeredIndex(state: LazyListState, initialIndex: Int): Int {
    val index by remember(state, initialIndex) {
        derivedStateOf {
            val layout = state.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            layout.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index ?: initialIndex
        }
    }
    return index
}
