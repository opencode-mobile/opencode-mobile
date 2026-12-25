package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSTabBarLabels { always, selected, none }

/** One place in a Tab Bar. [accessibilityLabel] can say more than the label, for example what the [badge] counts. */
class DSTabBarItem(
    val glyph: DSGlyph,
    val label: String,
    val badge: Int? = null,
    val accessibilityLabel: String = if (badge == null) label else "$label, $badge",
)

/** Switches between the main places of an app. A docked bar's fill reaches under the system navigation bar. */
@Composable
fun DSTabBar(
    items: List<DSTabBarItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    labels: DSTabBarLabels = DSTabBarLabels.always,
) {
    val style = DSTheme.component("tabBar")
    val floating = style.option("container") == "floating"
    val stroke = style.stroke("stroke")
    val border = DSTheme.colors.border
    val space = DSTheme.space
    val inner =
        if (floating) {
            Modifier.padding(space.xs)
        } else {
            Modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(top = stroke)
                .padding(if (style.option("indicator") == "pill") space.xs else space.none)
        }
    DSContainer(
        fill = dsFill("surface", stroke = if (floating) stroke else DSTheme.stroke.none),
        shape = if (floating) style.shape("radius") else dsShape(DSTheme.shape.none),
        modifier = modifier.fillMaxWidth().then(if (floating) Modifier else Modifier.edgeRule(stroke, top = true) { border }),
        elevation = style.elevation("elevation"),
    ) {
        Row(
            modifier = inner.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(if (floating) space.xxs else space.none),
        ) {
            items.forEachIndexed { index, item ->
                TabBarItem(style, item, index, index == selected, labels) { onSelect(index) }
            }
        }
    }
}

@Composable
private fun RowScope.TabBarItem(
    style: DSComponentStyle,
    item: DSTabBarItem,
    index: Int,
    selected: Boolean,
    labels: DSTabBarLabels,
    onClick: () -> Unit,
) {
    val indicator = style.option("indicator")
    val colors = selectedColors(style.option("selectedColor"))
    val rounded = style.option("container") == "floating" || indicator == "pill"
    val content =
        when {
            !selected -> DSTheme.colors.textMuted
            indicator == "pill" -> colors.onSoft
            indicator == "block" -> colors.onSolid
            else -> colors.on
        }
    val background =
        when {
            selected && indicator == "pill" -> colors.soft
            selected && indicator == "block" -> colors.solid
            else -> Color.Transparent
        }
    val label = item.accessibilityLabel
    EdgePressable(
        index = index,
        onClick = onClick,
        background = background,
        contentColor = content,
        shape = if (rounded) style.shape("radius") else dsShape(DSTheme.shape.none),
        modifier =
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .semantics {
                    this.selected = selected
                    contentDescription = label
                },
        role = Role.Tab,
    ) {
        if (selected && indicator == "bar") SelectedBar(style, colors.on, Modifier.matchParentSize())
        Column(
            modifier =
                Modifier
                    .defaultMinSize(minHeight = DSTheme.size.row)
                    .padding(DSTheme.space.xs)
                    .clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs, Alignment.CenterVertically),
        ) {
            Box {
                DSGlyphMark(item.glyph, DSTheme.size.iconMd)
                item.badge?.let { Count(it) }
            }
            if (labels == DSTabBarLabels.always || labels == DSTabBarLabels.selected && selected) {
                DSLabel(item.label, style.text("text"), maxLines = 1, align = TextAlign.Center)
            }
        }
    }
}

/** The `bar` indicator, on the item's top edge. */
@Composable
private fun SelectedBar(
    style: DSComponentStyle,
    color: Color,
    modifier: Modifier,
) {
    val inset = DSTheme.space.md
    val thickness = DSTheme.stroke.thick
    val shape = style.shape("radius")
    Box(
        modifier.drawWithCache {
            val side = inset.toPx()
            val outline = shape.createOutline(Size((size.width - 2 * side).coerceAtLeast(0f), thickness.toPx()), layoutDirection, this)
            onDrawBehind { translate(left = side) { drawOutline(outline, color) } }
        },
    )
}

/** Stands in for the library's Badge: a count over the icon's upper end corner that takes no space of its own. */
@Composable
private fun Count(count: Int) {
    val iconSize = DSTheme.size.iconMd
    DSContainer(
        fill = dsFill("solid", DSTone.danger),
        shape = dsShape(DSTheme.shape.full),
        modifier =
            Modifier.layout { measurable, _ ->
                val icon = iconSize.toPx()
                val badge = measurable.measure(Constraints())
                layout(0, 0) { badge.placeRelative((icon * COUNT_START).toInt(), (icon * COUNT_BOTTOM).toInt() - badge.height) }
            },
        contentAlignment = Alignment.Center,
    ) {
        DSLabel(
            text = count.toString(),
            type = DSTheme.type.labelSmall,
            modifier = Modifier.defaultMinSize(minWidth = DSTheme.size.iconSm).padding(horizontal = DSTheme.space.xs),
            maxLines = 1,
            align = TextAlign.Center,
        )
    }
}

// Where the count's start and bottom edges sit, as parts of the icon's size.
private const val COUNT_START = 0.65f
private const val COUNT_BOTTOM = 0.7f
