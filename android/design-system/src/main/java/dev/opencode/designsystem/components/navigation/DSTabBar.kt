package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.layout.LocalDSBesideBar
import dev.opencode.designsystem.components.layout.LocalDSBesideSide
import dev.opencode.designsystem.components.layout.LocalDSBottomBarKind
import dev.opencode.designsystem.components.overlays.LocalDSSheetHost
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.GLYPHS
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.ground
import dev.opencode.designsystem.draw.isSolid
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.losesItsInk
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.draw.selectedOnGlass
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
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
 * `side` it draws nothing. When a label does not fit on its line only the selected item keeps its own.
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
    val host = LocalDSSheetHost.current
    kind?.NotePlaces(
        floats = floating || fades || style.asksForGlass("material"),
        // The scaffold draws both, since they reach under everything that stands at the bottom, a sheet on the bar too.
        fadesBehind = floating && style.option("behind") == "fade",
        fadesOver = fades,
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
                    .then(if (fades) Modifier.background(DSTheme.colors.bgSubtle) else Modifier)
                    .barEdge(fill, stroke)
            },
        elevation = style.elevation("elevation"),
    ) {
        val gap = if (floating) space.xxs else space.none
        BoxWithConstraints(inner.fillMaxWidth().saysItsWidth(DSTheme.size.touch * items.size)) {
            val crowded = !labelsFit(style, items, selected, labels, (maxWidth - gap * (items.size - 1)) / items.size)
            val anyLabel = labels == DSTabBarLabels.always && !crowded || labels != DSTabBarLabels.none && selected in items.indices
            val low = style.option("itemPlace") == "low" && labels == DSTabBarLabels.always && !crowded
            // Between the bar's edge and its items.
            val lead = if (floating || pill || beside > space.none) space.xs else space.none
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .then(LocalDSPlacesFocus.current?.tracker ?: Modifier)
                        .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                items.forEachIndexed { index, item ->
                    val chosen = index == selected
                    val shows = if (crowded) chosen else labels.shows(chosen)
                    TabBarItem(
                        style = style,
                        item = item,
                        index = index,
                        selected = chosen,
                        overGlyph = roomOverGlyph(style, labelled = shows, anyLabel = anyLabel, low = low) + lead,
                        low = low,
                        labelled = shows,
                        crowded = crowded,
                        // Without a selected item, which takes the rest, they still share the width.
                        width = if (crowded && !chosen && selected in items.indices) crowdedWidth(item.badge != null) else null,
                    ) {
                        host?.dismiss()
                        onSelect(index)
                    }
                }
            }
        }
    }
}

/** Whether an item draws its label. */
private fun DSTabBarLabels.shows(selected: Boolean): Boolean = this == DSTabBarLabels.always || this == DSTabBarLabels.selected && selected

/** Whether every label that is drawn fits on its line in an item as wide as [width]. */
@Composable
private fun labelsFit(
    style: DSComponentStyle,
    items: List<DSTabBarItem>,
    selected: Int,
    labels: DSTabBarLabels,
    width: Dp,
): Boolean {
    val measurer = rememberTextMeasurer()
    val room = with(LocalDensity.current) { (width - DSTheme.space.xs * 2).toPx() }
    return items.withIndex().all { (index, item) ->
        val type = style.itemText(index == selected)
        !labels.shows(index == selected) ||
            measurer.measure(type.cased(item.label), type.text, softWrap = false, maxLines = 1).size.width <= room
    }
}

/**
 * How far an item's glyph is from the item's top. It is in the middle together with its label, or [low] at the item's foot, and all are as high as the highest,
 * which is one with a label when there is [anyLabel].
 */
@Composable
private fun roomOverGlyph(
    style: DSComponentStyle,
    labelled: Boolean,
    anyLabel: Boolean,
    low: Boolean,
): Dp {
    val glyph = if (style.option("glyphSize") == "iconLg") DSTheme.size.iconLg else DSTheme.size.iconMd
    val withLabel = glyph + DSTheme.space.xxs + style.labelHeight()
    val item = maxOf(style.size("height"), (if (anyLabel) withLabel else glyph) + DSTheme.space.xs * 2)
    return if (low) item - withLabel - DSTheme.space.xs else (item - if (labelled) withLabel else glyph) / 2
}

