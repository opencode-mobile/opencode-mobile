package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.layout.HugsRow
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.designsystem.components.layout.LocalDSEdgeInset
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.scrollsAcross
import dev.opencode.designsystem.draw.showsFocus
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTabsLook
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull

enum class DSTabsWidth { scroll, fill }

/** [trailingIcon] is a small mark after the label, part of the tab and no target of its own. */
class DSTabsItem(
    val label: String,
    val enabled: Boolean = true,
    val trailingIcon: DSGlyph? = null,
)

/**
 * Switches between views inside one screen. With `scroll` the selected tab stays in view; `fill` shares the width. A label is never cut:
 * where one does not fit its share, the row is as with `scroll` until all of them fit again.
 */
@Composable
fun DSTabs(
    items: List<DSTabsItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    width: DSTabsWidth = DSTabsWidth.scroll,
    accessibilityLabel: String? = null,
    look: DSTabsLook? = null,
) {
    val scrollInset = LocalDSEdgeInset.current
    val style = DSTheme.component("tabs", look)
    val indicator = style.option("indicator")
    val pill = indicator == "pill"
    val colors = selectedColors(style.option("selectedColor"))
    val fill = width == DSTabsWidth.fill
    val space = DSTheme.space
    val rule = style.stroke("rule")
    val ruleColor = DSTheme.colors.border
    val mark = DSTheme.stroke.thick
    val shape = if (pill) style.shape("pillRadius") else dsShape(DSTheme.shape.none)
    val tall = style.tabHeight()
    // What stands on the text edge is the words, not the first item's padding.
    val wordsAtEdge = !fill && style.option("edge") == "label" && (indicator == "underline" || indicator == "none")
    val underWords = style.option("indicatorWidth") == "label"

    val scroll = rememberScrollState()
    val inset = with(LocalDensity.current) { scrollInset.roundToPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val spans = remember(items) { mutableStateMapOf<Int, IntRange>() }
    val motion = DSTheme.motion
    LaunchedEffect(selected, items, motion) {
        // Again when the tabs or the room for them change their size, so that the selected one stays in view.
        snapshotFlow { spans[selected]?.takeIf { scroll.viewportSize > 0 }?.let { it to scroll.viewportSize } }
            .filterNotNull()
            .collectLatest { (span, room) ->
                scrollToShow(span, scroll.value, room)?.let { scroll.animateScrollTo(it, motion.standardSpec()) }
            }
    }

    val gap = if (pill || indicator == "none") style.space("gap") else space.none
    val place =
        modifier
            .then(if (fill) Modifier else HugsRow)
            .fillMaxWidth()
            // Under the tabs, so the selected one's underline or block covers it.
            .bottomRule(rule, ruleColor)
            .scrollsAcross(scroll)
            .showsFocus(scroll, Orientation.Horizontal)
            .padding(horizontal = scrollInset)
            .height(IntrinsicSize.Min)
            .padding(vertical = if (pill && style.option("itemHeight") == "auto") space.xs else space.none)
            .selectableGroup()
            .semantics { accessibilityLabel?.let { contentDescription = it } }
    TabRow(fill, gap, moreAtEnds = (style.space("padX") - space.xs) * 2, place) {
        items.forEachIndexed { index, item ->
            val current = index == selected
            val padX = if (fill) space.xs else style.space("padX")
            EdgePressable(
                index = index,
                onClick = { onSelect(index) },
                background =
                    when {
                        current && pill -> style.pillFill(colors)
                        current && indicator == "block" -> colors.solid
                        else -> Color.Transparent
                    },
                contentColor =
                    when {
                        !current -> DSTheme.colors.textMuted
                        pill -> colors.onSoft
                        indicator == "block" -> colors.onSolid
                        else -> colors.on
                    },
                shape = shape,
                modifier =
                    Modifier
                        .then(if (pill) Modifier else Modifier.fillMaxHeight())
                        .onPlaced {
                            val across = it.parentLayoutCoordinates?.size?.width ?: 0
                            spans[index] = tabSpan(it.positionInParent().x.toInt(), it.size.width, across, inset, rtl)
                        }.semantics { this.selected = current }
                        .then(
                            if (current &&
                                indicator == "underline" &&
                                !underWords
                            ) {
                                Modifier.edgeRule(mark, top = false) { colors.on }
                            } else {
                                Modifier
                            },
                        ),
                enabled = item.enabled,
                role = Role.Tab,
            ) {
                Row(
                    modifier =
                        Modifier
                            .defaultMinSize(minHeight = tall)
                            .height(IntrinsicSize.Min)
                            .padding(
                                start = if (wordsAtEdge && index == 0) space.none else padX,
                                end = if (wordsAtEdge && index == items.lastIndex) space.none else padX,
                            ),
                    horizontalArrangement = Arrangement.spacedBy(space.sm, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val room = if (fill && item.trailingIcon != null) Modifier.weight(1f, fill = false) else Modifier
                    val line =
                        if (current && indicator == "underline" && underWords) {
                            Modifier.fillMaxHeight().edgeRule(mark, top = false) { colors.on }
                        } else {
                            Modifier
                        }
                    Box(room.then(line), Alignment.Center) {
                        DSLabel(
                            item.label,
                            style.text("text"),
                            Modifier.padding(vertical = space.xs),
                            maxLines = 1,
                            align = TextAlign.Center,
                        )
                    }
                    item.trailingIcon?.let {
                        if (pill) {
                            Spacer(Modifier.size(DSTheme.stroke.hairline, DSTheme.size.iconMd).background(DSTheme.colors.borderStrong))
                        }
                        DSGlyphMark(it, DSTheme.size.iconSm)
                    }
                }
            }
        }
    }
}

/** The tabs from the start, or with [fill] in equal parts of the room as long as every one fits its part. */
@Composable
private fun TabRow(
    fill: Boolean,
    gap: Dp,
    moreAtEnds: Dp,
    modifier: Modifier,
    tabs: @Composable () -> Unit,
) {
    if (!fill) return Row(modifier, Arrangement.spacedBy(gap)) { tabs() }
    Layout(tabs, modifier) { measurables, constraints ->
        // It scrolls, so the room it has is the least that it may take.
        val apart = gap.roundToPx()
        val own = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val widths = tabWidths(constraints.minWidth, own, apart, moreAtEnds.roundToPx())
        val placeables =
            measurables.mapIndexed { index, it ->
                it.measure(constraints.copy(minWidth = widths[index], maxWidth = Constraints.Infinity, minHeight = 0))
            }
        val wide = placeables.sumOf { it.width } + apart * (placeables.size - 1).coerceAtLeast(0)
        val high = placeables.maxOfOrNull { it.height } ?: 0
        layout(maxOf(wide, constraints.minWidth), maxOf(high, constraints.minHeight)) {
            var x = 0
            placeables.forEach {
                it.placeRelative(x, 0)
                x += it.width + apart
            }
        }
    }
}

/**
 * How wide each tab is that shares [room] with the others: equal parts, or when one of them needs more than its part, each what it needs
 * by itself, [own], and [more] for the padding that a row that scrolls has.
 */
internal fun tabWidths(
    room: Int,
    own: List<Int>,
    gap: Int,
    more: Int,
): List<Int> {
    if (own.isEmpty()) return emptyList()
    val shared = (room - gap * (own.size - 1)).coerceAtLeast(0)
    val part = shared / own.size
    if (own.any { it > part }) return own.map { it + more.coerceAtLeast(0) }
    val left = shared % own.size
    return own.indices.map { if (it < left) part + 1 else part }
}

/**
 * What of the row has to be in view to show a tab, counted from where reading starts, as the scroll is. The tab is [width] wide and
 * stands [x] from the left of tabs that are [across] wide together. The [inset] of the row counts on both sides, so that the first and
 * the last tab scroll to the very ends and none comes to rest outside the page's text edge.
 */
internal fun tabSpan(
    x: Int,
    width: Int,
    across: Int,
    inset: Int,
    rtl: Boolean,
): IntRange {
    val start = if (rtl) across - x - width else x
    return start..start + width + inset * 2
}

/** Where a row scrolled to [at], of which [view] shows, has to go to show [span], or null when it does. */
internal fun scrollToShow(
    span: IntRange,
    at: Int,
    view: Int,
): Int? =
    when {
        span.first < at -> span.first
        span.last > at + view -> span.last - view
        else -> null
    }

/** The least height of a tab in the page. One lower than `touch` still takes the touches around it, as every control does. */
@Composable
internal fun DSComponentStyle.tabHeight(): Dp =
    when (val word = option("itemHeight")) {
        "auto" -> if (option("indicator") == "pill") DSTheme.size.controlMd else DSTheme.size.touch
        else -> requireNotNull(DSTheme.size[word])
    }

/** The ground of the chosen tab with a pill round it. */
@Composable
internal fun DSComponentStyle.pillFill(colors: SelectedColors): Color =
    if (option("pillFill") == "subtle" && option("selectedColor") == "text") {
        onGlass(DSTheme.colors.bgSubtle, selected = true)
    } else {
        colors.soft
    }

private fun Modifier.bottomRule(
    width: Dp,
    color: Color,
): Modifier =
    drawBehind {
        val line = width.toPx()
        if (line > 0f) drawRect(color, Offset(0f, size.height - line), Size(size.width, line))
    }
