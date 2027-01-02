package dev.opencode.designsystem.components.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

/**
 * The answers to one question, each a Button or a Split Button, or one of them in what the caller puts round it: the first at the start,
 * the others at the end, always in the order of [actions]. The buttons give up side room in steps before the line breaks, and then the
 * last has a line of its own, as the style says. Only widths change, so an open menu, the focus and a press stay. All buttons of a row
 * have the same side room: a pill and a usual one do not stand in one row.
 */
@Composable
fun DSActionRow(
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) {
    val style = DSTheme.component("actionRow")
    val padStep = style.sizeBetween("padStep") ?: PAD_STEP
    val padLeast = style.sizeBetween("padLeast") ?: PAD_LEAST
    val menuLeast = style.sizeBetween("menuLeast") ?: MENU_LEAST
    val tightens = style.option("fit") == "tighten"
    val usual = DSTheme.component("button").buttonSides()
    val give = remember(padLeast, menuLeast, tightens, usual) { RowGive(padLeast, menuLeast, tightens, usual) }
    val gap = style.space("gap")
    val shares = style.option("overflow") == "share"
    val policy =
        remember(give, gap, padStep, padLeast, menuLeast, tightens, shares) {
            ActionRowPolicy(give, gap) {
                ActionRowRule(
                    gap = gap.value.toDouble(),
                    padX = give.side.value.toDouble(),
                    padStep = padStep.value.toDouble(),
                    padLeast = padLeast.value.toDouble(),
                    menuLeast = menuLeast.value.toDouble(),
                    tightens = tightens,
                    shares = shares,
                )
            }
        }
    CompositionLocalProvider(LocalDSRowGive provides give) { Layout(actions, modifier, policy) }
}

/** [rule] is asked for while measuring, since the side room of the buttons is known only then. */
private class ActionRowPolicy(
    private val give: RowGive,
    private val gap: Dp,
    private val rule: () -> ActionRowRule,
) : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val room = if (constraints.hasBoundedWidth) constraints.maxWidth / density.toDouble() else Double.POSITIVE_INFINITY
        val lines = rule().lines(room, measurables.map { widthsOf(it, give) }, pixel = 1 / density.toDouble())
        return placeLines(measurables, lines.map { line -> line.map { it.width } }, gap.roundToPx(), constraints)
    }

    /** What a Grid asks. Measured without an end, as it would be otherwise, the row says how wide it is on one line. */
    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = px(rule().narrowest(measurables.map { widthsOf(it, give) }))
}

/** What [action] needs, from how wide it would like to be, which is made of whole units, and from what a Split Button in it says: see [RowGive]. */
private fun Density.widthsOf(
    action: IntrinsicMeasurable,
    give: RowGive,
): ActionWidths {
    give.halves = null
    val width = action.maxIntrinsicWidth(Constraints.Infinity) / density.toDouble()
    val halves = give.halves ?: return ActionWidths((width - 2.0 * give.side.value).roundToInt().toDouble())
    // What the caller puts round the button, if that takes room.
    val round = (width - halves.width).roundToInt().toDouble()
    return ActionWidths(halves.label + halves.between + round, halves.menu, halves.least + halves.between + round)
}

/** Each child measured once in its width. One line has its free room after the first; of more lines each fills the row. */
private fun MeasureScope.placeLines(
    children: List<Measurable>,
    lines: List<List<Double>>,
    gap: Int,
    constraints: Constraints,
): MeasureResult {
    val isOne = lines.size == 1
    val natural = lines.firstOrNull()?.let { line -> line.sumOf { px(it) } + gap * (line.size - 1) } ?: 0
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.constrainWidth(natural)
    var next = 0
    val rows =
        lines.map { line ->
            val widths = line.map { px(it) }.toMutableList()
            // What rounding leaves over goes to the last of a line that fills the row.
            if (!isOne) widths[widths.lastIndex] = (width - widths.dropLast(1).sum() - gap * (widths.size - 1)).coerceAtLeast(0)
            widths.map { children[next++].measure(Constraints.fixedWidth(it)) }
        }
    val heights = rows.map { row -> row.maxOf { it.height } }
    val height = constraints.constrainHeight(heights.sum() + gap * (rows.size - 1).coerceAtLeast(0))
    return layout(width, height) {
        var y = 0
        rows.forEachIndexed { at, row ->
            val free = if (isOne) width - row.sumOf { it.width } - gap * (row.size - 1) else 0
            var x = 0
            row.forEachIndexed { index, child ->
                if (index == 1) x += free
                child.placeRelative(x, y + (heights[at] - child.height) / 2)
                x += child.width + gap
            }
            y += heights[at] + gap
        }
    }
}

private fun Density.px(units: Double): Int = (units * density).roundToInt()

/**
 * The least [room] beside a label, in pixels. A button's width, its sides, its line and its second half are each rounded by themselves,
 * which can take a pixel or two: they come off the room here, or the label would break for want of one.
 */
private fun Density.leastPx(room: Dp): Int = (room.toPx().toInt() - 1).coerceAtLeast(0)

/**
 * What the buttons of an Action Row give up when they get less room than they would like: the [side] room down to [sideLeast], and the
 * second half of a Split Button down to [menuLeast]. Null anywhere else, where a button keeps both. A button here answers a parent that
 * asks for its width in whole units, so that the row can tell its label from its side room.
 */
