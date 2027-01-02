package dev.opencode.designsystem.draw

import android.os.SystemClock
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSPointer
import dev.opencode.designsystem.spec.DSPressStyle
import dev.opencode.designsystem.spec.DSStateStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance

/** A state [DSForcedState] can hold a component in. */
enum class DSInteractionState { enabled, pressed, focused }

internal val LocalForcedState = compositionLocalOf { DSInteractionState.enabled }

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
    /** Where it is touched: one place, or the two halves of a Split Button. */
    val touches: List<DSTouch>,
    /** False dims the control and stops input. */
    val enabled: Boolean,
    /** Stops input without dimming. */
    val busy: Boolean,
    /** Works on what was asked: it keeps the focus and takes no press. */
    val loading: Boolean,
    val pressed: Boolean,
    /** A mouse rests on it. */
    val hovered: Boolean,
    val focused: Boolean,
    private val progress: State<Float>,
    private val standing: State<Float>,
    private val mouse: State<Float>,
    private val motion: State<Float>,
) {
    val interactions: MutableInteractionSource get() = touches.first().interactions

    /** For the control's own `clickable`: it draws nothing, and says where the touch is. The tint is [dsPressTint]'s. */
    val touch: DSTouch get() = touches.first()

    /** 0 at rest, 1 fully pressed: there at once, and gone over `quick`. Read it while drawing, not while composing. */
    val fraction: Float get() = progress.value

    /** The same, only of a press that no finger makes: one that is held for a picture, or while its menu is open. */
    val settled: Float get() = standing.value

    /** 1 while a mouse rests on it. */
    val hover: Float get() = mouse.value

    /** How far it has moved or shrunk. A thing that is only held while its menu is open keeps the tint and stands in its own place. */
    val moved: Float get() = motion.value
}

/** Where a control is touched. Given to its `clickable` as the indication, it knows the place that a press is counted from. */
@Stable
internal class DSTouch : IndicationNodeFactory {
    val interactions = MutableInteractionSource()
    private var node: Modifier.Node? = null

    val coordinates: LayoutCoordinates? get() = node?.takeIf { it.isAttached }?.requireLayoutCoordinates()

    override fun create(interactionSource: InteractionSource): DelegatableNode = PlaceNode()

    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = System.identityHashCode(this)

    private inner class PlaceNode : Modifier.Node() {
        override fun onAttach() {
            this@DSTouch.node = this
        }

        override fun onDetach() {
            if (this@DSTouch.node === this) this@DSTouch.node = null
        }
    }
}

@Composable
internal fun rememberDSPress(
    enabled: Boolean = true,
    busy: Boolean = false,
    loading: Boolean = false,
    /** How it moves both when it is pressed and when it is let go, where the style says so. */
    move: FiniteAnimationSpec<Float>? = null,
): DSPress {
    val touch = remember { DSTouch() }
    val interactions = touch.interactions
    val forced = LocalForcedState.current
    val touched by interactions.collectShownPress(shortestPress(DSTheme.motion.quick.toLong()))
    val hasFocus by interactions.collectIsFocusedAsState()
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val held = LocalDSThing.current?.held == true
    val pressed = enabled && (!busy && !loading && (touched || held) || forced == DSInteractionState.pressed)
    val focused = enabled && (hasFocus && keyboard || forced == DSInteractionState.focused)
    val hasMouse by interactions.collectIsHoveredAsState()
    val hovered = enabled && !busy && !loading && hasMouse
    val stands = pressed && (held || forced == DSInteractionState.pressed)
    val quick = DSTheme.motion.quickSpec<Float>()
    val progress = animateFloatAsState(if (pressed) 1f else 0f, if (pressed) snap() else quick, label = "press")
    val standing = animateFloatAsState(if (stands) 1f else 0f, if (stands) snap() else quick, label = "held")
    val mouse = animateFloatAsState(if (hovered) 1f else 0f, quick, label = "hover")
    val moves = animateFloatAsState(if (pressed && !held) 1f else 0f, move ?: quick, label = "press motion")
    return DSPress(remember(touch) { listOf(touch) }, enabled, busy, loading, pressed, hovered, focused, progress, standing, mouse, moves)
}

