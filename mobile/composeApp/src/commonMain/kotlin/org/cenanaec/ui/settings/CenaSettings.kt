package org.cenanaec.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.components.CenaSettingsNavigationRow
import org.cenanaec.ui.layout.CenaScreen
import org.cenanaec.ui.navigation.CenaSettingsDestination
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu27_settings_account
import org.cenanaec.ui.resources.chu46_settings_manage_team
import org.cenanaec.ui.resources.chu47_settings_bell
import org.cenanaec.ui.resources.chu47_settings_calendar
import org.cenanaec.ui.resources.chu47_settings_globe
import org.cenanaec.ui.resources.chu47_settings_mail
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Displays the member or leader Settings list above the host's bottom navigation bar.
 * @param language Display name of the current language preference.
 * @param onOpen Opens the requested Settings destination from this root.
 * @param onManageTeam Opens leader management, or null to omit that row for members.
 * @param onSignOut Invokes the host's sign-out action.
 */
@Composable
internal fun CenaSettings(
    language: String,
    onOpen: (CenaSettingsDestination) -> Unit,
    onManageTeam: (() -> Unit)?,
    onSignOut: () -> Unit,
) {
    CenaScreen(footer = {
        val shape = RoundedCornerShape(2.dp)
        Box(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 67.dp)
                .heightIn(min = 52.dp).clip(shape).border(1.dp, Color(0xFFFFB6BD), shape)
                .clickable(role = Role.Button, onClick = onSignOut),
            contentAlignment = Alignment.Center,
        ) {
            Text("Sign Out", color = CenaTheme.colors.settingsActive, style = CenaTheme.typography.semiBold16)
        }
    }) {
        SettingsRow("Account Settings", Res.drawable.chu27_settings_account, { onOpen(CenaSettingsDestination.Account) })
        if (onManageTeam != null) SettingsRow("Manage Team", Res.drawable.chu46_settings_manage_team, onManageTeam)
        SettingsRow("Connected Calendars", Res.drawable.chu47_settings_calendar, { onOpen(CenaSettingsDestination.Calendars) })
        SettingsRow("Notifications", Res.drawable.chu47_settings_bell, { onOpen(CenaSettingsDestination.Notifications) })
        SettingsRow("Language", Res.drawable.chu47_settings_globe, { onOpen(CenaSettingsDestination.Language) }, language)
        SettingsRow("Contact Support", Res.drawable.chu47_settings_mail, { onOpen(CenaSettingsDestination.Support) })
    }
}

/**
 * Draws an original Settings icon and row, followed by its full-width source divider.
 * @param label Accessible navigation label.
 * @param icon Original artwork for the leading icon slot.
 * @param onClick Called only when the user activates the row.
 * @param value Optional preference summary shown before the chevron.
 */
@Composable
private fun SettingsRow(label: String, icon: DrawableResource, onClick: () -> Unit, value: String? = null) {
    CenaSettingsNavigationRow(label, painterResource(icon), onClick, Modifier.fillMaxWidth(), value = value)
    HorizontalDivider(color = Color(0xFFECEDEF))
}
