package org.cenanaec.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import org.cenanaec.ui.theme.CenaTheme

/**
 * Renders the main action with the source authentication gradient, radius and Inter label.
 *
 * Uses Material button semantics, focus, keyboard activation and press indication. Height is a
 * minimum so wrapped labels and larger fonts can grow. Width is content-driven; callers can use
 * fillMaxWidth. No work is launched or remembered: callers own asynchronous work and pass false
 * for enabled while an action is unavailable or running.
 *
 * @param label Localized action text, also exposed as the accessible button name.
 * @param onClick Invoked on enabled activation; callers own navigation, work and cancellation.
 * @param modifier Layout and semantics applied to the button.
 * @param enabled Whether activation is allowed; false removes the gradient and suppresses callbacks.
 * @param minHeight Minimum height specified by the screen, defaulting to the Sign In button height.
 */
@Composable
fun CenaPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = CenaTheme.dimensions.authButtonHeight,
) {
    CenaActionButton(label, onClick, modifier, enabled, ButtonVariant.Primary, minHeight)
}

/**
 * Renders an outlined neutral action for alternatives such as Cancel.
 *
 * Retains Material focus, press indication and disabled semantics. Label wrapping and font scaling
 * can increase height; no fixed width or single-line truncation is imposed. Styling of this generic
 * secondary action is an implementation default pending source design approval.
 *
 * @param label Localized action text and accessible name.
 * @param onClick Called on enabled activation; cancellation/discard behavior belongs to the caller.
 * @param modifier Layout and semantics applied to the button.
 * @param enabled Whether the action is available; disabled buttons never invoke onClick.
 */
@Composable
fun CenaSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    CenaActionButton(label, onClick, modifier, enabled, ButtonVariant.Secondary)
}

/**
 * Renders an outlined red action for destructive operations, with standard Material interaction.
 *
 * Callers must supply explicit text such as Delete event: color alone does not explain the action.
 * This component performs no deletion or confirmation itself. The generic destructive styling is
 * an implementation default, not an approved universal error role. Text may wrap and grow vertically.
 *
 * @param label Localized destructive action text and accessible name.
 * @param onClick Called on enabled activation; permissions, confirmation and mutation are caller-owned.
 * @param modifier Layout and semantics applied to the button.
 * @param enabled Whether activation is available; pass false while a mutation is running.
 */
@Composable
fun CenaDestructiveButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    CenaActionButton(label, onClick, modifier, enabled, ButtonVariant.Destructive)
}

/** Internal visual choices; all variants share activation and layout behavior. */
private enum class ButtonVariant { Primary, Secondary, Destructive }

/**
 * Applies source geometry and shared accessible interaction to one action variant.
 *
 * The gradient sits behind a transparent Material surface so its ripple remains visible. Disabled
 * colors use Material's standard 12% container / 38% content treatment with the Cena text color;
 * these are explicit implementation defaults, not newly approved Figma tokens.
 *
 * @param label Visible, wrapping label inherited by accessibility semantics.
 * @param onClick Enabled activation callback, never invoked during composition.
 * @param modifier Caller layout and semantics.
 * @param enabled Controls both interaction and disabled appearance.
 * @param variant Selects gradient primary, neutral secondary or red destructive appearance.
 * @param minHeight Minimum supported height, with room for larger font sizes.
 */
@Composable
private fun CenaActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    variant: ButtonVariant,
    minHeight: Dp = CenaTheme.dimensions.authButtonHeight,
) {
    val primary = variant == ButtonVariant.Primary
    val shape = CenaTheme.shapes.authButton
    val contentColor = when (variant) {
        ButtonVariant.Primary -> CenaTheme.colors.screen
        ButtonVariant.Secondary -> CenaTheme.colors.inputText
        ButtonVariant.Destructive -> CenaTheme.colors.settingsActive
    }
    val disabledContent = CenaTheme.colors.text.copy(alpha = 0.38f)
    val background = modifier.heightIn(min = minHeight).clip(shape)
    val paintedModifier = if (primary && enabled) {
        background.background(CenaTheme.colors.authPrimary)
    } else {
        background
    }
    Button(
        onClick = onClick,
        modifier = paintedModifier,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = contentColor,
            disabledContainerColor = if (primary) CenaTheme.colors.text.copy(alpha = 0.12f) else Color.Transparent,
            disabledContentColor = disabledContent,
        ),
        elevation = null,
        border = if (primary) null else BorderStroke(
            CenaTheme.dimensions.authBorderWidth,
            if (!enabled) disabledContent else if (variant == ButtonVariant.Destructive) {
                CenaTheme.colors.settingsActive
            } else CenaTheme.colors.authBorder,
        ),
        contentPadding = PaddingValues(
            horizontal = CenaTheme.spacing.s24,
            vertical = CenaTheme.spacing.s12,
        ),
    ) {
        Text(label, style = CenaTheme.typography.authButton, textAlign = TextAlign.Center)
    }
}