/**
 * Whether the control draws as pressed. In a scrolling page Compose reports the press of a quick tap only together with
 * its release, so a press shows for at least [hold] milliseconds.
 */
@Composable
private fun InteractionSource.collectShownPress(hold: Long): State<Boolean> {
    val shown = remember(this) { mutableStateOf(false) }
    // Not a key: a tap can change the style, and a new effect would miss the release it has to show.
    val shortest by rememberUpdatedState(hold)
    LaunchedEffect(this) { interactions.followPresses({ shortest }, { pressClock() }) { shown.value = it } }
    return shown
}

/** What the time a press has shown is measured with. A test that stops the clock of the page puts that one here. */
internal var pressClock: () -> Long = SystemClock::uptimeMillis

/** How long a press shows at least, in milliseconds: the time it takes to shrink the control, [quick], and [PRESS_SHOWN]. */
internal fun shortestPress(quick: Long): Long = quick + PRESS_SHOWN

/** Calls [show] as presses begin and end. A release waits until [hold] has passed; a press that turns into a scroll ends at once. */
internal suspend fun Flow<Interaction>.followPresses(
    hold: () -> Long,
    now: () -> Long,
    show: (Boolean) -> Unit,
) {
    var since = 0L
    filterIsInstance<PressInteraction>().collectLatest { press ->
        when (press) {
            is PressInteraction.Press -> {
                since = now()
                show(true)
            }
            is PressInteraction.Release -> {
                delay(hold() - (now() - since))
                show(false)
            }
            is PressInteraction.Cancel -> show(false)
        }
    }
}

/**
 * Everything a pressable does except its fill: input, `state.press` movement, focus ring and disabled opacity. A control smaller than
 * the `touch` size keeps its own size in the layout: Compose already takes touches around it. Follow it with [dsContainer] and the same
 * [press], [shape] and [elevation]; `DSPressable` does both. A [joined] control touches its neighbours, so it follows [dsContainer] with
 * [dsInsetFocusRing] instead, unless [ringLiesOverTouch]: then the ring is here, in [ringShape]. With [fades] off the surface keeps its
 * strength when disabled, and what stands on it has to fade by itself. With [moves] off a press moves nothing. A [longPress] is felt
 * once, after the system's own time, and the control is then not pressed. [over] is what a press draws over the control where the style
 * asks for it, null for nothing.
 */
@Composable
internal fun Modifier.dsPressable(
    press: DSPress,
    onClick: () -> Unit,
    shape: Shape,
    elevation: DSElevation = DSTheme.elevation.none,
    role: Role? = Role.Button,
    joined: Boolean = false,
    fades: Boolean = true,
    moves: Boolean = true,
    longPress: DSLongPress? = null,
    ringShape: Shape = shape,
    line: Modifier = Modifier,
    over: DSOverTint? = DSOverTint(shape),
): Modifier {
    val takes = press.enabled && !press.busy
    val ringOver = ringLiesOverTouch(moves)
    return then(LocalDSThing.current?.modifier ?: Modifier)
        .focusShape(if (joined) 0.dp else focusRingRoom(), isControl = takes)
        .loads(press)
        .dsTouch(press, onClick, shape, role, longPress, ring = ringShape.takeIf { ringOver }, line = line, over = over)
        .then(if (moves) Modifier.dsPressMotion(press, elevation) else Modifier)
        .dsDisabled(fades && !press.enabled)
        .then(if (joined || ringOver) Modifier else Modifier.dsFocusRing(press.focused, shape))
}

