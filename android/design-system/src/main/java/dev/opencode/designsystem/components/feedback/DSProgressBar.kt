package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.animateFloatAsState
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
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.draw.trackFill
import dev.opencode.designsystem.draw.trackThickness
import dev.opencode.designsystem.theme.DSTheme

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
    ProgressTrack(
        value = value,
        modifier = modifier,
        kind = kind,
        barTone = if (tone == DSProgressBarTone.accent) DSTone.of(style.option("color")) else DSTone.of(tone.name),
        complete = complete,
        accessibilityLabel = accessibilityLabel,
        shape = style.shape("radius"),
        thickness = style.trackThickness(),
    )
}

/** A [DSProgressBar] in a given [barTone], [shape] and [thickness], as in a Mini Player. */
@Composable
internal fun ProgressTrack(
    value: Float,
    modifier: Modifier,
    barTone: DSTone,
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
    val color = DSTheme.colors.tone(barTone).solid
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
            val turn = rememberSlowTurn(DSTheme.motion.easing)
            Spacer(
                inside.drawBehind {
                    val start = if (still) (1 - RUNNER) / 2 else -RUNNER + (1 + RUNNER) * turn.value
                    bar(start, start + RUNNER, color, shape, edge, stroke.toPx(), startEdge = true)
                },
            )
        } else {
            val drawn: State<Float> = animateFloatAsState(fraction, DSTheme.motion.standardSpec(), label = "progress")
            Spacer(inside.drawBehind { bar(0f, drawn.value, color, shape, edge, stroke.toPx()) })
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
