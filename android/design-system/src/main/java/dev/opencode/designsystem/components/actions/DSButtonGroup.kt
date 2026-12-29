package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.layout.FillsRow
import dev.opencode.designsystem.components.layout.LocalDSEdgeInset
import dev.opencode.designsystem.components.layout.RowReach
import dev.opencode.designsystem.components.layout.ScrollsRow
import dev.opencode.designsystem.components.layout.pageMargin
import dev.opencode.designsystem.components.layout.rememberRowReach
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.here
import dev.opencode.designsystem.draw.scrollWithRoom
import dev.opencode.designsystem.spec.DSButtonGroupLook
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSButtonGroupAxis { row, stack }

enum class DSButtonGroupDistribution { hug, fill }

enum class DSButtonGroupLayout { wrap, scroll }

/** One button of a [DSButtonGroup]; the same content and states as [DSButton]. */
@Immutable
class DSButtonGroupItem(
    val label: String,
    val onClick: () -> Unit,
    val emphasis: DSButtonEmphasis = DSButtonEmphasis.primary,
    val leadingIcon: DSGlyph? = null,
    val trailingIcon: DSGlyph? = null,
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val words: DSButtonWords = DSButtonWords.shown,
    val leadingDot: Color? = null,
    val look: DSButtonLook? = null,
)

/**
 * Buttons that belong together. A style may join them into one shape, all of them or those with the [look] `joined`. A `row` with [layout] `scroll` keeps them on one line that
 * scrolls sideways, all drawn `compact`, and ignores [distribution] and [size]. In a `DSEdgeToEdge` it scrolls from edge to edge.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DSButtonGroup(
    buttons: List<DSButtonGroupItem>,
    modifier: Modifier = Modifier,
    axis: DSButtonGroupAxis = DSButtonGroupAxis.row,
    distribution: DSButtonGroupDistribution = DSButtonGroupDistribution.hug,
    size: DSButtonSize = DSButtonSize.regular,
    layout: DSButtonGroupLayout = DSButtonGroupLayout.wrap,
    accessibilityLabel: String? = null,
    look: DSButtonGroupLook? = null,
) {
    val style = DSTheme.component("buttonGroup", look)
    val attached = style.option("join") == "attached"
    // Joined buttons share one border.
    val gap = if (attached) -DSTheme.component("button").stroke("stroke") else style.space("gap")
    val fill = distribution == DSButtonGroupDistribution.fill
    val scrolls = layout == DSButtonGroupLayout.scroll && axis == DSButtonGroupAxis.row
    val shownSize = if (scrolls) DSButtonSize.compact else size
    val height = if (scrolls) style.size("scrollHeight") else null
    val reach = rememberRowReach()
    val group =
        modifier
            .then(
                if (scrolls && reach != null) {
                    ScrollsRow(reach)
                } else if (scrolls || fill) {
                    FillsRow
                } else {
                    Modifier
                },
            ).semantics {
                isTraversalGroup = true
                accessibilityLabel?.let { contentDescription = it }
            }
    val content: @Composable () -> Unit = {
        buttons.forEachIndexed { index, item ->
            key(index) { GroupButton(item, shownSize, height, attached, axis, first = index == 0, last = index == buttons.lastIndex) }
        }
    }
    when {
        axis == DSButtonGroupAxis.stack ->
            Column(
                modifier = group.then(if (fill) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max)),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) { content() }
        scrolls -> ScrollingRow(gap, LocalDSEdgeInset.current, reach, group, content)
        fill || attached -> ButtonRow(gap, fill, group, content)
        else ->
            FlowRow(
                modifier = group,
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) { content() }
    }
}

/** One line that scrolls. A button that gets focus comes into view clear of the edges. */
@Composable
private fun ScrollingRow(
    gap: Dp,
    inset: Dp,
    reach: RowReach?,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val room = focusRingRoom()
    val edge = if (reach == null) inset else pageMargin()
    Row(modifier.scrollWithRoom(room, inset, edge = room + edge, reach = reach), Arrangement.spacedBy(gap)) { content() }
}

