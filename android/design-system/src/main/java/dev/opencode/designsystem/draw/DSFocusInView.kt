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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusRequesterModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.requestFocus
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
import androidx.compose.ui.node.LayoutAwareModifierNode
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
import androidx.compose.ui.unit.IntSize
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
 * [covered] says how many pixels at the bottom something lies over, for what stands between two places across, and [above] how many
 * at the top. A [stop] learns
 * whether it is one.
 */
internal fun Modifier.showsFocus(
    scroll: ScrollState,
    orientation: Orientation = Orientation.Vertical,
    edge: Dp = 0.dp,
    stop: ScrollStop? = null,
    above: () -> Int = NothingAbove,
    covered: (left: Float, right: Float) -> Int = NothingOver,
): Modifier = this then ShowsFocusElement(scroll, orientation, edge, stop, above, covered)

private val NothingAbove = { 0 }

private val NothingOver = { _: Float, _: Float -> 0 }

private data class ShowsFocusElement(
    val scroll: ScrollState,
    val orientation: Orientation,
    val edge: Dp,
    val stop: ScrollStop?,
    val above: () -> Int,
    val covered: (Float, Float) -> Int,
) : ModifierNodeElement<ShowsFocusNode>() {
    override fun create() = ShowsFocusNode(scroll, orientation, edge, stop, above, covered)

    override fun update(node: ShowsFocusNode) {
        node.scroll = scroll
        node.orientation = orientation
        node.edge = edge
        node.stop = stop
        node.above = above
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
    /** Changes with the size of the page and of its text, but not with what is on it. */
    val size: Any,
)

internal data object ShowsFocusKey

internal class ShowsFocusNode(
    scroll: ScrollState,
    var orientation: Orientation,
    var edge: Dp,
    var stop: ScrollStop?,
    var above: () -> Int,
    var covered: (Float, Float) -> Int,
) : Modifier.Node(),
    BringIntoViewModifierNode,
    FocusEventModifierNode,
    LayoutAwareModifierNode,
    TraversableNode,
    CompositionLocalConsumerModifierNode {
    var scroll by mutableStateOf(scroll)
    override val traverseKey: Any = ShowsFocusKey

    /** What has focus, in the coordinates of the content, which do not move with the scroll. */
    private var asked: (() -> Rect?)? = null
    private var turn = 0
    private var inView = false

    private var wide by mutableIntStateOf(0)
    private var scales by mutableIntStateOf(0)

    /** What the person was reading, which only their own scrolling changes. Empty at the top of the page. */
    private var reading = emptyList<ReadMark>()

    /** Where this has scrolled itself, or the layout, and when the size last changed. */
    private var own = 0
    private var resized = Long.MIN_VALUE

    override fun onRemeasured(size: IntSize) {
        wide = size.width
    }

    override fun onDensityChange() {
        scales++
    }

    override fun onAttach() {
        coroutineScope.launch {
            var last: Extent? = null
            snapshotFlow {
                val state = this@ShowsFocusNode.scroll
                val size = Triple(state.viewportSize, wide, scales)
                val extent = Extent(state, state.viewportSize, state.maxValue, above() + covered(0f, Float.MAX_VALUE), size)
                Triple(extent, state.value, state.isScrollInProgress)
            }.collect { (extent, at, moves) ->
                if (extent == last) {
                    // Someone who has scrolled away from it is not pulled back by a change of size.
                    inView = isInView()
                    if (!moves && at != own) read()
                    return@collect
                }
                val sized = last != null && last?.size != extent.size
                val isNew = last == null
                last = extent
                settle()
                stop?.let { it.isOn = !it.onlyAsked && extent.most > 0 && !startsWithControl() }
                if (isNew) read()
                keepReading(sized)
                // Without a keyboard only a field has the focus, and it moves when the one on the screen takes its room.
                if (inView && (sized || currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard)) showAgain()
                own = extent.scroll.value
            }
        }
    }

    private fun read() {
        own = scroll.value
        if (orientation != Orientation.Vertical) return
        reading =
            if (scroll.value == 0) {
                emptyList()
            } else {
                val page = requireLayoutCoordinates()
                val all = pieces().mapNotNull { piece -> piece.linesIn(page)?.let { piece to it } }
                readAt(all, scroll.value.toFloat()).map { (piece, lines) -> ReadMark(piece, piece.words, lines) }
            }
    }

    /** After a change of size the page is laid out in steps, so what was read is put back for a little longer than the change itself. */
    private suspend fun keepReading(sized: Boolean) {
        val now = withFrameNanos { it }
        if (sized) resized = now
        val recent = resized != Long.MIN_VALUE && now - resized < TIME_TO_LAY_OUT
        if (!recent || reading.isEmpty() || scroll.isScrollInProgress || !isAttached) return
        val page = requireLayoutCoordinates()
        val byWords by lazy { pieces().groupBy { it.words } }
        reading
            .firstNotNullOfOrNull { mark ->
                val piece = mark.node.takeIf { it.isAttached } ?: byWords[mark.words]?.singleOrNull()
                piece?.linesIn(page)?.let { scrollBackTo(mark.lines, it) }
            }?.let { if (it != scroll.value) scroll.scrollTo(it) }
    }

    private fun pieces(): List<ReadableNode> =
        buildList {
            traverseDescendants(WordsKey) {
                add(it as ReadableNode)
                TraverseDescendantsAction.ContinueTraversal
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

    /** As when it got the focus: first all of the control, then what asked last, which can be the line with the cursor. */
    private suspend fun showAgain() {
        val last = asked ?: return
        var control: FocusShapeNode? = null
        traverseDescendants(FocusShapeKey) {
            it as FocusShapeNode
            if (it.isControl && it.hasFocus) control = it
            TraverseDescendantsAction.ContinueTraversal
        }
        val mine = turn
        control?.let { node ->
            val whole = { if (node.isAttached) boundsIn(node.requireLayoutCoordinates()) { node.shown } else null }
            if (show(whole)) settle()
        }
        // The focus may have moved on meanwhile.
        if (mine == turn && asked != null) show(last)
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
            Span(shape.top - at, shape.bottom - at, clear + above(), room - clear - covered(shape.left, shape.right))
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
) {
    claimFocus()
    repeat(FRAMES_TO_HOLD) {
        withFrameNanos {}
        if (!isThere()) ask()
    }
}

private fun BringIntoViewModifierNode.boundsIn(
    child: LayoutCoordinates,
    bounds: () -> Rect?,
): Rect? {
    if (!node.isAttached || !child.isAttached) return null
    return bounds()?.translate(requireLayoutCoordinates().localPositionOf(child, Offset.Zero))
}

// ---------- The shape that shows focus ----------

internal data object FocusShapeKey

/**
 * Goes outside whatever takes the focus: all of this shape comes into view with it, and the [ring] round it. Of one too large for
 * the room, what asked shows, such as the line with the cursor, or the [core] in its middle. A shape that only holds a control, as
 * a row holds a button, is not one itself: [isControl]. [isChosen] is the row that is selected in a list.
 */
internal fun Modifier.focusShape(
    ring: Dp = 0.dp,
    core: Dp = Dp.Unspecified,
    isControl: Boolean = true,
    isChosen: Boolean = false,
): Modifier = this then FocusShapeElement(ring, core, isControl, isChosen)

/** The ring of [dsFocusRing] and the room between it and the shape. */
@Composable
internal fun focusRingRoom(): Dp = DSTheme.state.focusWidth + DSTheme.state.focusOffset

private data class FocusShapeElement(
    val ring: Dp,
    val core: Dp,
    val isControl: Boolean,
    val isChosen: Boolean,
) : ModifierNodeElement<FocusShapeNode>() {
    override fun create() = FocusShapeNode(ring, core, isControl, isChosen)

    override fun update(node: FocusShapeNode) {
        node.ring = ring
        node.core = core
        node.isControl = isControl
        node.isChosen = isChosen
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "focusShape"
    }
}

internal class FocusShapeNode(
    var ring: Dp,
    var core: Dp,
    var isControl: Boolean,
    var isChosen: Boolean,
) : Modifier.Node(),
    TraversableNode,
    FocusEventModifierNode,
    FocusRequesterModifierNode,
    BringIntoViewModifierNode {
    override val traverseKey: Any = FocusShapeKey

    var hasFocus = false
        private set
    private var passer: PassesFocusOnNode? = null

    /** Whether it is there and a control that is not disabled. */
    val canTake: Boolean get() = isAttached && isControl

    fun focus(): Boolean = isAttached && requestFocus()

    override fun onFocusEvent(focusState: FocusState) {
        val had = hasFocus
        hasFocus = focusState.hasFocus
        if (!isControl && !had || had == hasFocus) return
        if (hasFocus) passer = passer()?.also { it.lands(this) } else passer?.leaves(this)
    }

    override fun onDetach() {
        if (hasFocus) passer?.leaves(this)
        hasFocus = false
        passer = null
    }

    private val whole: Rect? get() = if (isAttached) Rect(Offset.Zero, requireLayoutCoordinates().size.toSize()) else null

    /** All of it with the [ring]. */
    val shown: Rect? get() = whole?.inflate(with(requireDensity()) { ring.toPx() })

    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) {
        bringIntoView { shown }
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
    /** A page is read with its controls, and takes the focus only when there is none left. */
    val onlyAsked: Boolean = false,
) {
    var isOn by mutableStateOf(false)

    /** Set when the focus has nowhere else to go. */
    var isAsked by mutableStateOf(false)
    var isFocused by mutableStateOf(false)
    val focus = FocusRequester()
}

@Composable
internal fun rememberScrollStop(scroll: ScrollState = rememberScrollState()): ScrollStop = remember(scroll) { ScrollStop(scroll) }

/** Scrolls up and down with [stop]. The arrows, Page Up and Page Down scroll while the part itself has focus. */
@Composable
internal fun Modifier.verticalScroll(stop: ScrollStop): Modifier =
    scrollsWithKeys(stop)
        .verticalScroll(stop.scroll)
        .showsFocus(stop.scroll, stop = stop)
        .focusGroup()

/** The [stop] itself: a place for the focus that scrolls with the keys. */
@Composable
internal fun Modifier.scrollsWithKeys(stop: ScrollStop): Modifier {
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val scope = rememberCoroutineScope()
    val scroll = stop.scroll
    val step = with(LocalDensity.current) { DSTheme.size.touch.toPx() }
    return onKeyEvent { event ->
        if (!stop.isFocused) return@onKeyEvent false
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
        .onFocusChanged {
            if (stop.isFocused && !it.isFocused) stop.isAsked = false
            stop.isFocused = it.isFocused
        }.focusProperties { canFocus = stop.isOn || stop.isAsked || stop.isFocused }
        .dsInsetFocusRing(stop.isFocused && keyboard, RectangleShape)
        // Not `focusable`, which a screen reader would stop at. It reads the words by themselves.
        .focusTarget()
}

private const val HALF_A_PIXEL = 0.5f
private const val FRAMES_TO_SETTLE = 2
private const val FRAMES_TO_HOLD = 12
private const val PAGE = 9
private const val PAGE_PART = 0.8f

/** Nanoseconds in which a page takes its new shape after a change of size. */
private const val TIME_TO_LAY_OUT = 600_000_000L
