package org.cenanaec.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Observed light-theme colors from the approved Figma handoff.
 *
 * Context-specific reds and near-identical grays deliberately remain separate.
 * This palette makes no claim about undefined dark, error, or warning states.
 * Source IDs and full RGBA precision are recorded in docs/design/figma-theme.json.
 */
object CenaColors {
    /** Figma VariableID:32:579: color/background/screen. */
    val screen = Color(1f, 1f, 1f, 1f)

    /** Figma VariableID:32:580: color/text/input. */
    val inputText = Color(0.11999999731779099f, 0.12999999523162842f, 0.17000000178813934f, 1f)

    /** Figma VariableID:32:581: color/border/auth. */
    val authBorder = Color(0.8859999775886536f, 0.8980000019073486f, 0.921999990940094f, 1f)

    /** Figma VariableID:32:582: color/text/management-member. */
    val managementMemberText = Color(0.06666667014360428f, 0.0941176488995552f, 0.15294118225574493f, 1f)

    /** Figma VariableID:32:583: color/navigation/home-active. */
    val homeActive = Color(1f, 0.09803921729326248f, 0.09803921729326248f, 1f)

    /** Figma VariableID:32:584: color/navigation/schedule-active. */
    val scheduleActive = Color(0.8980392217636108f, 0.09803921729326248f, 0.03921568766236305f, 1f)

    /** Figma VariableID:32:585: color/navigation/team-active. */
    val teamActive = Color(0.8980392217636108f, 0.2235294133424759f, 0.2078431397676468f, 1f)

    /** Figma VariableID:32:586: color/navigation/events-active. */
    val eventsActive = Color(0.9098039269447327f, 0.09803921729326248f, 0.1725490242242813f, 1f)

    /** Figma VariableID:32:587: color/navigation/settings-active. */
    val settingsActive = Color(1f, 0f, 0f, 1f)

    /** Figma VariableID:22:345: rgb/0p000000_0p000000_0p000000. */
    val text = Color(0f, 0f, 0f, 1f)

    /** Figma VariableID:27:113: rgb/0p050980_0p050980_0p050980. */
    val rosterText = Color(0.05098039284348488f, 0.05098039284348488f, 0.05098039284348488f, 1f)

    /** Figma VariableID:27:64: rgb/0p090196_0p090196_0p090196. */
    val homeText = Color(0.09019608050584793f, 0.09019608050584793f, 0.09019608050584793f, 1f)

    /** Figma VariableID:22:35: rgb/0p419608_0p447059_0p501961. */
    val secondaryText = Color(0.41960784792900085f, 0.4470588266849518f, 0.501960813999176f, 1f)

    /** Figma VariableID:22:43: rgb/0p611765_0p639216_0p686275. */
    val mutedText = Color(0.6117647290229797f, 0.6392157077789307f, 0.686274528503418f, 1f)

    /** Figma VariableID:22:55: rgb/0p290196_0p290196_0p290196. */
    val assignmentMemberText = Color(0.29019609093666077f, 0.29019609093666077f, 0.29019609093666077f, 1f)

    /** Figma VariableID:22:66: rgb/0p125490_0p129412_0p168627. */
    val roleText = Color(0.125490203499794f, 0.12941177189350128f, 0.16862745583057404f, 1f)

    /** Figma VariableID:27:327: rgb/0p320000_0p320000_0p320000. */
    val roleCountText = Color(0.3199999928474426f, 0.3199999928474426f, 0.3199999928474426f, 1f)

    /** Figma VariableID:27:319: rgb/0p247059_0p247059_0p247059. */
    val notificationDescription = Color(0.24705882370471954f, 0.24705882370471954f, 0.24705882370471954f, 1f)

    /** Figma VariableID:22:32: rgb/0p886275_0p898039_0p921569. */
    val divider = Color(0.886274516582489f, 0.8980392217636108f, 0.9215686321258545f, 1f)

    /** Figma VariableID:27:101: rgb/0p784314_0p784314_0p784314. */
    val scheduleBorder = Color(0.7843137383460999f, 0.7843137383460999f, 0.7843137383460999f, 1f)

    /** Figma VariableID:27:263: rgb/0p086275_0p639216_0p290196. */
    val published = Color(0.08627451211214066f, 0.6392157077789307f, 0.29019609093666077f, 1f)

    /** Figma VariableID:27:322: rgb/0p086275_0p533333_0p278431. */
    val switchEnabled = Color(0.08627451211214066f, 0.5333333611488342f, 0.27843138575553894f, 1f)

    /** Figma VariableID:22:48: rgb/0p933333_0p000000_0p098039. */
    val eventMonth = Color(0.9333333373069763f, 0f, 0.09803921729326248f, 1f)

    /** Available assignment indicator; distinct from publication and confirmation. */
    val availabilityAvailable = Color(0xFF169B48)

    /** Unavailable assignment indicator; not a validation error color. */
    val availabilityUnavailable = Color(0xFFE32636)

    /** Vertical source paint with its original intermediate stop at 65%. */
    val authPrimary: Brush = Brush.verticalGradient(
        0f to Color(1f, 0f, 0.062745101749897f),
        0.6499999761581421f to Color(0.8980392217636108f, 0f, 0f),
        1f to Color(1f, 0.019607843831181526f, 0f),
    )
}