@Composable
private fun GroupButton(
    item: DSButtonGroupItem,
    size: DSButtonSize,
    height: Dp?,
    attached: Boolean,
    axis: DSButtonGroupAxis,
    first: Boolean,
    last: Boolean,
) {
    val round = item.corners()
    ButtonBody(
        label = item.label,
        onClick = item.onClick,
        shape = if (attached) round.joined(axis, first, last) else round,
        modifier = Modifier,
        emphasis = item.emphasis,
        size = size,
        width = if (axis == DSButtonGroupAxis.stack) DSButtonWidth.fill else DSButtonWidth.hug,
        leadingIcon = item.leadingIcon,
        trailingIcon = item.trailingIcon,
        enabled = item.enabled,
        loading = item.loading,
        joined = attached,
        tight = true,
        ownHeight = height,
        words = item.words,
        look = item.look,
        leadingDot = item.leadingDot,
    )
}

/** The corners of a button with a look of its own are the look's. */
@Composable
internal fun DSButtonGroupItem.corners(): RoundedCornerShape = DSTheme.component("button", look.here()).shape("radius")

/** Only the group's outer corners stay round. */
private fun RoundedCornerShape.joined(
    axis: DSButtonGroupAxis,
    first: Boolean,
    last: Boolean,
): RoundedCornerShape {
    val row = axis == DSButtonGroupAxis.row
    return RoundedCornerShape(
        topStart = if (first) topStart else ZeroCornerSize,
        topEnd = if (if (row) last else first) topEnd else ZeroCornerSize,
        bottomEnd = if (last) bottomEnd else ZeroCornerSize,
        bottomStart = if (if (row) first else last) bottomStart else ZeroCornerSize,
    )
}

/**
 * One line of buttons, equally wide when it should [fill] the width. Otherwise each takes its natural width, and all
 * shrink when they do not fit.
 */
@Composable
private fun ButtonRow(
    gap: Dp,
    fill: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    // How far a button can give up its side padding, which its least width still counts in full.
    val give = (DSTheme.component("button").space("padX") - DSTheme.space.sm).coerceAtLeast(0.dp) * 2
    Layout(content, modifier) { measurables, constraints ->
        if (measurables.isEmpty()) return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        val gaps = gap.roundToPx() * (measurables.size - 1)
        val natural = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val bounded = constraints.hasBoundedWidth
        val room = if (bounded) (constraints.maxWidth - gaps).coerceAtLeast(0) else natural.sum()
        val widths =
            when {
                fill && bounded -> List(natural.size) { room * (it + 1) / natural.size - room * it / natural.size }
                fill -> natural.map { natural.max() }
                natural.sum() > room -> natural.shrunkTo(room)
                else -> natural
            }.withRoomForWords(measurables.map { it.minIntrinsicWidth(Constraints.Infinity) - give.roundToPx() })
        val height = measurables.zip(widths).maxOf { (button, width) -> button.minIntrinsicHeight(width) }
        val placeables =
            measurables.zip(widths).map { (button, width) ->
                button.measure(Constraints(minWidth = width, maxWidth = width, minHeight = height))
            }
        val total = (widths.sum() + gaps).coerceIn(constraints.minWidth, constraints.maxWidth)
        layout(total, constraints.constrainHeight(placeables.maxOf { it.height })) {
            var x = 0
            placeables.forEachIndexed { index, button ->
                // The button further right lies on top, so that no shadow falls on a neighbour.
                val order = if (layoutDirection == LayoutDirection.Rtl) placeables.size - index else index
                button.placeRelative(x, 0, zIndex = order.toFloat())
                x += button.width + gap.roundToPx()
            }
        }
    }
}

/** Widens the buttons whose longest word needs more, up to [least], and takes that from the others. As it was when there is no room for all. */
internal fun List<Int>.withRoomForWords(least: List<Int>): List<Int> {
    var missing = zip(least).sumOf { (width, word) -> (word - width).coerceAtLeast(0) }
    var spare = zip(least).sumOf { (width, word) -> (width - word).coerceAtLeast(0) }
    if (missing == 0 || missing > spare) return this
    return zip(least).map { (width, word) ->
        if (width <= word) {
            word
        } else {
            val taken = (missing.toLong() * (width - word) / spare).toInt()
            missing -= taken
            spare -= width - word
            width - taken
        }
    }
}

/** Takes the same from every width, since it is the padding that gives; in proportion when that would halve one. */
private fun List<Int>.shrunkTo(room: Int): List<Int> {
    val over = sum() - room
    val even = mapIndexed { index, width -> width - (over * (index + 1) / size - over * index / size) }
    val fair = zip(even).all { (natural, width) -> width * 2 >= natural }
    return if (fair) even else map { (it.toLong() * room / sum()).toInt() }
}
