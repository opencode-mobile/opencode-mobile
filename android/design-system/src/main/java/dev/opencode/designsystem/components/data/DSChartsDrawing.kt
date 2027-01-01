package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.max
import kotlin.math.min

// What the charts draw with marks as thin as a pixel. In right-to-left the whole picture is mirrored, stripes and all.

internal inline fun DrawScope.mirroredInRtl(block: DrawScope.() -> Unit) {
    if (layoutDirection == LayoutDirection.Rtl) scale(scaleX = -1f, scaleY = 1f, pivot = center, block = block) else block()
}

/** The ground of a time that was not measured, in the colour of words. */
internal fun DrawScope.stripes(
    ink: Color,
    at: Offset,
    place: Size,
) {
    drawRect(ink.copy(alpha = ink.alpha * STRIPES_GROUND), at, place)
    val right = at.x + place.width
    val foot = at.y + place.height
    clipRect(left = at.x, top = at.y, right = right, bottom = foot) {
        var x = at.x - place.height
        while (x < right) {
            drawLine(
                color = ink.copy(alpha = ink.alpha * STRIPES_LINE),
                start = Offset(x, foot),
                end = Offset(x + place.height, at.y),
                strokeWidth = 1.dp.toPx(),
            )
            x += STRIPES_STEP.toPx()
        }
    }
}

/** The values at the foot and at the top of a sparkline: the setting `range`. */
internal fun chartRange(
    range: String,
    values: List<Double>,
): Pair<Double, Double> {
    val low = values.min()
    val high = values.max()
    val spread = high - low
    return when (range) {
        "padded" -> max(spread * MORE, 1.0).let { (low - it).coerceAtLeast(0.0) to high + it }
        "lifted" ->
            if (spread > 0) {
                (low - spread * MORE_BELOW).coerceAtLeast(0.0) to high + spread * MORE
            } else {
                0.0 to max(high * (1 + MORE_BELOW), 1.0)
            }
        else -> low to high
    }
}

/** The places of the values that follow each other without a gap. */
internal fun chartRuns(values: List<Double?>): List<List<Int>> {
    val runs = mutableListOf<MutableList<Int>>()
    values.forEachIndexed { index, value ->
        if (value == null) return@forEachIndexed
        if (index == 0 || values[index - 1] == null) runs.add(mutableListOf())
        runs.last().add(index)
    }
    return runs
}

