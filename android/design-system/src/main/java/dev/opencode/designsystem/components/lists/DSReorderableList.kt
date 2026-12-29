package dev.opencode.designsystem.components.lists

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.layout.LocalDSCovered
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSThing
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.draw.actionsWith
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class DSReorderableListHandleSide { end, start }

/** One row, usually a `DSListItem`. [name] is what a screen reader calls it, and [id] stays with it when it moves. */
class DSReorderableListRow(
    val name: String,
    val id: Any = name,
    val content: @Composable () -> Unit,
)

/** What a screen reader hears, from the row's name, its place and how many there are. */
class DSReorderableListWords(
    /** The handle, such as "Move Boathouse". */
    val handle: (name: String) -> String,
    /** "Boathouse picked up, 2 of 4". */
    val lifted: (name: String, place: Int, of: Int) -> String,
    /** "3 of 4", for every place the row passes. */
    val moved: (place: Int, of: Int) -> String,
    /** "Boathouse is now 3 of 4". */
    val dropped: (name: String, place: Int, of: Int) -> String,
    /** "Boathouse is back at 2 of 4". */
    val cancelled: (name: String, place: Int, of: Int) -> String,
    val moveUp: String,
    val moveDown: String,
    val moveToTop: String,
    val moveToBottom: String,
)

/**
 * Up to a screenful or two of [rows] that a person drags into another order: at once by the handle, or anywhere on a row after a long press.
 * On a keyboard the handle lifts its row, the arrows move it, and Escape puts it back. A screen reader finds the moves as actions of
 * the row.
 *
 * [onReorder] is called once, when the row is put down, and the caller then gives the [rows] in their new order. [lifted] draws that
 * row as if it was held, for galleries.
 */
@Composable
fun DSReorderableList(
    rows: List<DSReorderableListRow>,
    onReorder: (from: Int, to: Int) -> Unit,
    accessibilityLabel: String,
    words: DSReorderableListWords,
    modifier: Modifier = Modifier,
    handleSide: DSReorderableListHandleSide = DSReorderableListHandleSide.end,
    lifted: Int? = null,
) {
    val style = DSTheme.component("reorderableList")
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val covered = LocalDSCovered.current
    val state = remember { ReorderState() }
    val standard by rememberUpdatedState(DSTheme.motion.standardSpec<Float>())
    // Kept while nothing in it changes: a new one each time would be read where it is written, and the list would never rest.
    val latest by rememberUpdatedState(remember(rows, onReorder, words, scope) { ReorderCalls(rows, onReorder, words, scope) })
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val handleAtRight = (handleSide == DSReorderableListHandleSide.end) != rtl
    state.count = rows.size
    AutoScroll(state, with(density) { NEAR.toPx() }, with(density) { SPEED.toPx() }, covered)
    LaunchedEffect(state.said) {
        if (state.said.isEmpty()) return@LaunchedEffect
        delay(SAID)
        state.said = ""
    }

    val order = state.carried?.let { it.order(rows.size) } ?: rows.indices.toList()
    val touch = DSTheme.size.touch
    Box(
        modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = accessibilityLabel
                collectionInfo = CollectionInfo(rows.size, 1)
            }.nestedScroll(NoScroll, state.scroller)
            .onGloballyPositioned { state.place = it }
            .pointerInput(state, handleAtRight) {
                detectRows(
                    state = state,
                    onHandle = { x -> if (handleAtRight) x > size.width - touch.toPx() else x < touch.toPx() },
                    onLift = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        latest.tellLifted(state, it)
                    },
                    onMove = { latest.tellMoved(state, it) },
                    onDrop = { cancelled -> latest.drop(state, cancelled, standard) },
                )
            }.placeMark(state, style, lifted, with(density) { DSTheme.space.sm.toPx() }),
    ) {
        Column {
            order.forEachIndexed { place, index ->
                val row = rows[index]
                key(row.id) {
                    if (place > 0 && style.option("separator") == "divider") DSDivider()
                    ReorderRow(row, index, place, state, style, handleSide, lifted == index, latest)
                }
            }
        }
        val said = state.said
        // Always there, or a screen reader would not hear it change.
        Spacer(
            Modifier.size(1.dp).semantics {
                contentDescription = said
                liveRegion = LiveRegionMode.Polite
            },
        )
    }
}

