package org.cenanaec.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu49_language_check
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

/**
 * Presents the two supported app-language choices in the Settings preference layout.
 * The caller owns the saved selection and updates this screen with the selected language.
 *
 * @param language The stored language code (`en` or `fr`); unknown values display English.
 * @param onLanguageChange Receives the new language code when a different option is selected.
 * @param onBack Returns to the Settings screen.
 */
@Composable
fun CenaLanguageSettings(language: String, onLanguageChange: (String) -> Unit, onBack: () -> Unit) {
    val isFrench = language == "fr"
    Column(Modifier.fillMaxSize().background(CenaTheme.colors.screen).windowInsetsPadding(WindowInsets.safeDrawing)) {
        CenaSettingsHeader("Language", onBack)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = CenaTheme.spacing.s22),
        ) {
            Text(
                "App Language",
                Modifier.padding(top = CenaTheme.spacing.s16, bottom = CenaTheme.spacing.s8),
                color = Color(0xFF202020),
                style = CenaTheme.typography.semiBold15,
            )
            Column(
                Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s12),
            ) {
                LanguageOption("English", selected = !isFrench) { onLanguageChange("en") }
                LanguageOption("Français", selected = isFrench) { onLanguageChange("fr") }
            }
            Text(
                "Your selection is saved on this device. App translation is unavailable in this build.",
                Modifier.padding(top = CenaTheme.spacing.s28, bottom = CenaTheme.spacing.s16),
                color = CenaTheme.colors.notificationDescription,
                style = CenaTheme.typography.regular14Line22,
            )
        }
    }
}

/**
 * Draws a selectable language row and exposes its current selection to accessibility services.
 *
 * @param label Language name in its own language.
 * @param selected Whether this is the active preference.
 * @param onSelect Saves the option when selected from an inactive state.
 */
@Composable
private fun LanguageOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    val shape = CenaTheme.shapes.r5
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(shape)
            .border(1.dp, Color(0xFFECEDEF), shape)
            .selectable(selected = selected, role = Role.RadioButton) { if (!selected) onSelect() }
            .padding(horizontal = CenaTheme.spacing.s16, vertical = CenaTheme.spacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = CenaTheme.colors.text, style = CenaTheme.typography.semiBold16)
        if (selected) {
            Box(
                Modifier.size(20.dp).background(CenaTheme.colors.settingsActive, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(painterResource(Res.drawable.chu49_language_check), null, Modifier.size(14.dp, 11.dp))
            }
        }
    }
}