/** A sparkline with gaps, a range of its own or a wash that fades. A null in [values] is a gap that keeps its place. */
@Composable
internal fun ChartRuns(
    values: List<Double?>,
    chosen: Int?,
    marksGaps: Boolean,
    ink: Color,
    modifier: Modifier,
) {
    val style = DSTheme.component("charts")
    val range = style.option("range")
    val area = style.option("area")
    val smooth = style.option("line") == "smooth"
    val slotWide = style.option("gapWidth") == "slot"
    val line = style.sizeBetween("stroke") ?: style.stroke("stroke")
    val dot = (style.sizeBetween("dot") ?: DSTheme.space.sm) / 2
    val fade = style.sizeBetween("fade")?.value ?: WASH
    // `full` keeps clear of the edge on all sides, the others only above and below.
    val beside = if (range == "full") DSTheme.space.xs else 0.dp
    val above = if (range == "full") DSTheme.space.xs else style.sizeBetween("inset") ?: DSTheme.space.xs
    val gapColor = DSTheme.colors.danger.let { it.copy(alpha = it.alpha * WASH) }
    val runs = remember(values) { chartRuns(values) }
    val marked = min(values.lastIndex, chosen ?: values.lastIndex)
    Spacer(
        modifier.drawBehind {
            mirroredInRtl {
                val left = beside.toPx()
                val top = above.toPx()
                val width = size.width - left * 2f
                val tall = size.height - top * 2f
                val step = if (values.size > 1) width / values.lastIndex else width

                fun x(index: Int): Float = if (values.size > 1) left + index * step else size.width / 2f
                if (marksGaps) {
                    val wide = if (slotWide) width / values.size else step
                    values.forEachIndexed { index, value ->
                        if (value != null) return@forEachIndexed
                        val from = (x(index) - wide / 2f).coerceAtLeast(0f)
                        val to = (x(index) + wide / 2f).coerceAtMost(size.width)
                        drawRect(gapColor, Offset(from, 0f), Size(max(to - from, 1f), size.height))
                    }
                }
                if (runs.isEmpty()) return@mirroredInRtl
                val (low, high) = chartRange(range, values.filterNotNull())

                fun place(index: Int): Offset {
                    val share = if (high > low) (((values[index] ?: low) - low) / (high - low)).toFloat() else 0.5f
                    return Offset(x(index), top + (1f - share) * tall)
                }
                runs.forEach { run ->
                    val dots = run.map(::place)
                    if (dots.size == 1) {
                        drawCircle(ink, line.toPx(), dots.first())
                        return@forEach
                    }
                    val path = linePath(dots, smooth)
                    if (area != "none") wash(path, dots, ink, fades = area == "fade", strength = fade, foot = top + tall)
                    drawPath(path, ink, style = Stroke(line.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                if (values[marked] != null) drawCircle(ink, dot.toPx(), place(marked))
            }
        },
    )
}

/** What lies under a [line] through [dots]: even down to [foot], or fading from the chart's top to nothing at its edge. */
private fun DrawScope.wash(
    line: Path,
    dots: List<Offset>,
    ink: Color,
    fades: Boolean,
    strength: Float,
    foot: Float,
) {
    val end = if (fades) size.height else foot
    val under =
        Path().apply {
            addPath(line)
            lineTo(dots.last().x, end)
            lineTo(dots.first().x, end)
            close()
        }
    if (fades) {
        val colors = listOf(ink.copy(alpha = ink.alpha * strength), ink.copy(alpha = 0f))
        drawPath(under, Brush.verticalGradient(colors, startY = 0f, endY = size.height))
    } else {
        drawPath(under, ink, alpha = WASH)
    }
}

/** What stands in one place of a strip: its [color], or null for a gap, and stripes when it was not measured. */
internal class ChartPart(
    val color: Color?,
    val unknown: Boolean,
)

/** One part for each point, all as large as each other. */
@Composable
internal fun ChartStrip(
    parts: List<ChartPart>,
    modifier: Modifier,
) {
    val corner = DSTheme.component("charts").sizeBetween("stripCorner") ?: DSTheme.space.xxs
    val ink = DSTheme.colors.text
    Spacer(
        modifier.drawBehind {
            mirroredInRtl {
                val gap = (if (parts.size > MANY_PARTS) 0.5.dp else 1.dp).toPx()
                val width = stripWidth(size.width, parts.size, gap)
                val round = CornerRadius(min(corner.toPx(), width / 2f))
                parts.forEachIndexed { index, part ->
                    val at = Offset(index * (width + gap), 0f)
                    val place = Size(width, size.height)
                    if (part.unknown) {
                        val shape = Path().apply { addRoundRect(RoundRect(at.x, 0f, at.x + width, size.height, round)) }
                        clipPath(shape) { stripes(ink, at, place) }
                    } else if (part.color != null) {
                        drawRoundRect(part.color, at, place, round)
                    }
                }
            }
        },
    )
}

/** How wide each of [count] parts is in [room], [gap] apart. */
internal fun stripWidth(
    room: Float,
    count: Int,
    gap: Float,
): Float = ((room - gap * (count - 1)) / count).coerceAtLeast(0.5f)

/** Bars of `barWidth: share`, which have no room of their own between them. */
internal class ShareBars(
    val points: List<DSChartsPoint>,
    /** Of each bar. */
    val colors: List<Color>,
    /** Of the stripes. */
    val ink: Color,
    /** Of a bar of zero. Null draws none. */
    val zero: Color?,
    val zeroHeight: Dp,
    /** The setting `baseline`, and its line. */
    val baseline: String,
    val line: Color,
    val lineWidth: Dp,
    val corner: Dp,
    /** Kept free over the bars. */
    val top: Dp,
) {
    private val most = points.maxOfOrNull { it.value ?: 0.0 } ?: 0.0

    /** The least height of a bar that is not zero. */
    private val least = if (baseline == "on") 1.5.dp else if (baseline == "under") 0.dp else zeroHeight

    /** The room under the bars. */
    fun foot(): Dp = if (baseline == "on") lineWidth else 0.dp

    /** How many pixels high the bar of [point] is in a drawing of [tall] pixels, or null where nothing stands. */
    fun height(
        point: DSChartsPoint,
        tall: Float,
        scope: Density,
    ): Float? =
        with(scope) {
            val value = point.value ?: return null
            if (value <= 0.0) return if (zero == null) null else zeroHeight.toPx()
            max(least.toPx(), (value / most).toFloat() * (tall - foot().toPx() - top.toPx()))
        }
}

/** [bars] over the whole of the place. */
internal fun DrawScope.drawShares(bars: ShareBars) {
    if (bars.points.isEmpty()) return
    val slot = size.width / bars.points.size
    val wide = slot * SHARE
    val round = CornerRadius(min(bars.corner.toPx(), wide / 2f))
    val foot = size.height - bars.foot().toPx()
    // A line that the bars reach over is behind everything.
    if (bars.baseline == "under") footLine(bars.line, bars.lineWidth)
    bars.points.forEachIndexed { index, point ->
        if (point.unknown) stripes(bars.ink, Offset(slot * index, 0f), Size(slot, size.height))
    }
    bars.points.forEachIndexed { index, point ->
        val tall = bars.height(point, size.height, this) ?: return@forEachIndexed
        val at = Offset(slot * index + (slot - wide) / 2f, foot - tall)
        if ((point.value ?: 0.0) > 0.0) {
            drawRoundRect(bars.colors[index], at, Size(wide, tall), round)
        } else if (bars.zero != null) {
            drawRect(bars.zero, at, Size(wide, tall))
        }
    }
    if (bars.baseline == "on") footLine(bars.line, bars.lineWidth)
}

/** A line along the foot of the place. */
internal fun DrawScope.footLine(
    color: Color,
    width: Dp,
) {
    val y = size.height - width.toPx() / 2f
    drawLine(color, Offset(0f, y), Offset(size.width, y), width.toPx())
}

/** How much of its place a bar of `barWidth: share` takes. */
internal const val SHARE = 0.7f

/** How strong a wash under a sparkline is, and the mark of a gap. */
internal const val WASH = 0.14f

/** What `range` adds above the highest value, and below the lowest where that is more. */
private const val MORE = 0.15
private const val MORE_BELOW = 0.25

/** From here on the parts of a strip stand closer. */
private const val MANY_PARTS = 70

private val STRIPES_STEP = 5.dp
private const val STRIPES_GROUND = 0.05f
private const val STRIPES_LINE = 0.10f
