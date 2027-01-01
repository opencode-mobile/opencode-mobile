package dev.opencode.designsystem.components.inputs

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.util.lerp
import dev.opencode.designsystem.components.actions.withRoomForWords
import dev.opencode.designsystem.components.data.tabular
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.GLYPHS
import dev.opencode.designsystem.draw.LocalDSOverPage
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.contrast
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.oneLineRadius
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.selected
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

enum class DSSegmentedControlWidth { hug, fill }

enum class DSSegmentedControlContent { label, icon }

/**
 * One segment. The label is also the screen reader name when the control shows icons. [count] is a number after it, and [unseen] a dot
 * after that for something new. A screen reader hears the three with [unseenLabel] for the dot, or [accessibilityLabel] in their place.
 * [identifier] is a tag for the app's tests.
 */
@Immutable
data class DSSegment(
    val label: String,
    val glyph: DSGlyph? = null,
    val count: Int? = null,
    val unseen: Boolean = false,
    val unseenLabel: String = "",
    val identifier: String? = null,
    val accessibilityLabel: String? = null,
)

/** What a screen reader hears where the label by itself is not all of it, or null. */
internal fun DSSegment.spokenName(icon: Boolean): String? =
    when {
        accessibilityLabel != null -> accessibilityLabel
        icon || count != null || unseen ->
            listOfNotNull(label, count?.toString(), unseenLabel.takeIf { unseen && it.isNotEmpty() }).joinToString(", ")
        else -> null
    }

