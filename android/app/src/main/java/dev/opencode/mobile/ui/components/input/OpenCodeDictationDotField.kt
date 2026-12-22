package dev.opencode.mobile.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

private val DictationDotFieldHeight = 100.dp
private val DictationReviewMarkWidth = 32.dp
private val DictationReviewMarkHeight = 19.dp

/** Redraw at most about 40 times a second: the field drifts slowly. */
private const val DICTATION_FIELD_FRAME_NANOS = 25_000_000L
private const val DICTATION_ATTACK_SECONDS = 0.05f
private const val DICTATION_RELEASE_SECONDS = 0.22f

/** Coarse level steps with animations off, so the still field redraws only on real changes. */
private const val DICTATION_STILL_LEVEL_STEPS = 3

/** Pure geometry of the recording dot field and the review mark. */
internal object OpenCodeDictationDots {
    /** Grid pitch in dp. */
    const val UNIT = 5.25f

    /** The frame shown with animations off. */
    const val STILL_SECONDS = 1.7f

    /** How long the field takes to settle after Done. */
    const val FOLD_SECONDS = 0.65f

    const val MAX_RADIUS_FRACTION = 0.63f

    /**
     * Radius of dot ([column], [row]) as a fraction of [UNIT]. A travelling wave over the grid,
     * swollen by [amplitude] (the smoothed mic level, 0..1) and thinned towards the top and
     * bottom edges.
     */
    fun radius(
        column: Int,
        row: Int,
        columns: Int,
        rows: Int,
        seconds: Float,
        amplitude: Float,
    ): Float {
        val u = column.toFloat() / columns
        val z = (row + 0.5f) / rows
        val theta = u * 10.6f - seconds * 2
        val field =
            0.5f + 0.3f * cos(theta + sin(z * 6.28f - seconds)) +
                0.29f * sin(z * 9 + 2.6f * seconds - u * 6) +
                0.15f * sin(18 * u + 11 * z + seconds)
        val weight = (0.07f + field.coerceIn(0f, 1f) * (0.45f + 0.53f * amplitude)) * (0.28f + 0.78f * sin(PI.toFloat() * z))
        return (weight * 0.68f).coerceAtMost(MAX_RADIUS_FRACTION)
    }

    /** How much of the level still shows [seconds] after Done: 1 down to 0. */
    fun fold(seconds: Float): Float = 1f - (seconds / FOLD_SECONDS).coerceIn(0f, 1f)

    private val MarkColumns = listOf(1, 3, 5, 7, 5, 3, 5, 5, 3, 3, 1)
    private val MarkRadii = listOf(0.76f, 1.08f, 1.26f, 1.38f, 1.31f, 1.05f, 1.16f, 1.31f, 1.15f, 0.88f, 0.65f)

    /** The review mark's dots in its 32 × 19 box: centre and radius. */
    val markDots: List<Pair<Offset, Float>> =
        MarkColumns.flatMapIndexed { column, count ->
            val half = (count - 1) / 2
            (-half..half).map { step ->
                Offset(1.5f + 2.9f * column, 9.5f + 2.76f * step) to MarkRadii[column] - abs(step) * 0.18f
            }
        }
}

/** Fast attack, slower release, so speech pops and pauses settle. */
internal fun smoothDictationLevel(
    current: Float,
    target: Float,
    dtSeconds: Float,
): Float {
    if (dtSeconds <= 0f) return current
    val tau = if (target > current) DICTATION_ATTACK_SECONDS else DICTATION_RELEASE_SECONDS
    return current + (target - current) * (1f - exp(-dtSeconds / tau))
}

/** The level in [DICTATION_STILL_LEVEL_STEPS] steps, for the still field. */
internal fun steppedDictationLevel(level: Float): Float =
    (level.coerceIn(0f, 1f) * DICTATION_STILL_LEVEL_STEPS).roundToInt().toFloat() / DICTATION_STILL_LEVEL_STEPS

/**
 * The recording dot field: dots swell with [level] and settle in pauses and after Done
 * ([transcribing]). Read in the draw phase, so frames never recompose. A still frame with
 * animations off whose size still follows the level in coarse steps.
 */
@Composable
internal fun DictationDotField(
    level: Float,
    transcribing: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val animationsOn = rememberFloatingPillAnimationsOn()
    val target by rememberUpdatedState(if (transcribing) 0f else level.coerceIn(0f, 1f))
    val folding by rememberUpdatedState(transcribing)
    val seconds = remember { mutableFloatStateOf(OpenCodeDictationDots.STILL_SECONDS) }
    val amplitude = remember { mutableFloatStateOf(0f) }
    if (animationsOn) {
        LaunchedEffect(Unit) {
            var displayed = 0f
            var foldSeconds = 0f
            var elapsed = seconds.floatValue
            var last = 0L
            var lastDrawn = 0L
            while (true) {
                withFrameNanos { now ->
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, 0.1f)
                    last = now
                    elapsed += dt
                    foldSeconds = if (folding) foldSeconds + dt else 0f
                    displayed = smoothDictationLevel(displayed, target, dt)
                    if (now - lastDrawn >= DICTATION_FIELD_FRAME_NANOS) {
                        lastDrawn = now
                        seconds.floatValue = elapsed
                        amplitude.floatValue = displayed * OpenCodeDictationDots.fold(foldSeconds)
                    }
                }
            }
        }
    }
    val stillAmplitude = if (transcribing) 0f else steppedDictationLevel(level)
    val path = remember { Path() }
    Canvas(modifier.fillMaxWidth().height(DictationDotFieldHeight)) {
        val unit = OpenCodeDictationDots.UNIT.dp.toPx()
        val columns = floor(size.width / unit).toInt()
        val rows = floor(size.height / unit).toInt()
        if (columns <= 0 || rows <= 0) return@Canvas
        val time = if (animationsOn) seconds.floatValue else OpenCodeDictationDots.STILL_SECONDS
        val power = if (animationsOn) amplitude.floatValue else stillAmplitude
        val left = (size.width - unit * columns) / 2
        val top = (size.height - unit * rows) / 2
        path.rewind()
        for (column in 0 until columns) {
            for (row in 0 until rows) {
                val radius = OpenCodeDictationDots.radius(column, row, columns, rows, time, power) * unit
                if (radius <= 0f) continue
                val center = Offset(left + (column + 0.5f) * unit, top + (row + 0.5f) * unit)
                path.addOval(Rect(center, radius))
            }
        }
        drawPath(path, color)
    }
}

/** The collapsed field shown in the review header. */
@Composable
internal fun DictationReviewMark(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val path = remember { Path() }
    Canvas(modifier.size(DictationReviewMarkWidth, DictationReviewMarkHeight)) {
        val unit = size.width / 32f
        path.rewind()
        OpenCodeDictationDots.markDots.forEach { (center, radius) ->
            path.addOval(Rect(center * unit, radius * unit))
        }
        drawPath(path, color)
    }
}
