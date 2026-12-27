package dev.opencode.designsystem.components.navigation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.layout.LocalDSNarrowSide
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSNavigationRailWidth { compact, expanded }

/**
 * One place in a Navigation Rail or a Navigation Drawer. [accessibilityLabel] can say more than the label, for example what the
 * [badge] counts or what the [dot] stands for.
 */
class DSNavigationRailItem(
    val glyph: DSGlyph,
    val label: String,
    val badge: Int? = null,
    val accessibilityLabel: String = if (badge == null) label else "$label, $badge",
    val dot: Boolean = false,
)

/**
 * The button of a Navigation Rail that switches its width. A screen reader says [showLess] or [showAll], what it will do, and
 * then [compact] or [expanded], how the rail is now. [onWidth] gets the width a person asks for.
 */
class DSNavigationRailToggle(
    val showLess: String,
    val showAll: String,
    val compact: String,
    val expanded: String,
    val onWidth: (DSNavigationRailWidth) -> Unit,
)

/**
 * The main places of an app down the side of a wide window, in the `side` of a `DSScreenScaffold` with the same places as the Tab
 * Bar there. [header] stands above the items and [footer] below them, both in place while the items scroll. It keeps clear of the
 * system bars itself. In a window without the room for an expanded rail it draws the compact one without the [toggle]; [width]
 * stays what the person chose. [accessibilityLabel] names the group of places.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DSNavigationRail(
    items: List<DSNavigationRailItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    width: DSNavigationRailWidth = DSNavigationRailWidth.compact,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    toggle: DSNavigationRailToggle? = null,
) {
    val style = DSTheme.component("navigationRail")
    val space = DSTheme.space
    val narrow = LocalDSNarrowSide.current
    val expanded = width == DSNavigationRailWidth.expanded && !narrow
    val textScale = LocalDensity.current.fontScale
    val whole = railWidth(expanded, textScale)
    val drawn = animateDpAsState(whole, DSTheme.motion.standardSpec(), label = "rail width")
    val stroke = style.stroke("stroke")
    val line = DSTheme.colors.border
    DSContainer(
        fill = DSFill(style.color("fill"), DSTheme.colors.text),
        shape = dsShape(DSTheme.shape.none),
        modifier =
            modifier
                .fillMaxHeight()
                .semantics { isTraversalGroup = true }
                .drawWithContent {
                    drawContent()
                    val thick = stroke.toPx()
                    val x = if (layoutDirection == LayoutDirection.Rtl) 0f else size.width - thick
                    if (thick > 0f) drawRect(line, Offset(x, 0f), Size(thick, size.height))
                },
    ) {
        Column(
            Modifier
                .windowInsetsPadding(sideInsets())
                .animatedWidth(drawn, whole, expanded)
                .padding(vertical = space.sm)
                .padding(end = stroke),
        ) {
            header?.let { RailEnd(expanded, it) }
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .semantics { contentDescription = accessibilityLabel }
                        .selectableGroup()
                        .padding(vertical = space.sm),
                verticalArrangement = Arrangement.spacedBy(if (expanded) style.space("gap") else maxOf(style.space("gap"), space.xs)),
            ) { RailItems(items, selected, onSelect, expanded) }
            if (footer != null || toggle != null && !narrow) {
                RailEnd(expanded) {
                    footer?.invoke()
                    if (toggle != null && !narrow) ToggleButton(toggle, expanded)
                }
            }
        }
    }
}

/** An item's words get more room as the text grows, up to a point. */
internal fun railWidth(
    expanded: Boolean,
    textScale: Float,
): Dp = if (expanded) (280.dp * textScale).coerceIn(280.dp, 360.dp) else (80.dp * textScale).coerceIn(80.dp, 128.dp)

/** The system's bars and a camera above, below and at the start. The keyboard may cover the foot of what stands at the side. */
@Composable
internal fun sideInsets(): WindowInsets =
    WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)

/** Takes the [drawn] width in the layout. Rows are laid out for the [whole] one, so that words do not break again while it moves. */
private fun Modifier.animatedWidth(
    drawn: State<Dp>,
    whole: Dp,
    expanded: Boolean,
): Modifier =
    clipToBounds().layout { measurable, constraints ->
        val now = constraints.constrainWidth(drawn.value.roundToPx())
        val inside = if (expanded) constraints.constrainWidth(whole.roundToPx()) else now
        val rail = measurable.measure(constraints.copy(minWidth = inside, maxWidth = inside))
        layout(now, rail.height) { rail.placeRelative(0, 0) }
    }

