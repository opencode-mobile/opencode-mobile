package dev.opencode.designsystem.components.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.localPercent
import dev.opencode.designsystem.components.layout.DSPaneFocus
import dev.opencode.designsystem.components.layout.LocalDSPaneFocus
import dev.opencode.designsystem.draw.ChosenRow
import dev.opencode.designsystem.draw.claimFocus
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.holdFocus
import dev.opencode.designsystem.draw.leastForAnything
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** True in the second pane of a Split Pane while the first is beside it, so there is nowhere to go back to. */
internal val LocalDSPaneBeside = staticCompositionLocalOf { false }

/** One of the two panes of a [DSSplitPane]. */
enum class DSSplitPaneSide { primary, secondary }

/** Where the divider of a [DSSplitPane] is, and which pane shows where there is room for one. */
@Stable
class DSSplitPaneState internal constructor(
    width: Dp = PaneWidths.START,
    closed: Boolean = false,
    showing: DSSplitPaneSide = DSSplitPaneSide.primary,
    /** Draws the divider as if a finger were on it. */
    internal val held: Boolean = false,
    private val keptWidth: MutableFloatState = mutableFloatStateOf(width.value),
    private val keptClosed: MutableState<Boolean> = mutableStateOf(closed),
    private val keptShowing: MutableState<DSSplitPaneSide> = mutableStateOf(showing),
) {
    /** Where the divider is under a finger, until it lets go: the width, and whether that puts the first pane away. */
    private var dragged by mutableStateOf<Pair<Dp, Boolean>?>(null)

    /** The width a person chose for the first pane. It can get less in a narrow window. */
    internal val width: Dp get() = dragged?.first ?: keptWidth.floatValue.dp

    /** Whether the first pane is put away. That says nothing where one pane shows at a time. */
    var closed: Boolean
        get() = dragged?.second ?: keptClosed.value
        internal set(value) {
            keptClosed.value = value
        }

    /** The pane that shows where there is room for one. */
    val showing: DSSplitPaneSide get() = keptShowing.value

    /** Shows the second pane when something was chosen in the first, or the first one again. It changes nothing while both show. */
    fun show(side: DSSplitPaneSide) {
        keptShowing.value = side
    }

    internal fun moveTo(
        width: Dp,
        all: Dp,
    ) {
        keptClosed.value = false
        keptWidth.floatValue = PaneWidths.held(width, all).value
    }

    /** A finger has pulled the divider to [width]. */
    internal fun drag(
        width: Dp,
        all: Dp,
    ) {
        val away = width < PaneWidths.LEAST_FIRST / 2
        dragged = (if (away) this.width else PaneWidths.held(width, all)) to away
    }

    internal fun letGo() {
        val (width, closed) = dragged ?: return
        keptWidth.floatValue = width.value
        keptClosed.value = closed
        dragged = null
    }
}

/** The state of a Split Pane, kept when the window changes. [closed] and [dragging] start it so, for galleries and captures. */
@Composable
fun rememberDSSplitPaneState(
    closed: Boolean = false,
    dragging: Boolean = false,
): DSSplitPaneState {
    val width = rememberSaveable { mutableFloatStateOf(PaneWidths.START.value) }
    val away = rememberSaveable { mutableStateOf(closed) }
    val showing = rememberSaveable { mutableStateOf(DSSplitPaneSide.primary) }
    return remember(width, away, showing) {
        DSSplitPaneState(held = dragging, keptWidth = width, keptClosed = away, keptShowing = showing)
    }
}

/** The widths of the two panes. */
internal object PaneWidths {
    val START = 360.dp
    val LEAST_FIRST = 280.dp
    val LEAST_SECOND = 320.dp

    /** How far an arrow key moves the divider, and how far Page Up and a screen reader do. */
    val STEP = 24.dp
    val PAGE = 96.dp

    /** Whether [all] has no room for both panes. */
    fun stacked(all: Dp): Boolean = all - LEAST_SECOND < LEAST_FIRST

    /** The first pane's width where [wished] is asked for and both have [all] together. */
    fun held(
        wished: Dp,
        all: Dp,
    ): Dp = maxOf(LEAST_FIRST, minOf(wished, all - LEAST_SECOND))
}

/**
 * A list, [primary], and what is chosen in it, [secondary], side by side with a divider that moves. Each pane brings its own
 * scrolling and its own Top Bar, usually a `DSScreenScaffold`.
 *
 * Where there is no room for both, one shows at a time. A choice in the list calls [DSSplitPaneState.show] with `secondary`, and
 * the `back` button of the second pane's Top Bar with `primary`, as the system's back does by itself. That button is drawn only
 * then. [primary] is told whether the other pane is `beside` it, since the list marks its choice as selected only then.
 *
 * [label] names the divider for a screen reader, such as "Width of the list", and [closedLabel] says that the list is put away.
 */
