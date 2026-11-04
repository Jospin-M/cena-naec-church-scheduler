package org.cenanaec.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.resources.*
import org.cenanaec.ui.theme.CenaTheme

/**
 * Already-formatted, localized calendar labels; this presentation layer does not choose time zones or dates.
 * @param month Source month label (normally uppercase), supplied in the caller's locale.
 * @param day Day label, including any locale-specific digits.
 * @param weekday Localized short weekday.
 */
data class CenaDateLabels(val month: String, val day: String, val weekday: String)

/**
 * Displays the dark Home next-assignment card from Figma node 7:985.
 *
 * Only the details button activates; the card does not duplicate that action. Confirmation wording and
 * formatting are caller-owned and do not grant permissions. The observed 340dp baseline retains the
 * source bottom breathing room; content may grow with wrapping or font scaling. Requires CenaTheme.
 *
 * @param heading Localized section caption such as NEXT ASSIGNMENT.
 * @param dateLabel Formatted full date.
 * @param positionLabel Assigned role/position.
 * @param timeLabel Formatted time range.
 * @param locationLabel Address shown beside the original location artwork.
 * @param confirmationLabel Localized confirmation text; the green dot represents this observed state only.
 * @param detailsLabel Localized action text and accessible button name.
 * @param onDetails Enabled action callback; screen owns navigation and lifecycle.
 * @param modifier Card layout; source width is 361dp within the Home gutter.
 * @param confirmed Whether the response is accepted; false omits the source confirmation dot.
 */
@Composable
fun CenaNextAssignmentCard(
    heading: String, dateLabel: String, positionLabel: String, timeLabel: String,
    locationLabel: String, confirmationLabel: String, detailsLabel: String,
    onDetails: () -> Unit, modifier: Modifier = Modifier, confirmed: Boolean = true,
) {
    Column(
        modifier.clip(CenaTheme.shapes.r8).background(CenaListColors.card)
            .heightIn(min = 340.dp).padding(CenaTheme.spacing.s16),
        verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s17),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 17.dp), horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s7)) {
            CenaSourceArtwork(Res.drawable.chu27_card_calendar, 16.dp)
            Text(heading, color = CenaTheme.colors.screen, style = CenaTheme.typography.semiBold11)
        }
        Text(dateLabel, color = CenaTheme.colors.screen, style = CenaTheme.typography.regular17)
        Text(positionLabel, color = CenaTheme.colors.screen, style = CenaTheme.typography.semiBold24)
        Text(timeLabel, color = CenaTheme.colors.screen, style = CenaTheme.typography.medium21)
        Row(Modifier.fillMaxWidth().heightIn(min = 20.dp), horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s7)) {
            CenaSourceArtwork(Res.drawable.chu27_card_location, 14.dp, 18.dp)
            Text(locationLabel, color = CenaListColors.cardLocation, style = CenaTheme.typography.regular12)
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 17.dp),
            horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (confirmed) CenaSourceArtwork(Res.drawable.chu27_card_confirmed, 8.dp)
            Text(confirmationLabel, color = CenaTheme.colors.screen, style = CenaTheme.typography.medium12)
        }
        Box(
            Modifier.fillMaxWidth().clip(CenaTheme.shapes.r4).background(CenaTheme.colors.screen)
                .clickable(role = Role.Button, onClick = onDetails).heightIn(min = 39.dp).padding(vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(detailsLabel, color = CenaTheme.colors.homeText, style = CenaTheme.typography.semiBold14)
        }
    }
}

/**
 * Renders the compact Home upcoming row (29:111), distinct from Schedule and Events layouts.
 *
 * Uses the source 98dp date column and 18dp gaps; text wraps and the 96dp baseline may grow.
 * All strings are caller-formatted; no data fetching, clock reads or navigation state is created.
 *
 * @param dateLabel Localized short date.
 * @param timeLabel Localized start time in the left column.
 * @param title Event name.
 * @param timeRangeLabel Time range in the details column.
 * @param locationLabel Address text.
 * @param onClick Caller-owned details action.
 * @param modifier Row width/insets; Home uses 361dp.
 * @param actionLabel Optional localized accessibility action description.
 */
@Composable
fun CenaUpcomingAssignmentRow(
    dateLabel: String, timeLabel: String, title: String, timeRangeLabel: String, locationLabel: String,
    onClick: () -> Unit, modifier: Modifier = Modifier, actionLabel: String? = null,
) {
    Row(modifier.cenaRowClick(onClick, actionLabel).heightIn(min = CenaTheme.dimensions.rowUpcomingHeight),
        horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s18), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(98.dp).heightIn(min = 45.dp), verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s4)) {
            Text(dateLabel, color = CenaTheme.colors.homeText, style = CenaTheme.typography.medium12)
            Text(timeLabel, color = CenaTheme.colors.homeText, style = CenaTheme.typography.regular12)
        }
        Column(Modifier.weight(1f).heightIn(min = 50.dp), verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s5)) {
            Text(title, color = CenaTheme.colors.homeText, style = CenaTheme.typography.semiBold14)
            Text(timeRangeLabel, color = CenaTheme.colors.homeText, style = CenaTheme.typography.regular10)
            Text(locationLabel, color = CenaTheme.colors.homeText, style = CenaTheme.typography.regular10)
        }
        CenaSourceArtwork(Res.drawable.chu27_upcoming_chevron, 8.dp, 12.dp)
    }
}

