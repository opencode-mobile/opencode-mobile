package dev.opencode.designsystem.components.actions

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.LocalDSScreenColor
import dev.opencode.designsystem.components.lists.LocalDSInBlock
import dev.opencode.designsystem.components.lists.LocalDSRowGround
import dev.opencode.designsystem.components.lists.LocalDSRowShape
import dev.opencode.designsystem.components.lists.LocalDSWideRow
import dev.opencode.designsystem.components.lists.rowInset
import dev.opencode.designsystem.components.overlays.LocalInlineOverlay
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSThing
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.draw.actionsWith
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

enum class DSSwipeActionsEdge { trailing, leading }

enum class DSSwipeActionsTone { neutral, accent, success, warning, danger }

/** One action under a row. A screen reader offers it on the row by its [label]. */
class DSSwipeAction(
    val glyph: DSGlyph,
    val label: String,
    val tone: DSSwipeActionsTone = DSSwipeActionsTone.neutral,
    val onClick: () -> Unit,
)

/** Which side of a row of [DSSwipeActions] is open, and how far it has been swiped. */
@Stable
class DSSwipeActionsState internal constructor(
    open: DSSwipeActionsEdge?,
    /** Holds the row as if swiped so far that letting go would do the outermost action. */
    internal val held: DSSwipeActionsEdge? = null,
) {
    /** The side whose actions show, or null while the row is closed. */
    var open: DSSwipeActionsEdge? by mutableStateOf(open)
        private set

    /** True while the row follows a finger or moves by itself. Otherwise it stands where [open] says, at any width. */
    private var moves by mutableStateOf(false)
    private val shift = Animatable(0f)
    internal var width = 0
    internal var leadingWidth = 0
    internal var trailingWidth = 0
    internal var committed by mutableStateOf(held != null)
    internal var place: LayoutCoordinates? = null
    internal var focused by mutableStateOf<DSSwipeActionsEdge?>(null)

    /** True while the focus goes on from the row to its first action. */
    internal var enters by mutableStateOf(false)

    /** The actions of a closed row take no focus, but the focus can go on from one side to the other. */
    internal fun takesFocus(edge: DSSwipeActionsEdge): Boolean = enters || focused != null || open == edge

    /** The side the row is off from now. */
    internal val side: DSSwipeActionsEdge?
        get() =
            when {
                held != null -> held
                !moves -> open
                shift.value > 0f -> DSSwipeActionsEdge.leading
                shift.value < 0f -> DSSwipeActionsEdge.trailing
                else -> null
            }

    /** How far the row is moved along the reading direction, in pixels. Over 0 shows the leading actions. */
    internal fun shiftNow(): Float =
        when {
            held != null -> width * held.sign.toFloat()
            moves -> shift.value
            else -> restOf(open)
        }

    internal fun widthOf(edge: DSSwipeActionsEdge): Int = if (edge == DSSwipeActionsEdge.leading) leadingWidth else trailingWidth

    private fun restOf(edge: DSSwipeActionsEdge?): Float = if (edge == null) 0f else widthOf(edge) * edge.sign.toFloat()

    internal suspend fun follow(to: Float) {
        if (!moves) {
            shift.snapTo(shiftNow())
            moves = true
        }
        shift.snapTo(to)
    }

    internal suspend fun settle(
        edge: DSSwipeActionsEdge?,
        speed: AnimationSpec<Float>,
    ) {
        val from = shiftNow()
        committed = false
        open = edge
        if (!moves) {
            shift.snapTo(from)
            moves = true
        }
        shift.animateTo(restOf(edge), speed)
        moves = false
    }
}

internal val DSSwipeActionsEdge.sign: Int get() = if (this == DSSwipeActionsEdge.leading) 1 else -1

/** The state of one row, which starts [open] on that side. [committed] holds it swiped all the way, for galleries and captures. */
@Composable
fun rememberDSSwipeActionsState(
    open: DSSwipeActionsEdge? = null,
    committed: Boolean = false,
): DSSwipeActionsState {
    val saver =
        Saver<DSSwipeActionsState, String>(
            save = { it.open?.name.orEmpty() },
            restore = { name ->
                DSSwipeActionsState(DSSwipeActionsEdge.entries.firstOrNull { it.name == name }, open.takeIf { committed })
            },
        )
    return rememberSaveable(saver = saver) { DSSwipeActionsState(open, open.takeIf { committed }) }
}

