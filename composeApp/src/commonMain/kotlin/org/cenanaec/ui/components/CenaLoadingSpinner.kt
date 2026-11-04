package org.cenanaec.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.layout.cenaReadStatus
import org.cenanaec.ui.theme.CenaTheme

/**
 * Draws a rotating, fading ring with a transparent center and surround. Animation ends when removed.
 * @param modifier Layout and an optional screen-specific accessibility label.
 */
@Composable
fun CenaLoadingSpinner(modifier: Modifier = Modifier) {
    val ink = CenaTheme.colors.homeText
    val rotation = rememberInfiniteTransition(label = "Read spinner").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing)),
        label = "Ring rotation",
    )
    Canvas(modifier.size(32.dp).cenaReadStatus(loading = true)) {
        val stroke = 2.5.dp.toPx().coerceAtMost(size.minDimension)
        val diameter = size.minDimension - stroke
        if (diameter > 0f) {
            rotate(rotation.value) {
                drawArc(
                    brush = Brush.sweepGradient(0f to ink.copy(alpha = 0.12f), 0.94f to ink, 1f to ink),
                    startAngle = 3f,
                    sweepAngle = 338f,
                    useCenter = false,
                    topLeft = center - Offset(diameter / 2, diameter / 2),
                    size = Size(diameter, diameter),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
    }
}