/**
 * Picks one of two to five views or modes. All segments are as wide as the widest. Where the labels do not fit, their side padding
 * gives way first, then each segment gets the room its longest word needs, and at last they stand under each other. A style can keep
 * one height and one line instead, with labels that get smaller and are cut at last, and can let the thumb slide to a new choice.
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
    /** What a screen reader calls each segment, or null for nothing. */
    segmentRole: Role? = Role.RadioButton,
) {
    val style = DSTheme.component("segmentedControl")
    val colors = DSTheme.colors
    val press = rememberInputPress(enabled)
    val haptics = rememberDSHaptics("segmentedControl")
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
    val inset =
        if (cells ||
            track == "none" ||
            indicator == "underline"
        ) {
            DSTheme.space.none
        } else {
            style.sizeBetween("inset") ?: DSTheme.space.xxs
        }
    val shrinks = style.option("overflow") == "shrink"
    val low = DSTheme.elevation.low
    val systemShadow = style.option("thumbShadow") == "system"
    val cuts = style.option("trackCut") == "all" && track != "none"
    val moves = style.option("thumbMotion") == "slide"
    val fit = remember { SegmentFit() }
    val indent = line + inset
    val text = style.text("text")
    val height = style.sizeBetween("height") ?: style.size("height")
    val radius =
        minOf(
            style.sizeBetween("radius") ?: style.radius("radius"),
            if (shrinks) {
                height / 2
            } else {
                oneLineRadius(
                    height,
                    text,
                    DSTheme.space.xxs + indent,
                )
            },
        )
    // Under each other the segments make a shape that is too high for a pill.
    val stackedRadius = minOf(radius, height / 2)
    val trackFill =
        DSFill(
            background = if (track == "sunken") onGlass(colors.surfaceSunken) else Color.Transparent,
            content = colors.text,
            border = if (track == "outline") colors.borderStrong else colors.border,
            borderWidth = line,
        )
    val chosenFill = segmentFill(indicator, style.option("thumbFill"), stroke, trackFill)
    val lifted = DSTheme.isDark && indicator == "raised" && style.option("thumbFill") == "raised" && chosenFill.material == DSFillMaterial.solid
    val look =
        SegmentLook(
            fill = chosenFill,
            radius = if (indicator == "underline") 0.dp else (radius - indent).coerceAtLeast(0.dp),
            stackedRadius = if (indicator == "underline") 0.dp else (stackedRadius - indent).coerceAtLeast(0.dp),
            raised = indicator == "raised",
            underline = indicator == "underline",
            cellLine = if (cells) line else 0.dp,
            text = text,
            systemShadow = systemShadow,
            // A lifted plate is see-through, and its shadow would show in it.
            elevation = if (lifted) DSTheme.elevation.none else style.sizeBetween("shadow")?.let { low.copy(blur = it) } ?: low,
            // What is cut is drawn apart from its segment, so that the segment's focus ring and its room for a finger stay whole.
            slides = indicator == "raised" && (moves || cuts),
            shrinks = shrinks,
            countInk = style.color("countColor"),
            // A lifted plate is too light for the quiet colour of a count, and in some styles for that of the dot.
            chosenCountInk = if (lifted) chosenFill.content else style.color("countColor"),
            chosenDot = if (lifted) colors.dotOn(chosenFill, trackFill) else colors.accent,
        )
    val millis = style.sizeBetween("slide")?.value?.roundToInt() ?: DSTheme.motion.standard
    val slide = if (moves) style.move("thumb", tween<Float>(millis, easing = DSTheme.motion.easing)) else snap()
    val trackShape = RoundedCornerShape(fit.corner { if (it) stackedRadius else radius })
    val strength = style.sizeBetween("disabled")?.value ?: DSTheme.state.disabledOpacity
    val fill = width == DSSegmentedControlWidth.fill
    SegmentRow(
        fit = fit,
        fill = fill,
        look = look,
        cut = if (cuts) TrackCut(trackShape, indent) else null,
        thumbAt = if (look.slides && selected in segments.indices) rememberThumbPlace(selected, slide) else null,
        modifier =
            modifier
                .inputLabel(accessibilityLabel)
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                .then(if (shrinks) Modifier.alpha(if (press.enabled) 1f else strength) else Modifier.dsDisabled(!press.enabled, strength))
                .dsContainer(trackFill, trackShape)
                .then(if (shrinks) Modifier.height(height) else Modifier.defaultMinSize(minHeight = height))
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
                        role = segmentRole,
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

    /** The thumb in a track that cuts it, from the corner of the track. */
    var thumb by mutableStateOf(IntRect.Zero)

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

/** Where the thumb is, counted in segments. It starts at the first choice, so that it only moves from one to another. */
@Composable
private fun rememberThumbPlace(
    selected: Int,
    moving: FiniteAnimationSpec<Float>,
): State<Float> = animateFloatAsState(selected.toFloat(), moving, label = "thumb")

@Composable
private fun SegmentRow(
    fit: SegmentFit,
    fill: Boolean,
    look: SegmentLook,
    cut: TrackCut?,
    thumbAt: State<Float>?,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val space = DSTheme.space
    val padding = if (look.shrinks) space.sm..space.sm else space.xs..space.md
    val touch = DSTheme.size.touch
    val policy =
        remember(fit, fill, padding, touch, thumbAt, look.shrinks, cut?.indent) {
            SegmentPolicy(fit, fill, padding, touch, thumbAt, look.shrinks, cut?.indent)
        }
    Layout(
        content = {
            if (thumbAt != null) {
                val shape = RoundedCornerShape(fit.corner { look.radiusOf(it) })
                val ink = Color.Black.copy(alpha = look.elevation.opacity)
                val thumb =
                    if (look.systemShadow) {
                        Modifier.shadow(look.elevation.y, shape, ambientColor = ink, spotColor = ink).dsContainer(look.fill, shape)
                    } else {
                        Modifier.dsContainer(look.fill, shape, look.elevation)
                    }
                // A last thumb that is rounded up can lie half a pixel over the round corner of its track.
                if (cut == null) Spacer(thumb) else Box(Modifier.clip(cut.shape)) { Spacer(Modifier.placedAs(fit).then(thumb)) }
            }
            content()
        },
        modifier = modifier,
        measurePolicy = policy,
    )
}

/** The shape of a track that cuts what lies in it, and how far inside of it the segments begin. */
private class TrackCut(
    val shape: Shape,
    val indent: Dp,
)

/** The size and the place that [SegmentPolicy] gave the thumb. */
private fun Modifier.placedAs(fit: SegmentFit): Modifier =
    layout { measurable, constraints ->
        val at = fit.thumb
        val thumb = measurable.measure(Constraints.fixed(at.width, at.height))
        layout(constraints.maxWidth, constraints.maxHeight) { thumb.placeRelativeWithLayer(at.left, at.top) }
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
    /** Where the thumb is, which comes before the segments then. */
    private val thumbAt: State<Float>?,
    private val shrinks: Boolean,
    /** How far the track goes past the segments, where it cuts the thumb. The thumb then comes in a box as large as the track. */
    private val cutIndent: Dp?,
) : MeasurePolicy {
    private fun <T> List<T>.segments(): List<T> = if (thumbAt == null) this else drop(1)

    private fun Density.widths(
        segments: List<IntrinsicMeasurable>,
        room: Int?,
    ) = if (shrinks) {
        evenWidths(segments.map { it.maxIntrinsicWidth(Constraints.Infinity) }, room, fill, paddingPx().first, touch.roundToPx())
    } else {
        fittedWidths(segments, room)
    }

    private fun Density.fittedWidths(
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
        val segments = measurables.segments()
        val widths = widths(segments, if (constraints.hasBoundedWidth) constraints.maxWidth else null)
        fit.side = widths.side
        fit.stacked = widths.stacked
        // One height at every text size: the words fit it, not the other way round.
        val needed = if (shrinks) emptyList() else heights(segments, widths)
        val row = maxOf(needed.maxOrNull() ?: 0, constraints.minHeight)
        val parts =
            segments.mapIndexed { i, it -> it.measure(Constraints.fixed(widths.each[i], if (widths.stacked) needed[i] else row)) }
        val width =
            when {
                widths.stacked -> widths.each.max()
                // Even widths are rounded, and what is over belongs to the end.
                shrinks -> constraints.constrainWidth(widths.each.sum())
                else -> widths.each.sum()
            }
        val place =
            thumbAt?.let {
                widths.share?.let { share -> (share * it.value).roundToInt() to share.roundToInt() }
                    ?: thumbPlace(it.value, parts.map { part -> if (widths.stacked) part.height else part.width })
            }
        val tall = if (widths.stacked) parts.sumOf { it.height } else row
        val edge = cutIndent?.roundToPx()
        val thumb =
            place?.let { (start, long) ->
                val at = if (widths.stacked) IntOffset(0, start) else IntOffset(start, 0)
                val size = if (widths.stacked) IntSize(width, long) else IntSize(long, row)
                if (edge == null) {
                    measurables.first().measure(Constraints.fixed(size.width, size.height)) to at
                } else {
                    fit.thumb = IntRect(at + IntOffset(edge, edge), size)
                    measurables.first().measure(Constraints.fixed(width + 2 * edge, tall + 2 * edge)) to IntOffset(-edge, -edge)
                }
            }
        return layout(width, tall) {
            thumb?.let { (part, at) -> if (edge == null) part.placeRelativeWithLayer(at) else part.placeRelative(at) }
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
    ): Int =
        measurables.segments().maxOfOrNull { maxOf(it.minIntrinsicWidth(Constraints.Infinity) + 2 * paddingPx().first, touch.roundToPx()) }
            ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = widths(measurables.segments(), null).each.sum()

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int {
        val segments = measurables.segments()
        val widths = widths(segments, width.takeIf { it != Constraints.Infinity })
        val needed = heights(segments, widths)
        return if (widths.stacked) needed.sum() else needed.maxOrNull() ?: 0
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int = minIntrinsicHeight(measurables, width)
}

/** Where a thumb [at] a place between segments of these [lengths] starts, and how long it is there. */
internal fun thumbPlace(
    at: Float,
    lengths: List<Int>,
): Pair<Int, Int> {
    val here = at.coerceIn(0f, lengths.lastIndex.toFloat())
    val before = here.toInt()
    val after = (before + 1).coerceAtMost(lengths.lastIndex)
    val part = here - before
    val start = lengths.take(before).sum() + lengths[before] * part
    return start.roundToInt() to lerp(lengths[before].toFloat(), lengths[after].toFloat(), part).roundToInt()
}

/** The widths where labels get smaller in place of their room: all the same, whatever the labels need. */
internal fun evenWidths(
    natural: List<Int>,
    room: Int?,
    fill: Boolean,
    side: Int,
    least: Int,
): SegmentWidths {
    val count = natural.size
    if (count == 0) return SegmentWidths(emptyList(), side, stacked = false)
    val wished = maxOf(natural.max() + 2 * side, least)
    val all = room ?: (wished * count)
    if (!fill && wished * count <= all) return SegmentWidths(List(count) { wished }, side, stacked = false)
    val share = all / count.toFloat()
    val even = share.roundToInt()
    return SegmentWidths(List(count) { minOf(even, (all - even * it).coerceAtLeast(0)) }, side, stacked = false, share = share)
}

/**
 * The width of [each] segment, the padding at the [side]s of all of them, and whether they stand under each other. [share] is the width
 * before it was rounded, where it is one for all.
 */
internal data class SegmentWidths(
    val each: List<Int>,
    val side: Int,
    val stacked: Boolean,
    val share: Float? = null,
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
    /** Under the `raised` one. */
    val elevation: DSElevation,
    /** The platform draws that shadow, as high as [elevation] is offset and as strong. */
    val systemShadow: Boolean,
    /** One thumb goes from choice to choice, and the segments have none of their own. */
    val slides: Boolean,
    /** One height and one line, in which a label gets smaller. */
    val shrinks: Boolean,
    val countInk: Color,
    /** The colour of the count and of the dot in the chosen segment. */
    val chosenCountInk: Color,
    val chosenDot: Color,
) {
    fun radiusOf(stacked: Boolean): Dp = if (stacked) stackedRadius else radius
}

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
        else -> dsFill(thumb, stroke = stroke).let { if (thumb == "raised") it.liftedOver(track) else it }.selected(track)
    }

/**
 * This plate, lighter than the [track] in dark as it is in light. Many styles have a raised colour there that is darker than a sunken one,
 * so it is a step of the text's colour on the track itself, which is as clear on whatever the control stands.
 */
@Composable
internal fun DSFill.liftedOver(track: DSFill): DSFill {
    if (!DSTheme.isDark || material != DSFillMaterial.solid) return this
    val colors = DSTheme.colors
    val plate = colors.text.copy(alpha = LIFT)
    // Over a page that must not show through, the track is in the plate's colour too.
    return copy(background = if (LocalDSOverPage.current) plate.compositeOver(track.background.compositeOver(colors.bg)) else plate)
}

/**
 * The colour of the dot for something new on a lifted [plate] over its [track]: `accent` where that shows on a page and on a card, and else the
 * label's own, so that one style has one colour wherever the control stands.
 */
internal fun DSColors.dotOn(
    plate: DSFill,
    track: DSFill,
): Color {
    val grounds = listOf(bg, surface, surfaceRaised).map { plate.background.compositeOver(track.background.compositeOver(it.compositeOver(bg))) }
    return if (grounds.all { contrast(accent.compositeOver(it), it) >= GLYPHS }) accent else plate.content
}

/** How much of the text's colour a raised segment has over its track in dark. */
private const val LIFT = 0.12f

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
    role: Role?,
    onSelect: () -> Unit,
) {
    val colors = DSTheme.colors
    val press = rememberDSPress(busy = !takesInput)
    // Cells share the corners of the track: the first and the last have two each, on other sides once they are stacked.
    val corner = { beside: Boolean, stacked: Boolean ->
        fit.corner {
            when {
                look.cellLine > 0.dp && !(if (it) stacked else beside) -> 0.dp
                else -> look.radiusOf(it)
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
    val fill =
        when {
            !chosen -> dsFill("ghost").copy(content = colors.textMuted)
            look.slides -> dsFill("ghost").copy(content = look.fill.content)
            else -> look.fill
        }
    val elevation = if (chosen && look.raised && !look.slides) look.elevation else DSTheme.elevation.none
    val divider = if (first) 0.dp else look.cellLine
    val bar = if (chosen && look.underline) DSTheme.stroke.thick else 0.dp
    val spoken = segment.spokenName(icon)
    val name = if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier
    val tag = segment.identifier?.let { Modifier.testTag(it) } ?: Modifier
    Box(
        modifier =
            Modifier
                .semantics { selected = chosen }
                .then(name)
                .then(tag)
                .innerPressable(press, onSelect, shape, DSOverTint(shape).offGlass(fill), elevation, role)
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
                .padding(vertical = if (look.shrinks) DSTheme.space.none else DSTheme.space.xxs),
        contentAlignment = Alignment.Center,
    ) {
        OnFill(fill, press) {
            if (icon && segment.glyph != null) {
                DSGlyphMark(segment.glyph, DSTheme.size.iconMd)
            } else if (segment.count == null && !segment.unseen) {
                SegmentLabel(segment, look, if (spoken == null) Modifier else Modifier.clearAndSetSemantics {})
            } else {
                Row(
                    // As tall as the segment where it has one height, so that each part is centred in it by itself.
                    modifier = Modifier.clearAndSetSemantics {}.then(if (look.shrinks) Modifier.fillMaxHeight() else Modifier),
                    horizontalArrangement = Arrangement.spacedBy(AFTER_LABEL),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SegmentLabel(segment, look, Modifier.weight(1f, fill = false))
                    segment.count?.let { DSLabel(it.toString(), look.text.tabular(), color = if (chosen) look.chosenCountInk else look.countInk, maxLines = 1) }
                    if (segment.unseen) Spacer(Modifier.size(AFTER_LABEL).background(if (chosen) look.chosenDot else colors.accent, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun SegmentLabel(
    segment: DSSegment,
    look: SegmentLook,
    modifier: Modifier,
) = DSLabel(
    text = segment.label,
    type = look.text,
    modifier = modifier,
    maxLines = if (look.shrinks) 1 else Int.MAX_VALUE,
    align = TextAlign.Center,
    minScale = if (look.shrinks) LEAST_LABEL else 1f,
)

/** Between a label, its count and its dot, and how wide the dot is. */
private val AFTER_LABEL = 6.dp

/** How small a label gets before it is cut. */
private const val LEAST_LABEL = 0.8f