/**
 * A [row], usually a `DSListItem`, that shows actions when it is swiped sideways: the [leading] ones at its start and the
 * [trailing] ones at its end, both in reading order. The outermost is the first of the leading and the last of the trailing ones;
 * with [fullSwipe] a long swipe does it. A keyboard reaches the actions after the row, and a screen reader finds them on the row.
 * An action that destroys something offers Undo or asks first.
 */
@Composable
fun DSSwipeActions(
    modifier: Modifier = Modifier,
    leading: List<DSSwipeAction> = emptyList(),
    trailing: List<DSSwipeAction> = emptyList(),
    fullSwipe: Boolean = false,
    state: DSSwipeActionsState = rememberDSSwipeActionsState(),
    row: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val speed by rememberUpdatedState(DSTheme.motion.standardSpec<Float>())
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val rowFocus = remember { FocusRequester() }
    val firstAction = remember { FocusRequester() }
    val hasActions = leading.isNotEmpty() || trailing.isNotEmpty()
    val focus = LocalFocusManager.current
    val full by rememberUpdatedState(fullSwipe)
    val sides by rememberUpdatedState(mapOf(DSSwipeActionsEdge.leading to leading, DSSwipeActionsEdge.trailing to trailing))
    OneOpenRow(state) { scope.launch { state.settle(null, speed) } }
    FollowFocus(state) { scope.launch { state.settle(it, snap()) } }
    LaunchedEffect(state, state.open) {
        // Closed by a finger elsewhere. In touch mode a row takes no focus, and then nothing has it.
        if (state.open == null && state.focused != null && state.held == null && !rowFocus.requestFocus()) focus.clearFocus()
    }

    fun act(action: DSSwipeAction) {
        if (keyboard && state.focused != null) rowFocus.requestFocus()
        if (state.held == null) scope.launch { state.settle(null, speed) }
        action.onClick()
    }
    val swipes =
        remember(state) {
            SwipeCalls(
                state = state,
                has = { !sides[it].isNullOrEmpty() },
                full = { full },
                move = { scope.launch { state.follow(it) } },
                armed = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                settle = { scope.launch { state.settle(it, speed) } },
                commit = { edge ->
                    val list = sides[edge].orEmpty()
                    val action = if (edge == DSSwipeActionsEdge.leading) list.first() else list.last()
                    scope.launch { state.settle(null, speed) }
                    action.onClick()
                },
            )
        }
    val outer = LocalDSThing.current
    val own = (leading + trailing).map { CustomAccessibilityAction(it.label) { act(it).let { true } } }
    val thing = DSThing(outer.actionsWith(own), outer?.opens, outer?.held == true, outer?.onPlace)
    val inset = rowInset()
    val block = if (LocalDSInBlock.current) LocalDSRowShape.current else null
    val off = state.side != null
    val radius = DSTheme.component("swipeActions").radius("radius")
    val leastWidth = DSTheme.size.touch * LEAST_TOUCHES
    Layout(
        contents =
            listOf(
                {
                    Box(
                        Modifier
                            .focusRequester(rowFocus)
                            .focusProperties {
                                onExit = {
                                    if (hasActions && requestedFocusDirection == FocusDirection.Next && state.held == null) {
                                        state.enters = true
                                        firstAction.requestFocus()
                                        state.enters = false
                                    }
                                }
                            }.focusGroup()
                            .then(if (off) Modifier.openRow(state, radius) else Modifier),
                        propagateMinConstraints = true,
                    ) { CompositionLocalProvider(LocalDSThing provides thing, LocalDSWideRow provides true, content = row) }
                },
                { Side(DSSwipeActionsEdge.leading, leading, state, radius, firstAction, ::act) },
                { Side(DSSwipeActionsEdge.trailing, trailing, state, radius, firstAction.takeIf { leading.isEmpty() }, ::act) },
            ),
        modifier =
            modifier
                .outset(start = inset.outset, end = inset.outset)
                .onGloballyPositioned { state.place = it }
                .onPreviewKeyEvent {
                    val closes = (it.key == Key.Escape || it.key == Key.Back) && state.focused != null
                    if (closes && it.type == KeyEventType.KeyDown) rowFocus.requestFocus()
                    closes
                }.fillMaxWidth()
                .then(if (off) Modifier.clipToBounds().then(if (block == null) Modifier else Modifier.clip(block)) else Modifier)
                // Not on the row, which moves with the finger.
                .pointerInput(swipes, rtl) { awaitSwipe(swipes, if (rtl) -1 else 1) },
    ) { (rows, leads, trails), constraints ->
        val main = rows.first().measure(constraints.copy(minHeight = 0))
        val tuck = radius.roundToPx()
        val least = leastWidth.roundToPx()
        state.width = main.width
        val before = sideWidths(leads, least, main.width, main.height)
        val after = sideWidths(trails, least, main.width, main.height)
        state.leadingWidth = before.sum()
        state.trailingWidth = after.sum()
        val shift = state.shiftNow().roundToInt()
        val taken = { edge: DSSwipeActionsEdge -> if (shift.sign == edge.sign) abs(shift) else 0 }
        val first = grown(before, taken(DSSwipeActionsEdge.leading), tuck, main.width, before.lastIndex, 0, state.committed)
        val last = grown(after, taken(DSSwipeActionsEdge.trailing), tuck, main.width, 0, after.lastIndex, state.committed)
        val leadParts = leads.mapIndexed { index, it -> it.measure(Constraints.fixed(first[index], main.height)) }
        val trailParts = trails.mapIndexed { index, it -> it.measure(Constraints.fixed(last[index], main.height)) }
        layout(main.width, main.height) {
            // The order of placing is the order of focus.
            main.placeRelative(shift, 0, zIndex = 1f)
            var x = 0
            leadParts.forEach {
                it.placeRelative(x, 0)
                x += it.width
            }
            x = main.width - trailParts.sumOf { it.width }
            trailParts.forEach {
                it.placeRelative(x, 0)
                x += it.width
            }
        }
    }
}

