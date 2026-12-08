package org.cenanaec.ui.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.cenanaec.ui.theme.CenaTheme

private val monthLabels = Month.entries.map { it.name.take(3).lowercase().replaceFirstChar(Char::uppercase) }

/**
 * Selects a calendar date using the same snapping wheels as the event time picker.
 * Month and day wheels clamp their selection when the year, month, or lower bound changes.
 * @param initial Previously confirmed date. Dates older than the lower bound start at that bound.
 * @param earliest First selectable date in the event's time zone.
 * @param onDismiss Closes the picker without changing the form.
 * @param isAllowed Checks the latest date boundary and whether the current time range fits.
 * @param onConfirm Receives the valid date after the wheels settle.
 */
@Composable
internal fun EventDateDialog(
    initial: LocalDate,
    earliest: LocalDate,
    onDismiss: () -> Unit,
    isAllowed: (LocalDate) -> Boolean,
    onConfirm: (LocalDate) -> Unit,
) {
    val start = initial.coerceAtLeast(earliest)
    val yearLabels = remember(earliest.year) { (earliest.year..9999).map(Int::toString) }
    val initialYearIndex = start.year - earliest.year
    val years = rememberLazyListState(initialYearIndex)
    val yearIndex = centeredIndex(years, initialYearIndex)
    val year = earliest.year + yearIndex

    var preferredMonth by remember { mutableIntStateOf(start.month.ordinal + 1) }
    val firstMonth = if (year == earliest.year) earliest.month.ordinal + 1 else 1
    val initialMonthIndex = preferredMonth.coerceAtLeast(firstMonth) - firstMonth
    val months = key(year, firstMonth) { rememberLazyListState(initialMonthIndex) }
    val monthIndex = centeredIndex(months, initialMonthIndex)
    val month = firstMonth + monthIndex

    var preferredDay by remember { mutableIntStateOf(start.day) }
    val firstDay = if (year == earliest.year && month == earliest.month.ordinal + 1) earliest.day else 1
    val lastDay = LocalDate(year, month, 1).plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).day
    val initialDayIndex = preferredDay.coerceIn(firstDay, lastDay) - firstDay
    val days = key(year, month, firstDay) { rememberLazyListState(initialDayIndex) }
    val dayIndex = centeredIndex(days, initialDayIndex)
    val selected = LocalDate(year, month, firstDay + dayIndex)
    val settling = years.isScrollInProgress || months.isScrollInProgress || days.isScrollInProgress
    SideEffect {
        preferredMonth = month
        preferredDay = selected.day
    }
    val monthsShown = remember(firstMonth) { monthLabels.drop(firstMonth - 1) }
    val daysShown = remember(firstDay, lastDay) { (firstDay..lastDay).map(Int::toString) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Date") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Choose today or a later date.", style = CenaTheme.typography.regular14)
                EventPickerWheels(listOf("Month", "Day", "Year")) {
                    EventPickerWheel("Month", monthsShown, months, monthIndex, Modifier.weight(1f))
                    EventPickerWheel("Day", daysShown, days, dayIndex, Modifier.weight(1f))
                    EventPickerWheel("Year", yearLabels, years, yearIndex, Modifier.weight(1f))
                }
                if (!settling && !isAllowed(selected)) {
                    Text("The selected times are unavailable on this date", style = CenaTheme.typography.regular13)
                }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton(
                onClick = { if (!settling && isAllowed(selected)) onConfirm(selected) },
                enabled = !settling && isAllowed(selected),
            ) { Text("Done") }
        },
    )
}
