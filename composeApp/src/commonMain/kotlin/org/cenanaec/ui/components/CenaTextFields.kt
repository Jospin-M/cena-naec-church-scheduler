package org.cenanaec.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import org.cenanaec.ui.theme.CenaTheme

/**
 * Renders a labeled text input with optional icons, helper text and caller-provided validation.
 *
 * Values are hoisted: update value promptly from onValueChange to preserve editing/IME behavior.
 * This component neither validates nor trims input, starts work, or steals focus on composition.
 * KeyboardActions.Default retains Compose Next/Done behavior; callers can override it for a form.
 * Source auth height is a minimum; multiline content and scaled labels/supporting text can grow.
 * Focus/error/disabled treatments are documented implementation defaults pending design approval.
 *
 * @param value Current editable text, never saved or logged by the component.
 * @param onValueChange Receives edits; callers own validation, persistence and asynchronous work.
 * @param label Persistent localized caption, also the accessible input name.
 * @param modifier Layout, focus-request and focus-order modifiers for the field subtree.
 * @param placeholder Optional localized hint shown only when value is empty; it never replaces label.
 * @param helperText Optional guidance shown when there is no nonblank errorText.
 * @param errorText Nonblank validation message; takes precedence over helperText and sets error semantics.
 * @param enabled False blocks editing and focus; programmatic value updates still render.
 * @param readOnly True allows focus/selection but suppresses user edits.
 * @param singleLine True scrolls long input horizontally; false allows wrapping and line breaks.
 * @param keyboardOptions Input type and IME action requested from the platform keyboard.
 * @param keyboardActions IME callbacks; callers own submission, focus movement and keyboard dismissal.
 * @param leadingIcon Optional decorative content; callers should omit redundant accessibility labels.
 * @param trailingIcon Optional content; callers must disable interactive controls when enabled is false.
 */
@Composable
fun CenaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    helperText: String? = null,
    errorText: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    CenaField(
        value, onValueChange, label, modifier, placeholder, helperText, errorText,
        enabled, readOnly, singleLine, keyboardOptions, keyboardActions,
        VisualTransformation.None, leadingIcon, trailingIcon,
    )
}

/**
 * Renders a single-line password input with a localized, accessible reveal/hide control.
 *
 * Password text and visibility are both hoisted; initialize passwordVisible to false in each form
 * and reset it when leaving the form. The component never stores a password or visibility state.
 * Masking is visual presentation, not encryption or a secure-storage facility. Password keyboard
 * type and disabled autocorrection remain configured even when text is revealed. Toggling visibility
 * leaves the value unchanged. Disabled fields also disable the toggle; read-only fields allow reveal.
 *
 * @param value Current password, not persisted or logged by this component.
 * @param onValueChange Receives unmodified user edits; callers own password validation and lifecycle.
 * @param label Localized persistent caption and accessible input name.
 * @param passwordVisible Whether to show clear text rather than password masking.
 * @param onPasswordVisibilityChange Receives the requested visibility; caller must update its state.
 * @param showPasswordLabel Localized accessible action name for revealing a hidden password.
 * @param hidePasswordLabel Localized accessible action name for masking a revealed password.
 * @param modifier Layout and focus modifiers for the field subtree.
 * @param placeholder Optional hint for an empty value.
 * @param helperText Guidance shown in the absence of a nonblank error.
 * @param errorText Caller-provided validation message; no password rules are imposed here.
 * @param enabled False suppresses editing, focus and visibility activation.
 * @param readOnly True suppresses edits while preserving selection and visibility activation.
 * @param keyboardOptions IME configuration; password type and autocorrection settings are enforced.
 * @param keyboardActions IME callbacks, with Compose defaults unless overridden by the caller.
 * @param leadingIcon Optional decorative icon supplied by the caller.
 */
@Composable
fun CenaPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    passwordVisible: Boolean,
    onPasswordVisibilityChange: (Boolean) -> Unit,
    showPasswordLabel: String,
    hidePasswordLabel: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    helperText: String? = null,
    errorText: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    CenaField(
        value, onValueChange, label, modifier, placeholder, helperText, errorText,
        enabled, readOnly, true,
        keyboardOptions.copy(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        keyboardActions,
        if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        leadingIcon,
        trailingIcon = {
            IconButton(
                onClick = { onPasswordVisibilityChange(!passwordVisible) },
                enabled = enabled,
                modifier = Modifier.semantics {
                    contentDescription = if (passwordVisible) hidePasswordLabel else showPasswordLabel
                },
            ) {
                PasswordVisibilityIcon(passwordVisible)
            }
        },
    )
}