@Composable
fun DSSplitPane(
    label: String,
    closedLabel: String,
    modifier: Modifier = Modifier,
    state: DSSplitPaneState = rememberDSSplitPaneState(),
    primary: @Composable (beside: Boolean) -> Unit,
    secondary: @Composable () -> Unit,
) {
    val stroke = DSTheme.component("splitPane").stroke("stroke")
    val touch = DSTheme.size.touch
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds().saysItsWidth(leastForAnything())) {
        val all = maxWidth
        val stacked = PaneWidths.stacked(all)
        val speed = DSTheme.motion.standardSpec<Float>()
        val opened = animateFloatAsState(if (state.closed) 0f else 1f, speed, label = "pane")
        val second = state.showing == DSSplitPaneSide.secondary
        val slid = animateFloatAsState(if (second) 1f else 0f, speed, label = "panes")
        val firstFocus = remember { FocusRequester() }
        val rows = remember { DSPaneFocus() }
        val chosen = remember { ChosenRow() }
        val secondFocus = remember { FocusRequester() }
        val dividerFocus = remember { FocusRequester() }
        // Which part has the focus: a pane, or the divider.
        val inFirst = remember { mutableStateOf(false) }
        val inside = remember { mutableStateOf(false) }
        MoveFocus(state, stacked, firstFocus, rows, secondFocus)
        LeaveHidden(state, stacked, { inFirst.value }, { inside.value }, firstFocus, chosen, dividerFocus, secondFocus)
        BackHandler(enabled = stacked && second) { state.show(DSSplitPaneSide.primary) }
        Layout(
            modifier = Modifier.onFocusChanged { inside.value = it.hasFocus },
            contents =
                listOf(
                    {
                        val hidden = if (stacked) second else state.closed
                        Pane(0f, firstFocus, hidden, WindowInsetsSides.End.takeIf { !stacked }, chosen, { inFirst.value = it }) {
                            CompositionLocalProvider(LocalDSPaneBeside provides false, LocalDSPaneFocus provides rows) { primary(!stacked) }
                        }
                    },
                    { if (!stacked) Divider(state, all, label, closedLabel, dividerFocus) },
                    {
                        val beside = !stacked && !state.closed
                        Pane(2f, secondFocus, stacked && !second, WindowInsetsSides.Start.takeIf { beside }) {
                            CompositionLocalProvider(
                                LocalDSPaneBeside provides !stacked,
                                LocalDSPaneFocus provides null,
                                content = secondary,
                            )
                        }
                    },
                ),
        ) { (firsts, dividers, seconds), constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            if (stacked) {
                val whole = Constraints.fixed(width, height)
                val list = firsts.first().measure(whole)
                val page = seconds.first().measure(whole)
                val moved = slid.value.coerceIn(0f, 1f)
                layout(width, height) {
                    if (moved < 1f) list.placeRelative((-width * moved * LIST_MOVES).roundToInt(), 0)
                    if (moved > 0f) page.placeRelative((width * (1f - moved)).roundToInt(), 0, zIndex = 1f)
                }
            } else {
                val line = stroke.roundToPx()
                val at = PaneWidths.held(state.width, all).roundToPx()
                val edge = (at * opened.value.coerceIn(0f, 1f)).roundToInt()
                val list = firsts.first().measure(Constraints.fixed(at, height))
                val page = seconds.first().measure(Constraints.fixed((width - edge - line).coerceAtLeast(0), height))
                val divider = dividers.first().measure(Constraints.fixed(touch.roundToPx(), height))
                layout(width, height) {
                    if (edge > 0) list.placeRelative(edge - at, 0)
                    // The focus goes from one to the next in the order they are placed.
                    divider.placeRelative(edge + (line - divider.width) / 2, 0, zIndex = 1f)
                    page.placeRelative(edge + line, 0)
                }
            }
        }
    }
}

