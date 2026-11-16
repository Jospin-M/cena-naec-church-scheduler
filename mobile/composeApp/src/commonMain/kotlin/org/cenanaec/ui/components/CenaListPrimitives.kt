package org.cenanaec.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** Additional observed colors used by cards/rows, kept separate from global semantic roles. */
internal object CenaListColors {
    val card = Color(0xFF222222)
    val cardLocation = Color(0xFFC3C3C3)
    val scheduleDetail = Color(0xFF555555)
    val scheduleWeekday = Color(0xFF888888)
    val managementRole = Color(0xFF374151)
    val settingsLabel = Color(0xFF1A1A2E)
}

/**
 * Renders local source artwork at a caller-specified logical size.
 *
 * @param resource Local lossless PNG exported from the source node at 3x resolution.
 * @param width Source logical width, independent of PNG pixel density.
 * @param height Source logical height; defaults to width for square artwork.
 * @param description Optional localized accessibility name; null marks decorative artwork.
 * @param tint Optional color for monochrome artwork.
 */
@Composable
internal fun CenaSourceArtwork(
    resource: DrawableResource, width: Dp, height: Dp = width, description: String? = null, tint: Color? = null,
) {
    Image(painterResource(resource), description, Modifier.size(width, height), colorFilter = tint?.let { ColorFilter.tint(it) })
}

/**
 * Adds optional caller-owned activation without making a read-only row look interactive to accessibility.
 *
 * @param onClick Null leaves the receiver unchanged; otherwise adds standard Compose click/focus/ripple behavior.
 * @param label Localized action label, supplied by the screen for context-specific announcements.
 * @return Modifier that never invokes callbacks during composition and starts no asynchronous work.
 */
internal fun Modifier.cenaRowClick(onClick: (() -> Unit)?, label: String?): Modifier =
    if (onClick == null) this else clickable(role = Role.Button, onClickLabel = label, onClick = onClick)

/** Observed separator contexts; similar source grays remain deliberately distinct. */
enum class CenaListDividerStyle { Home, Schedule, Events, Roles }

/**
 * Renders a source one-dp list separator independently of row heights and actions.
 *
 * @param modifier Width/inset configuration; source lists generally use full-width or their content gutter.
 * @param style Source context: Home #EEE, Schedule #EBEBEB, Events #F3F4F6, or Roles' theme divider.
 */
@Composable
fun CenaListDivider(modifier: Modifier = Modifier, style: CenaListDividerStyle = CenaListDividerStyle.Roles) {
    val color = when (style) {
        CenaListDividerStyle.Home -> Color(0xFFEEEEEE)
        CenaListDividerStyle.Schedule -> Color(0xFFEBEBEB)
        CenaListDividerStyle.Events -> Color(0xFFF3F4F6)
        CenaListDividerStyle.Roles -> CenaTheme.colors.divider
    }
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}
