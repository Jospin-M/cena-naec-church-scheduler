package org.cenanaec.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu27_settings_chevron
import org.cenanaec.ui.theme.CenaTheme

/**
 * Renders the source Settings navigation row with caller-supplied 26dp icon artwork.
 *
 * The row exposes one button action and does not decide which roles may see it. Callers must hide
 * leader-only entries such as Manage Team and supply the corresponding original icon painter.
 * The 56dp baseline may grow for wrapping and larger text; no network or navigation state is created.
 *
 * @param label Localized entry text, also its accessible name.
 * @param icon Already-loaded source icon painter; drawn without tint inside its original 26dp slot.
 * @param onClick Screen-owned navigation callback.
 * @param modifier Row layout; source width is 393dp.
 * @param actionLabel Optional localized contextual accessibility action description.
 * @param value Optional preference value shown immediately before the disclosure chevron.
 */
@Composable
fun CenaSettingsNavigationRow(label: String, icon: Painter, onClick: () -> Unit,
    modifier: Modifier = Modifier, actionLabel: String? = null, value: String? = null) {
    Row(modifier.cenaRowClick(onClick, actionLabel).heightIn(min = CenaTheme.dimensions.rowSettingsHeight)
        .padding(horizontal = CenaTheme.spacing.s20, vertical = CenaTheme.spacing.s12), horizontalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s14),
        verticalAlignment = Alignment.CenterVertically) {
        Image(icon, null, Modifier.size(26.dp))
        Text(label, Modifier.weight(1f), color = CenaListColors.settingsLabel, style = CenaTheme.typography.medium16)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (value != null) {
                Text(value, color = Color(0xFF9CA3AF), style = CenaTheme.typography.regular15)
            }
            CenaSourceArtwork(Res.drawable.chu27_settings_chevron, 16.dp)
        }
    }
}

/**
 * Presents the source notification title/description row with a caller-owned trailing control.
 *
 * The source specifies only the enabled switch artwork. This presentational row reserves its 38x22dp
 * slot without inventing an off appearance, permission prompt or persistence. The screen owns control
 * state, semantics, callbacks and any expanded interaction target. Text wraps and the 64dp baseline grows.
 *
 * @param title Localized preference name.
 * @param description Localized explanatory text, using the source 11sp/17sp line-height style.
 * @param modifier Row constraints; source width is 393dp.
 * @param control Caller-owned source-matched control, including its accessible name and checked state.
 */
@Composable
fun CenaNotificationPreferenceRow(title: String, description: String, modifier: Modifier = Modifier,
    control: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = CenaTheme.dimensions.rowNotificationHeight).padding(horizontal = CenaTheme.spacing.s20, vertical = CenaTheme.spacing.s12),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f, fill = false).widthIn(max = 280.dp + CenaTheme.spacing.s14).padding(end = CenaTheme.spacing.s14),
            verticalArrangement = Arrangement.spacedBy(CenaTheme.spacing.s3)) {
            Text(title, color = CenaTheme.colors.text, style = CenaTheme.typography.semiBold15)
            Text(description, color = CenaTheme.colors.notificationDescription, style = CenaTheme.typography.regular11Line17)
        }
        Box(Modifier.size(38.dp, 22.dp), contentAlignment = Alignment.Center) { control() }
    }
}
