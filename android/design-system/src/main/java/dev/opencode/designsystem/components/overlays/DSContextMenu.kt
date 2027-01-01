package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import dev.opencode.designsystem.components.lists.rowInset
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSThing
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.draw.ThingMenu
import dev.opencode.designsystem.draw.actionsWith
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

/** Where a [DSContextMenu] opens for a secondary click. A long press and a key open it under the thing all the same. */
enum class DSContextMenuAt { thing, pointer }

/**
 * What opens a [DSContextMenu]: a long press, a secondary click and a key, or only a secondary click, for a thing whose long press does
 * something else and whose actions a screen reader has already.
 */
enum class DSContextMenuOpens { hold, secondary }

/**
 * A Menu that belongs to the [target], such as a List Item, a Card or a Media Tile. A long press, a secondary click, Shift+F10
 * and the menu key ask for it with [onOpenChange]; so do picking an item, Back and a touch outside, to close it. Every one of
 * the [sections]' items is also an action a screen reader offers on the target, and [openLabel] is what it says that holding the
 * target does. With [at] `pointer` a secondary click opens it where it points. When it [opens] by a `secondary` click only, none of the
 * rest is there: no long press, key, haptic or action, and [openLabel] is not heard. Do not make the menu the only way to an action.
 */
@Composable
fun DSContextMenu(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    sections: List<List<DSMenuItem>>,
    accessibilityLabel: String,
    openLabel: String,
    modifier: Modifier = Modifier,
    at: DSContextMenuAt = DSContextMenuAt.thing,
    opens: DSContextMenuOpens = DSContextMenuOpens.hold,
    target: @Composable () -> Unit,
) {
    val style = DSTheme.component("contextMenu")
    val lifted = style.option("lift") == "raised"
    val keepsTint = !lifted && style.option("held") == "tint"
    val holds = opens == DSContextMenuOpens.hold
    if (LocalInlineOverlay.current != null && open) {
        InlineContextMenu(sections, accessibilityLabel, lifted, keepsTint, modifier, target)
        return
    }
    val outer = LocalDSThing.current
    val change by rememberUpdatedState(onOpenChange)
    val haptics = LocalHapticFeedback.current
    // The thing's own shape can be wider than the place it has, so the two are marked apart.
    val place = remember { AnchorSpot() }
    val shape = remember { AnchorSpot() }
    var pointer by remember { mutableStateOf<IntOffset?>(null) }
    val asks = { from: IntOffset? ->
        pointer = from
        change(true)
    }
    val actions = if (holds) sections.actions() else emptyList()
    val thing =
        DSThing(
            actions = outer.actionsWith(actions),
            opens = if (holds) ThingMenu(openLabel) { asks(null) } else outer?.opens,
            held = open && keepsTint,
            onPlace = shape::moved,
        )
    Box(
        modifier
            .marks(place)
            .then(if (holds) Modifier.opensByKey { asks(null) } else Modifier)
            .pointerInput(at, holds) {
                awaitHold(holds) { clicked ->
                    if (holds) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    asks(clicked?.round()?.takeIf { at == DSContextMenuAt.pointer })
                }
            },
        propagateMinConstraints = true,
    ) { CompositionLocalProvider(LocalDSThing provides thing, content = target) }
    val close = { onOpenChange(false) }
    MenuOverlay(open, close) { motion ->
        if (lifted) {
            Scrim(motion) {}
            Box(Modifier.matchParentSize().graphicsLayer { alpha = motion.opacity }) { LiftedThing(place, shape, target) }
        }
        Box(Modifier.matchParentSize().outsideTouch(close))
        val layer = Modifier.fillMaxSize().graphicsLayer { alpha = motion.opacity }.safeDrawingPadding()
        val panel: @Composable () -> Unit = { MenuPanel(sections, close, accessibilityLabel, component = "contextMenu") }
        val from = pointer
        if (from == null) {
            val spot = if (shape.bounds == null) place else shape
            MenuLayer(spot, DSMenuPlacement.below, DSTheme.space.xs, contextInset(), style.endRoom(), layer, panel)
        } else {
            PanelAtPointer(place, from, layer, panel)
        }
    }
}

/**
 * The menu of a thing that hears the secondary click itself: open while [at] is given, the place of the pointer in the box this stands
 * in, in pixels from its top left corner in either direction. Its start corner is there, and all of it in the window.
 */
@Composable
fun DSContextMenu(
    at: IntOffset?,
    onDismiss: () -> Unit,
    sections: List<List<DSMenuItem>>,
    accessibilityLabel: String,
) {
    if (LocalInlineOverlay.current != null) {
        val side = Modifier.padding(horizontal = DSTheme.space.screen)
        if (at != null) MenuPanel(sections, onDismiss, accessibilityLabel, side, component = "contextMenu")
        return
    }
    if (LocalDSMenuHook.current != null) {
        if (at == null) return
        val margin = contextInset()
        val edge = DSTheme.component("contextMenu").endRoom() ?: margin
        val place = with(LocalDensity.current) { pointerPlace(at, margin.roundToPx(), edge.roundToPx()) }
        MenuWindow(place, onDismiss) {
            MenuPanel(sections, onDismiss, accessibilityLabel, Modifier.widthIn(max = widthInside(margin)), component = "contextMenu")
        }
        return
    }
    val spot = remember { AnchorSpot() }
    // It keeps its place while it fades.
    val last = remember { Ref<IntOffset>() }
    if (at != null) last.value = at
    Spacer(Modifier.onGloballyPositioned { own -> own.parentLayoutCoordinates?.let(spot::moved) })
    MenuOverlay(at != null, onDismiss) { motion ->
        Box(Modifier.matchParentSize().outsideTouch(onDismiss))
        val layer = Modifier.fillMaxSize().graphicsLayer { alpha = motion.opacity }.safeDrawingPadding()
        PanelAtPointer(spot, last.value ?: IntOffset.Zero, layer) {
            MenuPanel(sections, onDismiss, accessibilityLabel, component = "contextMenu")
        }
    }
}

