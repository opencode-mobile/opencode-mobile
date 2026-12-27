package dev.opencode.designsystem.draw

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.TraversableNode.Companion.TraverseDescendantsAction
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.node.traverseDescendants
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.toSize
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.launch
import kotlin.math.abs

// "Keyboard focus" in the spec's README. Compose scrolls to what has focus as well, but with an animation and without knowing what
// lies over a scroll area, so the scrollers of the library do it themselves, before Compose finds nothing left to do.

/**
 * How far `[from]..[to]` has to move to be inside `[low]..[high]`: not at all, or just enough. What is larger than the room fills it
 * from its start, which is its lower end, or its upper one where it [startsHigh].
 */
internal fun missing(
    from: Float,
    to: Float,
    low: Float,
    high: Float,
    startsHigh: Boolean = false,
): Float =
    when {
        to - from > high - low ->
            when {
                from <= low && to >= high -> 0f
                startsHigh -> to - high
                else -> from - low
            }
        from < low -> from - low
        to > high -> to - high
        else -> 0f
    }

/**
 * Goes right after a scroll modifier with the same [scroll]: what gets focus inside is in view at once, [edge] clear of both ends.
 * [covered] says how many pixels at the bottom something lies over, for what stands between two places across. A [stop] learns
 * whether it is one.
 */
internal fun Modifier.showsFocus(
    scroll: ScrollState,
    orientation: Orientation = Orientation.Vertical,
    edge: Dp = 0.dp,
    stop: ScrollStop? = null,
    covered: (left: Float, right: Float) -> Int = NothingOver,
): Modifier = this then ShowsFocusElement(scroll, orientation, edge, stop, covered)

private val NothingOver = { _: Float, _: Float -> 0 }

private data class ShowsFocusElement(
    val scroll: ScrollState,
    val orientation: Orientation,
    val edge: Dp,
    val stop: ScrollStop?,
    val covered: (Float, Float) -> Int,
) : ModifierNodeElement<ShowsFocusNode>() {
    override fun create() = ShowsFocusNode(scroll, orientation, edge, stop, covered)

    override fun update(node: ShowsFocusNode) {
        node.scroll = scroll
        node.orientation = orientation
        node.edge = edge
        node.stop = stop
        node.covered = covered
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "showsFocus"
    }
}

private data class Extent(
    val scroll: ScrollState,
    val room: Int,
    val most: Int,
    val covered: Int,
)

private class ShowsFocusNode(
    scroll: ScrollState,
    var orientation: Orientation,
    var edge: Dp,
    var stop: ScrollStop?,
    var covered: (Float, Float) -> Int,
) : Modifier.Node(),
    BringIntoViewModifierNode,
    FocusEventModifierNode,
    CompositionLocalConsumerModifierNode {
    var scroll by mutableStateOf(scroll)

    /** What has focus, in the coordinates of the content, which do not move with the scroll. */
    private var asked: (() -> Rect?)? = null
    private var turn = 0
    private var inView = false

    override fun onAttach() {
        coroutineScope.launch {
            var last: Extent? = null
            snapshotFlow {
                val state = this@ShowsFocusNode.scroll
                Extent(state, state.viewportSize, state.maxValue, covered(0f, Float.MAX_VALUE)) to state.value
            }.collect { (extent, _) ->
                if (extent == last) {
                    // Someone who has scrolled away from it is not pulled back by a change of size.
                    inView = isInView()
                    return@collect
                }
                last = extent
                settle()
                stop?.let { it.isOn = extent.most > 0 && !startsWithControl() }
                if (inView && currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard) asked?.let { show(it) }
            }
        }
    }

    override fun onFocusEvent(focusState: FocusState) {
        if (!focusState.hasFocus) asked = null
    }

    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) {
        val shape = { boundsIn(childCoordinates, boundsProvider) }
        turn++
        val mine = turn
        if (show(shape)) settle()
        // Something else has got focus meanwhile, and asks for itself.
        if (mine == turn) bringIntoView(shape)
    }

    /** Scrolls to [shape] and says whether that moved anything. */
    private suspend fun show(shape: () -> Rect?): Boolean {
        asked = shape
        val span = span(shape() ?: return false)
        val by = missing(span.from, span.to, span.low, span.high, startsHigh = mirrored)
        val was = scroll.value
        if (abs(by) >= HALF_A_PIXEL) scroll.scrollBy(if (mirrored) -by else by)
        inView = true
        return scroll.value != was
    }

    private fun isInView(): Boolean = asked?.invoke()?.let(::span)?.let { it.to > it.low && it.from < it.high } ?: false

    /** A row counts its scroll from its start, which is at the right in a right-to-left layout. */
    private val mirrored: Boolean get() = orientation == Orientation.Horizontal && requireLayoutDirection() == LayoutDirection.Rtl

    private fun span(shape: Rect): Span {
        val at = if (mirrored) scroll.maxValue - scroll.value else scroll.value
        val clear = with(requireDensity()) { edge.toPx() }
        val room = scroll.viewportSize.toFloat()
        return if (orientation == Orientation.Horizontal) {
            Span(shape.left - at, shape.right - at, clear, room - clear)
        } else {
            Span(shape.top - at, shape.bottom - at, clear, room - clear - covered(shape.left, shape.right))
        }
    }

    private class Span(
        val from: Float,
        val to: Float,
        val low: Float,
        val high: Float,
    )

    /** Whether the first control can be seen with the content at its top. */
    private fun startsWithControl(): Boolean {
        var bottom = Float.MAX_VALUE
        traverseDescendants(FocusShapeKey) { node ->
            node as FocusShapeNode
            if (!node.isControl) return@traverseDescendants TraverseDescendantsAction.ContinueTraversal
            bottom = requireLayoutCoordinates().localPositionOf(node.requireLayoutCoordinates(), Offset.Zero).y +
                node.requireLayoutCoordinates().size.height
            TraverseDescendantsAction.CancelTraversal
        }
        return bottom <= scroll.viewportSize
    }
}

