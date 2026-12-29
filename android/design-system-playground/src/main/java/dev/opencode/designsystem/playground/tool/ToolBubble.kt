package dev.opencode.designsystem.playground.tool

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.dsPageScroll
import dev.opencode.designsystem.spec.DSGlyph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The bubble of one sample screen. It lives outside what draws it, which moves to another window while an overlay is open. */
@Stable
internal class BubbleState(
    private val scope: CoroutineScope,
    place: BubblePlace,
    private val onPlace: (BubblePlace) -> Unit,
) {
    var place by mutableStateOf(place)
        private set
    var isOpen by mutableStateOf(false)
        private set

    /** The middle of the bubble as it is drawn. */
    var centre by mutableStateOf(Offset.Zero)

    /** The window it was drawn in last. */
    var room = BubbleRoom(0f, 0f)
    var isRtl = false

    /** The middle under the finger that drags it. */
    private var held by mutableStateOf<Offset?>(null)
    val isHeld: Boolean get() = held != null

    /** How far it still is from its place. */
    private val away = Animatable(Offset.Zero, Offset.VectorConverter)
    val strength = Animatable(1f)

    /** How far the panel is open. */
    val grown = Animatable(0f)
    private var touches by mutableIntStateOf(0)
    var hasFocus by mutableStateOf(false)

    /** Whether a keyboard has come to the closed bubble from an open overlay, which has a window of its own. */
    var hasKeys by mutableStateOf(false)
    val button = FocusRequester()

    fun drawnAt(rest: Offset): Offset = held ?: (rest + away.value)

    fun open(opens: Boolean) {
        isOpen = opens
        touched()
    }

    fun touched() {
        touches++
    }

    fun lift() {
        open(false)
        held = centre
    }

    fun drag(by: Offset) {
        held = held?.plus(by)
    }

    fun drop() {
        val from = held ?: return
        goTo(room.dropped(from, isRtl), from)
        touched()
    }

    fun changeSide() = goTo(place.copy(atEnd = !place.atEnd), centre)

    private fun goTo(
        to: BubblePlace,
        from: Offset,
    ) {
        place = to
        onPlace(to)
        val rest = room.rest(to, isRtl)
        scope.launch {
            away.snapTo(from - rest)
            held = null
            away.animateTo(Offset.Zero, tween(GLIDE, easing = EaseOut))
        }
    }

    /** Opens and closes the panel, and lets a bubble that nobody touches step back. */
    @Composable
    fun Moves() {
        LaunchedEffect(isOpen) { grown.animateTo(if (isOpen) 1f else 0f, tween(OPENING, easing = EaseOut)) }
        val isBusy = isOpen || hasFocus || held != null
        LaunchedEffect(touches, isBusy) {
            strength.snapTo(1f)
            if (isBusy) return@LaunchedEffect
            delay(QUIET_AFTER)
            strength.animateTo(QUIET, tween(GLIDE))
        }
    }

    private companion object {
        const val GLIDE = 250
        const val OPENING = 180
        const val QUIET_AFTER = 4_000L
        const val QUIET = 0.55f
    }
}

/** [place] is where the bubble starts, and [onPlace] hears where a person moves it. */
@Composable
internal fun rememberBubble(
    place: BubblePlace,
    onPlace: (BubblePlace) -> Unit,
): BubbleState {
    val scope = rememberCoroutineScope()
    val hears by rememberUpdatedState(onPlace)
    return remember { BubbleState(scope, place) { hears(it) } }.also { it.Moves() }
}

/** Closes the open panel with Escape. When the key is let go: an overlay under it would hear that otherwise, and close too. */
internal fun Modifier.escapeCloses(bubble: BubbleState): Modifier =
    onPreviewKeyEvent {
        (bubble.isOpen && it.key == Key.Escape).also { isOurs -> if (isOurs && it.type == KeyEventType.KeyUp) bubble.open(false) }
    }

/** Gives the [bubble] the focus when a keyboard starts on this page, which would begin with what stands highest. */
internal fun Modifier.startsAt(bubble: BubbleState): Modifier =
    focusProperties { onEnter = { if (requestedFocusDirection != FocusDirection.Enter) bubble.button.requestFocus() } }.focusGroup()

/**
 * The tool's controls over a whole window: a round button that can be dragged to either side, and the [panel] it opens. [system] is what
 * the bubble keeps clear of. Only the button takes touches while the panel is closed. An open one takes them all, and one outside
 * closes it.
 */