internal val LocalDSRowGive = staticCompositionLocalOf<RowGive?> { null }

internal class RowGive(
    private val padLeast: Dp,
    val menuLeast: Dp,
    val tightens: Boolean,
    usual: Dp,
) {
    /** The side room of the buttons of this row, which a pill or a look may have other than usual. */
    var side by mutableStateOf(usual)
        private set

    /** What the Split Button that was asked last is made of. Not a state: the row asks one child after the other, and reads it at once. */
    var halves: Halves? = null

    val sideLeast get() = leastOf(side)

    fun leastOf(own: Dp): Dp = if (tightens) minOf(own, padLeast) else own

    fun menuOf(own: Dp): Dp = if (tightens) minOf(own, menuLeast) else own

    @Composable
    fun Note(own: Dp) = SideEffect { if (side != own) side = own }

    /** In dp: the [label] on one line, what is [between] the halves, the second half, the [least] of the first, and all of it as it would like to be. */
    class Halves(
        val label: Double,
        val between: Double,
        val menu: Double,
        val least: Double,
        val width: Double,
    )
}

/**
 * The side room of a button in an Action Row: [full], and down to [least] when it gets less. [parts] is what stands beside the label, each
 * with its gap. The button would like to have its label on one line with the full side room, and can be as narrow as that with the least.
 */
internal data class RowSides(
    private val full: Dp,
    private val least: Dp,
    private val parts: List<Dp> = emptyList(),
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val side =
            if (constraints.hasBoundedWidth) {
                val free = constraints.maxWidth - measurable.maxIntrinsicWidth(Constraints.Infinity)
                (free / 2).coerceIn(leastPx(least), full.roundToPx())
            } else {
                full.roundToPx()
            }
        val content = measurable.measure(constraints.offset(horizontal = -2 * side))
        return layout(constraints.constrainWidth(content.width + 2 * side), content.height) { content.placeRelative(side, 0) }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = asked(measurable, full)

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = asked(measurable, least)

    private fun Density.asked(
        measurable: IntrinsicMeasurable,
        side: Dp,
    ): Int {
        val label = measurable.maxIntrinsicWidth(Constraints.Infinity) - parts.sumOf { it.roundToPx() }
        val units = wholeWidth(label / density.toDouble()) + parts.sumOf { wholeWidth(it.value.toDouble()) } + 2 * side.value
        return px(units)
    }
}

/**
 * The two halves of a Split Button in an Action Row, [between] apart, with a [line] there or nothing. The [second] is [most] wide, and
 * less when the [first] needs the room. The first takes the rest, and is never narrower than [least].
 */
@Composable
internal fun RowHalves(
    give: RowGive,
    most: Dp,
    between: Dp,
    least: Dp,
    modifier: Modifier = Modifier,
    first: @Composable () -> Unit,
    line: @Composable () -> Unit,
    second: @Composable () -> Unit,
) = Layout(
    content = {
        first()
        line()
        second()
    },
    modifier = modifier,
    measurePolicy = remember(give, most, between, least) { RowHalvesPolicy(give, most, between, least) },
)

private class RowHalvesPolicy(
    private val give: RowGive,
    private val most: Dp,
    private val between: Dp,
    private val least: Dp,
) : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val first = measurables.first()
        val apart = between.roundToPx()
        val widest = maxOf(first.maxIntrinsicWidth(Constraints.Infinity), least.roundToPx()) + apart + most.roundToPx()
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else maxOf(widest, constraints.minWidth)
        val free = width - apart - maxOf(first.minIntrinsicWidth(Constraints.Infinity), least.roundToPx())
        val end = free.coerceIn(leastPx(give.menuOf(most)), most.roundToPx()).coerceAtMost(width)
        val start = (width - apart - end).coerceAtLeast(0)

        fun Measurable.at(units: Int) = measure(Constraints(units, units, 0, constraints.maxHeight))
        val half = first.at(start)
        val lines = measurables.subList(1, measurables.lastIndex).map { it.at(apart) }
        val menu = measurables.last().at(end)
        return layout(width, constraints.constrainHeight(maxOf(half.height, menu.height))) {
            half.placeRelative(0, 0)
            lines.forEach { it.placeRelative(start, 0) }
            menu.placeRelative(start + apart, 0)
        }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int {
        val halves = halves(measurables.first().maxIntrinsicWidth(Constraints.Infinity), give.side, most)
        give.halves = halves
        return px(halves.width)
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = px(halves(measurables.first().minIntrinsicWidth(Constraints.Infinity), give.sideLeast, give.menuOf(most)).width)

    /** Turned into pixels once, as a whole, so that what is lost by rounding stays less than half a unit. */
    private fun Density.halves(
        first: Int,
        side: Dp,
        second: Dp,
    ): RowGive.Halves {
        val sides = 2.0 * side.value
        val label = (first / density - sides).roundToInt().toDouble()
        val apart = wholeWidth(between.value.toDouble())
        return RowGive.Halves(label, apart, second.value.toDouble(), least.value.toDouble(), maxOf(least.value.toDouble(), label + sides) + apart + second.value)
    }
}

/** What the steps are where the style says nothing. */
private val PAD_STEP = 12.dp
private val PAD_LEAST = 10.dp
private val MENU_LEAST = 36.dp
