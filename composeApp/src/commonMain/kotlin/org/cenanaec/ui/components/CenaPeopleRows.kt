package org.cenanaec.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.resources.*
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.DrawableResource

/**
 * Displays the source 70dp roster leader identity with a 45dp portrait and role subtitle.
 *
 * This read-only row does not infer an action or leader permission from the displayed role.
 * Names wrap and the baseline grows when needed. Avatar acquisition remains outside composition.
 *
 * @param name Localized/display name, also the portrait's accessible identity through adjacent text.
 * @param roleLabel Localized role caption.
 * @param avatar Already-loaded caller-provided portrait; no fixed sample person is embedded.
 * @param modifier Row constraints; source width is 393dp.
 */
@Composable
fun CenaRosterLeaderListItem(name: String, roleLabel: String, avatar: Painter, modifier: Modifier = Modifier) {
    Row(modifier.heightIn(min = CenaTheme.dimensions.rowRosterLeaderHeight).padding(horizontal = CenaTheme.spacing.s16, vertical = CenaTheme.spacing.s12p5),
        horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s12), verticalAlignment = Alignment.CenterVertically) {
        Image(avatar, null, Modifier.size(45.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s2)) {
            Text(name, color = CenaTheme.colors.rosterText, style = CenaTheme.typography.medium15)
            Text(roleLabel, color = CenaTheme.colors.secondaryText, style = CenaTheme.typography.regular13)
        }
    }
}

/**
 * Displays the distinct 54dp roster member row with a 36dp portrait and no invented subtitle/action.
 *
 * @param name Display name; wrapping can increase row height without truncation.
 * @param avatar Caller-owned portrait painter, acquired outside this composable.
 * @param modifier Layout constraints; source horizontal inset is 16dp.
 */
@Composable
fun CenaRosterMemberListItem(name: String, avatar: Painter, modifier: Modifier = Modifier) {
    Row(modifier.heightIn(min = CenaTheme.dimensions.rowRosterMemberHeight).padding(horizontal = CenaTheme.spacing.s16, vertical = CenaTheme.spacing.s9),
        horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s10), verticalAlignment = Alignment.CenterVertically) {
        Image(avatar, null, Modifier.size(36.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        Text(name, Modifier.weight(1f), color = CenaTheme.colors.rosterText, style = CenaTheme.typography.medium15)
    }
}

/**
 * Presents a Manage Team member email/identity with separate role and more-actions callbacks.
 *
 * Source geometry (7:1516) is a 353x32 row with a 122x26 role control and 24x16 menu slot.
 * Controls retain independent button semantics; neither mutates membership or supplies menu choices.
 * Callers enforce permissions and own asynchronous work. Text can wrap beyond the baseline height.
 *
 * @param memberLabel Localized/display identity or email.
 * @param roleLabel Displayed role, not an authorization check.
 * @param onRoleClick Requests caller-owned role selection UI.
 * @param onMoreClick Requests caller-owned actions UI.
 * @param roleActionLabel Localized contextual accessibility label for role activation.
 * @param moreActionLabel Localized contextual accessibility label for member actions.
 * @param modifier Row layout; management screen supplies its own 20dp gutter.
 * @param enabled Whether both controls accept activation; false leaves source visuals but disables actions.
 */
@Composable
fun CenaTeamMemberRow(
    memberLabel: String, roleLabel: String, onRoleClick: () -> Unit, onMoreClick: () -> Unit,
    roleActionLabel: String, moreActionLabel: String, modifier: Modifier = Modifier, enabled: Boolean = true,
) {
    Row(modifier.heightIn(min = CenaTheme.dimensions.managementRowHeight), horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s6),
        verticalAlignment = Alignment.CenterVertically) {
        Text(memberLabel, Modifier.weight(1f), color = CenaTheme.colors.managementMemberText, style = CenaTheme.typography.regular13)
        CenaCompactSelector(roleLabel, 122.dp, Res.drawable.chu27_member_chevron, 14.dp,
            CenaTheme.typography.regular12, CenaListColors.managementRole, onRoleClick, roleActionLabel, enabled,
            contentStart = CenaTheme.spacing.s9, contentEnd = CenaTheme.spacing.s3)
        Box(Modifier.size(24.dp, 16.dp).clickable(enabled = enabled, role = Role.Button, onClickLabel = moreActionLabel, onClick = onMoreClick),
            contentAlignment = Alignment.Center) {
            CenaSourceArtwork(Res.drawable.chu27_member_more, 12.dp, 2.dp, moreActionLabel)
        }
    }
}

