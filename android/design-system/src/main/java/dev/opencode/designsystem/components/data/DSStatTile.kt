package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.lineOnEdge
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.LocalDSKeepsNumbers
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.directionOfUnits
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSStatTileTrend { none, up, down }

/**
 * One number with its label, as wide as its parent allows. A [value] of several words breaks between them. [delta] is the change, shown with an arrow when there is a [trend].
 *
 * [deltaAccessibilityLabel] is the change in words, such as "Up 12%", for a screen reader, which does not see the arrow.
 *
 * [detail] is a line under the value for what a trend cannot say. The three line limits cut their text, which a screen reader still
 * hears whole. With one, the value first shrinks to [minScale] of its size.
 */
@Composable
fun DSStatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    trend: DSStatTileTrend = DSStatTileTrend.none,
    delta: String? = null,
    deltaAccessibilityLabel: String? = null,
    detail: String? = null,
    labelMaxLines: Int = Int.MAX_VALUE,
    valueMaxLines: Int = Int.MAX_VALUE,
    detailMaxLines: Int = Int.MAX_VALUE,
    minScale: Float = 1f,
) {
    val style = DSTheme.component("statTile")
    val fill = dsFill(style.option("fill"), stroke = style.stroke("stroke")).asGround().copy(dashed = style.option("line") == "dashed")
    val shape = style.shape("radius")
    val strokePlace = style.option("strokePlace")
    val onEdge = strokePlace == "edge"
    val direction = directionOfUnits(style.option("unitOrder"))
    // Its value breaks between words only.
    CompositionLocalProvider(LocalDSKeepsNumbers provides false) {
        DSContainer(
            fill = if (onEdge) fill.copy(borderWidth = 0.dp) else fill,
            shape = shape,
            modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            elevation = style.elevation("elevation"),
            clipContent = strokePlace == "over",
        ) {
            Column(
                Modifier.padding(
                    horizontal = style.sizeBetween("padX") ?: style.space("pad"),
                    vertical = style.sizeBetween("padY") ?: style.space("pad"),
                ),
                verticalArrangement = Arrangement.spacedBy(style.space("gap")),
            ) {
                DSLabel(label, style.text("labelText"), color = style.color("labelColor"), maxLines = labelMaxLines)
                ValueAndChange(
                    value = {
                        DSLabel(
                            text = value,
                            type = style.text("valueText").tabular(),
                            maxLines = valueMaxLines,
                            direction = direction,
                            minScale = minScale,
                        )
                    },
                    change = {
                        if (trend != DSStatTileTrend.none &&
                            delta != null
                        ) {
                            Delta(trend == DSStatTileTrend.up, delta, deltaAccessibilityLabel)
                        }
                    },
                )
                if (!detail.isNullOrEmpty()) {
                    DSLabel(
                        text = detail,
                        type = style.text("detailText"),
                        color = DSTheme.colors.textMuted,
                        maxLines = detailMaxLines,
                        direction = direction,
                    )
                }
            }
            if (onEdge) Spacer(Modifier.matchParentSize().lineOnEdge(fill, shape))
        }
    }
}

/** The change stands on the line of the value, or below it when they do not fit together. The value breaks only then, between words. */
@Composable
private fun ValueAndChange(
    value: @Composable () -> Unit,
    change: @Composable () -> Unit,
) = Layout(contents = listOf(value, change), measurePolicy = ValuePolicy(DSTheme.space.sm, DSTheme.space.xs))

private class ValuePolicy(
    private val beside: Dp,
    private val below: Dp,
) : MultiContentMeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<List<Measurable>>,
        constraints: Constraints,
    ): MeasureResult {
        val room = Constraints(maxWidth = constraints.maxWidth)
        val value = measurables[0].first().measure(room)
        val change = measurables[1].firstOrNull()?.measure(room)
        val gap = beside.roundToPx()
        val inLine = change != null && value.width + gap + change.width <= constraints.maxWidth
        val base = value[LastBaseline].takeIf { it != AlignmentLine.Unspecified } ?: value.height
        val changeBase = change?.get(LastBaseline)?.takeIf { it != AlignmentLine.Unspecified } ?: change?.height ?: 0
        val drop = if (inLine) (changeBase - base).coerceAtLeast(0) else 0
        val y = if (inLine) base + drop - changeBase else value.height + below.roundToPx()
        val width = maxOf(value.width + if (inLine) gap + change.width else 0, change?.width ?: 0)
        val height = maxOf(value.height + drop, change?.let { y + it.height } ?: 0)
        return layout(constraints.constrainWidth(width), height) {
            value.placeRelative(0, drop)
            change?.placeRelative(if (inLine) value.width + gap else 0, y)
        }
    }

    // A Grid asks for the longest word, to know how many columns there can be, and then how high the tile is in one of them.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int = maxOf(measurables[0].first().minIntrinsicWidth(height), measurables[1].firstOrNull()?.maxIntrinsicWidth(height) ?: 0)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<List<IntrinsicMeasurable>>,
        height: Int,
    ): Int {
        val change = measurables[1].firstOrNull()?.let { it.maxIntrinsicWidth(height) + beside.roundToPx() } ?: 0
        return measurables[0].first().maxIntrinsicWidth(height) + change
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int {
        val value = measurables[0].first()
        val tall = value.minIntrinsicHeight(width)
        val change = measurables[1].firstOrNull() ?: return tall
        val inLine = maxIntrinsicWidth(measurables, Constraints.Infinity) <= width
        val short = change.minIntrinsicHeight(width)
        return if (inLine) maxOf(tall, short) else tall + below.roundToPx() + short
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<List<IntrinsicMeasurable>>,
        width: Int,
    ): Int = minIntrinsicHeight(measurables, width)
}

@Composable
private fun Delta(
    up: Boolean,
    text: String,
    accessibilityLabel: String?,
) {
    val color = if (up) DSTheme.colors.success else DSTheme.colors.dangerText
    val label = accessibilityLabel?.let { Modifier.clearAndSetSemantics { contentDescription = it } } ?: Modifier
    Row(label, verticalAlignment = Alignment.CenterVertically) {
        DSGlyphMark(if (up) DSGlyph.chevronUp else DSGlyph.chevronDown, DSTheme.size.iconSm, color = color)
        DSLabel(text, DSTheme.type.labelSmall.tabular(), color = color, direction = TextDirection.ContentOrLtr)
    }
}
