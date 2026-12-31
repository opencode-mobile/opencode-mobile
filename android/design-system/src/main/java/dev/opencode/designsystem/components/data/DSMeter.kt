package dev.opencode.designsystem.components.data

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.directionOfUnits
import dev.opencode.designsystem.draw.overPage
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.draw.trackFill
import dev.opencode.designsystem.draw.trackThickness
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import kotlin.math.roundToInt

enum class DSMeterKind { bar, segments }

enum class DSMeterLayout { stacked, row }

enum class DSMeterTone { accent, success, warning, danger, info }

/**
 * How much of a fixed amount is used. [value] is a fraction, 0 to 1; as `segments` it lights the nearest whole number of
 * the [segments] dashes. [valueText] stands in for the percentage, and an empty one shows nothing there.
 *
 * As a `row` the label, the bar and the value stand on one line, and the words are cut to it. A screen reader hears them whole.
 *
 * Without [describes] it is no progress bar for a screen reader, which finds its words where they are drawn. The caller then says on
 * [modifier] how they belong together.
 */
@Composable
fun DSMeter(
    value: Float,
    label: String,
    modifier: Modifier = Modifier,
    kind: DSMeterKind = DSMeterKind.bar,
    layout: DSMeterLayout = DSMeterLayout.stacked,
    tone: DSMeterTone = DSMeterTone.accent,
    segments: Int = 8,
    valueText: String? = null,
    describes: Boolean = true,
) {
    val style = DSTheme.component("meter")
    val part = value.coerceIn(0f, 1f)
    val color =
        when (tone) {
            DSMeterTone.accent -> style.color("color")
            else -> DSTheme.colors.tone(DSTone.of(tone.name)).solid
        }
    val words =
        if (describes) {
            Modifier.clearAndSetSemantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f)
                if (!valueText.isNullOrEmpty()) stateDescription = valueText
            }
        } else {
            Modifier
        }
    if (layout == DSMeterLayout.row) {
        MeterRow(style, label, valueText ?: localPercent(part), modifier.fillMaxWidth().then(words)) {
            MeterBar(style, kind, part, segments, color, it, inRow = true)
        }
        return
    }
    Column(modifier.fillMaxWidth().then(words), Arrangement.spacedBy(DSTheme.space.sm)) {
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
        MeterBar(style, kind, part, segments, color, Modifier.fillMaxWidth())
    }
}

/** Label, bar and value on one line. */
@Composable
private fun MeterRow(
    style: DSComponentStyle,
    label: String,
    value: String,
    modifier: Modifier,
    bar: @Composable (Modifier) -> Unit,
) {
    val shares = style.option("rowSplit") == "shares"
    val direction = directionOfUnits(style.option("unitOrder"))
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(style.sizeBetween("gap") ?: DSTheme.space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val labelWidth = style.sizeBetween("labelWidth") ?: (DSTheme.size.row * 2)
        DSLabel(
            text = label,
            type = style.text("rowText"),
            modifier = if (shares) Modifier.weight(LABEL_SHARE) else Modifier.width(labelWidth),
            maxLines = 1,
            direction = direction,
        )
        bar(Modifier.weight(if (shares) BAR_SHARE else 1f))
        // An empty value keeps its share, so that the bars of rows under each other are as long.
        if (shares || value.isNotEmpty()) {
            DSLabel(
                text = value,
                type = DSTheme.type.caption.tabular(),
                modifier = if (shares) Modifier.weight(VALUE_SHARE) else Modifier.widthIn(min = DSTheme.size.iconLg),
                color = DSTheme.colors.textMuted,
                maxLines = 1,
                align = TextAlign.End,
                direction = direction,
                clips = true,
            )
        }
    }
}

/** The bar or its dashes. */
@Composable
private fun MeterBar(
    style: DSComponentStyle,
    kind: DSMeterKind,
    part: Float,
    segments: Int,
    color: Color,
    modifier: Modifier,
    inRow: Boolean = false,
) {
    when (kind) {
        DSMeterKind.bar -> {
            val moving = style.move("fill", DSTheme.motion.standardSpec<Float>())
            // At once is with the words beside it. An animation that jumps would come a frame after them.
            val atOnce = moving is SnapSpec && moving.delay == 0
            val filled = if (atOnce) part else animateFloatAsState(part, moving, label = "meter").value
            // An easing may overshoot.
            Track(style, color, filled.coerceIn(0f, 1f), modifier, edge = style.stroke("stroke"), inRow = inRow)
        }
        DSMeterKind.segments -> {
            val count = segments.coerceAtLeast(1)
            val lit = litSegments(part, count)
            Row(modifier, Arrangement.spacedBy(DSTheme.space.xs)) {
                repeat(count) { index -> Track(style, color, if (index < lit) 1f else 0f, Modifier.weight(1f), inRow = inRow) }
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
    inRow: Boolean = false,
) {
    val stroke = style.stroke("stroke")
    val thickness = style.sizeBetween("track") ?: style.trackThickness()
    val least = style.sizeBetween("least") ?: 0.dp
    // Half of the thickness in units, not of the whole pixels that it is drawn in.
    val shape = if (inRow) dsShape(minOf(style.radius("radius"), thickness / 2)) else style.shape("radius")
    val border = DSTheme.colors.border
    val inside: @Composable BoxScope.() -> Unit = {
        if (filled > 0f) {
            Box(
                modifier =
                    Modifier
                        .padding(stroke)
                        .fillMaxHeight()
                        .then(if (least > 0.dp) Modifier.widthIn(min = least) else Modifier)
                        .fillMaxWidth(filled)
                        .clip(shape)
                        .background(color),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (edge > 0.dp) Spacer(Modifier.fillMaxHeight().width(edge).background(border))
            }
        }
    }
    val fill = style.trackFill()
    val track = modifier.height(thickness)
    if (inRow) {
        // The ground is cut to the shape together with what lies on it.
        val line = if (stroke > 0.dp) Modifier.border(stroke, fill.border, shape) else Modifier
        Box(track.clip(shape).background(fill.overPage().background).then(line), content = inside)
    } else {
        DSContainer(fill = fill, shape = shape, modifier = track, clipContent = true, content = inside)
    }
}

// How a row of `rowSplit: shares` is divided.
private const val LABEL_SHARE = 0.42f
private const val BAR_SHARE = 0.46f
private const val VALUE_SHARE = 0.12f

/** The nearest whole number of [count] dashes to [value]. */
internal fun litSegments(
    value: Float,
    count: Int,
): Int = (value * count).roundToInt()
