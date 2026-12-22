package dev.opencode.mobile.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private val BinaryIndicatorSize = 16.dp

/** Redraw at about 30 fps: the dots swell slowly, so more frames only cost battery. */
private const val BINARY_FRAME_MS = 30L

/**
 * Pure geometry of the working indicator: two swells orbiting a round field of dots. Driven by a
 * clock value, so a re-created composable picks up where the last one was.
 */
internal object OpenCodeBinaryGeometry {
    const val BOX_SIZE = 16f
    const val PERIOD_MS = 3_200L
    const val MIN_RADIUS = 0.48
    const val MAX_RADIUS = 1.78

    /** The frame shown with animations off. */
    const val STILL_MS = 710L
    const val DONE_MS = 380L
    const val REDUCED_DONE_MS = 160L
    const val CHECK_STROKE_WIDTH = 1.85f

    /** The check in the 16-unit box. */
    val CheckLine = listOf(Offset(2.4f, 8.3f), Offset(6.25f, 11.8f), Offset(13.6f, 3.8f))

    private const val PITCH = 3
    private const val CENTER = 8f
    private const val ORBIT = 1.55
    private const val FALLOFF = 0.65

    private data class Cell(
        val x: Int,
        val y: Int,
    )

    private val cells: List<Cell> =
        (-2..2).flatMap { x -> (-2..2).map { y -> Cell(x, y) } }.filter { it.x * it.x + it.y * it.y <= 5 }

    /** Dot centres in the 16-unit box. */
    val centers: List<Offset> = cells.map { Offset(CENTER + it.x * PITCH, CENTER + it.y * PITCH) }

    /** Radius of the dot at [index] of [centers]. */
    fun radius(
        index: Int,
        clockMs: Long,
    ): Float {
        val angle = 2 * PI * clockMs.mod(PERIOD_MS) / PERIOD_MS
        val (x, y) = cells[index]
        val along = abs(x * cos(angle) + y * sin(angle)) - ORBIT
        val across = y * cos(angle) - x * sin(angle)
        val distance = along * along + across * across
        return (MIN_RADIUS + (MAX_RADIUS - MIN_RADIUS) * exp(-FALLOFF * distance)).toFloat()
    }

    /** How far the dots have given way to the check, 0..1, smoothstepped. */
    fun doneProgress(
        elapsedMs: Long,
        durationMs: Long = DONE_MS,
    ): Float {
        val time = (elapsedMs.toFloat() / durationMs).coerceIn(0f, 1f)
        return time * time * (3 - 2 * time)
    }
}

/**
 * The working indicator. Read in the draw phase, so a frame never recomposes. A still frame
 * with animations off.
 *
 * [doneProgress] fades the dots out and the check in, in [checkColor].
 */
@Composable
internal fun OpenCodeBinaryIndicator(
    color: Color,
    modifier: Modifier = Modifier,
    checkColor: Color = color,
    doneProgress: () -> Float = { 0f },
) {
    val animationsOn = rememberFloatingPillAnimationsOn()
    val clock = remember { mutableLongStateOf(System.currentTimeMillis()) }
    if (animationsOn) {
        LaunchedEffect(Unit) {
            while (true) {
                withFrameMillis {
                    val now = System.currentTimeMillis()
                    if (abs(now - clock.longValue) >= BINARY_FRAME_MS) clock.longValue = now
                }
            }
        }
    }
    val path = remember { Path() }
    Canvas(modifier.size(BinaryIndicatorSize)) {
        val done = doneProgress().coerceIn(0f, 1f)
        if (done < 1f) {
            drawBinaryDots(path, if (animationsOn) clock.longValue else OpenCodeBinaryGeometry.STILL_MS, color, 1f - done)
        }
        if (done > 0f) drawBinaryCheck(path, checkColor, done)
    }
}

private fun DrawScope.drawBinaryDots(
    path: Path,
    clockMs: Long,
    color: Color,
    alpha: Float,
) {
    val unit = size.minDimension / OpenCodeBinaryGeometry.BOX_SIZE
    path.rewind()
    OpenCodeBinaryGeometry.centers.forEachIndexed { index, center ->
        path.addOval(Rect(center * unit, OpenCodeBinaryGeometry.radius(index, clockMs) * unit))
    }
    drawPath(path, color, alpha = alpha)
}

private fun DrawScope.drawBinaryCheck(
    path: Path,
    color: Color,
    alpha: Float,
) {
    val unit = size.minDimension / OpenCodeBinaryGeometry.BOX_SIZE
    path.rewind()
    OpenCodeBinaryGeometry.CheckLine.forEachIndexed { index, point ->
        if (index == 0) path.moveTo(point.x * unit, point.y * unit) else path.lineTo(point.x * unit, point.y * unit)
    }
    val stroke = Stroke(width = OpenCodeBinaryGeometry.CHECK_STROKE_WIDTH * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(path, color, alpha = alpha, style = stroke)
}