/** How wide the actions of one side are at rest: what each needs, and less only when all of them would take too much of the row. */
private fun sideWidths(
    actions: List<Measurable>,
    least: Int,
    row: Int,
    height: Int,
): List<Int> {
    val most = (row * MOST_OF_ROW).toInt()
    val whole = actions.map { maxOf(least, it.maxIntrinsicWidth(height)) }
    if (whole.sum() <= most) return whole
    return actions.map { minOf(least, most / actions.size) }
}

/**
 * The widths of the actions of one side with the row [shift] pixels off it. Room over their own [widths] goes to all of them, or to
 * the [outer] one alone when it is [committed]. The [inner] one reaches [tuck] further, under the round corners of the row.
 */
internal fun grown(
    widths: List<Int>,
    shift: Int,
    tuck: Int,
    row: Int,
    inner: Int,
    outer: Int,
    committed: Boolean,
): List<Int> {
    if (widths.isEmpty()) return widths
    if (committed && shift > 0) return List(widths.size) { if (it == outer) (shift + tuck).coerceAtMost(row) else 0 }
    val all = widths.sum()
    val more = (shift - all).coerceAtLeast(0)
    val under = tuck.coerceAtMost((row - all - more).coerceAtLeast(0))
    return widths.mapIndexed { index, width ->
        val share = more / widths.size + if (index == inner) more % widths.size + under else 0
        width + share
    }
}

/** The row while it is off its place: on the fill of what it stands on, with its own corners on the open side. */
@Composable
private fun Modifier.openRow(
    state: DSSwipeActionsState,
    radius: Dp,
): Modifier {
    val ground = LocalDSRowGround.current ?: LocalDSScreenColor.current ?: DSTheme.colors.bg
    val start = if (state.side == DSSwipeActionsEdge.leading) radius else 0.dp
    val end = if (state.side == DSSwipeActionsEdge.trailing) radius else 0.dp
    val shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
    return clip(shape).background(ground)
}