/**
 * The input alone: a tap, and what [longPress] does. A [DSPressHook] goes right before it, and then a [line] and a [ring] that lie over
 * the touch and what it draws [over] the control.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.dsTouch(
    press: DSPress,
    onClick: () -> Unit,
    shape: Shape,
    role: Role? = Role.Button,
    longPress: DSLongPress? = null,
    ring: Shape? = null,
    line: Modifier = Modifier,
    over: DSOverTint? = DSOverTint(shape),
): Modifier {
    val hook = LocalDSPressHook.current
    val takes = press.enabled && !press.busy
    val indication = press.indication(over)
    val held by rememberUpdatedState(longPress)
    val hold = remember { { held?.run?.invoke() ?: Unit } }
    val ringed =
        dsPointer(takes)
            .then(if (longPress != null && takes && !press.loading) Modifier.opensToo(hold) else Modifier)
            .then(hook.around(shape, takes))
            .then(line)
            .then(if (ring == null) Modifier else Modifier.dsRingOverTouch(press.focused, ring))
    if (longPress == null) {
        return ringed.clickable(
            interactionSource = press.interactions,
            indication = indication,
            enabled = takes,
            role = role,
            onClick = { if (!press.loading) onClick() },
        )
    }
    return ringed.combinedClickable(
        interactionSource = press.interactions,
        indication = indication,
        enabled = takes,
        role = role,
        onLongClickLabel = longPress.label,
        // The haptic of a long press comes with it.
        onLongClick = { if (!press.loading) hold() },
        onClick = { if (!press.loading) onClick() },
    )
}

/** `state.pointer`: a mouse over a control that [takes] input is a hand, and over one that does not an arrow, whatever is around it. */
@Composable
internal fun Modifier.dsPointer(takes: Boolean): Modifier =
    if (DSTheme.state.pointer == DSPointer.hand) pointerHoverIcon(if (takes) PointerIcon.Hand else PointerIcon.Default) else this

