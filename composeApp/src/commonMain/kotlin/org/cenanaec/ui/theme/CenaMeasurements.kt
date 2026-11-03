package org.cenanaec.ui.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Observed gaps/insets in dp; fractional auth measurements are intentionally retained. */
object CenaSpacing {
    val s24 = 24.dp
    val s10 = 10.dp
    val s4 = 4.dp
    val s8 = 8.dp
    val s15p378260612487793 = 15.378260612487793.dp
    val s17p086956024169922 = 17.086956024169922.dp
    val s12 = 12.dp
    val s6 = 6.dp
    val s3 = 3.dp
    val s18p795652389526367 = 18.795652389526367.dp
    val s5p126087188720703 = 5.126087188720703.dp
    val s7 = 7.dp
    val s14 = 14.dp
    val s16 = 16.dp
    val s17 = 17.dp
    val s18 = 18.dp
    val s5 = 5.dp
    val s30 = 30.dp
    val s22 = 22.dp
    val s2 = 2.dp
    val s36 = 36.dp
    val s25 = 25.dp
    val s12p5 = 12.5.dp
    val s9 = 9.dp
    val s20 = 20.dp
    val s40 = 40.dp
    val s28 = 28.dp
    val s32 = 32.dp
    /** Authentication horizontal gutter; product screens select their own insets. */
    val authGutter = PaddingValues(horizontal = s24)
    /** Current Home content: 16dp horizontal, 6dp top, and no bottom inset. */
    val homeContent = PaddingValues(start = s16, top = s6, end = s16, bottom = 0.dp)
}

/** Source radii, independent of Material's default component corner sizes. */
object CenaShapes {
    val r5 = RoundedCornerShape(5.dp)
    val r8 = RoundedCornerShape(8.dp)
    val r5p126087188720703 = RoundedCornerShape(5.126087188720703.dp)
    val r6p834782600402832 = RoundedCornerShape(6.834782600402832.dp)
    val r3 = RoundedCornerShape(3.dp)
    val r2 = RoundedCornerShape(2.dp)
    val r4 = RoundedCornerShape(4.dp)
    val r33 = RoundedCornerShape(33.dp)
    val r11 = RoundedCornerShape(11.dp)
    val r14 = RoundedCornerShape(14.dp)
    val authField = r5
    val authButton = r6p834782600402832
}

/** Baseline component measurements; layouts must still support text scaling and adaptive widths. */
object CenaDimensions {
    /** Figma VariableID:32:588. */
    val inputAuthHeight = 48.dp
    /** Figma VariableID:32:589. */
    val rowUpcomingHeight = 96.dp
    /** Figma VariableID:32:590. */
    val rowScheduleHeight = 140.dp
    /** Figma VariableID:32:591. */
    val rowEventHeight = 104.dp
    /** Figma VariableID:32:592. */
    val rowRosterMemberHeight = 54.dp
    /** Figma VariableID:32:593. */
    val rowRosterLeaderHeight = 70.dp
    /** Figma VariableID:32:594. */
    val rowNotificationHeight = 64.dp
    /** Figma VariableID:32:595. */
    val rowSettingsHeight = 56.dp
    /** Figma VariableID:32:596. */
    val rowRoleHeight = 60.dp
    /** Figma VariableID:32:597. */
    val iconNavigationSmall = 22.dp
    /** Figma VariableID:32:598. */
    val iconNavigationDefault = 24.dp
    /** Figma VariableID:32:599. */
    val authBorderWidth = 1.dp
    val authButtonHeight = 51.260868072509766.dp
    val authIconInputHeight = 52.969566345214844.dp
    val resetFieldHeight = 50.dp
    val managementRowHeight = 32.dp
    val assignmentSelectorHeight = 30.dp
    val eventInputHeight = 36.dp
    val eventNotesHeight = 44.dp
    val accountInputHeight = 36.dp
    val accountAlternateInputHeight = 38.dp
    val supportSelectorHeight = 53.dp
    val supportNotesHeight = 60.dp
    val navigationDefaultHeight = 68.dp
    val navigationEventsHeight = 82.dp
    val navigationSettingsHeight = 73.dp
    val passwordEyeSize = 22.dp
    val switchWidth = 38.dp
    val switchHeight = 22.dp
    val availabilityIcon = 16.dp
    val availabilityStroke = 1.2000000476837158.dp
}