@Composable
private fun Side(
    edge: DSSwipeActionsEdge,
    actions: List<DSSwipeAction>,
    state: DSSwipeActionsState,
    radius: Dp,
    first: FocusRequester?,
    onAct: (DSSwipeAction) -> Unit,
) {
    val style = DSTheme.component("swipeActions")
    val leads = edge == DSSwipeActionsEdge.leading
    val outer = if (leads) 0 else actions.lastIndex
    val inner = actions.lastIndex - outer
    val shows = state.side == edge
    actions.forEachIndexed { index, action ->
        val corner = if (index == outer) radius else 0.dp
        val shape =
            if (leads) {
                RoundedCornerShape(topStart = corner, bottomStart = corner)
            } else {
                RoundedCornerShape(topEnd = corner, bottomEnd = corner)
            }
        // Under the round corners of the row.
        val hidden = if (index == inner || state.committed && index == outer) radius else 0.dp
        val fill =
            when (action.tone) {
                DSSwipeActionsTone.neutral -> dsFill("sunken")
                else -> dsFill(style.option("fill"), DSTone.of(action.tone.name))
            }
        ActionUnder(
            action = action,
            fill = fill,
            shape = shape,
            start = if (leads) 0.dp else hidden,
            end = if (leads) hidden else 0.dp,
            modifier =
                Modifier
                    .then(if (index == 0 && first != null) Modifier.focusRequester(first) else Modifier)
                    .focusProperties { canFocus = state.takesFocus(edge) }
                    .onFocusChanged {
                        if (it.isFocused) {
                            state.focused = edge
                        } else if (state.focused == edge) {
                            state.focused = null
                        }
                    }
                    // A closed row has no fill to cover them with, and offers them itself to a screen reader.
                    .drawWithContent { if (shows) drawContent() }
                    .then(
                        if (shows) Modifier.semantics { contentDescription = action.label } else Modifier.clearAndSetSemantics {},
                    ),
            // What a closed row covers takes no press either.
        ) { if (state.open == edge) onAct(action) }
    }
}

@Composable
private fun ActionUnder(
    action: DSSwipeAction,
    fill: DSFill,
    shape: Shape,
    start: Dp,
    end: Dp,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val style = DSTheme.component("swipeActions")
    val space = DSTheme.space
    val beside = style.option("label") == "beside"
    val pad = if (beside) space.xl else space.md
    // The ring goes round the part that shows.
    DSPressable(onClick, fill, shape, modifier, joined = true, ringShape = TuckedShape(shape, start, end)) {
        val whole = @Composable {
            val glyph = @Composable { DSGlyphMark(action.glyph, DSTheme.size.iconMd) }
            val label = @Composable { DSLabel(action.label, style.text("text"), Modifier.clearAndSetSemantics {}, maxLines = 1) }
            when (style.option("label")) {
                "hidden" -> glyph()
                "beside" ->
                    Row(horizontalArrangement = Arrangement.spacedBy(space.sm), verticalAlignment = Alignment.CenterVertically) {
                        glyph()
                        label()
                    }
                else ->
                    Column(verticalArrangement = Arrangement.spacedBy(space.xxs), horizontalAlignment = Alignment.CenterHorizontally) {
                        glyph()
                        label()
                    }
            }
        }
        FittingAction(pad, start, end, whole) { DSGlyphMark(action.glyph, DSTheme.size.iconMd) }
    }
}

/** A [shape] without the parts at its [start] and [end] that lie under something. */
private data class TuckedShape(
    val shape: Shape,
    val start: Dp,
    val end: Dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val before = with(density) { start.toPx() }
        val after = with(density) { end.toPx() }
        val left = if (layoutDirection == LayoutDirection.Ltr) before else after
        val inner = shape.createOutline(size.copy(width = (size.width - before - after).coerceAtLeast(0f)), layoutDirection, density)
        return when (inner) {
            is Outline.Rectangle -> Outline.Rectangle(inner.rect.translate(left, 0f))
            is Outline.Rounded -> Outline.Rounded(inner.roundRect.translate(Offset(left, 0f)))
            is Outline.Generic -> inner
        }
    }
}