/** What is scrolled has its new place only after the next frame. */
internal suspend fun settle() = repeat(FRAMES_TO_SETTLE) { withFrameNanos {} }

/**
 * [Asks][ask] for the focus until it [is there][isThere] to stay. When what had it goes with a change of size, Android gives the
 * focus to the first control it finds, and what should have it may not have its place yet.
 */
internal suspend fun holdFocus(
    isThere: () -> Boolean,
    ask: () -> Unit,
) = repeat(FRAMES_TO_HOLD) {
    withFrameNanos {}
    if (!isThere()) ask()
}

private fun BringIntoViewModifierNode.boundsIn(
    child: LayoutCoordinates,
    bounds: () -> Rect?,
): Rect? {
    if (!node.isAttached || !child.isAttached) return null
    return bounds()?.translate(requireLayoutCoordinates().localPositionOf(child, Offset.Zero))
}

// ---------- The shape that shows focus ----------

private data object FocusShapeKey

/**
 * Goes outside whatever takes the focus: all of this shape comes into view with it, and the [ring] round it. Of one too large for
 * the room, what asked shows, such as the line with the cursor, or the [core] in its middle. A shape that only holds a control, as
 * a row holds a button, is not one itself: [isControl].
 */
internal fun Modifier.focusShape(
    ring: Dp = 0.dp,
    core: Dp = Dp.Unspecified,
    isControl: Boolean = true,
): Modifier = this then FocusShapeElement(ring, core, isControl)

/** The ring of [dsFocusRing] and the room between it and the shape. */
@Composable
internal fun focusRingRoom(): Dp = DSTheme.state.focusWidth + DSTheme.state.focusOffset

private data class FocusShapeElement(
    val ring: Dp,
    val core: Dp,
    val isControl: Boolean,
) : ModifierNodeElement<FocusShapeNode>() {
    override fun create() = FocusShapeNode(ring, core, isControl)

    override fun update(node: FocusShapeNode) {
        node.ring = ring
        node.core = core
        node.isControl = isControl
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "focusShape"
    }
}

private class FocusShapeNode(
    var ring: Dp,
    var core: Dp,
    var isControl: Boolean,
) : Modifier.Node(),
    TraversableNode,
    BringIntoViewModifierNode {
    override val traverseKey: Any = FocusShapeKey

    private val whole: Rect? get() = if (isAttached) Rect(Offset.Zero, requireLayoutCoordinates().size.toSize()) else null

    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) {
        bringIntoView { whole?.inflate(with(requireDensity()) { ring.toPx() }) }
        val part = {
            if (core.isSpecified) {
                val half = with(requireDensity()) { core.toPx() } / 2
                whole?.let { Rect(it.left, it.center.y - half, it.right, it.center.y + half) }
            } else {
                boundsIn(childCoordinates, boundsProvider)
            }
        }
        if (part() != whole) bringIntoView(part)
    }
}

// ---------- A part of an overlay that scrolls ----------

/**
 * The scroll of a part of an overlay. The part is a stop for the keyboard of its own, before its controls, while the first of them
 * is out of sight at its top or there is none. So the words above a control can be read.
 */
@Stable
internal class ScrollStop(
    val scroll: ScrollState,
) {
    var isOn by mutableStateOf(false)
    val focus = FocusRequester()
}

@Composable
internal fun rememberScrollStop(scroll: ScrollState = rememberScrollState()): ScrollStop = remember(scroll) { ScrollStop(scroll) }

/** Scrolls up and down with [stop]. The arrows, Page Up and Page Down scroll while the part itself has focus. */
@Composable
internal fun Modifier.verticalScroll(stop: ScrollStop): Modifier {
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val scope = rememberCoroutineScope()
    val scroll = stop.scroll
    val step = with(LocalDensity.current) { DSTheme.size.touch.toPx() }
    return onKeyEvent { event ->
        if (!focused) return@onKeyEvent false
        val by =
            when (event.key) {
                Key.DirectionDown -> 1
                Key.DirectionUp -> -1
                Key.PageDown, Key.Spacebar -> PAGE
                Key.PageUp -> -PAGE
                else -> return@onKeyEvent false
            }
        // At its end an arrow goes on to what is there, for a remote that has nothing else.
        if (if (by > 0) !scroll.canScrollForward else !scroll.canScrollBackward) return@onKeyEvent abs(by) == PAGE
        if (event.type == KeyEventType.KeyDown) {
            val far = if (abs(by) == PAGE) scroll.viewportSize * PAGE_PART else step
            scope.launch { scroll.scrollBy(if (by > 0) far else -far) }
        }
        true
    }.focusRequester(stop.focus)
        .onFocusChanged { focused = it.isFocused }
        .focusProperties { canFocus = stop.isOn || focused }
        .dsInsetFocusRing(focused && keyboard, RectangleShape)
        // Not `focusable`, which a screen reader would stop at. It reads the words by themselves.
        .focusTarget()
        .verticalScroll(scroll)
        .showsFocus(scroll, stop = stop)
        .focusGroup()
}

private const val HALF_A_PIXEL = 0.5f
private const val FRAMES_TO_SETTLE = 2
private const val FRAMES_TO_HOLD = 12
private const val PAGE = 9
private const val PAGE_PART = 0.8f
