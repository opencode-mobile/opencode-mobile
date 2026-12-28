package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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

/**
 * A Menu that belongs to the [target], such as a List Item, a Card or a Media Tile. A long press, a secondary click, Shift+F10
 * and the menu key ask for it with [onOpenChange]; so do picking an item, Back and a touch outside, to close it. Every one of
 * the [sections]' items is also an action a screen reader offers on the target, and [openLabel] is what it says that holding the
 * target does. Do not make the menu the only way to an action.
 */
@Composable
fun DSContextMenu(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    sections: List<List<DSMenuItem>>,
    accessibilityLabel: String,
    openLabel: String,
    modifier: Modifier = Modifier,
    target: @Composable () -> Unit,
) {
    val lifted = DSTheme.component("contextMenu").option("lift") == "raised"
    if (LocalInlineOverlay.current != null && open) {
        InlineContextMenu(sections, accessibilityLabel, lifted, modifier, target)
        return
    }
    val outer = LocalDSThing.current
    val change by rememberUpdatedState(onOpenChange)
    val haptics = LocalHapticFeedback.current
    // The thing's own shape can be wider than the place it has, so the two are marked apart.
    val place = remember { AnchorSpot() }
    val shape = remember { AnchorSpot() }
    val actions =
        sections.flatten().filter { it.enabled }.map { item ->
            CustomAccessibilityAction(item.label) {
                item.onClick()
                true
            }
        }
    val thing =
        DSThing(
            actions = outer.actionsWith(actions),
            opens = ThingMenu(openLabel) { change(true) },
            held = open && !lifted,
            onPlace = shape::moved,
        )
    Box(
        modifier
            .marks(place)
            .onPreviewKeyEvent {
                val asks = it.key == Key.Menu || it.key == Key.F10 && it.isShiftPressed
                if (asks && it.type == KeyEventType.KeyDown) change(true)
                asks
            }.pointerInput(Unit) {
                awaitHold {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    change(true)
                }
            },
        propagateMinConstraints = true,
    ) { CompositionLocalProvider(LocalDSThing provides thing, content = target) }
    val close = { onOpenChange(false) }
    OverlayWindow(open, close, OverlaySpeed.Quick) { motion ->
        val space = DSTheme.space
        if (lifted) {
            Scrim(motion) {}
            Box(Modifier.matchParentSize().graphicsLayer { alpha = motion.opacity }) { LiftedThing(place, shape, target) }
        }
        Box(Modifier.matchParentSize().outsideTouch(close))
        AnchoredPlacement(
            spot = if (shape.bounds == null) place else shape,
            gap = space.xs,
            margin = space.xs,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = motion.opacity }.safeDrawingPadding(),
        ) { MenuPanel(sections, close, accessibilityLabel, component = "contextMenu") }
    }
}

/**
 * Calls [open] when a finger has been down for the spec's time without moving away, or at once for a secondary click. What the
 * finger does afterwards goes nowhere, so letting go is not a tap.
 */
private suspend fun PointerInputScope.awaitHold(open: () -> Unit) =
    awaitEachGesture {
        // Something further out, such as an open row of Swipe Actions, may have taken the press.
        val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Initial)
        val secondary = currentEvent.buttons.isSecondaryPressed
        if (!secondary) {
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
        open()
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
    modifier: Modifier,
    target: @Composable () -> Unit,
) = Box(Modifier.fillMaxSize()) {
    if (lifted) Scrim(OverlayMotion(null)) {}
    val reach = rowInset().outset
    val side = DSTheme.space.screen - DSTheme.space.sm
    Column(modifier.padding(horizontal = side)) {
        Box {
            if (lifted) LiftFill(Modifier.matchParentSize())
            val held = DSThing(emptyList(), held = !lifted)
            Box(Modifier.padding(horizontal = reach)) { CompositionLocalProvider(LocalDSThing provides held, content = target) }
        }
        MenuPanel(sections, {}, accessibilityLabel, Modifier.padding(vertical = DSTheme.space.xs), component = "contextMenu")
    }
}

private const val HOLD_TIME = 500L

/** A finger that moves this far is not holding still. */
private val SLIP = 10.dp
