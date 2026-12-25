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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

enum class DSMeterKind { bar, segments }

enum class DSMeterTone { accent, success, warning, danger }

/** How much of a fixed amount is used. [value] is a percentage, 0 to 100. */
@Composable
fun DSMeter(
    value: Int,
    label: String,
    modifier: Modifier = Modifier,
    kind: DSMeterKind = DSMeterKind.bar,
    tone: DSMeterTone = DSMeterTone.accent,
) {
    val style = DSTheme.component("meter")
    val percent = value.coerceIn(0, FULL)
    val part = percent / FULL.toFloat()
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
            },
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
            DSLabel(label, DSTheme.type.label, Modifier.weight(1f).alignByBaseline())
            DSLabel(
                text = localPercent(percent),
                type = DSTheme.type.caption.tabular(),
                modifier = Modifier.alignByBaseline(),
                color = DSTheme.colors.textMuted,
            )
        }
        when (kind) {
            DSMeterKind.bar -> {
                val filled by animateFloatAsState(part, DSTheme.motion.standardSpec(), label = "meter")
                // An easing may overshoot.
                Track(style, color, filled.coerceIn(0f, 1f), Modifier.fillMaxWidth(), edge = style.stroke("stroke"))
            }
            DSMeterKind.segments -> {
                val lit = (part * SEGMENTS).roundToInt()
                Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
                    repeat(SEGMENTS) { index -> Track(style, color, if (index < lit) 1f else 0f, Modifier.weight(1f)) }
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
    val sunken = dsFill("sunken", stroke = stroke)
    DSContainer(
        // Without a border the sunken colour is too close to the background to show what is left.
        fill = if (stroke == 0.dp) sunken.copy(background = border) else sunken,
        shape = shape,
        modifier = modifier.height(trackThickness(style.option("track"))),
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

/** The spec's track words. */
private fun trackThickness(word: String): Dp =
    when (word) {
        "slim" -> 4.dp
        "chunky" -> 14.dp
        else -> 8.dp
    }

private const val FULL = 100
private const val SEGMENTS = 8
