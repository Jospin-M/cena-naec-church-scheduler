package org.cenanaec.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.layout.CenaBackAppBar
import org.cenanaec.ui.layout.CenaBackBarStyle
import org.cenanaec.ui.layout.CenaBarAction

/**
 * Shows the source Settings detail header and delegates back navigation to its caller.
 * @param title Centered screen heading.
 * @param onBack Called when the user activates the back control.
 * @param height Source header height identifying the Account, Support or preference variant.
 */
@Composable
internal fun CenaSettingsHeader(title: String, onBack: () -> Unit, height: Dp = 56.dp) {
    val style = when (height) {
        48.dp -> CenaBackBarStyle.Account
        52.dp -> CenaBackBarStyle.EventDetails
        else -> CenaBackBarStyle.Preferences
    }
    CenaBackAppBar(CenaBarAction("Back", onBack), style, title = title)
}