/** A [count] on the corner of a glyph that is [over] the bar's top edge. It grows with the text, but stays inside the bar. */
@Composable
private fun CountOnGlyph(
    count: Int,
    tone: DSBadgeTone,
    glyph: Dp,
    over: Dp,
) {
    val density = LocalDensity.current
    val badge = DSTheme.component("badge")
    val type = badge.text("text").text
    val around = (DSTheme.space.xxs + badge.stroke("stroke")) * 2
    val place =
        countPlace(density.fontScale, over + glyph * COUNT_FOOT) { scale ->
            with(Density(density.density, scale)) { type.fontSize.toDp() * (type.lineHeight.value / type.fontSize.value) } + around
        }
    CompositionLocalProvider(LocalDensity provides Density(density.density, place.scale)) {
        DSBadge(Modifier.onGlyphCorner(glyph, inside = true, down = place.down), DSBadgeKind.count, tone, count)
    }
}

/** The text size a count is drawn at, and how far it moves [down] over its glyph. */
internal data class CountPlace(
    val scale: Float,
    val down: Dp,
)

/**
 * The largest text size up to [scale] at which a count, [height] tall, fits in the [room] above its foot. It is not smaller than the
 * usual one: where that has no room either, the count moves down.
 */
internal fun countPlace(
    scale: Float,
    room: Dp,
    height: (Float) -> Dp,
): CountPlace {
    var fits = scale
    while (fits > 1f && height(fits) > room) fits = (fits - SCALE_STEP).coerceAtLeast(1f)
    return CountPlace(fits, (height(fits) - room).coerceAtLeast(0.dp))
}

/** Where a count ends on its glyph, as a share of the glyph's height from its top. */
private const val COUNT_FOOT = 0.6f
private const val SCALE_STEP = 0.05f

/** How wide an item without its label is in a bar whose labels do not all fit. A [counted] one has room for its count. */
@Composable
private fun crowdedWidth(counted: Boolean): Dp = if (counted) DSTheme.size.touch * 1.5f else DSTheme.size.touch

/** What the bar itself is filled with, nothing when the page fades out behind it. [stroke] is its border; a docked bar draws a rule instead. */
@Composable
internal fun DSComponentStyle.barFill(stroke: Dp): DSFill {
    val surface = dsFill("surface", stroke = stroke).asGround()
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
    labelled: Boolean,
    /** Only the selected item of the bar has its label. */
    crowded: Boolean,
    /** Its glyph and label stand at its foot. */
    low: Boolean,
    /** From the bar's top edge, or its line, to the glyph. */
    overGlyph: Dp,
    /** Null for an even share of the bar. */
    width: Dp?,
    onClick: () -> Unit,
) {
    val indicator = style.option("indicator")
    val colors = selectedColors(style.option("selectedColor"), style.barGround())
    val rounded = style.option("container") == "floating" || indicator == "pill"
    val washed = selected && indicator == "none" && losesItsInk()
    val content =
        when {
            !selected -> style.color("restColor")
            indicator == "pill" -> colors.onSoft
            indicator == "block" -> colors.onSolid
            else -> colors.on
        }
    val mark = if (selected && !washed) style.selectedGlyphInk() else null
    val background = if (selected) style.selectedItemFill() else Color.Transparent
    val label = item.accessibilityLabel
    val glyph = if (style.option("glyphSize") == "iconLg") DSTheme.size.iconLg else DSTheme.size.iconMd
    val tone = enumValueOf<DSBadgeTone>(style.option("badgeTone"))
    EdgePressable(
        index = index,
        onClick = onClick,
        background = background,
        contentColor = content,
        shape =
            when {
                !rounded -> dsShape(DSTheme.shape.none)
                // The item is taller then, and rounder corners would reach into the label.
                crowded -> dsShape(minOf(style.radius("radius"), style.size("height") / 2))
                else -> style.shape("radius")
            },
        modifier =
            Modifier
                .then(if (width == null) Modifier.weight(1f) else Modifier.width(width))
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
                    .defaultMinSize(minHeight = style.size("height"))
                    .then(if (low) Modifier.fillMaxHeight() else Modifier)
                    .padding(DSTheme.space.xs)
                    .clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs, if (low) Alignment.Bottom else Alignment.CenterVertically),
        ) {
            val solid = washed || selected && style.option("selectedGlyph") == "solid"
            val line = selected && style.needsLine(labelled, item.glyph.isSolid(solid))
            Box(if (line) Modifier.lineBelow() else Modifier, contentAlignment = Alignment.Center) {
                DSGlyphMark(item.glyph, glyph, color = mark ?: LocalDSContentColor.current, solid = solid)
                item.badge?.let { CountOnGlyph(it, tone, glyph, overGlyph) }
                if (item.dot && item.badge == null) DSBadge(Modifier.onGlyphCorner(glyph, inside = true, dot = true), tone = tone)
            }
            if (labelled) {
                // As high at rest as when it is chosen, so that nothing moves.
                Box(Modifier.defaultMinSize(minHeight = style.labelHeight()), Alignment.Center) {
                    DSLabel(item.label, style.itemText(selected), maxLines = 1, align = TextAlign.Center)
                }
            }
        }
    }
}