/** A row in a finger's hold: which one, where it would land and how far it has moved, in pixels. */
@Stable
internal class RowDrag(
    val from: Int,
    val tops: List<Float>,
    val heights: List<Float>,
    /** The finger, and how far the list was down the window, when the row was lifted. */
    val startY: Float,
) {
    var to by mutableIntStateOf(from)
    var by by mutableFloatStateOf(0f)

    /** Where the row lands: the top of its new place. */
    val landing: Float get() = if (to > from) tops[to] + heights[to] - heights[from] else tops[to]

    /** Follows the finger, which has moved [distance] down the list, and says whether the row covers another place now. */
    fun follow(distance: Float): Boolean {
        val last = tops.lastIndex
        val own = tops[from]
        val high = heights[from]
        by = distance.coerceIn(tops[0] - own, tops[last] + heights[last] - own - high)
        // It takes the place of a row once it covers more than half of it.
        var place = from
        while (place < last && own + by + high > tops[place + 1] + heights[place + 1] / 2) place++
        while (place in 1..from && own + by < tops[place - 1] + heights[place - 1] / 2) place--
        return (place != to).also { to = place }
    }

    /** How far another row makes way. */
    fun shift(index: Int): Float =
        when (index) {
            in (from + 1)..to -> -heights[from]
            in to until from -> heights[from]
            else -> 0f
        }
}

/** A row that a keyboard has lifted: which one, and where it is now. */
internal class RowCarry(
    val from: Int,
    val to: Int = from,
) {
    fun order(count: Int): List<Int> = (0 until count).toMutableList().apply { add(to, removeAt(from)) }
}

@Stable
private class ReorderState {
    var count = 0
    var drag by mutableStateOf<RowDrag?>(null)
    var carried by mutableStateOf<RowCarry?>(null)
    var said by mutableStateOf("")
    var place: LayoutCoordinates? = null
    val scroller = NestedScrollDispatcher()

    /** The finger in the window, which stays where it is while the page moves under it. */
    var fingerY = 0f

    /** True while a row that was let go moves to its place. */
    var settling = false
    val tops = mutableMapOf<Int, Float>()
    val heights = mutableMapOf<Int, Float>()

    fun top(): Float = place?.takeIf { it.isAttached }?.positionInRoot()?.y ?: 0f

    fun rowAt(y: Float): Int? = (0 until count).firstOrNull { y >= (tops[it] ?: 0f) && y < (tops[it] ?: 0f) + (heights[it] ?: 0f) }

    fun lift(
        index: Int,
        y: Float,
    ) {
        val indices = 0 until count
        drag = RowDrag(index, indices.map { tops[it] ?: 0f }, indices.map { heights[it] ?: 0f }, y)
    }

    fun follow(): Boolean {
        val held = drag ?: return false
        return held.follow(fingerY - top() - held.startY)
    }
}

