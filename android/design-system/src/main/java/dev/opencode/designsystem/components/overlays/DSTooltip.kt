package dev.opencode.designsystem.components.overlays

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlassPlace
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.KeepTextSize
import kotlinx.coroutines.delay

enum class DSTooltipEdge { above, below }

/**
 * A short hint about [anchor]. It shows on a long press, under a mouse pointer and with keyboard focus, on the other
 * side of the anchor when [edge] has no room, and stays while [shown] is true. The anchor keeps its own accessibility
 * label.
 */
@Composable
fun DSTooltip(
    text: String,
    modifier: Modifier = Modifier,
    edge: DSTooltipEdge = DSTooltipEdge.above,
    shown: Boolean = false,
    anchor: @Composable () -> Unit,
) {
    if (LocalInlineOverlay.current != null) {
        Column(modifier, Arrangement.spacedBy(DSTheme.space.xs), Alignment.CenterHorizontally) {
            if (edge == DSTooltipEdge.above) Tip(text)
            anchor()
            if (edge == DSTooltipEdge.below) Tip(text)
        }
        return
    }
    var pressed by remember { mutableStateOf(false) }
    var hovered by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard

    // A long press has no end to wait for, so its hint leaves by itself.
    val reading = DSTheme.motion.slow * READING_STEPS.toLong()
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(pressed) {
        if (!pressed) return@LaunchedEffect
        delay(accessibility?.calculateRecommendedTimeoutMillis(reading, containsText = true) ?: reading)
        pressed = false
    }
    Box(
        modifier
            .onFocusChanged { focused = it.hasFocus }
            .onPreviewKeyEvent {
                if (it.key == Key.Escape) {
                    focused = false
                    hovered = false
                }
                false
            }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (down.type == PointerType.Mouse) return@awaitEachGesture
                    try {
                        withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation(PointerEventPass.Initial) }
                    } catch (_: PointerEventTimeoutCancellationException) {
                        pressed = true
                        // The press asked for the hint, so letting go must not also click the anchor.
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                }
            }.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.first().type != PointerType.Mouse) continue
                        when (event.type) {
                            PointerEventType.Enter -> hovered = true
                            PointerEventType.Exit, PointerEventType.Press -> hovered = false
                        }
                    }
                }
            },
    ) {
        anchor()
        TipPopup(text, edge, shown = shown || pressed || hovered || focused && keyboard)
    }
}

@Composable
private fun TipPopup(
    text: String,
    edge: DSTooltipEdge,
    shown: Boolean,
) {
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = shown
    if (!visible.currentState && !visible.targetState) return
    val density = LocalDensity.current
    val gap = with(density) { DSTheme.space.xs.roundToPx() }
    Popup(popupPositionProvider = remember(edge, gap) { TipPosition(edge, gap) }) {
        val motion = DSTheme.motion
        val opacity by rememberTransition(visible, "tooltip").animateFloat({ motion.quickSpec() }, "opacity") { if (it) 1f else 0f }
        KeepTextSize(density) {
            CompositionLocalProvider(LocalDSGlassPlace provides DSGlassPlace.outside) {
                Tip(
                    text = text,
                    modifier =
                        Modifier
                            .graphicsLayer { alpha = opacity.coerceIn(0f, 1f) }
                            .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

@Composable
private fun Tip(
    text: String,
    modifier: Modifier = Modifier,
) {
    val style = DSTheme.component("tooltip")
    DSContainer(
        fill = dsFill(style.option("fill"), stroke = style.stroke("stroke")).asGround(),
        shape = style.shape("radius"),
        modifier = modifier.widthIn(max = DSTheme.size.touch * MAX_WIDTH_TOUCHES),
    ) {
        DSLabel(
            text = text,
            type = style.text("text"),
            modifier = Modifier.padding(horizontal = DSTheme.space.sm, vertical = DSTheme.space.xs),
            align = TextAlign.Center,
        )
    }
}

/** Centred on the anchor's [edge], or the other one when the window ends there. */
private class TipPosition(
    private val edge: DSTooltipEdge,
    private val gap: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val above = anchorBounds.top - gap - popupContentSize.height
        val below = anchorBounds.bottom + gap
        val fitsAbove = above >= 0
        val fitsBelow = below + popupContentSize.height <= windowSize.height
        val y =
            when (edge) {
                DSTooltipEdge.above -> if (fitsAbove || !fitsBelow) above else below
                DSTooltipEdge.below -> if (fitsBelow || !fitsAbove) below else above
            }
        val x = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
        return IntOffset(x.coerceIn(gap, (windowSize.width - popupContentSize.width - gap).coerceAtLeast(gap)), y)
    }
}

private const val MAX_WIDTH_TOUCHES = 5

/** How long a hint stays after a long press, in slow motion steps. Accessibility settings can make it longer. */
private const val READING_STEPS = 6
