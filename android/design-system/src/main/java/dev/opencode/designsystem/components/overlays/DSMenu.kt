package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.opencode.designsystem.components.primitives.DividerLine
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.LocalDSPressHook
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.rememberScrollStop
import dev.opencode.designsystem.draw.verticalScroll
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSMenuItemKind { plain, icon, checked, danger }

/**
 * One row of a Menu. `icon` and `danger` show their [glyph]; `checked` is one of several choices, [checked] or not. A [shortcut] is the
 * typed way to the same, which is seen and not heard, and [countLabel] says a [count] in words. [accessibilityLabel] is read in the
 * place of all the words, and [glyphLabel] is for a glyph that says something they do not. A test finds the row by its [id].
 */
class DSMenuItem(
    val label: String,
    val item: DSMenuItemKind = DSMenuItemKind.plain,
    val glyph: DSGlyph? = null,
    val checked: Boolean = false,
    val enabled: Boolean = true,
    val subtitle: String? = null,
    val shortcut: String? = null,
    val count: Int? = null,
    val countLabel: String? = null,
    val accessibilityLabel: String? = null,
    val glyphLabel: String? = null,
    val id: String? = null,
    val onClick: () -> Unit = {},
)

/** A section of a Menu that has a [heading], or no [divider] before it. One with neither is just a list of its [items]. */
class DSMenuSection(
    val items: List<DSMenuItem>,
    val heading: String? = null,
    val divider: Boolean = true,
) : List<DSMenuItem> by items

/**
 * A short list of actions that opens where [placement] says from its [anchor], or on the other side when there is no room. Picking an
 * item closes it with [onDismiss] and runs the item, in the order the style's `runs` gives; Back and a tap outside only close it. A
 * divider separates the [sections], each a list of items or a [DSMenuSection]. A screen reader says [accessibilityLabel] when the menu
 * opens.
 */
@Composable
fun DSMenu(
    open: Boolean,
    onDismiss: () -> Unit,
    sections: List<List<DSMenuItem>>,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    matchAnchorWidth: Boolean = false,
    placement: DSMenuPlacement = DSMenuPlacement.below,
    anchor: @Composable () -> Unit,
) {
    if (LocalInlineOverlay.current != null) {
        if (open) {
            MenuPanel(sections, onDismiss, accessibilityLabel, modifier.padding(horizontal = DSTheme.space.screen))
        } else {
            anchor()
        }
        return
    }
    if (LocalDSMenuHook.current != null) {
        HookedMenu(open, onDismiss, sections, accessibilityLabel, modifier, placement, anchor)
        return
    }
    val spot = remember { AnchorSpot() }
    Box(modifier.marks(spot), propagateMinConstraints = true) { anchor() }
    MenuOverlay(open, onDismiss) { motion ->
        Box(Modifier.matchParentSize().outsideTap(onDismiss))
        val style = DSTheme.component("menu")
        val gap = style.sizeBetween("offset") ?: DSTheme.space.xs
        val margin = style.sizeBetween("windowInset") ?: DSTheme.space.screen
        val layer = Modifier.fillMaxSize().graphicsLayer { alpha = motion.opacity }.safeDrawingPadding()
        MenuLayer(spot, placement, gap, margin, style.endRoom(), layer) {
            val width = spot.bounds?.takeIf { matchAnchorWidth }?.let { with(LocalDensity.current) { it.width.toDp() } }
            MenuPanel(sections, onDismiss, accessibilityLabel, if (width == null) Modifier else Modifier.width(width))
        }
    }
}

/** The menu of an app with a [DSMenuHook], in a window of its own size. */
@Composable
private fun HookedMenu(
    open: Boolean,
    onDismiss: () -> Unit,
    sections: List<List<DSMenuItem>>,
    accessibilityLabel: String,
    modifier: Modifier,
    placement: DSMenuPlacement,
    anchor: @Composable () -> Unit,
) {
    val style = DSTheme.component("menu")
    val gap = style.sizeBetween("offset") ?: DSTheme.space.xs
    val inset = style.sizeBetween("barInset") ?: 0.dp
    val margin = style.sizeBetween("windowInset") ?: DSTheme.space.screen
    val isBar = placement == DSMenuPlacement.barEnd
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val edge = style.endRoom() ?: DSTheme.space.sm
    val most = Modifier.sizeIn(maxWidth = widthInside(margin), maxHeight = roomFor(placement, bounds, gap, edge, style.size("itemHeight")))
    val density = LocalDensity.current
    val place =
        remember(placement, gap, inset, margin, edge, density) {
            with(density) { menuPlace(placement, gap.roundToPx(), inset.roundToPx(), margin.roundToPx(), edge.roundToPx()) }
        }
    Box(
        modifier.onGloballyPositioned { bounds = it.boundsInWindow() },
        propagateMinConstraints = true,
    ) {
        anchor()
        if (open) {
            MenuWindow(place, onDismiss, bounds.takeIf { isBar }) { MenuPanel(sections, onDismiss, accessibilityLabel, most) }
        }
    }
}

/**
 * Puts the panel of an open menu next to its [spot], [gap] away and [margin] clear of the window's sides. With an [end] it may be as tall
 * as its side of the window, less that.
 */
