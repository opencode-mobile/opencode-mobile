package dev.opencode.designsystem.draw

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSPressStyle
import dev.opencode.designsystem.spec.DSStateStyle
import dev.opencode.designsystem.theme.DSTheme

/** A state [DSForcedState] can hold a component in. */
enum class DSInteractionState { enabled, pressed, focused }

private val LocalForcedState = compositionLocalOf { DSInteractionState.enabled }

/** Draws the components inside as if pressed or keyboard-focused. For galleries and captures, not for app code. */
@Composable
fun DSForcedState(
    state: DSInteractionState,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalForcedState provides state, content = content)
}

/** The interaction state of one pressable. Make it with [rememberDSPress] and hand it to the modifiers below. */
@Stable
internal class DSPress(
    val interactions: MutableInteractionSource,
    /** False dims the control and stops input. */
    val enabled: Boolean,
    /** Stops input without dimming, for example while loading. */
    val busy: Boolean,
    val pressed: Boolean,
    val focused: Boolean,
    private val progress: State<Float>,
) {
    /** 0 at rest, 1 fully pressed. Read it while drawing, not while composing. */
    val fraction: Float get() = progress.value
}

@Composable
internal fun rememberDSPress(
    enabled: Boolean = true,
    busy: Boolean = false,
): DSPress {
    val interactions = remember { MutableInteractionSource() }
    val forced = LocalForcedState.current
    val touched by interactions.collectIsPressedAsState()
    val hasFocus by interactions.collectIsFocusedAsState()
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val pressed = enabled && (touched || forced == DSInteractionState.pressed)
    val focused = enabled && (hasFocus && keyboard || forced == DSInteractionState.focused)
    val progress = animateFloatAsState(if (pressed) 1f else 0f, DSTheme.motion.quickSpec(), label = "press")
    return DSPress(interactions, enabled, busy, pressed, focused, progress)
}

/**
 * Everything a pressable does except its fill: touch size, input, `state.press` movement, focus ring and disabled
 * opacity. Follow it with [dsContainer] and the same [press], [shape] and [elevation]; `DSPressable` does both. A [joined]
 * control touches its neighbours, so it follows [dsContainer] with [dsInsetFocusRing] instead.
 */
@Composable
internal fun Modifier.dsPressable(
    press: DSPress,
    onClick: () -> Unit,
    shape: Shape,
    elevation: DSElevation = DSTheme.elevation.none,
    role: Role? = Role.Button,
    joined: Boolean = false,
): Modifier =
    dsTouchTarget()
        .clickable(
            interactionSource = press.interactions,
            indication = null,
            enabled = press.enabled && !press.busy,
            role = role,
            onClick = onClick,
        ).dsPressMotion(press, elevation)
        .dsDisabled(!press.enabled)
        .then(if (joined) Modifier else Modifier.dsFocusRing(press.focused, shape))

/** Reserves at least the `touch` size and centres the control in it. */
@Composable
internal fun Modifier.dsTouchTarget(): Modifier {
    val touch = DSTheme.size.touch
    return layout { measurable, constraints ->
        val control = measurable.measure(constraints)
        val width = constraints.constrainWidth(maxOf(control.width, touch.roundToPx()))
        val height = constraints.constrainHeight(maxOf(control.height, touch.roundToPx()))
        layout(width, height) {
            control.place((width - control.width) / 2, (height - control.height) / 2)
        }
    }
}

/** `scale` shrinks the control; `sink` moves it onto its shadow. */
@Composable
internal fun Modifier.dsPressMotion(
    press: DSPress,
    elevation: DSElevation,
): Modifier {
    val pressScale = DSTheme.motion.pressScale
    return when (DSTheme.state.press) {
        DSPressStyle.overlay -> this
        DSPressStyle.scale ->
            graphicsLayer {
                scaleX = lerp(1f, pressScale, press.fraction)
                scaleY = scaleX
            }
        DSPressStyle.sink ->
            if (elevation.isNone) {
                this
            } else {
                graphicsLayer {
                    translationX = elevation.x.toPx() * press.fraction
                    translationY = elevation.y.toPx() * press.fraction
                }
            }
    }
}

/** How strongly the pressed overlay covers a fill. */
internal fun DSStateStyle.overlayOpacity(elevation: DSElevation): Float =
    when {
        press != DSPressStyle.sink -> pressedOverlay
        elevation.isNone -> SINK_WITHOUT_SHADOW_OVERLAY
        else -> 0f
    }

/** The keyboard focus ring, outside [shape] and following its corners. */
@Composable
internal fun Modifier.dsFocusRing(
    focused: Boolean,
    shape: Shape,
): Modifier {
    if (!focused) return this
    val state = DSTheme.state
    val color = DSTheme.component("focusRing").color("color")
    return drawWithContent {
        drawContent()
        val width = state.focusWidth.toPx()
        val grow = state.focusOffset.toPx() + width / 2
        val ring = Size(size.width + 2 * grow, size.height + 2 * grow)
        val outline = shape.grownBy(grow, size, this).createOutline(ring, layoutDirection, this)
        translate(-grow, -grow) { drawOutline(outline, color, style = Stroke(width)) }
    }
}

/** The focus ring inside [shape], for a control that touches its neighbours or a scrolling parent's edge. */
@Composable
internal fun Modifier.dsInsetFocusRing(
    focused: Boolean,
    shape: Shape,
): Modifier {
    if (!focused) return this
    val width = DSTheme.state.focusWidth
    val color = DSTheme.component("focusRing").color("color")
    return drawWithContent {
        drawContent()
        val line = width.toPx()
        val ring = Size(size.width - line, size.height - line)
        translate(line / 2, line / 2) {
            drawOutline(shape.createOutline(ring, layoutDirection, this@drawWithContent), color, style = Stroke(line))
        }
    }
}

/** Fades the control as one picture, its shadow included, so its layers do not show through each other. */
@Composable
internal fun Modifier.dsDisabled(disabled: Boolean): Modifier {
    if (!disabled) return this
    val state = DSTheme.state
    val high = DSTheme.elevation.high
    return drawWithContent {
        // A plain alpha layer would cut the shadow off at the control's bounds.
        val reach = (maxOf(high.x, high.y, 0.dp) + high.blur * 2).toPx()
        val bounds = Rect(-reach, -reach, size.width + reach, size.height + reach)
        val canvas = drawContext.canvas
        canvas.saveLayer(bounds, Paint().apply { alpha = state.disabledOpacity })
        drawContent()
        canvas.restore()
    }
}

/** The same corners, [grow] pixels further out. Square corners stay square. */
private fun Shape.grownBy(
    grow: Float,
    size: Size,
    density: Density,
): Shape {
    if (this !is CornerBasedShape) return this

    fun CornerSize.grown(): CornerSize {
        val radius = toPx(size, density)
        return CornerSize(if (radius > 0f) radius + grow else 0f)
    }
    return RoundedCornerShape(topStart.grown(), topEnd.grown(), bottomEnd.grown(), bottomStart.grown())
}

/** The spec's overlay for `sink` on a control with no elevation to sink into. */
private const val SINK_WITHOUT_SHADOW_OVERLAY = 0.12f
