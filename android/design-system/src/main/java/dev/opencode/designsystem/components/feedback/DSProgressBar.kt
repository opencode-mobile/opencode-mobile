package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.draw.trackFill
import dev.opencode.designsystem.draw.trackThickness
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

enum class DSProgressBarKind { determinate, indeterminate }

enum class DSProgressBarTone { accent, success, warning, danger }

/** How far a task has got. [value] goes from 0 to 1; a [complete] bar is full whatever its value or [kind]. */
@Composable
fun DSProgressBar(
    value: Float,
    modifier: Modifier = Modifier,
    kind: DSProgressBarKind = DSProgressBarKind.determinate,
    tone: DSProgressBarTone = DSProgressBarTone.accent,
    complete: Boolean = false,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("progressBar")
    val ownColor = style.option("color")
    ProgressTrack(
        value = value,
        modifier = modifier,
        kind = kind,
        barColor =
            when {
                tone != DSProgressBarTone.accent -> DSTheme.colors.tone(DSTone.of(tone.name)).solid
                ownColor == "text" -> DSTheme.colors.text
                else -> DSTheme.colors.tone(DSTone.of(ownColor)).solid
            },
        complete = complete,
        accessibilityLabel = accessibilityLabel,
        shape = style.shape("radius"),
        thickness = style.trackThickness(),
    )
}

/** A [DSProgressBar] in a given [barColor], [shape] and [thickness], as in a Mini Player. */
@Composable
internal fun ProgressTrack(
    value: Float,
    modifier: Modifier,
    barColor: Color,
    shape: Shape,
    thickness: Dp,
    accessibilityLabel: String?,
    kind: DSProgressBarKind = DSProgressBarKind.determinate,
    complete: Boolean = false,
) {
    val style = DSTheme.component("progressBar")
    val stroke = style.stroke("stroke")
    val moving = kind == DSProgressBarKind.indeterminate && !complete
    val fraction = progressFraction(value, complete)
    val edge = DSTheme.colors.border

    DSContainer(
        fill = style.trackFill(),
        shape = shape,
        modifier =
            modifier
                .semantics {
                    progressBarRangeInfo =
                        if (moving) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(fraction, 0f..1f)
                    accessibilityLabel?.let { contentDescription = it }
                }.fillMaxWidth()
                .height(thickness),
        clipContent = true,
    ) {
        val inside = Modifier.fillMaxSize().padding(stroke)
        if (moving) {
            val still = animationsAreOff()
            val turn =
                if (style.option("travel") ==
                    "even"
                ) {
                    rememberTurn(EVEN_ROUND, LinearEasing)
                } else {
                    rememberSlowTurn(DSTheme.motion.easing)
                }
            val narrow = style.option("segment") == "narrow"
            Spacer(
                inside.drawBehind {
                    val runner = if (narrow) narrowRunner(size.width, NARROW_LEAST.toPx()) else RUNNER
                    val start = if (still) (1 - runner) / 2 else -runner + (1 + runner) * turn.value
                    bar(start, start + runner, barColor, shape, edge, stroke.toPx(), startEdge = true)
                },
            )
        } else {
            val filling = style.sizeBetween("fill")?.value?.roundToInt() ?: DSTheme.motion.standard
            val moving = style.move("fill", tween<Float>(filling, easing = DSTheme.motion.easing))
            val drawn: State<Float> = animateFloatAsState(fraction, moving, label = "progress")
            Spacer(inside.drawBehind { bar(0f, drawn.value, barColor, shape, edge, stroke.toPx()) })
        }
    }
}

/** A task's progress as a fraction. A complete task is always full, and a value that is no number counts as none. */
internal fun progressFraction(
    value: Float,
    complete: Boolean,
): Float =
    when {
        complete -> 1f
        value.isNaN() -> 0f
        else -> value.coerceIn(0f, 1f)
    }

/** The bar between two fractions of the track. Where it ends inside a bordered track, the border closes it. */
private fun DrawScope.bar(
    from: Float,
    to: Float,
    color: Color,
    shape: Shape,
    edge: Color,
    stroke: Float,
    startEdge: Boolean = false,
) {
    val width = size.width * (to - from)
    if (width <= 0f) return
    val rtl = layoutDirection == LayoutDirection.Rtl
    val left = if (rtl) size.width * (1 - to) else size.width * from
    val outline = Path().apply { addOutline(shape.createOutline(Size(width, size.height), layoutDirection, this@bar)) }
    translate(left = left) {
        drawPath(outline, color)
        if (stroke > 0f) {
            clipPath(outline) {
                val line = Size(stroke, size.height)
                val end = Offset(if (rtl) 0f else width - stroke, 0f)
                val start = Offset(if (rtl) width - stroke else 0f, 0f)
                if (to < 1f) drawRect(edge, end, line)
                if (startEdge) drawRect(edge, start, line)
            }
        }
    }
}

/** The share of the track the indeterminate bar covers. */
private const val RUNNER = 0.4f

/** The share of a track [width] pixels wide that a `narrow` one covers: 30%, and no less than [least] while the track has that. */
internal fun narrowRunner(
    width: Float,
    least: Float,
): Float = if (width <= 0f) NARROW else maxOf(NARROW, least / width).coerceAtMost(1f)

private const val NARROW = 0.3f
private val NARROW_LEAST = 24.dp

/** One round of `travel: even`, in milliseconds. */
private const val EVEN_ROUND = 1400