/**
 * Renders a 140dp Schedule assignment row with an independent availability-selector action.
 *
 * Available, Pending and Unavailable share the observed neutral selector styling. The row never
 * cycles states or creates a menu: callers own its contents, validation, permissions and updates.
 * Minimum heights allow text growth; no fixed line limits truncate localized content.
 *
 * @param date Caller-formatted calendar labels; month casing is preserved.
 * @param title Event name.
 * @param timeLabel Time range.
 * @param locationLabel Address.
 * @param statusLabel Localized availability label, unrelated to publication or confirmation.
 * @param onStatusClick Requests the caller's availability UI without selecting any value itself.
 * @param modifier Row layout; source width is 393dp.
 * @param statusActionLabel Localized contextual accessibility action description.
 * @param onDetails Optional separate activation on the event details column.
 * @param statusEnabled Whether the availability selector accepts input.
 * @param statusMenu Optional popup anchored to the selector.
 */
@Composable
fun CenaScheduleAssignmentRow(
    date: CenaDateLabels, title: String, timeLabel: String, locationLabel: String,
    statusLabel: String, onStatusClick: () -> Unit, modifier: Modifier = Modifier, statusActionLabel: String? = null,
    onDetails: (() -> Unit)? = null, statusEnabled: Boolean = true, statusMenu: @Composable () -> Unit = {},
) {
    Row(modifier.heightIn(min = CenaTheme.dimensions.rowScheduleHeight).padding(start = CenaTheme.spacing.s24, end = CenaTheme.spacing.s22, top = CenaTheme.spacing.s30, bottom = CenaTheme.spacing.s30),
        horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s12), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(44.dp).heightIn(min = 70.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s2)) {
            Text(date.month, color = CenaTheme.colors.scheduleActive, style = CenaTheme.typography.bold11Tracking0p5)
            Text(date.day, color = CenaTheme.colors.text, style = CenaTheme.typography.largeDate)
            Text(date.weekday, color = CenaListColors.scheduleWeekday, style = CenaTheme.typography.regular11)
        }
        Column(Modifier.weight(1f).cenaRowClick(onDetails, null), verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s2)) {
            Text(title, color = CenaTheme.colors.text, style = CenaTheme.typography.bold15)
            Text(timeLabel, color = CenaListColors.scheduleDetail, style = CenaTheme.typography.regular12)
            Text(locationLabel, color = CenaListColors.scheduleDetail, style = CenaTheme.typography.regular10)
        }
        Box {
            Row(Modifier.clip(CenaTheme.shapes.r4).border(1.dp, CenaTheme.colors.scheduleBorder, CenaTheme.shapes.r4)
                .clickable(enabled = statusEnabled, onClickLabel = statusActionLabel, role = Role.Button, onClick = onStatusClick)
                .padding(start = CenaTheme.spacing.s10, end = CenaTheme.spacing.s8, top = CenaTheme.spacing.s6, bottom = CenaTheme.spacing.s6),
                horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s4), verticalAlignment = Alignment.CenterVertically) {
                Text(statusLabel, color = CenaTheme.colors.text, style = CenaTheme.typography.medium12)
                CenaSourceArtwork(Res.drawable.chu27_schedule_chevron, 10.dp)
            }
            statusMenu()
        }
    }
}

/** Observed Events list publication variants; these do not encode the viewer's authorization. */
enum class CenaEventPublication { Published, Draft }

/**
 * Renders the source Events list item, with Published text or Draft text plus its original chevron.
 *
 * Source baseline is 104dp with a separate 40dp date column; no rounded Material card is added.
 * Callers filter draft visibility for members and supply already-localized labels and callbacks.
 *
 * @param date Calendar labels; formatting and timezone decisions belong to the caller.
 * @param title Event name.
 * @param timeLabel Formatted time range.
 * @param locationLabel Address beside the original 11x13 pin.
 * @param publication Selects only observed publication typography/artwork.
 * @param publicationLabel Localized status text; never inferred from an English string.
 * @param onClick Caller-owned details action.
 * @param modifier Row constraints; source width is 393dp.
 * @param actionLabel Optional contextual accessibility action label.
 */
@Composable
fun CenaEventListItem(
    date: CenaDateLabels, title: String, timeLabel: String, locationLabel: String,
    publication: CenaEventPublication, publicationLabel: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, actionLabel: String? = null,
) {
    Row(modifier.cenaRowClick(onClick, actionLabel).heightIn(min = CenaTheme.dimensions.rowEventHeight)
        .padding(horizontal = CenaTheme.spacing.s16, vertical = CenaTheme.spacing.s18), horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(40.dp), verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s3)) {
            Text(date.month, color = CenaTheme.colors.eventMonth, style = CenaTheme.typography.bold11Uppercase)
            Text(date.day, color = CenaTheme.colors.text, style = CenaTheme.typography.largeDate)
            Text(date.weekday, color = CenaTheme.colors.secondaryText, style = CenaTheme.typography.regular12)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s3)) {
            Text(title, color = CenaTheme.colors.text, style = CenaTheme.typography.bold16)
            Text(timeLabel, color = CenaTheme.colors.secondaryText, style = CenaTheme.typography.regular13)
            Row(Modifier.heightIn(min = 17.dp), horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s3), verticalAlignment = Alignment.CenterVertically) {
                CenaSourceArtwork(Res.drawable.chu27_event_location, 11.dp, 13.dp)
                Text(locationLabel, color = CenaTheme.colors.secondaryText, style = CenaTheme.typography.regular12)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s4), verticalAlignment = Alignment.CenterVertically) {
            Text(publicationLabel, color = if (publication == CenaEventPublication.Published) CenaTheme.colors.published else CenaTheme.colors.mutedText,
                style = if (publication == CenaEventPublication.Published) CenaTheme.typography.semiBold13 else CenaTheme.typography.regular13)
            if (publication == CenaEventPublication.Draft) CenaSourceArtwork(Res.drawable.chu27_draft_chevron, 8.dp, 12.dp)
        }
    }
}