/** What the list does and says for its caller. */
private class ReorderCalls(
    val rows: List<DSReorderableListRow>,
    val onReorder: (Int, Int) -> Unit,
    val words: DSReorderableListWords,
    val scope: CoroutineScope,
) {
    fun tellLifted(
        state: ReorderState,
        index: Int,
    ) {
        state.said = words.lifted(rows[index].name, index + 1, rows.size)
    }

    fun tellMoved(
        state: ReorderState,
        to: Int,
    ) {
        state.said = words.moved(to + 1, rows.size)
    }

    fun tellDone(
        state: ReorderState,
        from: Int,
        to: Int,
        cancelled: Boolean,
    ) {
        val name = rows[from].name
        state.said = if (cancelled) words.cancelled(name, from + 1, rows.size) else words.dropped(name, to + 1, rows.size)
        if (!cancelled && to != from) onReorder(from, to)
    }

    /** Lets the row go to its place, and only then changes the order. */
    fun drop(
        state: ReorderState,
        cancelled: Boolean,
        speed: AnimationSpec<Float>,
    ) {
        val drag = state.drag ?: return
        if (state.settling) return
        state.settling = true
        scope.launch {
            try {
                if (cancelled) drag.to = drag.from
                Animatable(drag.by).animateTo(drag.landing - drag.tops[drag.from], speed) { drag.by = value }
                tellDone(state, drag.from, drag.to, cancelled)
            } finally {
                state.drag = null
                state.settling = false
            }
        }
    }

    fun move(
        state: ReorderState,
        from: Int,
        to: Int,
    ) {
        tellDone(state, from, to, cancelled = false)
    }

    fun release(
        state: ReorderState,
        cancelled: Boolean,
    ) {
        val carried = state.carried ?: return
        state.carried = null
        tellDone(state, carried.from, carried.to, cancelled)
    }

    fun onKey(
        event: KeyEvent,
        index: Int,
        state: ReorderState,
    ): Boolean {
        if (event.key == Key.Escape && state.drag != null) {
            if (event.type == KeyEventType.KeyDown) drop(state, cancelled = true, snap())
            return true
        }
        val press = event.key in lifting
        val carried = state.carried
        if (!press && (carried == null || event.key !in moving)) return false
        if (event.type != KeyEventType.KeyDown) return true
        when {
            press && carried == null -> {
                state.carried = RowCarry(index)
                tellLifted(state, index)
            }
            press -> release(state, cancelled = false)
            event.key == Key.Escape -> release(state, cancelled = true)
            carried != null -> {
                val last = rows.lastIndex
                val to =
                    when (event.key) {
                        Key.DirectionUp -> carried.to - 1
                        Key.DirectionDown -> carried.to + 1
                        Key.MoveHome -> 0
                        else -> last
                    }
                if (to in 0..last && to != carried.to) {
                    state.carried = RowCarry(carried.from, to)
                    tellMoved(state, to)
                }
            }
        }
        return true
    }
}

private val lifting = setOf(Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter)
private val moving = setOf(Key.DirectionUp, Key.DirectionDown, Key.MoveHome, Key.MoveEnd, Key.Escape)