@Composable
private fun PanelAtPointer(
    spot: AnchorSpot,
    pointer: IntOffset,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val margin = contextInset()
    val edge = DSTheme.component("contextMenu").endRoom() ?: margin
    val least = DSTheme.component("menu").size("itemHeight")
    val place = with(LocalDensity.current) { pointerPlace(pointer, margin.roundToPx(), edge.roundToPx()) }
    PlacedPanel(
        spot = spot,
        place = place,
        margin = margin,
        modifier = modifier,
        room = { anchor, window -> menuRoom(null, anchor, window.height, gap = 0, edge.roundToPx(), least.roundToPx()) },
        content = content,
    )
}

/** How far the menu stays from the sides of the window. */
@Composable
private fun contextInset(): Dp = DSTheme.component("menu").sizeBetween("windowInset") ?: DSTheme.space.xs

/** The items as what a screen reader offers on the thing itself. */
private fun List<List<DSMenuItem>>.actions(): List<CustomAccessibilityAction> =
    flatten().filter { it.enabled }.map { item ->
        CustomAccessibilityAction(item.label) {
            item.onClick()
            true
        }
    }

/** Shift+F10 and the menu key call [ask]. */
private fun Modifier.opensByKey(ask: () -> Unit): Modifier =
    onPreviewKeyEvent {
        val isAsked = it.key == Key.Menu || it.key == Key.F10 && it.isShiftPressed
        if (isAsked && it.type == KeyEventType.KeyDown) ask()
        isAsked
    }

/**
 * Calls [open] at once for a secondary click, with its place, and where the menu [holds] when a finger has been down for the spec's time
 * without moving away. What the finger does afterwards goes nowhere, so letting go is not a tap.
 */
private suspend fun PointerInputScope.awaitHold(
    holds: Boolean,
    open: (clicked: Offset?) -> Unit,
) =
    awaitEachGesture {
        // Something further out, such as an open row of Swipe Actions, may have taken the press.
        val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Initial)
        val secondary = currentEvent.buttons.isSecondaryPressed
        if (!secondary) {
            if (!holds) return@awaitEachGesture
            val slip = SLIP.toPx()
            val leftEarly =
                try {
                    withTimeout(HOLD_TIME) {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            if ((change.position - down.position).getDistance() > slip) break
                            // A scroll or a swipe has the finger now.
                            val later = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id }
                            if (later == null || later.isConsumed) break
                        }
                    }
                    true
                } catch (_: PointerEventTimeoutCancellationException) {
                    false
                }
            if (leftEarly) return@awaitEachGesture
        }
        open(down.position.takeIf { secondary })
        currentEvent.changes.forEach { it.consume() }
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
    }

/** A copy of the thing where it stands, on a raised fill as large as its own shape. It is only to be seen. */
@Composable
private fun BoxScope.LiftedThing(
    place: AnchorSpot,
    shape: AnchorSpot,
    target: @Composable () -> Unit,
) {
    val at = place.bounds ?: return
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.matchParentSize().onPlaced { origin = it.positionOnScreen() }) {
        LiftFill(Modifier.fills(shape.bounds ?: at, origin))
        Box(Modifier.fills(at, origin).stillCopy(), propagateMinConstraints = true) {
            CompositionLocalProvider(LocalDSThing provides null, content = target)
        }
    }
}

@Composable
private fun LiftFill(modifier: Modifier) {
    val style = DSTheme.component("contextMenu")
    DSContainer(dsFill("raised").asGround(), style.shape("radius"), modifier, elevation = style.elevation("elevation")) {}
}

/** Takes the place [bounds] has on the screen, in a layer that starts at [origin]. */
@Composable
private fun Modifier.fills(
    bounds: Rect,
    origin: Offset,
): Modifier =
    with(LocalDensity.current) {
        absoluteOffset { IntOffset((bounds.left - origin.x).roundToInt(), (bounds.top - origin.y).roundToInt()) }
            .size(bounds.width.toDp(), bounds.height.toDp())
    }

/** Neither focused nor read: the thing itself is still on the page. */
private fun Modifier.stillCopy(): Modifier = focusProperties { canFocus = false }.focusGroup().clearAndSetSemantics {}

/** The open menu under its thing, in the parent box of a gallery. */
@Composable
private fun InlineContextMenu(
    sections: List<List<DSMenuItem>>,
    accessibilityLabel: String,
    lifted: Boolean,
    keepsTint: Boolean,
    modifier: Modifier,
    target: @Composable () -> Unit,
) = Box(Modifier.fillMaxSize()) {
    if (lifted) Scrim(OverlayMotion(null)) {}
    val reach = rowInset().outset
    val side = DSTheme.space.screen - DSTheme.space.sm
    Column(modifier.padding(horizontal = side)) {
        Box {
            if (lifted) LiftFill(Modifier.matchParentSize())
            val held = DSThing(emptyList(), held = keepsTint)
            Box(Modifier.padding(horizontal = reach)) { CompositionLocalProvider(LocalDSThing provides held, content = target) }
        }
        MenuPanel(sections, {}, accessibilityLabel, Modifier.padding(vertical = DSTheme.space.xs), component = "contextMenu")
    }
}

private const val HOLD_TIME = 500L

/** A finger that moves this far is not holding still. */
private val SLIP = 10.dp
