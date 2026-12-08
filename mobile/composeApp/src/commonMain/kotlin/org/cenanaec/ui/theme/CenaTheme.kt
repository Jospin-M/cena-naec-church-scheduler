package org.cenanaec.ui.theme

import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.RippleDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val LocalCenaTypography = staticCompositionLocalOf<CenaTypography> {
    error("CenaTypography requires a CenaTheme ancestor")
}

@OptIn(ExperimentalMaterial3Api::class)
private val cenaRippleConfiguration = RippleConfiguration(
    rippleAlpha = RippleAlpha(
        pressedAlpha = 0f,
        focusedAlpha = RippleDefaults.RippleAlpha.focusedAlpha,
        draggedAlpha = RippleDefaults.RippleAlpha.draggedAlpha,
        hoveredAlpha = RippleDefaults.RippleAlpha.hoveredAlpha,
    ),
)

/**
 * Shared access to the approved light theme and its context-specific extensions.
 *
 * Colors/measurements are immutable singletons. Typography is composition-scoped
 * because bundled fonts are loaded by Compose resources. No system dark mode or
 * dynamic color substitution is applied to the source design.
 */
object CenaTheme {
    val colors: CenaColors = CenaColors
    val spacing: CenaSpacing = CenaSpacing
    val dimensions: CenaDimensions = CenaDimensions
    val shapes: CenaShapes = CenaShapes

    val typography: CenaTypography
        /**
         * Reads the nearest theme's bundled Inter catalog.
         *
         * @return Theme-local observed text styles.
         * @throws IllegalStateException when called outside [CenaTheme].
         */
        @Composable get() = LocalCenaTypography.current
}

/**
 * Applies shared source colors, Inter typography, and measured shapes to a UI subtree.
 *
 * Material slots are a compatibility mapping; screen-specific APIs should use
 * [CenaTheme] extensions for exact observed variants, including the auth gradient.
 * Material dialog and menu containers use the white screen surface.
 * Recomposition preserves fonts and does not create application state or platform services.
 * Presses have no background flash. Keyboard focus and hover feedback remain available.
 *
 * @param content UI rendered under this light theme and its composition-local typography.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun CenaTheme(content: @Composable () -> Unit) {
    val type = rememberCenaTypography()
    CompositionLocalProvider(
        LocalCenaTypography provides type,
        LocalRippleConfiguration provides cenaRippleConfiguration,
    ) {
        MaterialTheme(
            colorScheme = lightColorScheme(
                primary = CenaColors.settingsActive,
                onPrimary = CenaColors.screen,
                background = CenaColors.screen,
                onBackground = CenaColors.text,
                surface = CenaColors.screen,
                surfaceContainerLowest = CenaColors.screen,
                surfaceContainerLow = CenaColors.screen,
                surfaceContainer = CenaColors.screen,
                surfaceContainerHigh = CenaColors.screen,
                surfaceContainerHighest = CenaColors.screen,
                onSurface = CenaColors.text,
                onSurfaceVariant = CenaColors.secondaryText,
                primaryContainer = CenaColors.divider,
                onPrimaryContainer = CenaColors.inputText,
                secondaryContainer = CenaColors.divider,
                onSecondaryContainer = CenaColors.inputText,
                outline = CenaColors.authBorder,
                outlineVariant = CenaColors.divider,
                surfaceTint = Color.Transparent,
            ),
            typography = materialTypography(type),
            shapes = Shapes(
                extraSmall = CenaShapes.r2,
                small = CenaShapes.authField,
                medium = CenaShapes.r8,
                large = CenaShapes.r11,
                extraLarge = CenaShapes.r14,
            ),
            content = content,
        )
    }
}

/**
 * Adapts measured styles to Material's finite slots without discarding the full catalog.
 *
 * The design does not define a universal Material hierarchy. These compatibility
 * choices use observed sizes; actual screens use named styles where they differ.
 * Explicitly fills every slot to prevent default Roboto metrics leaking into shared UI.
 *
 * @param type Bundled Inter source catalog for this composition.
 * @return Material typography containing only styles measured in the Figma source.
 */
private fun materialTypography(type: CenaTypography): Typography = Typography(
    displayLarge = type.largeDate,
    displayMedium = type.largeDate,
    displaySmall = type.eventHeading,
    headlineLarge = type.eventHeading,
    headlineMedium = type.homeGreeting,
    headlineSmall = type.authHeading,
    titleLarge = type.screenHeader,
    titleMedium = type.semiBold16,
    titleSmall = type.semiBold15,
    bodyLarge = type.regular15,
    bodyMedium = type.regular14,
    bodySmall = type.regular13,
    labelLarge = type.authButton,
    labelMedium = type.semiBold12,
    labelSmall = type.regular11,
)