/**
 * Renders the source Create/Edit Event assignment selector (7:1528) without inventing an open menu.
 *
 * @param positionLabel Localized position using the source screen's Medium 15 override.
 * @param memberLabel Localized selected member or selection prompt.
 * @param onSelectClick Requests the caller's member picker; does not assign a member itself.
 * @param actionLabel Contextual localized accessibility action label.
 * @param modifier Row constraints; source width is 361dp and baseline height 30dp.
 * @param enabled Whether selection activation is permitted by the caller.
 */
@Composable
fun CenaAssignmentSelectRow(
    positionLabel: String, memberLabel: String, onSelectClick: () -> Unit, actionLabel: String,
    modifier: Modifier = Modifier, enabled: Boolean = true,
) {
    Row(modifier.heightIn(min = CenaTheme.dimensions.assignmentSelectorHeight), horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s8),
        verticalAlignment = Alignment.CenterVertically) {
        Text(positionLabel, Modifier.weight(1f), color = CenaTheme.colors.roleText, style = CenaTheme.typography.selectorPosition)
        CenaCompactSelector(memberLabel, 170.dp, Res.drawable.chu27_assignment_chevron, 16.dp,
            CenaTheme.typography.regular14, CenaTheme.colors.assignmentMemberText, onSelectClick, actionLabel, enabled)
    }
}

/** The only two observed read-only availability-indicator states; neither is assignment confirmation. */
enum class CenaAssignmentAvailability { Available, Unavailable }

/**
 * Displays a read-only Event Details assignment using the actual screen's Medium 14 position text.
 *
 * The optional trailing 16dp check or X represents availability or an assignment response.
 * The icon has a localized semantic label, and the row never enables reassignment or availability edits.
 * The 31dp baseline grows for wrapping, preserving the 180dp position column at the source width.
 *
 * @param positionLabel Position name.
 * @param memberLabel Assigned member, or null to show unassignedLabel in the source muted style.
 * @param unassignedLabel Localized unassigned text, never hardcoded in this component.
 * @param modifier Row layout; source width is 393dp.
 * @param availability Optional observed indicator, valid only for an assigned member.
 * @param availabilityLabel Localized nonblank accessible status when an indicator is supplied.
 * @param responseLabel Localized acceptance or decline label for a leader view. Null hides the response.
 * @param responseAccepted True for the check artwork and false for the X when responseLabel is supplied.
 * @throws IllegalArgumentException if an indicator lacks a member or an accessible status label.
 */
