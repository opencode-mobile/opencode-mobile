package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSMark
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.draw.inkOnGlass
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.rememberNumbersKept
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.draw.trackThickness
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class DSChartsKind { sparkline, bar, band, proportion, strip }

enum class DSChartsTone { auto, accent, success, warning, danger }

/** What a `sparkline` does at a point without a value: leaves it out, ends its line there, or marks the place too. */
enum class DSChartsGaps { skip, `break`, mark }

/**
 * One value of a chart: its [label], how much it is and the same in words, [text], such as "5.1 km". A `band` has [low] and [high]
 * in place of a [value]. A point with neither is a gap.
 *
 * An [unknown] one was not measured, which is no gap and no zero: a `bar` and a `strip` have stripes for it. [tone] is the colour of a bar
 * or of a part of a strip, in place of the chart's.
 */
class DSChartsPoint(
    val label: String,
    val value: Double? = null,
    val text: String = "",
    val low: Double? = null,
    val high: Double? = null,
    val tone: DSChartsTone? = null,
    val unknown: Boolean = false,
) {
    internal val top: Double? get() = high ?: value
    internal val known: Boolean get() = (value ?: low) != null

    /** Whether a screen reader has something to say about it. */
    internal val heard: Boolean get() = known || unknown && text.isNotEmpty()
}

/**
 * A small chart as wide as its place: a `sparkline`, `bar`s from zero, a `band` from low to high, a `proportion` of parts with a key, or
 * a `strip` that shows how each of many points went. For axes, a second series or zoom, use a charting library.
 *
 * [chosen] is the place of the point that stands out, null for none; a `sparkline` then marks the last one. [height] is that of the
 * drawing alone, and [fillHeight] takes that of its place instead, labels included. [showValue] puts the chosen bar's words above it.
 * [highText] and [lowText] name the ends of a `band`, and [highText] stands over the end of the `bar`s, for the highest.
 *
 * [tone] is a status colour in place of the style's. The words have to say the same.
 *
 * A screen reader hears [accessibilityLabel], then [summary], such as "18.4 km in five walks", then each value in words. A
 * `proportion` has five colours and then begins again, so join the smallest parts. Without a value it shows [emptyText]. With an empty
 * label a screen reader skips the chart, for a place whose own words say what it shows.
 *
 * Without [describes] the chart says nothing of its own, and the caller describes it on [modifier]. The [highText] over the `bar`s is then
 * a text like any other, read where it is drawn.
 */
