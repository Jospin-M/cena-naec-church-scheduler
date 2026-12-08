package org.cenanaec.ui.layout

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu30_back_detail
import org.cenanaec.ui.resources.chu30_back_preferences
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

/** Source back-bar variants: Event Details (52dp), Account (48dp), and Language (56dp). */
enum class CenaBackBarStyle { EventDetails, Account, Preferences }

/** A localized bar control with caller-owned activation and availability. */
data class CenaBarAction(val label: String, val onClick: () -> Unit, val enabled: Boolean = true)

/**
 * Renders a source back bar with original chevron artwork and a touch target at least 48dp tall.
 * Use no title for Event Details, where the title lives in the body. Account and preference
 * titles stay centered even with a leading control. The bar grows for larger text.
 *
 * @param back Localized back action; its label is announced for the icon.
 * @param style Selects source height, title color and chevron artwork.
 * @param modifier Outer bar layout and semantics.
 * @param title Optional localized heading.
 * @param trailingAction Optional screen-owned action, such as the guarded Edit action.
 */
@Composable
fun CenaBackAppBar(
    back: CenaBarAction,
    style: CenaBackBarStyle,
    modifier: Modifier = Modifier,
    title: String? = null,
    trailingAction: CenaBarAction? = null,
) {
    val preferences = style == CenaBackBarStyle.Preferences
    val height = when (style) {
        CenaBackBarStyle.EventDetails -> 52.dp
        CenaBackBarStyle.Account -> 48.dp
        CenaBackBarStyle.Preferences -> 56.dp
    }
    BarRow(
        modifier.heightIn(min = height),
        title,
        if (preferences) Color.Black else CenaTheme.colors.inputText,
        leading = {
            Box(
                Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable(enabled = back.enabled, role = Role.Button, onClick = back.onClick),
                contentAlignment = Alignment.CenterStart,
            ) {
                Image(
                    painterResource(if (preferences) Res.drawable.chu30_back_preferences else Res.drawable.chu30_back_detail),
                    back.label,
                    Modifier.size(10.dp, if (preferences) 17.dp else 18.dp),
                )
            }
        },
        trailing = {
            if (trailingAction != null) BarTextAction(trailingAction, Color(0xFFE8272A), trailing = true)
        },
    )
}

/**
 * Renders the event editor's 52dp bar and 1dp divider with centered title and Cancel/Save slots.
 * It invokes caller callbacks only; validation, saving and navigation remain screen-owned.
 * @param title Localized editor heading.
 * @param cancel Leading cancel control.
 * @param save Trailing save control; disabled controls do not activate.
 * @param modifier Outer bar layout and semantics, including divider.
 */
@Composable
fun CenaEditorAppBar(title: String, cancel: CenaBarAction, save: CenaBarAction, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        BarRow(
            Modifier.heightIn(min = 52.dp), title, CenaTheme.colors.inputText,
            leading = { BarTextAction(cancel, CenaTheme.colors.eventsActive, trailing = false) },
            trailing = {
                BarTextAction(save, if (save.enabled) CenaTheme.colors.eventsActive else CenaTheme.colors.text, trailing = true)
            },
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(CenaTheme.colors.divider))
    }
}

/**
 * Reserves a compact action row beneath the leader's Schedule tabs.
 * @param modifier Outer bar layout and semantics.
 * @param action Existing screen action; role-aware callers may leave the slot empty.
 */
@Composable
fun CenaEventsAppBar(modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Box(
        modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = CenaTheme.spacing.s16, vertical = CenaTheme.spacing.s6),
        contentAlignment = Alignment.CenterEnd,
    ) { action() }
}

/**
 * Arranges controls at source edges with balanced columns around a centered heading.
 * @param modifier Bar constraints including its source minimum height.
 * @param title Heading, or null to leave the center empty.
 * @param titleColor Source heading color.
 * @param leading Start-side control.
 * @param trailing End-side control.
 */
@Composable
private fun BarRow(
    modifier: Modifier,
    title: String?,
    titleColor: Color,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    Row(modifier.fillMaxWidth().padding(horizontal = CenaTheme.spacing.s16), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { leading() }
        if (title == null) {
            Spacer(Modifier.weight(2f))
        } else {
            Text(
                title, Modifier.weight(2f).semantics { heading() },
                color = titleColor, style = CenaTheme.typography.screenHeader, textAlign = TextAlign.Center,
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { trailing() }
    }
}

/**
 * Draws a wrapping localized text action with an accessible button target and disabled semantics.
 * @param action Label, activation callback and enabled flag.
 * @param color Source action color.
 * @param trailing Whether to align text at the end and use semibold emphasis.
 */
@Composable
private fun BarTextAction(action: CenaBarAction, color: Color, trailing: Boolean) {
    Box(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(enabled = action.enabled, role = Role.Button, onClick = action.onClick),
        contentAlignment = if (trailing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Text(
            action.label,
            color = if (action.enabled) color else color.copy(alpha = 0.38f),
            style = if (trailing) CenaTheme.typography.semiBold16 else CenaTheme.typography.medium16,
            textAlign = if (trailing) TextAlign.End else TextAlign.Start,
        )
    }
}
