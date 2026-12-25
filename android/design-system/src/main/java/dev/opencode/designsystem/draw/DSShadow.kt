package dev.opencode.designsystem.draw

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.theme.DSTheme

/**
 * Draws [elevation]'s shadow behind a [shape] in the theme's `shadow` colour. It draws outside the bounds, so a
 * clipping parent needs padding around the control.
 *
 * [sunk] is how far a sinking control has moved onto its shadow, 0 to 1; at 1 no shadow is drawn.
 */
@Composable
internal fun Modifier.dsShadow(
    elevation: DSElevation,
    shape: Shape,
    sunk: () -> Float = { 0f },
): Modifier {
    if (elevation.isNone) return this
    val color = DSTheme.colors.shadow
    val shadows = LocalGraphicsContext.current.shadowContext
    return drawWithCache {
        val hard = elevation.blur == 0.dp
        val outline = shape.createOutline(size, layoutDirection, this)
        val copy = Path().apply { addOutline(outline) }
        val soft = if (hard) null else shadows.createDropShadowPainter(shape, Shadow(radius = elevation.blur, color = color))
        onDrawBehind {
            val left = 1f - sunk()
            if (left <= 0f) return@onDrawBehind
            translate(elevation.x.toPx() * left, elevation.y.toPx() * left) {
                if (soft == null) {
                    drawPath(copy, color, alpha = elevation.opacity)
                } else {
                    with(soft) { draw(size, alpha = elevation.opacity * left) }
                }
            }
        }
    }
}