@Composable
fun CenaAssignmentSummaryRow(
    positionLabel: String, memberLabel: String?, unassignedLabel: String, modifier: Modifier = Modifier,
    availability: CenaAssignmentAvailability? = null, availabilityLabel: String? = null,
    responseLabel: String? = null, responseAccepted: Boolean = false,
) {
    require(availability == null || (memberLabel != null && !availabilityLabel.isNullOrBlank())) {
        "Availability requires an assigned member and localized accessibility label"
    }
    require(responseLabel == null || (availability == null && memberLabel != null && responseLabel.isNotBlank())) {
        "A response requires an assigned member, a label, and no availability indicator"
    }
    val indicatorLabel = responseLabel ?: availabilityLabel.takeIf { availability != null }
    Row(modifier.heightIn(min = 31.dp).padding(start = CenaTheme.spacing.s20, end = if (indicatorLabel == null) CenaTheme.spacing.s20 else CenaTheme.spacing.s8, top = CenaTheme.spacing.s7, bottom = CenaTheme.spacing.s7),
        verticalAlignment = Alignment.CenterVertically) {
        Text(positionLabel, Modifier.width(180.dp), color = CenaTheme.colors.rosterText, style = CenaTheme.typography.eventDetailsPosition)
        Text(memberLabel ?: unassignedLabel, Modifier.weight(1f),
            color = if (memberLabel == null) CenaTheme.colors.mutedText else CenaTheme.colors.assignmentMemberText,
            style = CenaTheme.typography.regular14)
        if (indicatorLabel != null) {
            Box(Modifier.padding(start = CenaTheme.spacing.s8)) {
                val showCheck = if (responseLabel != null) responseAccepted else availability == CenaAssignmentAvailability.Available
                CenaSourceArtwork(if (showCheck) Res.drawable.chu27_availability_available
                    else Res.drawable.chu27_availability_unavailable, 16.dp, description = indicatorLabel)
            }
        }
    }
}

/**
 * Shows the Roles screen's name/count row and its bottom divider at the source 60dp baseline.
 *
 * @param roleLabel Localized role name.
 * @param memberCountLabel Already-localized/pluralized count; the UI does not infer a membership list.
 * @param onClick Caller-owned role-details action.
 * @param modifier Row layout.
 * @param actionLabel Optional contextual accessibility action label.
 */
@Composable
fun CenaRoleSummaryRow(roleLabel: String, memberCountLabel: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, actionLabel: String? = null) {
    Box(modifier.cenaRowClick(onClick, actionLabel)) {
        Row(Modifier.fillMaxWidth().heightIn(min = CenaTheme.dimensions.rowRoleHeight)
            .padding(start = CenaTheme.spacing.s20, end = CenaTheme.spacing.s16, top = CenaTheme.spacing.s20, bottom = CenaTheme.spacing.s20),
            horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s8), verticalAlignment = Alignment.CenterVertically) {
            Text(roleLabel, Modifier.weight(1f), color = CenaTheme.colors.roleText, style = CenaTheme.typography.semiBold15)
            Text(memberCountLabel, color = CenaTheme.colors.roleCountText, style = CenaTheme.typography.regular14)
            CenaSourceArtwork(Res.drawable.chu27_role_chevron, 8.dp, 14.dp)
        }
        CenaListDivider(Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * Shares the source's compact picker surface while retaining each caller's text and artwork variants.
 *
 * @param text Visible localized selection label.
 * @param width Observed picker width; this is not a device/frame width.
 * @param icon Original source chevron resource.
 * @param iconSize Source chevron size.
 * @param style Observed screen-specific text style.
 * @param color Observed text color.
 * @param onClick Caller-owned picker request; never invoked during composition.
 * @param actionLabel Localized contextual accessibility action label.
 * @param enabled Whether activation is available; no unobserved disabled paint is invented.
 * @param contentStart Measured source text inset; management's bordered instance uses 9dp.
 * @param contentEnd Measured remaining inset after the original chevron, including source overflow behavior.
 */
@Composable
private fun CenaCompactSelector(text: String, width: Dp, icon: DrawableResource, iconSize: Dp,
    style: TextStyle, color: Color, onClick: () -> Unit, actionLabel: String, enabled: Boolean,
    contentStart: Dp = CenaTheme.spacing.s8, contentEnd: Dp = CenaTheme.spacing.s6) {
    Row(Modifier.width(width).clip(CenaTheme.shapes.r3).border(1.dp, CenaTheme.colors.authBorder, CenaTheme.shapes.r3)
        .clickable(enabled = enabled, role = Role.Button, onClickLabel = actionLabel, onClick = onClick)
        .heightIn(min = 26.dp).padding(start = contentStart, end = contentEnd), horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s6),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), color = color, style = style)
        CenaSourceArtwork(icon, iconSize)
    }
}