@Composable
internal fun MenuLayer(
    spot: AnchorSpot,
    placement: DSMenuPlacement,
    gap: Dp,
    margin: Dp,
    end: Dp?,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    if (end == null && placement != DSMenuPlacement.barEnd && placement != DSMenuPlacement.beside) {
        val align = if (placement == DSMenuPlacement.belowEnd) AnchorAlign.End else AnchorAlign.Start
        AnchoredPlacement(spot, gap, margin, modifier, above = placement == DSMenuPlacement.above, align = align, content = content)
        return
    }
    val style = DSTheme.component("menu")
    val inset = style.sizeBetween("barInset") ?: 0.dp
    val least = style.size("itemHeight")
    val edge = end ?: margin
    val place =
        with(LocalDensity.current) { menuPlace(placement, gap.roundToPx(), inset.roundToPx(), margin.roundToPx(), edge.roundToPx()) }
    PlacedPanel(
        spot = spot,
        place = place,
        margin = margin,
        modifier = modifier,
        room = { anchor, window -> menuRoom(placement, anchor, window.height, gap.roundToPx(), edge.roundToPx(), least.roundToPx()) },
        content = content,
    )
}

/** The rows of a Menu, or of a component that extends it, with the settings of [component]. */
@Composable
internal fun MenuPanel(
    sections: List<List<DSMenuItem>>,
    onDismiss: () -> Unit,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    component: String = "menu",
) {
    val style = DSTheme.component(component)
    val hook = LocalDSMenuHook.current
    val stroke = style.stroke("stroke")
    // A line over the rows takes no room from them.
    val edge = if (style.option("strokePlace") == "over") 0.dp else stroke
    val radius = style.radius("radius")
    // Square corners need no room above the first row.
    val inset = min(DSTheme.space.xs, radius)
    val least = DSTheme.component("menu").sizeBetween("leastWidth") ?: (DSTheme.size.touch * MIN_WIDTH_TOUCHES)
    val items = sections.flatten()
    val start = items.firstOrNull { it.checked && it.enabled } ?: items.firstOrNull { it.enabled }
    val focus = remember { FocusRequester() }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val asksForFocus = keyboard && hook == null && LocalInlineOverlay.current == null
    LaunchedEffect(Unit) { if (asksForFocus && start != null) focus.requestFocus() }

    DSContainer(
        fill = style.materialFill("material", dsFill("raised", stroke = stroke).asGround()),
        shape = style.shape("radius"),
        modifier =
            modifier
                .then(if (style.option("width") == "content") Modifier.wrapContentWidth(Alignment.Start, unbounded = true) else Modifier)
                .widthIn(min = least)
                .width(IntrinsicSize.Max)
                .semantics {
                    if (accessibilityLabel.isNotEmpty()) paneTitle = accessibilityLabel
                    if (hook != null) isTraversalGroup = true
                }.outsideTap {},
        elevation = style.elevation("elevation"),
    ) {
        val shape = dsShape((radius - edge).coerceAtLeast(0.dp))
        Column(Modifier.padding(edge).clip(shape).menuScroll(style, frame = edge * 2).padding(vertical = inset)) {
            WithPress(hook) {
                MenuSections(style, sections, inset, start, focus) { item ->
                    // `auto` is what Android does without a word for it: the item runs, then the menu closes.
                    if (style.option("runs") == "afterClose") {
                        onDismiss()
                        item.onClick()
                    } else {
                        item.onClick()
                        onDismiss()
                    }
                }
            }
        }
    }
}

/**
 * `tallest`: a menu takes a part of the window before it scrolls, or all the room it is given. A share the style gives is that of the
 * whole menu, its [frame] with it.
 */
@Composable
private fun Modifier.menuScroll(
    style: DSComponentStyle,
    frame: Dp,
): Modifier {
    val window = LocalWindowInfo.current.containerDpSize.height
    val share = tallestShare()
    val most =
        when {
            style.option("tallest") == "share" -> if (share == null) window * MAX_HEIGHT else window * share - frame
            // A gallery can stand in a page that scrolls, which gives it no end.
            LocalInlineOverlay.current != null -> window
            else -> null
        }
    val sized = if (most == null) this else heightIn(max = most)
    // The stop for the keyboard is the library's own. An app with a hook has its focus as it was.
    return if (LocalDSMenuHook.current == null) sized.verticalScroll(rememberScrollStop()) else sized.verticalScroll(rememberScrollState())
}

@Composable
private fun WithPress(
    hook: DSMenuHook?,
    content: @Composable () -> Unit,
) = if (hook == null) content() else CompositionLocalProvider(LocalDSPressHook provides hook.press, content = content)

@Composable
private fun MenuSections(
    style: DSComponentStyle,
    sections: List<List<DSMenuItem>>,
    inset: Dp,
    start: DSMenuItem?,
    focus: FocusRequester,
    onPick: (DSMenuItem) -> Unit,
) {
    val column = style.option("glyphColumn") == "menu" && sections.any { rows -> rows.any { it.glyph != null } }
    var index = 0
    sections.forEachIndexed { place, rows ->
        val section = rows as? DSMenuSection
        val divided = place > 0 && section?.divider != false
        if (divided) DividerLine(Modifier.padding(vertical = inset), color = null, system = style.option("separatorStroke") == "system")
        section?.heading?.let { MenuHeading(style, it, first = place == 0 || divided) }
        rows.forEach { item ->
            MenuRow(
                style = style,
                item = item,
                index = index++,
                column = column,
                modifier = if (item === start) Modifier.focusRequester(focus) else Modifier,
                onClick = { onPick(item) },
            )
        }
    }
}

private const val MIN_WIDTH_TOUCHES = 4.5f

/** Part of the window's height a menu takes before it scrolls, where the style gives no `tallestShare`. */
private const val MAX_HEIGHT = 0.6f