/**
 * Draws [whole] in the middle, or [bare] where that is too wide or too high. The parts at the [start] and the [end] that lie under
 * the row do not count. Asked how wide it wants to be, it says [whole] with [pad] at both sides.
 */
@Composable
private fun FittingAction(
    pad: Dp,
    start: Dp,
    end: Dp,
    whole: @Composable () -> Unit,
    bare: @Composable () -> Unit,
) = Layout(listOf(whole, bare), Modifier.fillMaxSize()) { (wholes, bares), constraints ->
    val large = wholes.first()
    val wanted = large.maxIntrinsicWidth(Constraints.Infinity)
    if (!constraints.hasBoundedWidth) return@Layout layout(wanted + (pad * 2).roundToPx(), constraints.minHeight) {}
    val height = constraints.maxHeight
    val from = start.roundToPx()
    val width = (constraints.maxWidth - from - end.roundToPx()).coerceAtLeast(0)
    val fits = wanted <= width && large.maxIntrinsicHeight(Constraints.Infinity) <= height
    val part = (if (fits) large else bares.first()).measure(Constraints())
    layout(constraints.maxWidth, height) { part.placeRelative(from + (width - part.width) / 2, (height - part.height) / 2) }
}

/** Opens the row while the keyboard is on one of its actions, and closes it when it moves on. */
@Composable
private fun FollowFocus(
    state: DSSwipeActionsState,
    settle: (DSSwipeActionsEdge?) -> Unit,
) {
    var was by remember { mutableStateOf<DSSwipeActionsEdge?>(null) }
    LaunchedEffect(state.focused) {
        val now = state.focused
        if (now != null || was != null) settle(now)
        was = now
    }
}

// ---------- One open row ----------

/** The open row of a screen. */
@Stable
internal class SwipedRows {
    private var row: DSSwipeActionsState? = null
    private var shut: () -> Unit = {}

    fun opened(
        state: DSSwipeActionsState,
        close: () -> Unit,
    ) {
        if (row !== state) shut()
        row = state
        shut = close
    }

    fun gone(state: DSSwipeActionsState) {
        if (row !== state) return
        row = null
        shut = {}
    }

    /** Closes the open row. Says whether there was one. */
    fun close(): Boolean {
        if (row == null) return false
        shut()
        row = null
        shut = {}
        return true
    }

    fun isOn(window: Offset): Boolean =
        row
            ?.place
            ?.takeIf { it.isAttached }
            ?.boundsInWindow()
            ?.contains(window) == true

    val hasFocus: Boolean get() = row?.focused != null
}

internal val LocalSwipedRows = staticCompositionLocalOf<SwipedRows?> { null }

/** A press beside the open row, or a scroll, closes it. The press does nothing else. */
@Composable
internal fun Modifier.closesSwipedRow(rows: SwipedRows): Modifier {
    val scrolls =
        remember(rows) {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    // Focus on an action keeps its row open while the page scrolls to it.
                    if (available.y != 0f && !rows.hasFocus) rows.close()
                    return Offset.Zero
                }
            }
        }
    var place by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { place = it.positionInWindow() }.nestedScroll(scrolls).pointerInput(rows) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!rows.isOn(place + down.position) && rows.close()) down.consume()
        }
    }
}

@Composable
private fun OneOpenRow(
    state: DSSwipeActionsState,
    close: () -> Unit,
) {
    val rows = LocalSwipedRows.current
    if (rows == null || LocalInlineOverlay.current != null) return
    val shut by rememberUpdatedState(close)
    LaunchedEffect(rows, state.open) { if (state.open != null) rows.opened(state) { shut() } else rows.gone(state) }
    DisposableEffect(rows, state) { onDispose { rows.gone(state) } }
}

// ---------- The swipe ----------

private class SwipeCalls(
    val state: DSSwipeActionsState,
    val has: (DSSwipeActionsEdge) -> Boolean,
    val full: () -> Boolean,
    val move: (Float) -> Unit,
    val armed: () -> Unit,
    val settle: (DSSwipeActionsEdge?) -> Unit,
    val commit: (DSSwipeActionsEdge) -> Unit,
)