@Composable
internal fun ToolBubble(
    bubble: BubbleState,
    system: WindowInsets,
    modifier: Modifier = Modifier,
    panel: @Composable ColumnScope.() -> Unit,
) {
    val direction = LocalLayoutDirection.current
    val byKeys = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val controls = remember { FocusRequester() }
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(bubble.isOpen) {
        if (byKeys && bubble.isOpen != wasOpen) {
            withFrameNanos {}
            (if (bubble.isOpen) controls else bubble.button).requestFocus()
        }
        wasOpen = bubble.isOpen
    }
    Layout(
        contents =
            listOf(
                { BubbleButton(bubble, Modifier.focusRequester(bubble.button)) },
                { if (bubble.isOpen || bubble.grown.value > 0f) Panel(Modifier.focusRequester(controls), panel) },
                { if (bubble.isOpen) Box(Modifier.fillMaxSize().closes(bubble)) },
            ),
        modifier =
            modifier
                .fillMaxSize()
                .semantics {
                    isTraversalGroup = true
                    traversalIndex = -1f
                }.focusProperties { onExit = { if (bubble.isOpen) cancelFocusChange() } }
                .focusGroup(),
    ) { (buttons, panels, outside), constraints ->
        val room = roomOf(constraints.maxWidth, constraints.maxHeight, system, direction)
        bubble.room = room
        bubble.isRtl = direction == LayoutDirection.Rtl
        val rest = room.rest(bubble.place, bubble.isRtl)
        val round = buttons.single().measure(Constraints())
        val behind = outside.map { it.measure(constraints) }
        val wide = room.panelWidth.dp.roundToPx()
        val opened =
            panels.map {
                val place = room.panel(rest, it.maxIntrinsicHeight(wide).toDp().value)
                place to it.measure(Constraints.fixed(wide, place.height.dp.roundToPx()))
            }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val centre = bubble.drawnAt(rest)
            bubble.centre = centre
            // First in the order of the focus, though it lies on top.
            round.place((centre.x.dp.toPx() - round.width / 2f).roundToInt(), (centre.y.dp.toPx() - round.height / 2f).roundToInt(), 2f)
            behind.forEach { it.place(0, 0) }
            opened.forEach { (place, part) ->
                part.placeWithLayer(place.left.dp.roundToPx(), place.top.dp.roundToPx(), 1f) {
                    val grown = bubble.grown.value
                    alpha = grown
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    scaleX = SMALLEST + (1 - SMALLEST) * grown
                    scaleY = scaleX
                    transformOrigin = TransformOrigin((rest.x - place.left) / place.width, (rest.y - place.top) / place.height)
                }
            }
        }
    }
}

/** The room of a window this large, in pixels. */
internal fun Density.roomOf(
    width: Int,
    height: Int,
    system: WindowInsets,
    direction: LayoutDirection,
) = BubbleRoom(
    width = width.toDp().value,
    height = height.toDp().value,
    left = system.getLeft(this, direction).toDp().value,
    top = system.getTop(this).toDp().value,
    right = system.getRight(this, direction).toDp().value,
    bottom = system.getBottom(this).toDp().value,
)

/** The closed bubble by itself, for a window that is only a little larger and hears the finger itself. */
@Composable
internal fun LoneBubble(bubble: BubbleState) = BubbleButton(bubble, Modifier.focusRequester(bubble.button))

@Composable
private fun BubbleButton(
    bubble: BubbleState,
    modifier: Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val ring = focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    LaunchedEffect(ring) { bubble.hasFocus = ring }
    Box(
        modifier
            .graphicsLayer {
                alpha = bubble.strength.value
                // Its shadow reaches past it, and a layer of its own would cut that off.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }.toolRing(ring, radius = (BUBBLE / 2).dp)
            .lifted(CircleShape)
            // Also for touches: the corners round the circle are the screen's.
            .clip(CircleShape)
            .background(Tool.colors.page)
            .toolEdge(CircleShape, Tool.colors.line)
            .moves(bubble)
            .clickable(interactions, indication = null, role = Role.Button) { bubble.open(!bubble.isOpen) }
            .semantics {
                contentDescription = "Playground controls"
                if (bubble.isOpen) {
                    collapse {
                        bubble.open(false)
                        true
                    }
                } else {
                    expand {
                        bubble.open(true)
                        true
                    }
                }
                customActions =
                    listOf(
                        CustomAccessibilityAction("Move to the other side") {
                            bubble.changeSide()
                            true
                        },
                    )
            }.size(BUBBLE.dp),
        Alignment.Center,
    ) { ToolGlyph(DSGlyph.sliders, size = 20.dp, color = Tool.colors.text) }
}

/** Follows a finger that drags it. */
private fun Modifier.moves(bubble: BubbleState): Modifier =
    pointerInput(bubble) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            bubble.touched()
        }
    }.pointerInput(bubble) {
        detectDragGestures(onDragStart = { bubble.lift() }, onDragEnd = bubble::drop, onDragCancel = bubble::drop) { change, by ->
            change.consume()
            bubble.drag(Offset(by.x.toDp().value, by.y.toDp().value))
        }
    }

/** Takes every touch, and closes the panel when the last finger is up. */
private fun Modifier.closes(bubble: BubbleState): Modifier =
    pointerInput(bubble) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false).consume()
            do {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            bubble.open(false)
        }
    }

@Composable
private fun Panel(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(ToolRadius.stage)
    Column(
        modifier
            .lifted(shape)
            .clip(shape)
            .background(Tool.colors.page)
            .toolEdge(shape, Tool.colors.line)
            // What lies between its controls is not outside it.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }
            .semantics { paneTitle = "Playground controls" }
            .focusGroup()
            .dsPageScroll(rememberScrollState(), edge = TOOL_RING_ROOM)
            .padding(12.dp),
        content = content,
    )
}

/** A soft shadow, the same in light and dark. */
private fun Modifier.lifted(shape: Shape): Modifier =
    dropShadow(shape, Shadow(radius = 8.dp, color = Color.Black.copy(alpha = 0.18f), offset = DpOffset(0.dp, 2.dp)))

private const val SMALLEST = 0.9f