/** The list scrolls nothing itself; its page does. */
private object NoScroll : NestedScrollConnection

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReorderRow(
    row: DSReorderableListRow,
    index: Int,
    place: Int,
    state: ReorderState,
    style: DSComponentStyle,
    handleSide: DSReorderableListHandleSide,
    drawnLifted: Boolean,
    calls: ReorderCalls,
) {
    val drag = state.drag
    val carried = state.carried?.from == index
    val held = drag?.from == index
    val up = held || carried || drawnLifted
    val away by animateFloatAsState(drag?.takeIf { !held }?.shift(index) ?: 0f, DSTheme.motion.quickSpec(), label = "makes way")
    val nudge = with(LocalDensity.current) { DSTheme.space.md.toPx() }
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(place, carried) { if (carried) view.bringIntoView() }
    val words = calls.words
    val last = calls.rows.lastIndex
    val actions =
        buildList {
            fun action(
                label: String,
                to: Int,
            ) = add(
                CustomAccessibilityAction(label) {
                    calls.move(state, index, to)
                    true
                },
            )
            if (index > 0) action(words.moveUp, index - 1)
            if (index < last) action(words.moveDown, index + 1)
            if (index > 1) action(words.moveToTop, 0)
            if (index < last - 1) action(words.moveToBottom, last)
        }
    val reach = DSTheme.space.sm
    val fill =
        if (up) {
            dsFill(
                if (style.option("liftFill") ==
                    "tonal"
                ) {
                    "soft"
                } else {
                    "raised"
                },
                stroke = style.stroke("liftStroke"),
            )
        } else {
            dsFill("ghost")
        }
    Box(
        Modifier
            .fillMaxWidth()
            .zIndex(if (up) 1f else 0f)
            .bringIntoViewRequester(view)
            .focusShape(isControl = false)
            .onGloballyPositioned {
                state.tops[index] =
                    it.parentLayoutCoordinates?.let { list -> list.localPositionOf(it, Offset.Zero).y } ?: 0f
            }.onSizeChanged { state.heights[index] = it.height.toFloat() }
            .graphicsLayer {
                translationY =
                    when {
                        held -> state.drag?.by ?: 0f
                        drawnLifted && state.drag == null -> nudge
                        // Once the row is down every row is where it belongs, with nothing left to slide back.
                        state.drag == null -> 0f
                        else -> away
                    }
            }.semantics { collectionItemInfo = CollectionItemInfo(place, 1, 0, 1) },
    ) {
        DSContainer(
            fill = fill,
            shape = style.shape("liftRadius"),
            modifier = Modifier.fillMaxWidth().outset(reach, reach),
            elevation = if (up) style.elevation("liftElevation") else DSTheme.elevation.none,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = reach),
                Arrangement.spacedBy(DSTheme.space.xs),
                Alignment.CenterVertically,
            ) {
                val content = @Composable {
                    val outer = LocalDSThing.current
                    CompositionLocalProvider(
                        LocalDSBareRow provides true,
                        LocalDSLiftedInk provides fill.content.takeIf { up && style.option("liftFill") == "tonal" },
                        LocalDSThing provides DSThing(outer.actionsWith(actions)),
                    ) {
                        row.content()
                    }
                }
                val handle = @Composable { Handle(row, index, up, state, style, handleSide, actions, calls) }
                if (handleSide == DSReorderableListHandleSide.start) handle()
                Box(Modifier.weight(1f)) { content() }
                if (handleSide == DSReorderableListHandleSide.end) handle()
            }
        }
    }
}

@Composable
private fun Handle(
    row: DSReorderableListRow,
    index: Int,
    up: Boolean,
    state: ReorderState,
    style: DSComponentStyle,
    side: DSReorderableListHandleSide,
    actions: List<CustomAccessibilityAction>,
    calls: ReorderCalls,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val touch = DSTheme.size.touch
    // The glyph stands on the row's edge, and the room for a finger reaches over it.
    val over = (touch - DSTheme.size.iconMd) / 2
    val label = calls.words.handle(row.name)
    val atEnd = side == DSReorderableListHandleSide.end
    Box(
        Modifier
            .outset(start = if (atEnd) 0.dp else over, end = if (atEnd) over else 0.dp)
            .size(touch)
            .focusShape()
            .semantics {
                contentDescription = label
                customActions = actions
            }.onFocusChanged { if (!it.isFocused && state.carried?.from == index) calls.release(state, cancelled = false) }
            .onPreviewKeyEvent { calls.onKey(it, index, state) }
            .dsInsetFocusRing(focused && keyboard, dsShape(DSTheme.shape.sm))
            .focusable(interactionSource = interactions),
        Alignment.Center,
    ) {
        DSGlyphMark(
            glyph = if (style.option("handle") == "bars") DSGlyph.menu else DSGlyph.grip,
            size = DSTheme.size.iconMd,
            color = if (up) LocalDSContentColor.current else DSTheme.colors.textMuted,
        )
    }
}

/** What shows where the lifted row will land. */
@Composable
private fun Modifier.placeMark(
    state: ReorderState,
    style: DSComponentStyle,
    drawnLifted: Int?,
    reach: Float,
): Modifier {
    val mark = style.option("place")
    if (mark == "empty") return this
    val sunken = onGlass(DSTheme.colors.surfaceSunken)
    val accent = DSTheme.colors.accentText
    val thick = DSTheme.stroke.thick
    val radius = style.radius("liftRadius")
    return drawBehind {
        val drag = state.drag
        val top = drag?.landing ?: drawnLifted?.let { state.tops[it] } ?: return@drawBehind
        val height = state.heights[drag?.from ?: drawnLifted] ?: return@drawBehind
        if (mark == "line") {
            drawRect(accent, Offset(0f, top), Size(size.width, thick.toPx()))
        } else {
            drawRoundRect(sunken, Offset(-reach, top), Size(size.width + 2 * reach, height), CornerRadius(minOf(radius.toPx(), height / 2)))
        }
    }
}