/** One pane, read as a whole. Nothing in a [hidden] one takes the focus. [inner] is the side where the other pane is. */
@Composable
private fun Pane(
    place: Float,
    focus: FocusRequester,
    hidden: Boolean,
    inner: WindowInsetsSides?,
    chosen: ChosenRow? = null,
    onFocus: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) = Box(
    modifier =
        Modifier
            .fillMaxSize()
            .onFocusChanged { onFocus(it.hasFocus) }
            .then(if (inner == null) Modifier else Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(inner)))
            .semantics {
                isTraversalGroup = true
                traversalIndex = place
            }.focusRequester(focus)
            .then(chosen?.modifier ?: Modifier)
            .focusProperties { onEnter = { if (hidden) cancelFocusChange() } }
            .focusGroup(),
    propagateMinConstraints = true,
) { content() }

/** With a keyboard the focus goes to the pane that takes over, and later back to where it was in the list. */
@Composable
private fun MoveFocus(
    state: DSSplitPaneState,
    stacked: Boolean,
    first: FocusRequester,
    rows: DSPaneFocus,
    second: FocusRequester,
) {
    val input = LocalInputModeManager.current
    var last by remember { mutableStateOf(state.showing) }
    LaunchedEffect(state.showing) {
        val changed = last != state.showing
        last = state.showing
        if (!changed || !stacked || input.inputMode != InputMode.Keyboard) return@LaunchedEffect
        val goesIn = state.showing == DSSplitPaneSide.secondary
        if (goesIn) rows.save()
        // A pane takes the focus only once it has its place, and the list gives it to its first control only if the row is gone.
        repeat(FRAMES_TO_PLACE) {
            withFrameNanos {}
            if (if (goesIn) second.requestFocus() else rows.restore()) return@LaunchedEffect
        }
        if (!goesIn) first.requestFocus()
    }
}

/**
 * The focus of a first pane that closes goes to the divider, which brings the pane back. When there is no more room for two, the
 * focus of the part that goes is taken by the pane that stays: by the chosen row of the list, or by the first control of the other.
 */
@Composable
private fun LeaveHidden(
    state: DSSplitPaneState,
    stacked: Boolean,
    inFirst: () -> Boolean,
    inside: () -> Boolean,
    first: FocusRequester,
    chosen: ChosenRow,
    divider: FocusRequester,
    second: FocusRequester,
) {
    val input = LocalInputModeManager.current
    LaunchedEffect(state.closed, stacked) {
        if (state.closed && !stacked && inFirst()) {
            claimFocus()
            divider.requestFocus()
        }
    }
    // Asked while the divider and both panes are still there.
    val places = LocalDSPlacesFocus.current
    val had = remember(stacked) { inside() && places?.moves != true }
    val hadFirst = remember(stacked) { inFirst() }
    // A list marks its choice only while the other pane is beside it.
    val row = remember(stacked) { if (stacked) chosen.find() else null }
    LaunchedEffect(stacked) {
        val showsFirst = state.showing == DSSplitPaneSide.primary
        if (!stacked || !had || hadFirst && showsFirst || input.inputMode != InputMode.Keyboard) return@LaunchedEffect
        holdFocus({ inside() && inFirst() == showsFirst && (!showsFirst || row?.isAttached != true || row.hasFocus) }) {
            if (!showsFirst) {
                second.requestFocus()
            } else if (row?.focus() != true) {
                first.requestFocus()
            }
        }
    }
}

