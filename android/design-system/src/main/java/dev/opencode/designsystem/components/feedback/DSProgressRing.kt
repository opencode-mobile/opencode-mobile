package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.localPercent
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

enum class DSProgressRingKind { determinate, indeterminate }

enum class DSProgressRingSize { small, medium, large }

enum class DSProgressRingTone { accent, text, muted, success, warning, danger }

/**
 * How far a task has got, from 0 to 1. A [complete] ring is full and shows a check mark. The small ring has no room
 * for its [label], so only screen readers get it there. A label that only repeats the percentage is not drawn twice.
 *
 * An `indeterminate` ring turns, for a wait whose length is not known yet. A [diameter] takes the place of [size] and shows no words. A
 * [decorative] ring stands beside words that say the same: it shows none and a screen reader skips it.
 */
@Composable
fun DSProgressRing(
    value: Float,
    label: String,
    modifier: Modifier = Modifier,
    size: DSProgressRingSize = DSProgressRingSize.medium,
    complete: Boolean = false,
    kind: DSProgressRingKind = DSProgressRingKind.determinate,
    tone: DSProgressRingTone = DSProgressRingTone.accent,
    diameter: Dp? = null,
    decorative: Boolean = false,
) {
    val style = DSTheme.component("progressRing")
    val colors = DSTheme.colors
    val sizes = DSTheme.size
    val wordless = size == DSProgressRingSize.small || diameter != null || decorative
    val moving = kind == DSProgressRingKind.indeterminate && !complete
    val ink = colors.ringInk(tone)
    val large = size == DSProgressRingSize.large
    val track =
        when (style.option("trackColor")) {
            "sunken" -> onGlass(colors.surfaceSunken)
            "tint" -> ink.copy(alpha = ink.alpha * TINT)
            else -> colors.border
        }
    val stroke = maxOf(style.stroke("stroke"), DSTheme.stroke.hairline)
    val cap = if (style.option("cap") == "round") StrokeCap.Round else StrokeCap.Butt
    val fraction = progressFraction(value, complete)
    val percent = localPercent(fraction)
    val inset = style.sizeBetween("inset") ?: 0.dp
    val filling = style.sizeBetween("fill")?.value?.roundToInt() ?: DSTheme.motion.standard
    val fills = style.move("fill", tween<Float>(filling, easing = DSTheme.motion.easing))
    val drawn = animateFloatAsState(fraction, fills, label = "progress")
    val turn = if (moving && !animationsAreOff()) rememberTurn(ROUND, LinearEasing) else null
    val dial =
        diameter ?: when (size) {
            DSProgressRingSize.small -> sizes.iconLg
            DSProgressRingSize.medium -> sizes.controlLg
            DSProgressRingSize.large -> sizes.controlLg * 2
        }
    // What is inside keeps clear of the ring, but never makes one of a given diameter larger.
    val clear = if (diameter == null) stroke + inset + DSTheme.space.xs else 0.dp

    Column(
        modifier =
            modifier.clearAndSetSemantics {
                if (decorative) return@clearAndSetSemantics
                contentDescription = label
                progressBarRangeInfo = if (moving) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(fraction, 0f..1f)
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
    ) {
        Box(
            modifier =
                Modifier
                    .drawBehind {
                        val line = stroke.toPx()
                        val edge = line / 2 + inset.toPx()
                        val corner = Offset(edge, edge)
                        val ring = Size(this.size.width - 2 * edge, this.size.height - 2 * edge)
                        drawArc(track, 0f, FULL_TURN, false, corner, ring, style = Stroke(line))
                        val share = if (moving) RUNNER else drawn.value
                        if (share > 0f) {
                            val start = TOP + FULL_TURN * (turn?.value ?: 0f)
                            drawArc(ink, start, FULL_TURN * share, false, corner, ring, style = Stroke(line, cap = cap))
                        }
                    }.dial(dial, clear),
            contentAlignment = Alignment.Center,
        ) {
            when {
                complete -> {
                    val mark =
                        when {
                            diameter != null -> minOf(sizes.iconSm * SMALL_MARK, diameter / 2)
                            size == DSProgressRingSize.small -> sizes.iconSm * SMALL_MARK
                            large -> sizes.iconLg
                            else -> sizes.iconMd
                        }
                    DSGlyphMark(DSGlyph.check, mark, color = ink)
                }
                !wordless && !moving ->
                    DSLabel(
                        text = percent,
                        type = if (large) DSTheme.type.heading else DSTheme.type.labelSmall,
                        color = colors.text,
                        maxLines = 1,
                    )
            }
        }
        if (!wordless && (moving || label != percent)) {
            DSLabel(label, DSTheme.type.caption, color = colors.textMuted, align = TextAlign.Center)
        }
    }
}

/** The colour of a ring and its check mark. */
internal fun DSColors.ringInk(tone: DSProgressRingTone): Color =
    when (tone) {
        DSProgressRingTone.accent -> accentText
        DSProgressRingTone.text -> text
        DSProgressRingTone.muted -> textMuted
        DSProgressRingTone.success -> success
        DSProgressRingTone.warning -> warning
        DSProgressRingTone.danger -> dangerText
    }

/** A square [least] wide, or as wide as what is inside with [clear] of room at each side. */
private fun Modifier.dial(
    least: Dp,
    clear: Dp,
): Modifier =
    layout { measurable, _ ->
        val inside = measurable.measure(Constraints())
        val side = maxOf(least.roundToPx(), inside.width + 2 * clear.roundToPx())
        layout(side, side) { inside.place((side - inside.width) / 2, (side - inside.height) / 2) }
    }

// Degrees.
private const val FULL_TURN = 360f
private const val TOP = -90f

/** How much of the circle turns, and how long one round takes in milliseconds. */
private const val RUNNER = 0.28f
private const val ROUND = 1100

/** How strong a track of the ring's own colour is. */
private const val TINT = 0.25f

/** Even the small icon size touches the small ring. */
private const val SMALL_MARK = 0.75f
