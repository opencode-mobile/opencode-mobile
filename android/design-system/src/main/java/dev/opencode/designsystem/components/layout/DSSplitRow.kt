package dev.opencode.designsystem.components.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.GlyphRoom
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSSplitRowAlign { center, top }

enum class DSSplitRowGap { regular, tight, none }

enum class DSSplitRowGlyphEdge { none, start, end, both }

/**
 * One line with the items of [start] at its start and those of [end] at its end. When the two do not fit side by side, [end]
 * goes on a line of its own below, still at the row's end, and a group wider than the row wraps. A gap of `none` is for
 * `tertiary` icon buttons, and [glyphEdge] puts the glyph of the one at that end, not its shape, on the row's edge.
 */
@Composable
fun DSSplitRow(
    start: @Composable () -> Unit,
    end: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    align: DSSplitRowAlign = DSSplitRowAlign.center,
    startGap: DSSplitRowGap = DSSplitRowGap.regular,
    endGap: DSSplitRowGap = DSSplitRowGap.regular,
    glyphEdge: DSSplitRowGlyphEdge = DSSplitRowGlyphEdge.none,
) {
    val style = DSTheme.component("splitRow")
    val gaps = style.gap(startGap) to style.gap(endGap)
    val between = style.space("between")
    val lineGap = style.space("lineGap")
    val startOut = glyphEdge == DSSplitRowGlyphEdge.start || glyphEdge == DSSplitRowGlyphEdge.both
    val endOut = glyphEdge == DSSplitRowGlyphEdge.end || glyphEdge == DSSplitRowGlyphEdge.both
    DSAskedLayout(
        contents = listOf(start, end),
        modifier = modifier,
        narrowest = { parts -> parts.flatten().maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0 },
    ) { (starts, ends), constraints, take ->
        val hangStart = if (startOut) glyphRoom(starts.firstOrNull()) else 0
        val hangEnd = if (endOut) glyphRoom(ends.lastOrNull()) else 0
        val loose = Constraints(maxWidth = constraints.maxWidth)
        // An item that would wrap to fit, such as a Button Group, still counts in full. Asked before measuring: an item asked
        // afterwards wants to be measured again, without end.
        val wanted = (starts + ends).map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val placed =
            (starts + ends).zip(wanted) { item, width ->
                take(item, if (item.parentData == HugsRow) loose.copy(maxWidth = hugging(width, loose.maxWidth)) else loose)
            }
        val first = placed.take(starts.size)
        val last = placed.drop(starts.size)
        val lines =
            splitLines(
                // What hangs over the edge takes no room in the row.
                start = first.mapIndexed { index, item -> item.width - if (index == 0) hangStart else 0 },
                end = last.mapIndexed { index, item -> item.width - if (index == last.lastIndex) hangEnd else 0 },
                room = if (constraints.hasBoundedWidth) constraints.maxWidth else null,
                startGap = gaps.first.roundToPx(),
                endGap = gaps.second.roundToPx(),
                between = between.roundToPx(),
                full = wanted.zip(first + last) { width, item -> maxOf(width, item.width) }.sum() - hangStart - hangEnd,
            )
        val items = first + last
        val heights = lines.map { line -> line.maxOf { items[it.index].height } }
        val widest = lines.maxOfOrNull { line -> line.last().let { it.x + it.width } } ?: 0
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.constrainWidth(widest)
        val down = lineGap.roundToPx()
        val height = constraints.constrainHeight(heights.sum() + down * (lines.size - 1).coerceAtLeast(0))
        layout(width, height) {
            var y = 0
            lines.forEachIndexed { number, line ->
                line.forEach { spot ->
                    val item: Placeable = items[spot.index]
                    val lower = if (align == DSSplitRowAlign.center) (heights[number] - item.height) / 2 else 0
                    item.placeRelative(spot.x - if (spot.index == 0) hangStart else 0, y + lower)
                }
                y += heights[number] + down
            }
        }
    }
}

/** Marks an item that fills the width anywhere else, such as Tabs that scroll. In a Split Row it is as wide as its content. */
internal object HugsRow : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this@HugsRow
}

/** The most room for an item that [wants] this much of a row with [room]. */
internal fun hugging(
    wants: Int,
    room: Int,
): Int = wants.coerceAtMost(room)

internal fun DSComponentStyle.gap(gap: DSSplitRowGap): Dp =
    when (gap) {
        DSSplitRowGap.regular -> space("gap")
        DSSplitRowGap.tight -> space("gapTight")
        DSSplitRowGap.none -> 0.dp
    }

private fun Density.glyphRoom(item: Measurable?): Int = (item?.parentData as? GlyphRoom)?.room?.roundToPx() ?: 0

/** Where the item at [index], counted through both groups, stands on its line. */
internal data class SplitSpot(
    val index: Int,
    val x: Int,
    val width: Int,
)

/**
 * The lines of a row [room] wide, from the widths of both groups' items: one line when they fit with [between] in the middle, else
 * the [start] group's and then the [end] group's, which stand at the row's end. [full] is what all items want together, when some
 * have wrapped to be narrower. Without a [room] everything fits.
 */
internal fun splitLines(
    start: List<Int>,
    end: List<Int>,
    room: Int?,
    startGap: Int,
    endGap: Int,
    between: Int,
    full: Int = start.sum() + end.sum(),
): List<List<SplitSpot>> {
    fun total(
        widths: List<Int>,
        gap: Int,
    ) = widths.sum() + gap * (widths.size - 1).coerceAtLeast(0)

    fun line(
        widths: List<Int>,
        from: Int,
        gap: Int,
        x: Int,
    ): List<SplitSpot> {
        var at = x
        return widths.mapIndexed { index, width -> SplitSpot(from + index, at, width).also { at += width + gap } }
    }
    val middle = if (start.isEmpty() || end.isEmpty()) 0 else between
    val natural = total(start, startGap) + middle + total(end, endGap)
    val width = room ?: natural
    if (room == null || natural - start.sum() - end.sum() + full <= width) {
        val both = line(start, 0, startGap, 0) + line(end, start.size, endGap, width - total(end, endGap))
        return listOf(both).filter { it.isNotEmpty() }
    }

    fun wrapped(
        widths: List<Int>,
        from: Int,
        gap: Int,
        atEnd: Boolean,
    ): List<List<SplitSpot>> {
        val lines = mutableListOf<MutableList<Int>>()
        widths.forEach { item ->
            if (lines.isEmpty() || total(lines.last() + item, gap) > width) lines += mutableListOf(item) else lines.last() += item
        }
        var index = from
        return lines.map { items ->
            line(items, index, gap, if (atEnd) width - total(items, gap) else 0).also { index += items.size }
        }
    }
    return wrapped(start, 0, startGap, atEnd = false) + wrapped(end, start.size, endGap, atEnd = true)
}