/**
 * Composes the common caption, editable surface and supporting-message behavior for both fields.
 *
 * Error state wins over focus styling and helper text. Disabled state wins over border colors.
 * BasicTextField owns selection, cursor, focus and platform editing; the decoration invokes its
 * inner field exactly once. No effects request focus or issue callbacks during composition.
 *
 * @param value Hoisted input text.
 * @param onValueChange Unmodified edit callback.
 * @param label Visible caption and input semantics name.
 * @param modifier Caller layout and focus modifiers on the containing subtree.
 * @param placeholder Hint rendered only for empty input.
 * @param helperText Guidance when errorText is absent or blank.
 * @param errorText Validation message associated with the editable semantics node.
 * @param enabled Controls native editing/focus and disabled appearance.
 * @param readOnly Preserves selection while preventing edits.
 * @param singleLine Selects horizontal scrolling versus multiline editing.
 * @param keyboardOptions Platform input and IME configuration.
 * @param keyboardActions Form-owned IME behavior.
 * @param transformation Visual masking; the underlying value remains caller-owned.
 * @param leadingIcon Optional leading decoration.
 * @param trailingIcon Optional trailing decoration or control.
 */
@Composable
private fun CenaField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier,
    placeholder: String?,
    helperText: String?,
    errorText: String?,
    enabled: Boolean,
    readOnly: Boolean,
    singleLine: Boolean,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    transformation: VisualTransformation,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val message = errorText?.takeIf { it.isNotBlank() }
    val errorColor = MaterialTheme.colorScheme.error
    val textColor = if (enabled) CenaTheme.colors.inputText else CenaTheme.colors.inputText.copy(alpha = 0.38f)
    val borderColor = when {
        !enabled -> CenaTheme.colors.text.copy(alpha = 0.12f)
        message != null -> errorColor
        focused -> CenaTheme.colors.settingsActive
        else -> CenaTheme.colors.authBorder
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s6)) {
        Text(
            label,
            modifier = Modifier.clearAndSetSemantics { },
            color = textColor,
            style = CenaTheme.typography.semiBold13,
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            readOnly = readOnly,
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = transformation,
            interactionSource = interactionSource,
            textStyle = CenaTheme.typography.authInput.copy(color = textColor),
            cursorBrush = SolidColor(CenaTheme.colors.inputText),
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = label
                if (message != null) error(message)
            },
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier
                        .heightIn(min = if (leadingIcon != null || trailingIcon != null) {
                            CenaTheme.dimensions.authIconInputHeight
                        } else CenaTheme.dimensions.inputAuthHeight)
                        .background(CenaTheme.colors.screen, CenaTheme.shapes.authField)
                        .border(
                            if (focused && enabled) CenaTheme.dimensions.authBorderWidth * 2 else CenaTheme.dimensions.authBorderWidth,
                            borderColor,
                            CenaTheme.shapes.authField,
                        )
                        .padding(horizontal = CenaTheme.spacing.s12),
                    horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s8),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompositionLocalProvider(LocalContentColor provides textColor) {
                        leadingIcon?.invoke()
                        Box(Modifier.weight(1f).padding(vertical = CenaTheme.spacing.s8)) {
                            if (value.isEmpty() && placeholder != null) {
                                Text(
                                    placeholder,
                                    modifier = Modifier.clearAndSetSemantics { },
                                    color = CenaTheme.colors.secondaryText,
                                    style = CenaTheme.typography.authInput,
                                )
                            }
                            innerTextField()
                        }
                        trailingIcon?.invoke()
                    }
                }
            },
        )
        val supportingText = message ?: helperText
        if (supportingText != null) {
            Text(
                supportingText,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = if (message != null) errorColor else CenaTheme.colors.secondaryText,
                style = CenaTheme.typography.regular12,
            )
        }
    }
}

/**
 * Draws a small eye using common Compose graphics, without an Android-only drawable dependency.
 *
 * Accessibility belongs to the containing IconButton. The eye is crossed while text is masked;
 * its drawing has no separate focus/semantics target and uses the inherited enabled content color.
 * This reveal-state drawing is an implementation default pending visual design approval.
 *
 * @param visible Whether password text is currently revealed.
 */
@Composable
private fun PasswordVisibilityIcon(visible: Boolean) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(CenaTheme.dimensions.passwordEyeSize)) {
        val eye = Path().apply {
            moveTo(0f, size.height / 2)
            quadraticTo(size.width / 2, 0f, size.width, size.height / 2)
            quadraticTo(size.width / 2, size.height, 0f, size.height / 2)
            close()
        }
        drawPath(eye, color, style = Stroke(width = size.width / 14))
        drawCircle(color, radius = size.width / 8, center = center)
        if (!visible) {
            drawLine(
                color,
                start = Offset(size.width / 10, size.height / 10),
                end = Offset(size.width * 0.9f, size.height * 0.9f),
                strokeWidth = size.width / 14,
            )
        }
    }
}
