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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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
import kotlinx.coroutines.flow.first

enum class DSTabsWidth { scroll, fill }

/** [trailingIcon] is a small mark after the label, part of the tab and no target of its own. */
class DSTabsItem(
    val label: String,
    val enabled: Boolean = true,
    val trailingIcon: DSGlyph? = null,
)

/** Switches between views inside one screen. With `scroll` the selected tab stays in view; `fill` shares the width. */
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
    val room = with(LocalDensity.current) { scrollInset.roundToPx() } * 2
    val spans = remember(items) { mutableStateMapOf<Int, IntRange>() }
    val motion = DSTheme.motion
    if (!fill) {
        LaunchedEffect(selected, items, motion) {
            val span = snapshotFlow { spans[selected]?.takeIf { scroll.viewportSize > 0 } }.first { it != null } ?: return@LaunchedEffect
            when {
                span.first < scroll.value -> scroll.animateScrollTo(span.first, motion.standardSpec())
                span.last > scroll.value + scroll.viewportSize ->
                    scroll.animateScrollTo(span.last - scroll.viewportSize, motion.standardSpec())
            }
        }
    }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                // Under the tabs, so the selected one's underline or block covers it.
                .bottomRule(rule, ruleColor)
                .then(
                    if (fill) {
                        Modifier
                    } else {
                        Modifier
                            .scrollsAcross(
                                scroll,
                            ).showsFocus(scroll, Orientation.Horizontal)
                            .padding(horizontal = scrollInset)
                    },
                ).height(IntrinsicSize.Min)
                .padding(vertical = if (pill && style.option("itemHeight") == "auto") space.xs else space.none)
                .selectableGroup()
                .semantics { accessibilityLabel?.let { contentDescription = it } },
        horizontalArrangement = Arrangement.spacedBy(if (pill || indicator == "none") style.space("gap") else space.none),
    ) {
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
                        .then(if (fill) Modifier.weight(1f) else Modifier)
                        .then(if (pill) Modifier else Modifier.fillMaxHeight())
                        .onPlaced {
                            val start = it.positionInParent().x.toInt()
                            // With the room on both sides, so the first and last tab scroll to the very ends.
                            spans[index] = start..start + it.size.width + room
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
