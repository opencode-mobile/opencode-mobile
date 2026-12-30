package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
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
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.oneLineRadius
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.selected
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme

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
    val haptics = rememberDSHaptics()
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
    val indent = line + inset
    val text = style.text("text")
    val height = style.sizeBetween("height") ?: style.size("height")
    val radius = minOf(style.sizeBetween("radius") ?: style.radius("radius"), oneLineRadius(height, text, DSTheme.space.xxs + indent))
    // Under each other the segments make a shape that is too high for a pill.
    val stackedRadius = minOf(radius, height / 2)
    val trackFill =
        DSFill(
            background = if (track == "sunken") onGlass(colors.surfaceSunken) else Color.Transparent,
            content = colors.text,
            border = if (track == "outline") colors.borderStrong else colors.border,
            borderWidth = line,
        )
    val look =
        SegmentLook(
            fill = segmentFill(indicator, style.option("thumbFill"), stroke, trackFill),
            radius = if (indicator == "underline") 0.dp else (radius - indent).coerceAtLeast(0.dp),
            stackedRadius = if (indicator == "underline") 0.dp else (stackedRadius - indent).coerceAtLeast(0.dp),
            raised = indicator == "raised",
            underline = indicator == "underline",
            cellLine = if (cells) line else 0.dp,
            text = text,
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
                .dsContainer(trackFill, RoundedCornerShape(fit.corner { if (it) stackedRadius else radius }))
                .defaultMinSize(minHeight = height)
                .padding(indent)
                .selectableGroup(),
    ) {
        OnFill(trackFill) {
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
                    ) {
                        if (index != selected) haptics.ticked()
                        onSelect(index)
                    }
                }
            }
        }
    }
}

/**
 * How the segments fit, found while they are measured: the padding at their sides in pixels, and whether they are [stacked]. Only
 * their own measuring and drawing read it, which come after that, so that nothing has to be composed again.
 */
@Stable
private class SegmentFit {
    var side by mutableIntStateOf(0)
    var stacked by mutableStateOf(false)
    private var trial: SegmentWidths? = null

    /** What [heights] come to with [widths], which change nothing yet. A parent asks this too, before it measures. */
    fun <T> trying(
        widths: SegmentWidths,
        heights: () -> T,
    ): T {
        trial = widths
        return try {
            heights()
        } finally {
            trial = null
        }
    }

    /** The padding and whether they are stacked, for one who asks how high a segment is. */
    fun tried(): Pair<Int, Boolean> = trial?.let { it.side to it.stacked } ?: (side to stacked)

    fun corner(radius: (stacked: Boolean) -> Dp): CornerSize = FitCorner(this, radius(false), radius(true))
}

/** A corner that is asked for its size when it is drawn. */
private data class FitCorner(
    val fit: SegmentFit,
    val beside: Dp,
    val stacked: Dp,
) : CornerSize {
    override fun toPx(
        shapeSize: Size,
        density: Density,
    ): Float = with(density) { (if (fit.stacked) stacked else beside).toPx() }
}

/**
 * The room round a segment's label: a [divider] before it, above it when the segments are stacked, and the padding that the row has
 * just chosen at its sides. What a segment wants to be is said with the divider and without that padding.
 */