/** Follows one finger. [reading] is 1 where the reading direction is to the right, else -1. */
private suspend fun PointerInputScope.awaitSwipe(
    calls: SwipeCalls,
    reading: Int,
) = awaitEachGesture {
    val state = calls.state
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    if (state.held != null) return@awaitEachGesture
    val start = state.shiftNow()
    val was = state.open
    // The actions have their own presses. A drag that starts on one moves the row as well.
    val onRow = down.position.x - start * reading in 0f..size.width.toFloat()
    // A tap on an open row only closes it.
    if (was != null && onRow) down.consume()
    // The row takes the press for itself, which says nothing about what the finger does next.
    awaitPointerEvent(PointerEventPass.Final)
    // Not later than a pager around the row, which would turn its page instead.
    val near = viewConfiguration.touchSlop
    var swipes = false
    var now = start
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id }
        val by = if (change == null) Offset.Zero else change.position - down.position
        if (change == null || !change.pressed) {
            if (swipes) {
                val time = if (change == null) 0 else change.uptimeMillis - down.uptimeMillis
                change?.consume()
                val edge = if (now > 0) DSSwipeActionsEdge.leading else DSSwipeActionsEdge.trailing
                when {
                    change == null -> calls.settle(was)
                    // Dragged past closed, where there is nothing to open.
                    now == 0f || !calls.has(edge) -> calls.settle(null)
                    state.committed -> calls.commit(edge)
                    else -> calls.settle(edge.takeIf { staysOpen(now, start, state.widthOf(edge), isFast(by.x, time)) })
                }
            } else if (was != null && onRow) {
                change?.consume()
                calls.settle(null)
            }
            return@awaitEachGesture
        }
        if (!swipes) {
            if (change.isConsumed) return@awaitEachGesture
            val across = abs(by.x)
            val along = abs(by.y)
            if (along > near && along >= across) return@awaitEachGesture
            if (across < near || across <= along) {
                // The page may have started to scroll.
                val later = awaitPointerEvent(PointerEventPass.Final)
                if (later.changes.any { it.id == down.id && it.pressed && it.isConsumed }) return@awaitEachGesture
                continue
            }
            swipes = true
        }
        change.consume()
        val asked = start + by.x * reading
        val edge = if (asked > 0) DSSwipeActionsEdge.leading else DSSwipeActionsEdge.trailing
        now =
            when {
                // Nothing to show there, so the row stays where it is.
                !calls.has(edge) -> 0f
                calls.full() -> asked.coerceIn(-state.width.toFloat(), state.width.toFloat())
                else -> resisted(asked, state.widthOf(edge))
            }
        val commits = calls.has(edge) && calls.full() && abs(now) > state.width * FULL_PART
        if (commits && !state.committed) calls.armed()
        state.committed = commits
        calls.move(now)
    }
}

/** As far as asked up to the [width] of the actions, and then less and less. */
internal fun resisted(
    asked: Float,
    width: Int,
): Float {
    val past = abs(asked) - width
    return if (past <= 0) asked else sign(asked) * (width + past / RESISTS)
}

private fun Density.isFast(
    pixels: Float,
    milliseconds: Long,
): Boolean = abs(pixels) / density / milliseconds.coerceAtLeast(1) * 1000 > FAST

/** Whether a row let go at [now], after it started at [from], shows its actions, which are [width] wide. A [fast] swipe goes on its way. */
internal fun staysOpen(
    now: Float,
    from: Float,
    width: Int,
    fast: Boolean,
): Boolean {
    val half = abs(now) > width / 2f
    // Past closed it is on its way to the other side, however far open it was on the first.
    val further = now * from < 0f || abs(now) > abs(from)
    return if (further) half || fast else half && !fast
}

/** Units a second, on average, that open a row whatever the distance. */
private const val FAST = 500f

/** Past this part of the row, letting go does the outermost action. */
private const val FULL_PART = 0.6f

/** How much the row holds back where there is nothing more to show. */
private const val RESISTS = 8f

/** The actions of one side take this part of the row at most. */
private const val MOST_OF_ROW = 0.7f

/** The least width of an action, in touch sizes. */
private const val LEAST_TOUCHES = 1.5f
