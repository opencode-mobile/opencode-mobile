package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.actions.withRoomForWords
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSSegmentedControlWidth { hug, fill }

enum class DSSegmentedControlContent { label, icon }

/** One segment. The label is also the screen reader name when the control shows icons. */
@Immutable
data class DSSegment(
    val label: String,
    val glyph: DSGlyph? = null,
)

/**
 * Picks one of two to five views or modes. All segments are as wide as the widest. Where the labels do not fit, their side padding
 * gives way first, then each segment gets the room its longest word needs, and at last they stand under each other.
 */
@Composable
fun DSSegmentedControl(
    segments: List<DSSegment>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    width: DSSegmentedControlWidth = DSSegmentedControlWidth.hug,
    content: DSSegmentedControlContent = DSSegmentedControlContent.label,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("segmentedControl")
    val colors = DSTheme.colors
    val press = rememberInputPress(enabled)
    val stroke = style.stroke("stroke")
    val track = style.option("track")
    val indicator = style.option("indicator")
    val line =
        when (track) {
            "none" -> DSTheme.stroke.none
            "outline" -> maxOf(stroke, DSTheme.stroke.thin)
            else -> stroke
        }
    // Solid segments in an outlined track fill it edge to edge and share their lines, like the cells of a table row.
    val cells = track == "outline" && indicator == "solid"
    val inset = if (cells || track == "none" || indicator == "underline") DSTheme.space.none else DSTheme.space.xxs
    val fit = remember { SegmentFit() }
    val outer = if (fit.stacked) minOf(style.radius("radius"), style.size("height") / 2) else style.radius("radius")
    val look =
        SegmentLook(
            fill = segmentFill(indicator, stroke),
            radius = if (indicator == "underline") 0.dp else (outer - line - inset).coerceAtLeast(0.dp),
            raised = indicator == "raised",
            underline = indicator == "underline",
            cellLine = if (cells) line else 0.dp,
            text = style.text("text"),
            stacked = fit.stacked,
        )
    val trackFill =
        DSFill(
            background = if (track == "sunken") colors.surfaceSunken else Color.Transparent,
            content = colors.text,
            border = if (track == "outline") colors.borderStrong else colors.border,
            borderWidth = line,
        )
    val fill = width == DSSegmentedControlWidth.fill
    SegmentRow(
        fit = fit,
        fill = fill,
        modifier =
            modifier
                .inputLabel(accessibilityLabel)
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                .dsDisabled(!press.enabled)
                .dsContainer(trackFill, dsShape(outer))
                .defaultMinSize(minHeight = style.size("height"))
                .padding(line + inset)
                .selectableGroup(),
    ) {
        segments.forEachIndexed { index, segment ->
            // The control dims as one, so its segments only stop taking input.
            ForcedStateFor(index == 1) {
                Segment(
                    segment = segment,
                    look = look,
                    fit = fit,
                    chosen = index == selected,
                    takesInput = press.takesInput,
                    first = index == 0,
                    last = index == segments.lastIndex,
                    icon = content == DSSegmentedControlContent.icon,
                ) { onSelect(index) }
            }
        }
    }
}

/** How the segments fit, found while they are measured: the padding at their sides in pixels, and whether they are [stacked]. */
@Stable
private class SegmentFit {
    var side by mutableIntStateOf(0)
    var stacked by mutableStateOf(false)
}

/** Reads the padding while measuring, so the row can choose it just before. */
private fun Modifier.sidePadding(side: () -> Int): Modifier =
    layout { measurable, constraints ->
        val both = side() * 2
        val placeable = measurable.measure(constraints.offset(horizontal = -both))
        layout(constraints.constrainWidth(placeable.width + both), placeable.height) { placeable.placeRelative(side(), 0) }
    }

@Composable
private fun SegmentRow(
    fit: SegmentFit,
    fill: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val most = DSTheme.space.md
    val tight = DSTheme.space.xs
    val touch = DSTheme.size.touch
    Layout(content, modifier) { segments, constraints ->
        // Both widths hold the padding of the last time.
        val was = fit.side * 2
        val widths =
            segmentWidths(
                natural = segments.map { it.maxIntrinsicWidth(Constraints.Infinity) - was },
                words = segments.map { it.minIntrinsicWidth(Constraints.Infinity) - was },
                room = if (constraints.hasBoundedWidth) constraints.maxWidth else null,
                fill = fill,
                padding = tight.roundToPx()..most.roundToPx(),
                least = touch.roundToPx(),
            )
        fit.side = widths.side
        fit.stacked = widths.stacked
        val needed = segments.zip(widths.each).map { (segment, width) -> segment.minIntrinsicHeight(width) }
        if (widths.stacked) {
            val rows = segments.mapIndexed { i, it -> it.measure(Constraints.fixed(widths.each[i], maxOf(needed[i], touch.roundToPx()))) }
            layout(widths.each.max(), rows.sumOf { it.height }) {
                var y = 0
                rows.forEach {
                    it.placeRelative(0, y)
                    y += it.height
                }
            }
        } else {
            val height = maxOf(needed.maxOrNull() ?: 0, constraints.minHeight)
            val cells = segments.mapIndexed { i, it -> it.measure(Constraints.fixed(widths.each[i], height)) }
            layout(widths.each.sum(), height) {
                var x = 0
                cells.forEach {
                    it.placeRelative(x, 0)
                    x += it.width
                }
            }
        }
    }
}