/** What stands behind the selected item: the indicator when it is a shape, or on glass the wash that takes the place of a colour. */
@Composable
internal fun DSComponentStyle.selectedItemFill(): Color {
    val colors = selectedColors(option("selectedColor"), barGround())
    return when (option("indicator")) {
        "pill" -> colors.soft
        "block" -> colors.solid
        "none" if losesItsInk() -> selectedOnGlass().background
        else -> Color.Transparent
    }
}

/** The colour of the selected item's glyph where it has one of its own, null for that of its label. */
@Composable
internal fun DSComponentStyle.selectedGlyphInk(): Color? {
    val word = option("selectedGlyphColor")
    if (word == "same" || option("indicator") != "none" && option("indicator") != "bar") return null
    return selectedColors(word, barGround(), GLYPHS).on
}

/** The colour that the items stand on without glass, where the page fades out behind them too. */
@Composable
private fun DSComponentStyle.barGround(): List<Color> {
    val colors = DSTheme.colors
    return listOf(
        when (option("fill")) {
            "surface" -> colors.ground(colors.surface)
            "fade" if option("container") == "docked" -> colors.bgSubtle
            else -> colors.bg
        },
    )
}

/**
 * Whether the item shows that it is selected by a wash on glass and nothing else: without a [labelled] word, and with a glyph that is
 * not [solid]. It then has a line under the glyph too, as "What stands on it" in the spec's README says.
 */
@Composable
internal fun DSComponentStyle.needsLine(
    labelled: Boolean,
    solid: Boolean,
): Boolean {
    val indicator = option("indicator")
    val onlyWash = indicator == "none" || indicator == "pill" && option("selectedColor") != "accent"
    return onlyWash && !labelled && !solid && losesItsInk()
}

/** The line under a glyph, which takes no room. */
@Composable
private fun Modifier.lineBelow(): Modifier {
    val color = DSTheme.colors.text
    val width = DSTheme.size.iconSm
    val thick = DSTheme.stroke.thick
    val gap = DSTheme.space.xxs
    return drawBehind {
        val line = Size(width.toPx(), thick.toPx())
        drawRoundRect(color, Offset((size.width - line.width) / 2, size.height + gap.toPx()), line, CornerRadius(line.height / 2))
    }
}

/** How high the line of a label is, selected or not. */
@Composable
private fun DSComponentStyle.labelHeight(): Dp = maxOf(itemText(true).lineHeight(), itemText(false).lineHeight())

/** The type of an item's label. Items share the bar's width equally while the labels fit, so nothing moves when one of them gets the bolder one. */
@Composable
internal fun DSComponentStyle.itemText(selected: Boolean): DSTypeRole {
    val type = if (selected || option("restText") == "same") text("text") else requireNotNull(DSTheme.type[option("restText")])
    if (selected || option("restWeight") == "same") return type
    return DSTypeRole(type.text.copy(fontWeight = FontWeight.Normal), type.family, type.uppercase)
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