@Composable
fun DSCharts(
    points: List<DSChartsPoint>,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    kind: DSChartsKind = DSChartsKind.bar,
    chosen: Int? = null,
    height: Dp = kind.usualHeight,
    showValue: Boolean = false,
    highText: String = "",
    lowText: String = "",
    summary: String = "",
    emptyText: String = "",
    tone: DSChartsTone = DSChartsTone.auto,
    gaps: DSChartsGaps = DSChartsGaps.skip,
    fillHeight: Boolean = false,
    describes: Boolean = true,
) {
    val known = points.filter { it.known }
    val takesUnknown = kind == DSChartsKind.bar || kind == DSChartsKind.strip
    // Marked gaps are something to see, also with no value between them.
    val marksGaps = kind == DSChartsKind.sparkline && gaps == DSChartsGaps.mark
    val empty = known.isEmpty() && !(takesUnknown && points.any { it.unknown }) && !(marksGaps && points.isNotEmpty())
    val said = listOf(accessibilityLabel, if (empty) emptyText else summary).filter { it.isNotEmpty() }.joinToString(", ")
    val hidden = !describes || accessibilityLabel.isEmpty()
    val spoken =
        when {
            !describes -> Modifier
            hidden -> Modifier.clearAndSetSemantics {}
            else ->
                Modifier.semantics {
                    contentDescription = said
                    isTraversalGroup = true
                }
        }
    val group = modifier.fillMaxWidth().then(spoken)
    val style = DSTheme.component("charts")
    val drawing = Modifier.fillMaxWidth().then(if (fillHeight) Modifier.fillMaxHeight() else Modifier.height(height))
    when {
        // The bar and the names of a proportion are only as tall as they need, and so is the word instead of them.
        empty -> {
            val room =
                when {
                    kind == DSChartsKind.proportion -> Modifier
                    fillHeight -> Modifier.fillMaxHeight()
                    else -> Modifier.heightIn(min = height)
                }
            NoValues(emptyText, room, style, group)
        }
        kind == DSChartsKind.proportion -> Proportion(known, tone, style, group)
        kind == DSChartsKind.sparkline -> {
            val shown = if (gaps == DSChartsGaps.skip) known else points
            Box(group) {
                Sparkline(shown, chosen, gaps, tone, style, drawing)
                if (!hidden) Spoken(shown, Modifier.matchParentSize())
            }
        }
        kind == DSChartsKind.strip ->
            Box(group) {
                val colors = DSTheme.colors
                val parts = points.map { ChartPart(style.chartColors(colors, it.tone ?: tone).fill.takeIf { _ -> it.known }, it.unknown) }
                ChartStrip(parts, drawing)
                if (!hidden) Spoken(points, Modifier.matchParentSize())
            }
        else ->
            Row(group, Arrangement.spacedBy(DSTheme.space.sm)) {
                val band = kind == DSChartsKind.band
                val room = if (fillHeight) null else height
                Box(Modifier.weight(1f)) {
                    Columns(points, band, chosen, room, showValue, highText.isNotEmpty() && !band, tone, style)
                    if (highText.isNotEmpty() && !band) {
                        val place = Modifier.align(Alignment.TopEnd).padding(end = DSTheme.space.xxs)
                        HighText(highText, style, if (describes) place.clearAndSetSemantics {} else place)
                    }
                    if (!hidden) Spoken(points, Modifier.matchParentSize())
                }
                if (band && (highText + lowText).isNotEmpty()) {
                    val type = style.text("labelText").tabular()
                    val labels = if (points.hasLabels) DSTheme.space.xs + type.lineHeight() else 0.dp
                    val ends = if (fillHeight) Modifier.fillMaxHeight().padding(bottom = labels) else Modifier.height(height)
                    Column(ends.clearAndSetSemantics {}, Arrangement.SpaceBetween) {
                        DSLabel(highText, type, color = DSTheme.colors.textMuted)
                        DSLabel(lowText, type, color = DSTheme.colors.textMuted)
                    }
                }
            }
    }
}

private val DSChartsKind.usualHeight: Dp
    get() =
        when (this) {
            DSChartsKind.sparkline -> 40.dp
            DSChartsKind.strip -> 14.dp
            else -> 120.dp
        }

private val List<DSChartsPoint>.hasLabels: Boolean get() = any { it.label.isNotEmpty() }

/** The words for the highest bar, over the end of the drawing. */
@Composable
private fun HighText(
    text: String,
    style: DSComponentStyle,
    modifier: Modifier,
) {
    val type = style.text("labelText").tabular()
    val own = style.sizeBetween("highSize")?.let { type.sized(it.value) } ?: type
    DSLabel(
        text = text,
        type = own,
        modifier = modifier,
        color = style.color("highColor"),
        maxLines = 1,
        direction = TextDirection.Content,
    )
}

/** This role [size] units large, with lines in the same proportion. */
private fun DSTypeRole.sized(size: Float): DSTypeRole {
    val line = text.lineHeight * (size / text.fontSize.value)
    return DSTypeRole(text.copy(fontSize = size.sp, lineHeight = line), family, uppercase, isTitle)
}

/**
 * What a screen reader finds over the drawing: each value, about where it is drawn. A gap is not read, and what was not measured only when
 * it has words.
 */
@Composable
private fun Spoken(
    points: List<DSChartsPoint>,
    modifier: Modifier,
) = Row(modifier) {
    points.forEach { point ->
        val words = if (point.heard) Modifier.semantics { contentDescription = point.words() } else Modifier
        Spacer(Modifier.weight(1f).fillMaxHeight().then(words))
    }
}

