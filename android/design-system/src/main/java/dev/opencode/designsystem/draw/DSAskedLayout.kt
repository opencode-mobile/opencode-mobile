package dev.opencode.designsystem.draw

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.theme.DSTheme

// A parent such as a Grid asks each item how narrow it gets and how high it will be, before it measures any of them. Unless told
// otherwise Compose answers by measuring with stand-ins, which are as wide as they may be, and that is wrong for many layouts here.

/** Measures a part of a [DSAskedLayout]. While it [isAsked], nothing may be noted: the layout may be measured in another way after. */
internal class Take(
    val isAsked: Boolean,
) {
    operator fun invoke(
        part: Measurable,
        room: Constraints,
    ): Placeable {
        if (!isAsked) return part.measure(room)
        val most = part.maxIntrinsicWidth(Constraints.Infinity).coerceIn(room.minWidth, room.maxWidth)
        return part.measure(room.copy(maxWidth = most))
    }
}

/** The parts of a [DSAskedLayout], one list for each content. */
internal typealias Parts = List<List<IntrinsicMeasurable>>

/**
 * A [Layout] that also answers a parent that asks first. [measure] measures its parts with the [Take] it is given: when it is only
 * asked for a height, a part is then no wider than it wants to be. The other answers are for a layout that cannot be measured
 * without a width, or that notes something while it is measured.
 */
@Composable
internal fun DSAskedLayout(
    contents: List<@Composable () -> Unit>,
    modifier: Modifier = Modifier,
    narrowest: (Density.(Parts) -> Int)? = null,
    widest: (Density.(Parts) -> Int)? = null,
    height: (Density.(Parts, width: Int) -> Int)? = null,
    measure: MeasureScope.(List<List<Measurable>>, Constraints, Take) -> MeasureResult,
) = Layout(contents, modifier, AskedPolicy(narrowest, widest, height, measure))

private class AskedPolicy(
    private val narrowest: (Density.(Parts) -> Int)?,
    private val widest: (Density.(Parts) -> Int)?,
    private val height: (Density.(Parts, Int) -> Int)?,
    private val measure: MeasureScope.(List<List<Measurable>>, Constraints, Take) -> MeasureResult,
) : MultiContentMeasurePolicy {
    private val asked =
        MultiContentMeasurePolicy { parts, constraints ->
            measure(parts, constraints, Take(isAsked = true))
        }

    override fun MeasureScope.measure(
        measurables: List<List<Measurable>>,
        constraints: Constraints,
    ): MeasureResult = measure(measurables, constraints, Take(isAsked = false))

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: Parts,
        height: Int,
    ): Int = narrowest?.invoke(this, measurables) ?: with(asked) { minIntrinsicWidth(measurables, height) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: Parts,
        height: Int,
    ): Int = widest?.invoke(this, measurables) ?: with(asked) { maxIntrinsicWidth(measurables, height) }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: Parts,
        width: Int,
    ): Int {
        val room = if (width == Constraints.Infinity) maxIntrinsicWidth(measurables, width) else width
        return height?.invoke(this, measurables, room) ?: with(asked) { minIntrinsicHeight(measurables, room) }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: Parts,
        width: Int,
    ): Int = minIntrinsicHeight(measurables, width)
}

/**
 * Answers for something that is composed only once its room is known, and which Compose cannot ask: it gets as narrow as [least]. It
 * does not know its height before it is measured, so it says 0 and the parent goes by the height that it turns out to have.
 */
internal fun Modifier.saysItsWidth(
    least: Dp,
    most: Dp = least,
): Modifier = then(SaidWidth({ least.roundToPx() }, { most.roundToPx() }))

/** The same for one whose [least] in pixels takes some work, which is done only when a parent asks. */
internal fun Modifier.saysItsWidth(least: Density.() -> Int): Modifier = then(SaidWidth(least, least))

/** The least for what is as wide as its place and has any content: three touch sizes, and more as the text grows. */
@Composable
internal fun leastForAnything(): Dp = DSTheme.size.touch * 3 * LocalDensity.current.fontScale.coerceAtLeast(1f)

private class SaidWidth(
    private val least: Density.() -> Int,
    private val most: Density.() -> Int,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = least()

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = most()

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = 0

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = 0
}

/** The width a parent asks about, for a layout inside a sideways scroll, which hides it. Null while nobody asks. */
internal class AskedRoom {
    var width: Int? = null
}

/** Lets [asked] know the room, outside of the scroll. [measured] measures the row, and says how wide its place is. */
internal class RoomForScroll(
    private val asked: AskedRoom,
    private val measured: MeasureScope.(Measurable, Constraints) -> MeasureResult = { row, constraints ->
        val placeable = row.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    },
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult = measured(measurable, constraints)

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = measurable.minIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = measurable.maxIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = heightIn(width) { measurable.minIntrinsicHeight(width) }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = heightIn(width) { measurable.maxIntrinsicHeight(width) }

    private fun heightIn(
        width: Int,
        height: () -> Int,
    ): Int {
        asked.width = width.takeIf { it != Constraints.Infinity }
        return try {
            height()
        } finally {
            asked.width = null
        }
    }
}
