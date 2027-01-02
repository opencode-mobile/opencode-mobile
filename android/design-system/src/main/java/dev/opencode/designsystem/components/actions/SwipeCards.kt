package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.LocalDSPressHook
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.around
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsPointer
import dev.opencode.designsystem.draw.dsPressTint
import dev.opencode.designsystem.draw.hoverOpacity
import dev.opencode.designsystem.draw.indication
import dev.opencode.designsystem.draw.ofWordsOn
import dev.opencode.designsystem.draw.overlayOpacity
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** An action with `shape: card` is a button beside the row: at least [width] wide, with [gap] at its sides and [inset] above and below. */
@Immutable
internal data class CardSizes(
    val width: Dp,
    val pad: Dp,
    val gap: Dp,
    val inset: Dp,
    val radius: Dp,
    /** `labelFit: shrink`: a card keeps its [width] whatever its label is. */
    val shrinksLabel: Boolean = false,
)

/** The actions of one side and how wide each is at rest. */
internal class CardSide(
    val actions: List<Measurable>,
    val widths: List<Int>,
)

/** How wide the cards of one side are at rest: what each needs, and less where all of them would take too much of the [row]. */
internal fun Density.cardWidths(
    actions: List<Measurable>,
    sizes: CardSizes,
    row: Int,
): List<Int> {
    if (actions.isEmpty()) return emptyList()
    val gap = sizes.gap.roundToPx()
    // A width with the room beside it is one length, so that it is as wide as the two together at every density.
    val least = (sizes.width + sizes.gap * 2).roundToPx() - gap * 2
    return cardWidths(
        wanted = actions.map { if (sizes.shrinksLabel) least else maxOf(least, it.maxIntrinsicWidth(Constraints.Infinity)) },
        room = row - gap * (actions.size + 1),
        most = (row * MOST_OF_ROW).toInt(),
        least = least,
    )
}

/** Several cards share [most] of the row where they want more. One by itself has all the [room], since only its words would be cut. */
internal fun cardWidths(
    wanted: List<Int>,
    room: Int,
    most: Int,
    least: Int,
): List<Int> {
    val all = room.coerceAtLeast(0)
    return when {
        wanted.size == 1 -> listOf(wanted.first().coerceAtMost(all))
        wanted.sum() <= minOf(most, all) -> wanted
        else -> wanted.map { minOf(least, most / wanted.size, all / wanted.size) }
    }
}

/**
 * The widths of the cards of one side with the row [shift] pixels off it. With [grows] they share the room there is, and when the outermost
 * is to be done it has all of it.
 */
internal fun shownCards(
    widths: List<Int>,
    shift: Int,
    gap: Int,
    outer: Int,
    grows: Boolean,
    committed: Boolean,
): List<Int> {
    if (committed && shift > 0) return List(widths.size) { if (it == outer) (shift - gap * 2).coerceAtLeast(0) else 0 }
    if (!grows) return widths
    val room = (shift - gap * (widths.size + 1)).coerceAtLeast(0)
    val all = widths.sum().coerceAtLeast(1)
    return widths.map { it * room / all }
}

/** Lays out the row and the cards beside it. They keep their place at the row's outer edge while it moves. */
internal fun MeasureScope.placeCards(
    row: Placeable,
    leading: CardSide,
    trailing: CardSide,
    state: DSSwipeActionsState,
    sizes: CardSizes,
    grows: Boolean,
): MeasureResult {
    val gap = sizes.gap.roundToPx()
    val inset = sizes.inset.roundToPx()
    val height = (row.height - inset * 2).coerceAtLeast(0)

    fun opening(widths: List<Int>) = if (widths.isEmpty()) 0 else widths.sum() + gap * (widths.size + 1)
    state.leadingWidth = opening(leading.widths)
    state.trailingWidth = opening(trailing.widths)
    val shift = state.shiftNow().roundToInt()

    fun shown(
        side: CardSide,
        edge: DSSwipeActionsEdge,
        outer: Int,
    ): List<Placeable> {
        val off = if (shift.sign == edge.sign) abs(shift) else 0
        val widths = shownCards(side.widths, off, gap, outer, grows, state.committed)
        return side.actions.mapIndexed { index, it -> it.measure(Constraints.fixed(widths[index], height)) }
    }
    val leads = shown(leading, DSSwipeActionsEdge.leading, 0)
    val trails = shown(trailing, DSSwipeActionsEdge.trailing, trailing.widths.lastIndex)
    return layout(row.width, row.height) {
        // The order of placing is the order of focus.
        row.placeRelative(shift, 0, zIndex = 1f)
        var x = gap
        leads.forEach {
            it.placeRelative(x, inset)
            x += it.width + gap
        }
        x = row.width - trails.sumOf { it.width } - gap * trails.size
        trails.forEach {
            it.placeRelative(x, inset)
            x += it.width + gap
        }
    }
}

/** One card. Its ground is cut to its shape and not drawn in it, since the tint of a press is cut as well: one edge for both. */
@Composable
internal fun ActionCard(
    style: DSComponentStyle,
    sizes: CardSizes,
    action: DSSwipeAction,
    fill: DSFill,
    modifier: Modifier,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val hook = LocalDSPressHook.current
    val press = rememberDSPress(enabled)
    val shape = dsShape(sizes.radius)
    val state = DSTheme.state
    Box(
        modifier =
            modifier
                .dsPointer(enabled)
                .then(hook.around(shape, enabled))
                .dsFocusRing(press.focused, shape)
                .clip(shape)
                .background(fill.background)
                .dsPressTint(press, shape, fill.content, state.overlayOpacity(DSTheme.elevation.none), state.hoverOpacity())
                .clickable(
                    interactionSource = press.interactions,
                    indication = press.indication(DSOverTint(shape).ofWordsOn(fill)),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
    ) {
        OnFill(fill, press) {
            if (action.glyph == null) {
                Box(Modifier.fillMaxSize().padding(horizontal = sizes.pad), contentAlignment = Alignment.Center) {
                    ActionWords(style, action, labelColor(style, action))
                }
            } else {
                FittingAction(style, action, sizes.pad)
            }
        }
    }
}
