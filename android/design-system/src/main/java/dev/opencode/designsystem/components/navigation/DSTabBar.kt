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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.layout.LocalDSBesideBar
import dev.opencode.designsystem.components.layout.LocalDSBesideSide
import dev.opencode.designsystem.components.layout.LocalDSBottomBarKind
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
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
 * keeps clear of it and of the screen's edges, and a Screen Scaffold lets the content scroll on under it, as it does under a glass bar
 * and one that the page fades out behind, docked or floating. The scaffold's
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
    val fades = !floating && style.option("fill") == "fade"
    val kind = LocalDSBottomBarKind.current
    // Outside a scaffold there is no page behind the bar, and what stands above it stays as it is.
    val reach = if (kind == null) DSTheme.space.none else DSTheme.size.touch * 2
    kind?.NotePlaces(
        floats = floating || fades || style.asksForGlass("material"),
        // The scaffold draws it, since it reaches under everything that stands at the bottom.
        fadesBehind = floating && style.option("behind") == "fade",
    )
    val stroke = if (fades) DSTheme.stroke.none else style.stroke("stroke")
    val inset = style.space("inset")
    val fill = style.barFill(if (floating) stroke else DSTheme.stroke.none)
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
        fill = if (floating) fill else fill.copy(borderWidth = space.none),
        shape = if (floating) style.shape("radius") else dsShape(DSTheme.shape.none),
        modifier =
            if (floating) {
                modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = inset, end = maxOf(inset, beside), bottom = space.md)
                    .fillMaxWidth()
            } else {
                modifier
                    .fillMaxWidth()
                    .then(if (fades) Modifier.fadesThePage(DSTheme.colors.bgSubtle, reach) else Modifier)
                    .barEdge(fill, stroke)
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

/** What the bar itself is filled with, nothing when the page fades out behind it. [stroke] is its border; a docked bar draws a rule instead. */
@Composable
internal fun DSComponentStyle.barFill(stroke: Dp): DSFill {
    val surface = dsFill("surface", stroke = stroke)
    return when (option("fill")) {
        "surface" -> materialFill("material", surface)
        "fade" if option("container") == "docked" -> DSFill(Color.Transparent, surface.content)
        else -> materialFill("material", surface.copy(background = DSTheme.colors.bg))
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
            !selected -> style.color("restColor")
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
    val glyph = if (style.option("glyphSize") == "iconLg") DSTheme.size.iconLg else DSTheme.size.iconMd
    val tone = enumValueOf<DSBadgeTone>(style.option("badgeTone"))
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
                DSGlyphMark(item.glyph, glyph, solid = selected && style.option("selectedGlyph") == "solid")
                item.badge?.let { DSBadge(Modifier.onGlyphCorner(glyph, inside = true), DSBadgeKind.count, tone, it) }
                if (item.dot && item.badge == null) DSBadge(Modifier.onGlyphCorner(glyph, inside = true), tone = tone)
            }
            if (labels == DSTabBarLabels.always || labels == DSTabBarLabels.selected && selected) {
                DSLabel(item.label, style.itemText(selected), maxLines = 1, align = TextAlign.Center)
            }
        }
    }
}

/** The type of an item's label. Items share the bar's width equally, so nothing moves when one of them gets the bolder one. */
@Composable
internal fun DSComponentStyle.itemText(selected: Boolean): DSTypeRole {
    val type = text("text")
    if (selected || option("restWeight") == "same") return type
    return DSTypeRole(type.text.copy(fontWeight = FontWeight.Normal), type.family, type.uppercase)
}

/**
 * The page fading out to [color] above a docked bar: from nothing, [reach] above it, to all of it at the bar's top edge. From there
 * down nothing of the page shows.
 */
private fun Modifier.fadesThePage(
    color: Color,
    reach: Dp,
): Modifier =
    drawWithCache {
        val above = reach.toPx()
        val all = above + size.height
        val fade = Brush.verticalGradient(*fadeStops(color, above / all), startY = -above, endY = size.height)
        onDrawBehind { drawRect(fade, Offset(0f, -above), Size(size.width, all)) }
    }

/** Clear to [color] in a straight line until [edge], the bar's top edge, and [color] from there on. */
internal fun fadeStops(
    color: Color,
    edge: Float,
): Array<Pair<Float, Color>> = arrayOf(0f to color.copy(alpha = 0f), edge to color, 1f to color)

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
