package dev.opencode.designsystem.components.data

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.draw.trackFill
import dev.opencode.designsystem.draw.trackThickness
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

enum class DSMeterKind { bar, segments }

enum class DSMeterTone { accent, success, warning, danger }

/**
 * How much of a fixed amount is used. [value] is a fraction, 0 to 1; as `segments` it lights the nearest whole number of
 * the [segments] dashes. [valueText] stands in for the percentage, and an empty one shows nothing there.
 */
@Composable
fun DSMeter(
    value: Float,
    label: String,
    modifier: Modifier = Modifier,
    kind: DSMeterKind = DSMeterKind.bar,
    tone: DSMeterTone = DSMeterTone.accent,
    segments: Int = 8,
    valueText: String? = null,
) {
    val style = DSTheme.component("meter")
    val part = value.coerceIn(0f, 1f)
    val color =
        when (tone) {
            DSMeterTone.accent -> style.color("color")
            else -> DSTheme.colors.tone(DSTone.of(tone.name)).solid
        }
    Column(
        modifier =
            modifier.fillMaxWidth().clearAndSetSemantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f)
                if (!valueText.isNullOrEmpty()) stateDescription = valueText
            },
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
            DSLabel(label, DSTheme.type.label, Modifier.weight(1f).alignByBaseline())
            if (valueText != "") {
                DSLabel(
                    text = valueText ?: localPercent(part),
                    type = DSTheme.type.caption.tabular(),
                    modifier = Modifier.alignByBaseline(),
                    color = DSTheme.colors.textMuted,
                )
            }
        }
        when (kind) {
            DSMeterKind.bar -> {
                val filled by animateFloatAsState(part, DSTheme.motion.standardSpec(), label = "meter")
                // An easing may overshoot.
                Track(style, color, filled.coerceIn(0f, 1f), Modifier.fillMaxWidth(), edge = style.stroke("stroke"))
            }
            DSMeterKind.segments -> {
                val count = segments.coerceAtLeast(1)
                val lit = litSegments(part, count)
                Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
                    repeat(count) { index -> Track(style, color, if (index < lit) 1f else 0f, Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** A track filled from the start up to [filled], 0 to 1. [edge] is the line that ends the filled part. */
@Composable
private fun Track(
    style: DSComponentStyle,
    color: Color,
    filled: Float,
    modifier: Modifier,
    edge: Dp = 0.dp,
) {
    val stroke = style.stroke("stroke")
    val shape = style.shape("radius")
    val border = DSTheme.colors.border
    DSContainer(
        fill = style.trackFill(),
        shape = shape,
        modifier = modifier.height(style.trackThickness()),
        clipContent = true,
    ) {
        if (filled > 0f) {
            Box(
                modifier =
                    Modifier
                        .padding(stroke)
                        .fillMaxHeight()
                        .fillMaxWidth(filled)
                        .clip(shape)
                        .background(color),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (edge > 0.dp) Spacer(Modifier.fillMaxHeight().width(edge).background(border))
            }
        }
    }
}

/** The nearest whole number of [count] dashes to [value]. */
internal fun litSegments(
    value: Float,
    count: Int,
): Int = (value * count).roundToInt()