/** While a row is held near the end of what can be seen of the list, the page moves, faster nearer the edge. */
@Composable
private fun AutoScroll(
    state: ReorderState,
    near: Float,
    speed: Float,
    covered: () -> Int,
) {
    val drag = state.drag
    LaunchedEffect(drag) {
        if (drag == null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val passed = ((now - last) / NANOS).coerceAtMost(LONGEST_FRAME)
            last = now
            val list = state.place?.takeIf { it.isAttached } ?: continue
            val seen = list.boundsInRoot()
            val top = list.positionInRoot().y
            // A bar that floats over the page is its edge.
            val bottom =
                minOf(
                    seen.bottom,
                    list
                        .findRootCoordinates()
                        .size.height
                        .toFloat() - covered(),
                )
            val part =
                edgeSpeed(
                    finger = state.fingerY,
                    top = seen.top.takeIf { top < seen.top - 1 },
                    bottom = bottom.takeIf { top + list.size.height > bottom + 1 },
                    near = minOf(near, (bottom - seen.top) / 4),
                )
            if (part == 0f || state.settling) continue
            state.scroller.dispatchPostScroll(Offset.Zero, Offset(0f, -part * speed * passed), NestedScrollSource.UserInput)
            state.follow()
        }
    }
}

/** From -1, up at full speed, to 1. An edge that is null has nothing more behind it. */
internal fun edgeSpeed(
    finger: Float,
    top: Float?,
    bottom: Float?,
    near: Float,
): Float =
    when {
        near <= 0f -> 0f
        top != null && finger < top + near -> -((top + near - finger) / near).coerceAtMost(1f)
        bottom != null && finger > bottom - near -> ((finger - bottom + near) / near).coerceAtMost(1f)
        else -> 0f
    }

/** Lifts a row by its handle at once, or after a long press, and follows the finger until it is up. */
private suspend fun PointerInputScope.detectRows(
    state: ReorderState,
    onHandle: (Float) -> Boolean,
    onLift: (Int) -> Unit,
    onMove: (Int) -> Unit,
    onDrop: (cancelled: Boolean) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    val index = state.rowAt(down.position.y)
    if (index == null || state.drag != null || state.carried != null) return@awaitEachGesture
    val finger: PointerId = down.id
    if (onHandle(down.position.x)) {
        down.consume()
    } else {
        // Moving first is a scroll, and letting go first is a tap.
        val ended =
            withTimeoutOrNull(HOLD) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == finger }
                    if (change == null || !change.pressed) break
                    if ((change.position - down.position).getDistance() > SLIP.toPx()) break
                }
                true
            }
        if (ended != null) return@awaitEachGesture
    }
    state.fingerY = down.position.y + state.top()
    state.lift(index, down.position.y)
    onLift(index)
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == finger }
        if (change == null) {
            onDrop(true)
            break
        }
        // The system ends a gesture that it takes over with an event that is used up already.
        val taken = change.isConsumed
        change.consume()
        if (!change.pressed) {
            onDrop(taken)
            break
        }
        state.fingerY = change.position.y + state.top()
        if (state.settling) continue
        if (state.follow()) onMove(state.drag?.to ?: index)
    }
}

/** How near an edge the page begins to move, and how fast it does at the edge, a second. */
private val NEAR = 64.dp
private val SPEED = 720.dp
private const val NANOS = 1_000_000_000f
private const val LONGEST_FRAME = 0.05f

/** How long a press lifts a row, in milliseconds, and how far a finger may slip meanwhile. */
private const val HOLD = 500L
private val SLIP = 10.dp

/** How long what was said stays where a screen reader can find it, in milliseconds. */
private const val SAID = 4000L
