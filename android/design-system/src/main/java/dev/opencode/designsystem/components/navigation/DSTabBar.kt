package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.layout.LocalDSBesideBar
import dev.opencode.designsystem.components.layout.LocalDSBesideSide
import dev.opencode.designsystem.components.layout.LocalDSBottomBarKind
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSTabBarLabels { always, selected, none }

/**
 * One place in a Tab Bar. [accessibilityLabel] can say more than the label, for example what the [badge] counts or what the
 * [dot] stands for.
 */
class DSTabBarItem(
    val glyph: DSGlyph,
    val label: String,
    val badge: Int? = null,
    val accessibilityLabel: String = if (badge == null) label else "$label, $badge",
    val dot: Boolean = false,
)

/**
 * Switches between the main places of an app. A docked bar's fill reaches under the system navigation bar. A floating one
 * keeps clear of it and of the screen's edges, and a Screen Scaffold lets the content scroll on under it. The scaffold's
 * `besideBar` button stands beside a floating bar, or on a docked one, whose items then keep clear of it. Beside the scaffold's
 * `side` it draws nothing.
 */
@Composable
fun DSTabBar(
    items: List<DSTabBarItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    labels: DSTabBarLabels = DSTabBarLabels.always,
) {
    if (LocalDSBesideSide.current) {
        // The Navigation Rail has its places. The page still has to scroll clear of the system's bar.
        LocalDSBottomBarKind.current?.NotePlaces(floats = true)
        Spacer(modifier.windowInsetsPadding(WindowInsets.navigationBars))
        return
    }
    val style = DSTheme.component("tabBar")
    val floating = style.option("container") == "floating"
    LocalDSBottomBarKind.current?.NotePlaces(floating)
    val stroke = style.stroke("stroke")
    val border = DSTheme.colors.border
    val space = DSTheme.space
    val beside = LocalDSBesideBar.current
    val pill = style.option("indicator") == "pill"
    val inner =
        if (floating) {
            Modifier.padding(space.xs)
        } else {
            Modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(top = stroke)
                .padding(
                    start = if (pill) space.xs else space.none,
                    end =
                        if (beside > space.none) {
                            beside
                        } else if (pill) {
                            space.xs
                        } else {
                            space.none
                        },
                    top = if (pill || beside > space.none) space.xs else space.none,
                    bottom = if (pill || beside > space.none) space.xs else space.none,
                )
        }
    DSContainer(
        fill = style.barFill(if (floating) stroke else DSTheme.stroke.none),
        shape = if (floating) style.shape("radius") else dsShape(DSTheme.shape.none),
        modifier =
            if (floating) {
                modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = space.screen, end = maxOf(space.screen, beside), bottom = space.md)
                    .fillMaxWidth()
            } else {
                modifier.fillMaxWidth().edgeRule(stroke, top = true) { border }
            },
        elevation = style.elevation("elevation"),
    ) {
        Row(
            modifier =
                inner
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .then(LocalDSPlacesFocus.current?.tracker ?: Modifier)
                    .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(if (floating) space.xxs else space.none),
        ) {
            items.forEachIndexed { index, item ->
                TabBarItem(style, item, index, index == selected, labels) { onSelect(index) }
            }
        }
    }
}

/** What the bar itself is filled with. [stroke] is its border; a docked bar draws a rule instead. */
@Composable
internal fun DSComponentStyle.barFill(stroke: Dp): DSFill {
    val surface = dsFill("surface", stroke = stroke)
    return if (option("fill") == "bg") surface.copy(background = DSTheme.colors.bg) else surface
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
                .chosenPlace(selected)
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
            Box(contentAlignment = Alignment.Center) {
                DSGlyphMark(item.glyph, DSTheme.size.iconMd, solid = selected && style.option("selectedGlyph") == "solid")
                item.badge?.let { DSBadge(Modifier.onGlyphCorner(DSTheme.size.iconMd, inside = true), DSBadgeKind.count, count = it) }
                if (item.dot && item.badge == null) DSBadge(Modifier.onGlyphCorner(DSTheme.size.iconMd, inside = true))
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