/** A screen reader hears of a control that is loading that it cannot be pressed now; its spinner says that it is busy. */
internal fun Modifier.loads(press: DSPress): Modifier = if (press.loading) semantics { disabled() } else this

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
                scaleX = lerp(1f, pressScale, press.moved)
                scaleY = scaleX
            }
        DSPressStyle.sink ->
            if (elevation.isNone) {
                this
            } else {
                graphicsLayer {
                    translationX = elevation.x.toPx() * press.moved
                    translationY = elevation.y.toPx() * press.moved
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

/** How strongly the tint covers a fill while a mouse rests on it: as the style says, or half as much as a press. */
internal fun DSStateStyle.hoverOpacity(): Float = hoverOverlay ?: hoverOpacityOfWords()

/** The same behind the words of a link, which has no layer of the system's ripple. */
internal fun DSStateStyle.hoverOpacityOfWords(): Float =
    (if (press == DSPressStyle.sink) SINK_WITHOUT_SHADOW_OVERLAY else pressedOverlay) / 2

@Composable
internal fun focusRingColor(): Color = LocalDSOnSolid.current ?: DSTheme.component("focusRing").color("color")

/** Focus Ring's `place: inside`: every ring of the style lies inside its control's own edge, and nothing keeps room for one. */
@Composable
internal fun ringLiesInside(): Boolean = DSTheme.component("focusRing").option("place") == "inside"

/**
 * Whether the ring goes before what takes the press, and so over all that a press draws. Only one that lies inside does. One that gets
 * smaller with its pressed control goes after it, as the control's movement does.
 */
@Composable
internal fun ringLiesOverTouch(moves: Boolean = true): Boolean =
    ringLiesInside() && (!moves || DSTheme.state.press == DSPressStyle.overlay)

/**
 * The ring where [ringLiesOverTouch], right before what takes the press. It is there without the focus too, so that nothing before a
 * control changes when it gets it.
 */
@Composable
internal fun Modifier.dsRingOverTouch(
    focused: Boolean,
    shape: Shape,
): Modifier {
    if (LocalDSPressHook.current?.ring != null) return this
    // Asked for here too: the interactions of a control that gets the focus in the moment it appears can come before anyone listens.
    var hasFocus by remember { mutableStateOf(false) }
    return onFocusChanged { hasFocus = it.isFocused }.ringInside(focused || hasFocus, shape)
}

/** The ring at the edge of [shape], and a thin line along its inner side, which tells it from a control as dark as it is. */
@Composable
private fun Modifier.ringInside(
    focused: Boolean,
    shape: Shape,
): Modifier {
    val color = focusRingColor()
    val inner = DSTheme.colors.surfaceQuiet
    val width = DSTheme.state.focusWidth
    val thin = DSTheme.stroke.thin
    return drawWithContent {
        drawContent()
        if (!focused) return@drawWithContent
        val ring = width.toPx()
        val line = thin.toPx()
        lineInside(shape, ring / 2f, ring, color)
        lineInside(shape, ring + line / 2f, line, inner)
    }
}

/** A line of [width] whose middle is [inset] inside the edge. It has the corners of [shape], not smaller ones. */
private fun DrawScope.lineInside(
    shape: Shape,
    inset: Float,
    width: Float,
    color: Color,
) {
    val box = Size((size.width - inset * 2f).coerceAtLeast(0f), (size.height - inset * 2f).coerceAtLeast(0f))
    val outline = shape.createOutline(box, layoutDirection, this)
    translate(inset, inset) { drawOutline(outline, color, style = Stroke(width)) }
}

/** The ring round words that are part of a text, one box for each line. */
@Immutable
internal class WordsRing(
    private val color: Color,
    private val width: Dp,
    private val offset: Dp,
    private val corner: Dp,
    /** The line along the inner side of a ring that lies inside, or null for one that lies outside. */
    private val inner: Color?,
    private val thin: Dp,
) {
    fun DrawScope.drawRound(line: Rect) {
        val ring = width.toPx()
        if (inner == null) {
            val grow = offset.toPx() + ring / 2
            frame(line.inflate(grow), color, ring, if (corner.value > 0f) corner.toPx() + grow else 0f)
        } else {
            val hair = thin.toPx()
            frame(line.deflate(ring / 2), color, ring, corner.toPx())
            frame(line.deflate(ring + hair / 2), inner, hair, corner.toPx())
        }
    }

    private fun DrawScope.frame(
        box: Rect,
        color: Color,
        width: Float,
        radius: Float,
    ) {
        if (!box.isEmpty) drawRoundRect(color, box.topLeft, box.size, CornerRadius(radius), Stroke(width))
    }
}

@Composable
internal fun wordsRing(): WordsRing =
    WordsRing(
        color = focusRingColor(),
        width = DSTheme.state.focusWidth,
        offset = DSTheme.state.focusOffset,
        corner = DSTheme.shape.xs,
        inner = if (ringLiesInside()) DSTheme.colors.surfaceQuiet else null,
        thin = DSTheme.stroke.thin,
    )

/** The keyboard focus ring, following the corners of [shape]: outside of it, or inside where the style says so. */
@Composable
internal fun Modifier.dsFocusRing(
    focused: Boolean,
    shape: Shape,
): Modifier {
    if (!focused || LocalDSPressHook.current?.ring != null) return this
    if (ringLiesInside()) return ringInside(focused = true, shape)
    val state = DSTheme.state
    val color = focusRingColor()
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
    if (!focused || LocalDSPressHook.current?.ring != null) return this
    if (ringLiesInside()) return ringInside(focused = true, shape)
    val width = DSTheme.state.focusWidth
    val color = focusRingColor()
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
internal fun Modifier.dsDisabled(
    disabled: Boolean,
    strength: Float = DSTheme.state.disabledOpacity,
): Modifier {
    if (!disabled) return this
    val high = DSTheme.elevation.high
    return drawWithContent {
        // A plain alpha layer would cut the shadow off at the control's bounds.
        val reach = (maxOf(high.x, high.y, 0.dp) + high.blur * 2).toPx()
        val bounds = Rect(-reach, -reach, size.width + reach, size.height + reach)
        val canvas = drawContext.canvas
        canvas.saveLayer(bounds, Paint().apply { alpha = strength })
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

/** Milliseconds a press stays at full strength: the spec's 200, and the frames it takes to start drawing. */
private const val PRESS_SHOWN = 240L

/** The spec's overlay for `sink` on a control with no elevation to sink into. */
private const val SINK_WITHOUT_SHADOW_OVERLAY = 0.12f
