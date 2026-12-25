package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.style.TextAlign
import dev.opencode.designsystem.components.data.localPercent
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSProgressRingSize { small, medium, large }

/**
 * How far a task has got, from 0 to 1. A [complete] ring is full and shows a check mark. The small ring has no room
 * for its [label], so only screen readers get it there. A label that only repeats the percentage is not drawn twice.
 */
@Composable
fun DSProgressRing(
    value: Float,
    label: String,
    modifier: Modifier = Modifier,
    size: DSProgressRingSize = DSProgressRingSize.medium,
    complete: Boolean = false,
) {
    val style = DSTheme.component("progressRing")
    val colors = DSTheme.colors
    val sizes = DSTheme.size
    val small = size == DSProgressRingSize.small
    val large = size == DSProgressRingSize.large
    val track = if (style.option("trackColor") == "sunken") colors.surfaceSunken else colors.border
    val stroke = maxOf(style.stroke("stroke"), DSTheme.stroke.hairline)
    val cap = if (style.option("cap") == "round") StrokeCap.Round else StrokeCap.Butt
    val fraction = progressFraction(value, complete)
    val percent = localPercent(fraction)
    val drawn = animateFloatAsState(fraction, DSTheme.motion.standardSpec(), label = "progress")
    // The percentage has to fit inside, so the ring grows with the user's text size.
    val textScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val dial =
        when (size) {
            DSProgressRingSize.small -> sizes.iconLg
            DSProgressRingSize.medium -> sizes.controlLg * textScale
            DSProgressRingSize.large -> sizes.controlLg * 2 * textScale
        }

    Column(
        modifier =
            modifier.clearAndSetSemantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
    ) {
        Box(
            modifier =
                Modifier.size(dial).drawBehind {
                    val line = stroke.toPx()
                    val corner = Offset(line / 2, line / 2)
                    val ring = Size(this.size.width - line, this.size.height - line)
                    drawArc(track, 0f, FULL_TURN, false, corner, ring, style = Stroke(line))
                    if (drawn.value > 0f) {
                        val sweep = FULL_TURN * drawn.value
                        drawArc(colors.accentText, TOP, sweep, false, corner, ring, style = Stroke(line, cap = cap))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                complete -> {
                    val mark =
                        when (size) {
                            DSProgressRingSize.small -> sizes.iconSm * SMALL_MARK
                            DSProgressRingSize.medium -> sizes.iconMd
                            DSProgressRingSize.large -> sizes.iconLg
                        }
                    DSGlyphMark(DSGlyph.check, mark, color = colors.accentText)
                }
                !small ->
                    DSLabel(
                        text = percent,
                        type = if (large) DSTheme.type.heading else DSTheme.type.labelSmall,
                        color = colors.text,
                        maxLines = 1,
                    )
            }
        }
        if (!small && label != percent) DSLabel(label, DSTheme.type.caption, color = colors.textMuted, align = TextAlign.Center)
    }
}

// Degrees.
private const val FULL_TURN = 360f
private const val TOP = -90f

/** Even the small icon size touches the small ring. */
private const val SMALL_MARK = 0.75f
