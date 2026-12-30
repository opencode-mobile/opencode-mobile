package dev.opencode.designsystem.components.primitives

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.min
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSSkeletonShape { line, block, circle }

/**
 * A placeholder shown while content loads. A line and a block take their parent's width. Screen readers skip it: the
 * region that loads says so itself.
 */
@Composable
fun DSSkeleton(
    modifier: Modifier = Modifier,
    shape: DSSkeletonShape = DSSkeletonShape.line,
) {
    val style = DSTheme.component("skeleton")
    val radius = style.radius("radius")
    val corners =
        when (shape) {
            DSSkeletonShape.line -> dsShape(radius)
            // A pill step would turn a block into a lozenge.
            DSSkeletonShape.block -> dsShape(min(radius, DSTheme.shape.lg))
            DSSkeletonShape.circle -> dsShape(DSTheme.shape.full)
        }
    val sized =
        when (shape) {
            DSSkeletonShape.line -> Modifier.fillMaxWidth().height(DSTheme.space.lg)
            DSSkeletonShape.block -> Modifier.fillMaxWidth().height(DSTheme.size.row * BLOCK_ROWS)
            DSSkeletonShape.circle -> Modifier.size(DSTheme.size.controlLg)
        }
    // A thin wash of the text colour shows on every background.
    val wash = DSTheme.colors.text.let { it.copy(alpha = it.alpha * WASH) }
    val animation = style.option("animation")
    Spacer(
        modifier
            .clearAndSetSemantics {}
            .then(sized)
            .then(if (animation == "pulse") Modifier.pulse() else Modifier)
            .background(wash, corners)
            .then(if (animation == "shimmer") Modifier.shimmer(corners, wash) else Modifier),
    )
}

@Composable
private fun Modifier.pulse(): Modifier {
    val opacity = rememberPulse()
    return graphicsLayer { alpha = opacity.value }
}

/** A soft band that travels from start to end. */
@Composable
private fun Modifier.shimmer(
    shape: Shape,
    wash: Color,
): Modifier {
    val travel =
        rememberInfiniteTransition(label = "shimmer").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(DSTheme.motion.slow * CYCLE, easing = LinearEasing)),
            label = "shimmer",
        )
    val clear = wash.copy(alpha = 0f)
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val rtl = layoutDirection == LayoutDirection.Rtl
        onDrawBehind {
            // The gradient is three widths long, so the band starts and ends outside the shape.
            val progress = if (rtl) 1f - travel.value else travel.value
            val start = size.width * 2 * (progress - 1f)
            val band =
                Brush.horizontalGradient(
                    0.3f to clear,
                    0.5f to wash,
                    0.7f to clear,
                    startX = start,
                    endX = start + size.width * 3,
                )
            drawOutline(outline, band)
        }
    }
}

/** An opacity that fades to under half and back, for ever. With animations turned off it stays at 1. */
@Composable
internal fun rememberPulse(): State<Float> =
    rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = PULSE_LOW,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(DSTheme.motion.slow * CYCLE / 2, easing = EaseInOut), RepeatMode.Reverse),
        label = "pulse",
    )

private const val WASH = 0.12f
private const val PULSE_LOW = 0.45f

/** One shimmer or pulse, in `motion.slow` steps. */
private const val CYCLE = 5

/** Height of a block, in rows. */
private const val BLOCK_ROWS = 2