/** The width of [each] segment, the padding at the [side]s of all of them, and whether they stand under each other. */
internal data class SegmentWidths(
    val each: List<Int>,
    val side: Int,
    val stacked: Boolean,
)

/**
 * Fits labels as wide as [natural] on one line and at least as wide as their longest [words] in [room], or in all they want when
 * it is null. Everything is in pixels.
 */
internal fun segmentWidths(
    natural: List<Int>,
    words: List<Int>,
    room: Int?,
    fill: Boolean,
    padding: IntRange,
    least: Int,
): SegmentWidths {
    val count = natural.size
    if (count == 0) return SegmentWidths(emptyList(), padding.last, stacked = false)
    val wished = maxOf(natural.max() + 2 * padding.last, least)
    val all = room ?: (wished * count)

    fun side(widths: List<Int>) = widths.zip(natural).minOf { (width, label) -> (width - label) / 2 }.coerceIn(padding)
    if (!fill && wished * count <= all) return SegmentWidths(List(count) { wished }, padding.last, stacked = false)
    val needs = words.map { maxOf(it + 2 * padding.first, least) }
    if (needs.sum() > all) {
        val one = List(count) { if (fill) all else minOf(wished, all) }
        return SegmentWidths(one, side(one), stacked = true)
    }
    val even = List(count) { all * (it + 1) / count - all * it / count }
    val widths = even.withRoomForWords(needs)
    return SegmentWidths(widths, side(widths), stacked = false)
}

@Immutable
private class SegmentLook(
    val fill: DSFill,
    val radius: Dp,
    val raised: Boolean,
    val underline: Boolean,
    /** Width of the line between cells; 0 when segments stand apart. */
    val cellLine: Dp,
    val text: DSTypeRole,
    /** The segments stand under each other. */
    val stacked: Boolean,
)

@Composable
private fun segmentFill(
    indicator: String,
    stroke: Dp,
): DSFill =
    when (indicator) {
        "solid" -> dsFill("solid", DSTone.primary)
        "outline" -> dsFill("outline", DSTone.primary, stroke)
        "underline" -> dsFill("ghost")
        else -> dsFill("raised", stroke = stroke)
    }

@Composable
private fun Segment(
    segment: DSSegment,
    look: SegmentLook,
    fit: SegmentFit,
    chosen: Boolean,
    takesInput: Boolean,
    first: Boolean,
    last: Boolean,
    icon: Boolean,
    onSelect: () -> Unit,
) {
    val colors = DSTheme.colors
    val press = rememberDSPress(busy = !takesInput)
    val round = dsShape(look.radius)
    val square = CornerSize(0.dp)
    val shape =
        if (look.cellLine == 0.dp) {
            round
        } else {
            round.copy(
                topStart = if (first) round.topStart else square,
                bottomStart = if (if (look.stacked) last else first) round.bottomStart else square,
                topEnd = if (if (look.stacked) first else last) round.topEnd else square,
                bottomEnd = if (last) round.bottomEnd else square,
            )
        }
    val fill = if (chosen) look.fill else dsFill("ghost").copy(content = colors.textMuted)
    val elevation = if (chosen && look.raised) DSTheme.elevation.low else DSTheme.elevation.none
    val divider = if (first) 0.dp else look.cellLine
    val bar = if (chosen && look.underline) DSTheme.stroke.thick else 0.dp
    val name = if (icon) Modifier.semantics { contentDescription = segment.label } else Modifier
    Box(
        modifier =
            Modifier
                .semantics { selected = chosen }
                .then(name)
                .innerPressable(press, onSelect, shape, elevation, Role.RadioButton)
                .drawWithContent {
                    drawContent()
                    val start = divider.toPx()
                    val left = if (layoutDirection == LayoutDirection.Rtl && !look.stacked) size.width - start else 0f
                    val line = if (look.stacked) Size(size.width, start) else Size(start, size.height)
                    if (start > 0f) drawRect(colors.borderStrong, Offset(left, 0f), line)
                    val height = bar.toPx()
                    if (height > 0f) drawRect(colors.primary, Offset(0f, size.height - height), Size(size.width, height))
                }.dsContainer(fill, shape, elevation, press)
                .padding(start = if (look.stacked) 0.dp else divider, top = if (look.stacked) divider else 0.dp)
                .sidePadding { fit.side }
                .padding(vertical = DSTheme.space.xxs),
        contentAlignment = Alignment.Center,
    ) {
        if (icon && segment.glyph != null) {
            DSGlyphMark(segment.glyph, DSTheme.size.iconMd, color = fill.content)
        } else {
            DSLabel(segment.label, look.text, color = fill.content, align = TextAlign.Center)
        }
    }
}