private fun DSChartsPoint.words(): String {
    val amount = text.ifEmpty { value?.toString() ?: "$low – $high" }
    return listOf(label, amount).filter { it.isNotEmpty() }.joinToString(", ")
}

@Composable
private fun NoValues(
    text: String,
    room: Modifier,
    style: DSComponentStyle,
    modifier: Modifier,
) {
    val line = DSTheme.colors.border
    val stroke = DSTheme.stroke.hairline
    Box(
        modifier
            .then(room)
            .drawBehind { drawRect(line, Offset(0f, size.height - stroke.toPx()), Size(size.width, stroke.toPx())) }
            .padding(vertical = DSTheme.space.sm)
            .clearAndSetSemantics {},
        Alignment.Center,
    ) { DSLabel(text, style.text("labelText"), color = DSTheme.colors.textMuted, align = TextAlign.Center) }
}

/** What a chart draws with: [ink] for lines on the page, [fill] for shapes and [rest] for the bars that are not chosen. */
private class ChartColors(
    val ink: Color,
    val fill: Color,
    val rest: Color,
)

/** [tone] takes the place of what the setting `color` names. */
private fun DSComponentStyle.chartColors(
    colors: DSColors,
    tone: DSChartsTone = DSChartsTone.auto,
): ChartColors {
    val accent = tone == DSChartsTone.accent || tone == DSChartsTone.auto && option("color") == "accent"
    val fill =
        when {
            accent -> colors.accent
            tone == DSChartsTone.auto -> color("color")
            else -> colors.tone(DSTone.of(tone.name)).solid
        }
    val rest =
        when (option("restColor")) {
            "primary" -> colors.primary
            "border" -> colors.borderStrong
            else -> fill.mixed(SOFT, colors.surface)
        }
    return ChartColors(if (accent) colors.accentText else fill, fill, rest)
}

private fun Color.mixed(
    share: Float,
    ground: Color,
): Color = copy(alpha = alpha * share).compositeOver(ground)