/** The header or the footer: in a row, or under each other in a compact rail. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RailEnd(
    expanded: Boolean,
    content: @Composable () -> Unit,
) {
    val space = DSTheme.space
    val gap = Arrangement.spacedBy(space.xs)
    if (expanded) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = space.md, vertical = space.xs),
            horizontalArrangement = gap,
            verticalArrangement = gap,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) { content() }
    } else {
        Column(Modifier.fillMaxWidth().padding(space.xs), gap, Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun ToggleButton(
    toggle: DSNavigationRailToggle,
    expanded: Boolean,
) = DSIconButton(
    glyph = DSGlyph.sidebar,
    accessibilityLabel = if (expanded) toggle.showLess else toggle.showAll,
    onClick = { toggle.onWidth(if (expanded) DSNavigationRailWidth.compact else DSNavigationRailWidth.expanded) },
    modifier = Modifier.semantics { stateDescription = if (expanded) toggle.expanded else toggle.compact },
    emphasis = DSIconButtonEmphasis.tertiary,
)

/**
 * The items of a Rail or a Drawer, which both read the Rail's settings. The first is number [from]. A choice of the
 * one that is [selected] is reported only when it [answers].
 */
@Composable
internal fun RailItems(
    items: List<DSNavigationRailItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    expanded: Boolean,
    from: Int = 0,
    answers: Boolean = false,
) {
    val style = DSTheme.component("navigationRail")
    items.forEachIndexed { index, item ->
        val number = from + index
        val chosen = number == selected
        RailItem(style, item, number, chosen, expanded) { if (answers || !chosen) onSelect(number) }
    }
}

@Composable
private fun RailItem(
    style: DSComponentStyle,
    item: DSNavigationRailItem,
    number: Int,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val indicator = style.option("indicator")
    val colors = selectedColors(style.option("selectedColor"))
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
    val side = if (expanded) DSTheme.space.md else DSTheme.space.xs
    val bar = if (style.option("barColor") == "accent") DSTheme.colors.accentText else colors.on
    val radius = style.radius("radius")
    val label = item.accessibilityLabel
    Box(Modifier.fillMaxWidth().then(if (selected && indicator == "bar") Modifier.edgeBar(bar) else Modifier).padding(horizontal = side)) {
        EdgePressable(
            index = number,
            onClick = onClick,
            background = background,
            contentColor = content,
            shape = dsShape(if (expanded) radius else minOf(radius, DSTheme.shape.lg)),
            modifier =
                Modifier.fillMaxWidth().semantics {
                    this.selected = selected
                    contentDescription = label
                },
            role = Role.Tab,
        ) {
            val solid = selected && style.option("selectedGlyph") == "solid"
            val tone = enumValueOf<DSBadgeTone>(style.option("badgeTone"))
            if (expanded) WideItem(style, item, solid, tone) else NarrowItem(item, solid, tone)
        }
    }
}

@Composable
private fun WideItem(
    style: DSComponentStyle,
    item: DSNavigationRailItem,
    solid: Boolean,
    tone: DSBadgeTone,
) = Row(
    modifier =
        Modifier
            .defaultMinSize(minHeight = style.size("itemHeight"))
            .padding(horizontal = DSTheme.space.md, vertical = DSTheme.space.xs)
            .clearAndSetSemantics {},
    horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
    verticalAlignment = Alignment.CenterVertically,
) {
    DSGlyphMark(item.glyph, DSTheme.size.iconMd, solid = solid)
    DSLabel(item.label, style.text("text"), Modifier.weight(1f))
    RailBadge(item, tone, Modifier)
}

@Composable
private fun NarrowItem(
    item: DSNavigationRailItem,
    solid: Boolean,
    tone: DSBadgeTone,
) {
    val space = DSTheme.space
    val glyph = DSTheme.size.iconMd
    Column(
        modifier =
            Modifier
                .defaultMinSize(minHeight = DSTheme.size.row)
                .padding(horizontal = space.xxs, vertical = space.sm)
                .clearAndSetSemantics {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(space.xxs, Alignment.CenterVertically),
    ) {
        Box(contentAlignment = Alignment.Center) {
            DSGlyphMark(item.glyph, glyph, solid = solid)
            // Never above its own item, where it would lie on the one before.
            RailBadge(item, tone, Modifier.onGlyphCorner(glyph, inside = true, most = glyph / 2 + space.sm))
        }
        DSLabel(item.label, DSTheme.type.labelSmall, maxLines = 2, align = TextAlign.Center)
    }
}

@Composable
private fun RailBadge(
    item: DSNavigationRailItem,
    tone: DSBadgeTone,
    modifier: Modifier,
) {
    if (item.badge != null) {
        DSBadge(modifier, DSBadgeKind.count, tone, item.badge)
    } else if (item.dot) {
        DSBadge(modifier, DSBadgeKind.dot, tone)
    }
}

/** The `bar` indicator, on the rail's outer edge beside the middle of the item. */
@Composable
private fun Modifier.edgeBar(color: Color): Modifier {
    val width = DSTheme.space.xs
    return drawBehind {
        val thick = width.toPx()
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - thick else 0f
        drawRect(color, Offset(x, size.height * (1f - BAR_PART) / 2), Size(thick, size.height * BAR_PART))
    }
}

/** How much of its item's height the bar takes. */
private const val BAR_PART = 0.6f
