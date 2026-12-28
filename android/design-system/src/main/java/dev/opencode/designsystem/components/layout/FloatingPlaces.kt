package dev.opencode.designsystem.components.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.actions.BarLabels
import dev.opencode.designsystem.components.actions.BarSpot
import dev.opencode.designsystem.components.actions.LocalDSBarSpot
import dev.opencode.designsystem.theme.DSTheme

/** Where a Floating Action Button stands in a corner of a Screen Scaffold: clear of the side of the screen, or touching it. */
enum class DSScreenScaffoldFloatingEdge { inset, attached }

/** The side of the screen that a Floating Action Button here touches: true for the end, false for the start, null for none. */
internal val LocalDSAttachedAtEnd = staticCompositionLocalOf<Boolean?> { null }

/** What stands in a floating place of a scaffold, from the bottom up: [bar], a row, and over it the corners and the [center] on one line. */
internal class FloatingStack(
    /** The top of what they stand on, [first] under the lowest of them. */
    floor: Int,
    first: Int,
    private val gap: Int,
    private val bar: Int,
    private val start: Int,
    private val center: Int,
    private val end: Int,
    /** Whether the middle has no room between the corners. */
    centerIsAbove: Boolean,
    /** What a row with a field rises to: the top of the keyboard, or of a bar on it. Null without a keyboard. */
    rise: Int? = null,
) {
    private val rest = floor - first

    /** The top of the row at rest and where it is now. */
    private val barAtRest = rest - bar
    val barTop: Int = if (rise == null || bar == 0) barAtRest else minOf(barAtRest, rise - gap - bar)
    val hasRisen: Boolean = barTop < barAtRest
    private val line = if (bar > 0) barAtRest - gap else rest
    val startTop: Int = line - start
    val endTop: Int = line - end
    private val corners = maxOf(start, end)
    val centerTop: Int = line - center - if (centerIsAbove && corners > 0) corners + gap else 0

    /** Whether something of this height that starts at [top] is covered: by the row that has risen, or by the keyboard from [edge] on. */
    fun hides(
        top: Int,
        height: Int,
        edge: Int?,
    ): Boolean = height == 0 || hasRisen && top + height > barTop || edge != null && top >= edge

    /** The highest that shows, or null when nothing does. [edge] is where the keyboard starts. */
    fun top(edge: Int?): Int? =
        buildList {
            if (!hides(startTop, start, edge)) add(startTop)
            if (!hides(endTop, end, edge)) add(endTop)
            if (!hides(centerTop, center, edge)) add(centerTop)
            if (bar > 0 && (hasRisen || edge == null || barTop < edge)) add(barTop)
        }.minOrNull()
}

/** Whether something [center] wide does not fit in the middle of [room] between [start] and [end], [gap] from both. */
internal fun centerGoesAbove(
    start: Int,
    center: Int,
    end: Int,
    room: Int,
    gap: Int,
): Boolean {
    if (center == 0 || start == 0 && end == 0) return false
    val side = maxOf(start, end)
    return center + 2 * (side + gap) > room
}

/** The fields in a floating row, which make it rise with the keyboard. */
@Stable
internal class RowFields {
    private var count by mutableIntStateOf(0)
    val hasAny: Boolean get() = count > 0

    @Composable
    fun Note() =
        DisposableEffect(this) {
            count++
            onDispose { count-- }
        }
}

internal val LocalDSRowFields = staticCompositionLocalOf<RowFields?> { null }

/** On what takes the room that the others in a floating row leave. A field, a button with the width `fill` and a row that scrolls do so by themselves. */
fun Modifier.dsFillsRow(): Modifier = then(FillsRow)

internal data object FillsRow : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this@FillsRow
}

/** The parts of `floatingBar` or `floatingTop` beside each other. Buttons in it lose their labels before a field gets too narrow. */
@Composable
internal fun FloatingRow(
    fields: RowFields,
    content: @Composable () -> Unit,
) {
    val labels = remember { BarLabels() }
    val space = DSTheme.space.sm
    val spot = BarSpot(labels, order = 0, height = null, glyphSize = DSTheme.size.iconMd)
    Layout(
        content = {
            CompositionLocalProvider(LocalDSRowFields provides fields, LocalDSBarSpot provides spot, content = content)
        },
    ) { parts, constraints ->
        val gap = space.roundToPx()
        val gaps = gap * (parts.size - 1).coerceAtLeast(0)
        val fill = parts.filter { it.parentData == FillsRow }
        val own = parts - fill.toSet()
        if (!labels.isEmpty) {
            val least = if (fields.hasAny) LEAST_FIELD.roundToPx() else 0
            labels.fit(own.sumOf { it.maxIntrinsicWidth(Constraints.Infinity) } + gaps + least * fill.size, constraints.maxWidth)
        }
        var left = constraints.maxWidth - gaps
        val loose = Constraints(maxHeight = constraints.maxHeight)
        val measured =
            own.associateWith { part ->
                part.measure(loose.copy(maxWidth = left.coerceAtLeast(0))).also { left -= it.width }
            } + fill.associateWith { it.measure(Constraints.fixedWidth((left.coerceAtLeast(0)) / fill.size)) }
        val all = parts.map(measured::getValue)
        val height = all.maxOfOrNull { it.height } ?: 0
        layout(constraints.maxWidth, height) {
            var x = 0
            all.forEach {
                it.placeRelative(x, (height - it.height) / 2)
                x += it.width + gap
            }
        }
    }
}

/** Leaves [height] free above the content. Read while measuring, so a change needs no new composition. */
internal fun Modifier.topRoom(height: () -> Int): Modifier =
    layout { measurable, constraints ->
        val room = height()
        val placeable = measurable.measure(constraints.offset(vertical = -room))
        layout(placeable.width, constraints.constrainHeight(placeable.height + room)) { placeable.place(0, room) }
    }

private val LEAST_FIELD = 160.dp