@Composable
private fun Sparkline(
    points: List<DSChartsPoint>,
    chosen: Int?,
    gaps: DSChartsGaps,
    tone: DSChartsTone,
    style: DSComponentStyle,
    modifier: Modifier,
) {
    val ink = style.chartColors(DSTheme.colors, tone).ink
    if (gaps != DSChartsGaps.skip || style.option("range") != "full" || style.option("area") == "fade") {
        ChartRuns(points.map { it.value }, chosen, gaps == DSChartsGaps.mark, ink, modifier)
        return
    }
    val smooth = style.option("line") == "smooth"
    val washed = style.option("area") == "fill"
    val stroke = style.sizeBetween("stroke") ?: style.stroke("stroke")
    val dot = (style.sizeBetween("dot") ?: DSTheme.space.sm) / 2
    val values = points.map { it.value ?: 0.0 }
    val marked = min(points.lastIndex, chosen ?: points.lastIndex)
    Spacer(
        modifier.padding(DSTheme.space.xs).drawWithCache {
            val rtl = layoutDirection == LayoutDirection.Rtl
            val dots = sparkDots(values, size).map { if (rtl) Offset(size.width - it.x, it.y) else it }
            val line = linePath(dots, smooth)
            val area =
                Path().apply {
                    addPath(line)
                    lineTo(dots.last().x, size.height)
                    lineTo(dots.first().x, size.height)
                    close()
                }
            onDrawBehind {
                if (washed) drawPath(area, ink, alpha = WASH)
                drawPath(line, ink, style = Stroke(stroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(ink, dot.toPx(), dots[marked])
            }
        },
    )
}

/** Where the points of a line stand in [size]: the lowest at the bottom, the highest at the top, all in the middle when equal. */
internal fun sparkDots(
    values: List<Double>,
    size: Size,
): List<Offset> {
    val least = values.min()
    val most = values.max()
    return values.mapIndexed { index, value ->
        val x = if (values.size > 1) index.toFloat() / values.lastIndex else 0.5f
        val y = if (most > least) 1f - ((value - least) / (most - least)).toFloat() else 0.5f
        Offset(x * size.width, y * size.height)
    }
}

/** How steep a smooth line is at each of [dots]: flat at a peak, a valley and the ends, so that it goes past none of them. */
internal fun slopes(dots: List<Offset>): List<Float> =
    dots.mapIndexed { index, dot ->
        val before = dots.getOrNull(index - 1)
        val after = dots.getOrNull(index + 1)
        if (before == null || after == null) return@mapIndexed 0f
        val left = (dot.y - before.y) / (dot.x - before.x)
        val right = (after.y - dot.y) / (after.x - dot.x)
        if (left * right <= 0f) 0f else 2 * left * right / (left + right)
    }

internal fun linePath(
    dots: List<Offset>,
    smooth: Boolean,
): Path =
    Path().apply {
        val steep = if (smooth) slopes(dots) else emptyList()
        dots.forEachIndexed { index, dot ->
            val last = dots.getOrNull(index - 1)
            when {
                last == null -> moveTo(dot.x, dot.y)
                !smooth -> lineTo(dot.x, dot.y)
                else -> {
                    val third = (dot.x - last.x) / 3
                    cubicTo(last.x + third, last.y + steep[index - 1] * third, dot.x - third, dot.y - steep[index] * third, dot.x, dot.y)
                }
            }
        }
    }

/** Bars or bands with their labels under them. They fill their place when [height] is null. */
@Composable
private fun Columns(
    points: List<DSChartsPoint>,
    band: Boolean,
    chosen: Int?,
    height: Dp?,
    showValue: Boolean,
    hasHigh: Boolean,
    tone: DSChartsTone,
    style: DSComponentStyle,
) {
    val colors = DSTheme.colors
    val own = style.chartColors(colors, tone)
    val main =
        points.mapIndexed { index, point ->
            val special = point.tone?.let { style.chartColors(colors, it).fill }
            special ?: if (index == chosen || chosen == null) own.fill else own.rest
        }
    val baseline = if (band) "none" else style.option("baseline")
    val hairline = DSTheme.stroke.hairline
    val zero = DSTheme.stroke.thick
    val drawsZero = style.option("zero") == "line"
    val top = if (hasHigh) HIGH_ROOM else 0.dp
    val shareBars =
        ShareBars(
            points = points,
            colors = main,
            ink = colors.text,
            zero = if (drawsZero) colors.borderStrong else null,
            zeroHeight = zero,
            baseline = baseline,
            line = colors.border,
            lineWidth = hairline,
            corner = style.sizeBetween("barCorner") ?: style.radius("radius"),
            top = top,
        ).takeIf { !band && style.option("barWidth") == "share" }
    // What is as tall as its place has no line to add for labels that are not there.
    val hasLine = points.hasLabels || height != null && style.option("labelRoom") != "needed"
    if (shareBars != null && !hasLine && !showValue) {
        val room = if (height == null) Modifier.fillMaxHeight() else Modifier.height(height)
        Spacer(Modifier.fillMaxWidth().then(room).drawBehind { mirroredInRtl { drawShares(shareBars) } })
        return
    }
    val type = style.text("labelText")
    val measurer = rememberTextMeasurer(cacheSize = points.size + 1)
    val kept = rememberNumbersKept()
    val words = points.map { kept.joined(type.cased(it.label)) }
    val value =
        points
            .getOrNull(chosen ?: -1)
            ?.takeIf { showValue && !band && it.text.isNotEmpty() }
            ?.text
            ?.let { kept.joined(type.cased(it)) }
    val above = if (showValue) type.lineHeight() + DSTheme.space.xs else 0.dp
    val near = DSTheme.space.xs
    val below = if (hasLine) near + type.lineHeight() else 0.dp
    val gap = if (shareBars == null) style.space("gap") else 0.dp
    val radius = style.radius("radius")
    val bothEnds = band || style.option("barEnds") == "both"
    val middle = style.stroke("stroke")
    val widest = if (band) DSTheme.space.md else DSTheme.size.controlLg
    val shares = remember(points, band) { shares(points, band) }
    val plain = type.text.merge(TextStyle(color = inkOnGlass(colors.textMuted, DSMark.word)))
    val strong = plain.copy(color = colors.text)
    val lineHeight = type.lineHeight()
    val room =
        when {
            height == null -> Modifier.fillMaxHeight()
            hasLine -> Modifier.height(above + height + near + lineHeight)
            else -> Modifier.height(above + height)
        }
    Spacer(
        Modifier.fillMaxWidth().then(room).drawWithCache {
            val rtl = layoutDirection == LayoutDirection.Rtl
            val slots = ChartSlots.of(size.width, points.size, gap.toPx())
            val labels =
                words.mapIndexed { index, word ->
                    measurer.measure(word, if (index == chosen) strong else plain, maxLines = 1, softWrap = false)
                }
            val shown =
                if (points.hasLabels) {
                    chartLabels(labels.map { it.size.width.toFloat() }, slots, size.width, chosen ?: -1, near.toPx())
                } else {
                    emptyList()
                }
            val tall = height?.toPx() ?: (size.height - above.toPx() - below.toPx()).coerceAtLeast(0f)
            val floor = if (height == null) above.toPx() + tall else (above + height).toPx()
            // The bars end above a line that they stand on.
            val foot = if (baseline == "on") floor - hairline.toPx() else floor
            val most = (foot - floor + tall - top.toPx()).coerceAtLeast(0f)
            val bar = if (shareBars == null) min(slots.width, widest.toPx()) else slots.width * SHARE
            val tops =
                shares.mapIndexed { index, share ->
                    when {
                        share == null -> null
                        shareBars != null -> shareBars.height(points[index], tall, this)
                        share.second <= 0f && !band -> if (drawsZero) zero.toPx() else null
                        else -> max(near.toPx(), share.second * most)
                    }
                }
            val valueText = value?.let { measurer.measure(it, strong, maxLines = 1, softWrap = false) }
            val valuePlace =
                valueText?.let { text -> valuePlace(text.size.width.toFloat(), slots, chosen ?: 0, bar, size.width, tops.map { it ?: 0f }) }

            fun mirrored(
                x: Float,
                width: Float,
            ) = if (rtl) size.width - x - width else x
            onDrawBehind {
                if (band) {
                    val line = hairline.toPx()
                    listOf(floor - tall, floor - line).forEach { y -> drawRect(colors.border, Offset(0f, y), Size(size.width, line)) }
                }
                if (shareBars != null) {
                    val under = (size.height - floor).coerceAtLeast(0f)
                    inset(left = 0f, top = floor - tall, right = 0f, bottom = under) { mirroredInRtl { drawShares(shareBars) } }
                } else if (!band) {
                    val line = hairline.toPx()
                    if (baseline == "under") drawRect(colors.border, Offset(0f, floor - line), Size(size.width, line))
                    mirroredInRtl {
                        points.forEachIndexed { index, point ->
                            if (point.unknown) stripes(colors.text, Offset(index * slots.pitch, floor - tall), Size(slots.width, tall))
                        }
                    }
                }
                shares.forEachIndexed { index, share ->
                    if (share == null || shareBars != null) return@forEachIndexed
                    val on = index == chosen
                    val x = mirrored(slots.middle(index) - bar / 2, bar)
                    if (band) {
                        val top = floor - tall * share.second
                        val box = Rect(Offset(x, top), Size(bar, max(near.toPx(), tall * (share.second - share.first))))
                        val round = CornerRadius(min(radius.toPx(), min(box.width, box.height) / 2))
                        drawRoundRect(if (on) own.fill else own.rest, box.topLeft, box.size, round)
                        val line = middle.toPx()
                        drawRect(if (on) colors.bg else own.ink, Offset(x, box.center.y - line / 2), Size(bar, line))
                        return@forEachIndexed
                    }
                    val high = tops[index] ?: return@forEachIndexed
                    if (share.second <= 0f) {
                        drawRect(colors.borderStrong, Offset(x, foot - high), Size(bar, high))
                    } else {
                        val round = CornerRadius(min(radius.toPx(), min(bar, high) / if (bothEnds) 2f else 1f).coerceAtMost(bar / 2))
                        val end = if (bothEnds) round else CornerRadius.Zero
                        val shape = Path().apply { addRoundRect(RoundRect(Rect(x, foot - high, x + bar, foot), round, round, end, end)) }
                        drawPath(shape, main[index])
                    }
                }
                if (shareBars == null && baseline == "on") {
                    drawRect(colors.border, Offset(0f, foot), Size(size.width, floor - foot))
                }
                shown.forEach { (index, at) ->
                    val text = labels[index]
                    draw(text, mirrored(at - text.size.width / 2f, text.size.width.toFloat()), floor + near.toPx())
                }
                if (valueText != null && valuePlace != null) {
                    val x = mirrored(valuePlace.x - valueText.size.width / 2f, valueText.size.width.toFloat())
                    draw(valueText, x, foot - valuePlace.y - near.toPx() - valueText.size.height)
                }
            }
        },
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.draw(
    text: TextLayoutResult,
    x: Float,
    y: Float,
) = drawText(text, topLeft = Offset(x, y))

/** Where each point's shape begins and ends, 0 at the foot and 1 at the top. Bars begin at zero, bands at the lowest low. */
internal fun shares(
    points: List<DSChartsPoint>,
    band: Boolean,
): List<Pair<Float, Float>?> {
    val known = points.filter { it.known }
    // Nothing may have been measured at all.
    val most = known.maxOfOrNull { it.top ?: 0.0 } ?: 0.0
    val least = if (band) known.minOf { it.low ?: 0.0 } else 0.0

    fun share(value: Double) = if (most > least) ((value - least) / (most - least)).toFloat() else 1f
    return points.map { point ->
        when {
            !point.known -> null
            band -> share(point.low ?: 0.0) to share(point.high ?: 0.0)
            (point.value ?: 0.0) <= 0.0 -> 0f to 0f
            else -> 0f to share(point.value ?: 0.0)
        }
    }
}

/** The equal places side by side that bars, bands and labels stand in. */
internal class ChartSlots(
    val width: Float,
    val pitch: Float,
) {
    fun middle(index: Int): Float = index * pitch + width / 2

    companion object {
        /** [count] places in [room]. The gap is never more than half of a place and its gap together. */
        fun of(
            room: Float,
            count: Int,
            gap: Float,
        ): ChartSlots {
            val apart = min(gap, room / 2 / count)
            val width = ((room - apart * (count - 1)) / count).coerceAtLeast(0f)
            return ChartSlots(width, width + apart)
        }
    }
}

/**
 * The labels that show, each by its place and its middle. When they do not all fit, every second or third one stays, counted from
 * the [chosen] or the last. The outer ones move in, and where one then touches the next it goes, or the next if it is the chosen.
 */
internal fun chartLabels(
    widths: List<Float>,
    slots: ChartSlots,
    room: Float,
    chosen: Int,
    apart: Float,
): List<Pair<Int, Float>> {
    val from = if (chosen in widths.indices) chosen else widths.lastIndex
    val step = max(1, ceil((widths.max() + apart) / slots.pitch).toInt())
    val shown =
        widths.indices
            .filter { (it - from) % step == 0 }
            .map { it to slots.middle(it).insideOf(room, widths[it]) }
            .toMutableList()

    fun touches(
        outer: Pair<Int, Float>,
        inner: Pair<Int, Float>,
    ) = kotlin.math.abs(outer.second - inner.second) < (widths[outer.first] + widths[inner.first] + apart) / 2
    if (shown.size > 1 && touches(shown[0], shown[1])) shown.removeAt(if (shown[0].first == from) 1 else 0)
    if (shown.size > 1 && touches(shown[shown.lastIndex], shown[shown.lastIndex - 1])) {
        shown.removeAt(if (shown.last().first == from) shown.lastIndex - 1 else shown.lastIndex)
    }
    return shown
}

/** The middle of something [width] wide that would stand here, moved so that it stays in [room]. */
private fun Float.insideOf(
    room: Float,
    width: Float,
): Float = if (width >= room) room / 2 else coerceIn(width / 2, room - width / 2)

/** The middle of the [chosen] bar's words, and how high above the foot they stand: above every bar they reach over. */
internal fun valuePlace(
    width: Float,
    slots: ChartSlots,
    chosen: Int,
    bar: Float,
    room: Float,
    tops: List<Float>,
): Offset {
    val at = slots.middle(chosen).insideOf(room, width)
    val under = tops.filterIndexed { index, _ -> kotlin.math.abs(slots.middle(index) - at) < (width + bar) / 2 }
    return Offset(at, under.maxOrNull() ?: 0f)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Proportion(
    points: List<DSChartsPoint>,
    tone: DSChartsTone,
    style: DSComponentStyle,
    modifier: Modifier,
) {
    val colors = style.partColors(tone)
    val radius = style.radius("radius")
    val apart = DSTheme.space.xxs
    val least = DSTheme.space.xs
    val type = style.text("labelText")
    val dot = DSTheme.space.sm
    Column(modifier, Arrangement.spacedBy(DSTheme.space.sm)) {
        Spacer(
            Modifier.fillMaxWidth().height(style.trackThickness()).drawBehind {
                val widths = partWidths(points.map { it.value ?: 0.0 }, size.width, apart.toPx(), least.toPx())
                var x = 0f
                widths.forEachIndexed { index, width ->
                    if (width <= 0f) return@forEachIndexed
                    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - x - width else x
                    val round = CornerRadius(min(radius.toPx(), min(width, size.height) / 2))
                    drawRoundRect(colors[index % colors.size], Offset(left, 0f), Size(width, size.height), round)
                    x += width + apart.toPx()
                }
            },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
        ) {
            points.forEachIndexed { index, point ->
                val words = point.words()
                Row(Modifier.clearAndSetSemantics { contentDescription = words }, Arrangement.spacedBy(DSTheme.space.xs)) {
                    Spacer(
                        Modifier.padding(top = (type.lineHeight() - dot).coerceAtLeast(0.dp) / 2).size(dot).drawBehind {
                            drawRoundRect(colors[index % colors.size], cornerRadius = CornerRadius(min(radius.toPx(), size.width / 2)))
                        },
                    )
                    DSLabel(point.label, type, Modifier.weight(1f, fill = false))
                    DSLabel(point.text.ifEmpty { point.value.toString() }, type.tabular(), color = DSTheme.colors.textMuted)
                }
            }
        }
    }
}

/** How wide each part of a whole is in [room], [apart] from the next. A small part is still [least] wide, and nothing has no part. */
internal fun partWidths(
    values: List<Double>,
    room: Float,
    apart: Float,
    least: Float,
): List<Float> {
    val drawn = values.count { it > 0 }
    if (drawn == 0) return values.map { 0f }
    val free = (room - apart * (drawn - 1)).coerceAtLeast(0f)
    // Parts that would be less than the least take that, and the others share what is left.
    val small = mutableSetOf<Int>()
    while (true) {
        val total = values.filterIndexed { index, _ -> index !in small }.filter { it > 0 }.sum()
        val left = free - least * small.size
        val widths =
            values.mapIndexed { index, value ->
                if (value <=
                    0
                ) {
                    0f
                } else if (index in small) {
                    least
                } else {
                    (value / total * left).toFloat()
                }
            }
        val more = widths.indices.filter { it !in small && widths[it] > 0f && widths[it] < least }
        if (more.isEmpty() || small.size + more.size >= drawn) return widths
        small += more
    }
}

@Composable
private fun DSComponentStyle.partColors(tone: DSChartsTone): List<Color> {
    val colors = DSTheme.colors
    if (option("parts") == "mixed") return listOf(colors.accent, colors.warning, colors.info, colors.success, colors.textSubtle)
    val fill = chartColors(colors, tone).fill
    return TINTS.map { fill.mixed(it, colors.surface) }
}

/** The strengths of the one colour of a proportion in tints. The last is also that of the bars that are not chosen. */
private val TINTS = listOf(1f, 0.76f, 0.56f, 0.4f, 0.27f)
private const val SOFT = 0.27f

/** Kept free over the bars for the words of the highest one. */
private val HIGH_ROOM = 14.dp