/** The line between the panes, in the middle of a strip as wide as a touch. Only the line itself and its handle take a finger. */
@Composable
private fun Divider(
    state: DSSplitPaneState,
    all: Dp,
    label: String,
    closedLabel: String,
    focus: FocusRequester,
) {
    val style = DSTheme.component("splitPane")
    val colors = DSTheme.colors
    val stroke = style.stroke("stroke")
    val touch = DSTheme.size.touch
    val inset = DSTheme.space.xs
    val barHeight = DSTheme.size.controlSm
    val thick = DSTheme.stroke.thick
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reading = if (rtl) -1 else 1
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    var focused by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(state.held) }
    val active = dragging || focused && keyboard
    val closed = state.closed
    val handled = closed || style.option("handle") == "bar"
    val lineColor = if (active) style.activeColor() else colors.border
    val barColor = if (active) style.activeColor() else colors.borderStrong
    val at = PaneWidths.held(state.width, all)
    val share = if (closed) 0f else at / all
    val shareText = if (closed) closedLabel else localPercent(share)

    fun step(by: Dp) = state.moveTo(if (state.closed) PaneWidths.LEAST_FIRST else PaneWidths.held(state.width, all) + by, all)

    fun onKey(key: Key): Boolean {
        when (key) {
            Key.DirectionRight -> step(PaneWidths.STEP * reading)
            Key.DirectionLeft -> step(-PaneWidths.STEP * reading)
            Key.PageUp -> step(PaneWidths.PAGE)
            Key.PageDown -> step(-PaneWidths.PAGE)
            Key.MoveHome -> state.moveTo(PaneWidths.LEAST_FIRST, all)
            Key.MoveEnd -> state.moveTo(all, all)
            Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter -> state.closed = !state.closed
            else -> return false
        }
        return true
    }
    val finger =
        Modifier.pointerInput(state, all, reading) {
            awaitDivider(
                start = { if (state.closed) 0.dp else PaneWidths.held(state.width, all) },
                reading = reading,
                onMove = { to ->
                    dragging = true
                    state.drag(to, all)
                },
                onEnd = {
                    dragging = false
                    state.letGo()
                },
                onTap = { if (state.closed) state.closed = false },
            )
        }
    Box(
        modifier =
            Modifier
                .fillMaxHeight()
                .focusRequester(focus)
                .onFocusChanged { focused = it.isFocused }
                .onKeyEvent {
                    // Letting go of a key that moved it is no key of its own either.
                    if (it.type == KeyEventType.KeyDown) onKey(it.key) else it.key in dividerKeys
                }.semantics {
                    traversalIndex = 1f
                    contentDescription = label
                    stateDescription = shareText
                    progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..(1f - PaneWidths.LEAST_SECOND / all))
                    setProgress { to ->
                        if (to != share) step(if (to > share) PaneWidths.PAGE else -PaneWidths.PAGE)
                        to != share
                    }
                    onClick {
                        state.closed = !state.closed
                        true
                    }
                }.focusShape()
                .focusable()
                .drawBehind {
                    val middle = size.width / 2
                    val line = if (active) thick.toPx() else stroke.toPx()
                    if (line > 0f) drawRect(lineColor, Offset(middle - line / 2, 0f), Size(line, size.height))
                    if (handled) {
                        val wide = inset.toPx()
                        val high = barHeight.toPx()
                        // A closed pane's handle stands inside the edge of the window.
                        val left = middle - wide / 2 + if (closed) reading * wide * 1.5f else 0f
                        drawRoundRect(barColor, Offset(left, (size.height - high) / 2), Size(wide, high), CornerRadius(wide / 2))
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(DSTheme.space.md * 2).fillMaxHeight().then(finger))
        // The drag that opens the pane goes on after it is open, so what it began on stays until it ends.
        if (handled || dragging) {
            val inside = if (closed) touch / 2 else 0.dp
            // The system's own swipe from the edge would take the drag that opens it.
            val own = if (closed || dragging) Modifier.systemGestureExclusion() else Modifier
            Box(
                Modifier
                    .offset(x = inside)
                    .then(own)
                    .width(touch)
                    .height(touch * 1.5f)
                    .then(finger),
            )
        }
    }
}

@Composable
private fun DSComponentStyle.activeColor() = if (option("activeColor") == "text") DSTheme.colors.text else DSTheme.colors.accentText

private val dividerKeys =
    setOf(
        Key.DirectionRight,
        Key.DirectionLeft,
        Key.PageUp,
        Key.PageDown,
        Key.MoveHome,
        Key.MoveEnd,
        Key.Enter,
        Key.NumPadEnter,
        Key.Spacebar,
        Key.DirectionCenter,
    )

/** Follows one finger from [start], the first pane's width then. [reading] is 1 where the reading direction is to the right, else -1. */
private suspend fun PointerInputScope.awaitDivider(
    start: () -> Dp,
    reading: Int,
    onMove: (Dp) -> Unit,
    onEnd: () -> Unit,
    onTap: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    down.consume()
    try {
        follow(down.id, start(), reading, onMove, onTap)
    } finally {
        onEnd()
    }
}

private suspend fun AwaitPointerEventScope.follow(
    finger: PointerId,
    from: Dp,
    reading: Int,
    onMove: (Dp) -> Unit,
    onTap: () -> Unit,
) {
    // The divider moves with the finger, so only the steps say how far that went.
    var moved = 0f
    var drags = false
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == finger }
        if (change == null || !change.pressed) {
            change?.consume()
            if (change != null && !drags) onTap()
            return
        }
        moved += (change.position.x - change.previousPosition.x) * reading
        change.consume()
        if (!drags && abs(moved) < NEAR.toPx()) continue
        drags = true
        onMove(from + moved.toDp())
    }
}

/** A finger moves this far before it is a drag. */
private val NEAR = 3.dp

/** How much of its width the list moves aside while the page slides over it. */
private const val LIST_MOVES = 0.25f

private const val FRAMES_TO_PLACE = 5