private data class SegmentRoom(
    val fit: SegmentFit,
    val divider: Dp,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val line = divider.roundToPx()
        val before = if (fit.stacked) 0 else line
        val above = if (fit.stacked) line else 0
        val both = fit.side * 2 + before
        val placeable = measurable.measure(constraints.offset(horizontal = -both, vertical = -above))
        return layout(constraints.constrainWidth(placeable.width + both), placeable.height + above) {
            placeable.placeRelative(before + fit.side, above)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = measurable.minIntrinsicWidth(height) + divider.roundToPx()

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = measurable.maxIntrinsicWidth(height) + divider.roundToPx()

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = heightFor(width, measurable::minIntrinsicHeight)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = heightFor(width, measurable::maxIntrinsicHeight)

    private fun IntrinsicMeasureScope.heightFor(
        width: Int,
        height: (Int) -> Int,
    ): Int {
        val line = divider.roundToPx()
        val (side, stacked) = fit.tried()
        val inside = width - side * 2 - if (stacked) 0 else line
        return height(inside.coerceAtLeast(0)) + if (stacked) line else 0
    }
}

@Composable
private fun SegmentRow(
    fit: SegmentFit,
    fill: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val padding = DSTheme.space.xs..DSTheme.space.md
    val touch = DSTheme.size.touch
    Layout(content, modifier, remember(fit, fill, padding, touch) { SegmentPolicy(fit, fill, padding, touch) })
}

/**
 * Only measuring tells [fit] what came out. A parent that asks for a width or a height first, such as a Grid, would otherwise change it
 * back and forth and never come to rest.
 */
private class SegmentPolicy(
    private val fit: SegmentFit,
    private val fill: Boolean,
    private val padding: ClosedRange<Dp>,
    private val touch: Dp,
) : MeasurePolicy {
    private fun Density.widths(
        segments: List<IntrinsicMeasurable>,
        room: Int?,
    ) = segmentWidths(
        natural = segments.map { it.maxIntrinsicWidth(Constraints.Infinity) },
        words = segments.map { it.minIntrinsicWidth(Constraints.Infinity) },
        room = room,
        fill = fill,
        padding = paddingPx(),
        least = touch.roundToPx(),
    )

    private fun Density.paddingPx() = padding.start.roundToPx()..padding.endInclusive.roundToPx()

    private fun Density.heights(
        segments: List<IntrinsicMeasurable>,
        widths: SegmentWidths,
    ): List<Int> {
        val least = if (widths.stacked) touch.roundToPx() else 0
        return fit.trying(widths) { segments.mapIndexed { i, it -> maxOf(it.minIntrinsicHeight(widths.each[i]), least) } }
    }

    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val widths = widths(measurables, if (constraints.hasBoundedWidth) constraints.maxWidth else null)
        fit.side = widths.side
        fit.stacked = widths.stacked
        val needed = heights(measurables, widths)
        val row = maxOf(needed.maxOrNull() ?: 0, constraints.minHeight)
        val parts =
            measurables.mapIndexed { i, it -> it.measure(Constraints.fixed(widths.each[i], if (widths.stacked) needed[i] else row)) }
        val width = if (widths.stacked) widths.each.max() else widths.each.sum()
        return layout(width, if (widths.stacked) parts.sumOf { it.height } else row) {
            var at = 0
            parts.forEach {
                if (widths.stacked) it.placeRelative(0, at) else it.placeRelative(at, 0)
                at += if (widths.stacked) it.height else it.width
            }
        }
    }

    /** Under each other they need no more than the longest word. */
    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = measurables.maxOfOrNull { maxOf(it.minIntrinsicWidth(Constraints.Infinity) + 2 * paddingPx().first, touch.roundToPx()) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = widths(measurables, null).each.sum()

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int {
        val widths = widths(measurables, width.takeIf { it != Constraints.Infinity })
        val needed = heights(measurables, widths)
        return if (widths.stacked) needed.sum() else needed.maxOrNull() ?: 0
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int = minIntrinsicHeight(measurables, width)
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
    val stackedRadius: Dp,
    val raised: Boolean,
    val underline: Boolean,
    /** Width of the line between cells; 0 when segments stand apart. */
    val cellLine: Dp,
    val text: DSTypeRole,
)

@Composable
private fun segmentFill(
    indicator: String,
    thumb: String,
    stroke: Dp,
    track: DSFill,
): DSFill =
    when (indicator) {
        "solid" -> dsFill("solid", DSTone.primary)
        "outline" -> dsFill("outline", DSTone.primary, stroke)
        "underline" -> dsFill("ghost")
        else -> dsFill(thumb, stroke = stroke).selected(track)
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
    // Cells share the corners of the track: the first and the last have two each, on other sides once they are stacked.
    val corner = { beside: Boolean, stacked: Boolean ->
        fit.corner {
            when {
                look.cellLine > 0.dp && !(if (it) stacked else beside) -> 0.dp
                it -> look.stackedRadius
                else -> look.radius
            }
        }
    }
    val shape =
        RoundedCornerShape(
            topStart = corner(first, first),
            topEnd = corner(last, first),
            bottomEnd = corner(last, last),
            bottomStart = corner(first, last),
        )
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
                    val left = if (layoutDirection == LayoutDirection.Rtl && !fit.stacked) size.width - start else 0f
                    val line = if (fit.stacked) Size(size.width, start) else Size(start, size.height)
                    if (start > 0f) drawRect(colors.borderStrong, Offset(left, 0f), line)
                    val height = bar.toPx()
                    if (height > 0f) drawRect(colors.primary, Offset(0f, size.height - height), Size(size.width, height))
                }.dsContainer(fill, shape, elevation, press)
                .then(SegmentRoom(fit, divider))
                .padding(vertical = DSTheme.space.xxs),
        contentAlignment = Alignment.Center,
    ) {
        OnFill(fill, press) {
            if (icon && segment.glyph != null) {
                DSGlyphMark(segment.glyph, DSTheme.size.iconMd)
            } else {
                DSLabel(segment.label, look.text, align = TextAlign.Center)
            }
        }
    }
}
