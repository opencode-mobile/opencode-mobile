package dev.opencode.designsystem.components.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.UiComposable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.DSPaneFocus
import dev.opencode.designsystem.components.layout.LocalDSPaneFocus
import dev.opencode.designsystem.draw.ChosenRow
import dev.opencode.designsystem.draw.claimFocus
import dev.opencode.designsystem.draw.holdFocus
import dev.opencode.designsystem.draw.leastForAnything
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

/** True in the second pane of a Split Pane while the first is beside it, so there is nowhere to go back to. */
internal val LocalDSPaneBeside = staticCompositionLocalOf { false }

/** One of the two panes of a [DSSplitPane]. */
enum class DSSplitPaneSide { primary, secondary }

/** Whether a [DSSplitPane] cuts its panes at their outer sides. `shown` is for a bar beside a pane, in the room of the notch. */
enum class DSSplitPaneOverflow { cut, shown }

/** Where the divider of a [DSSplitPane] is, and which pane shows where there is room for one. */
@Stable
class DSSplitPaneState internal constructor(
    width: Dp = PaneWidths.START,
    closed: Boolean = false,
    showing: DSSplitPaneSide = DSSplitPaneSide.primary,
    held: Boolean = false,
    private val keptWidth: MutableFloatState = mutableFloatStateOf(width.value),
    private val keptClosed: MutableState<Boolean> = mutableStateOf(closed),
    private val keptShowing: MutableState<DSSplitPaneSide> = mutableStateOf(showing),
) {
    /** Draws the divider as if a finger were on it, until one lets it go. */
    internal var held by mutableStateOf(held)
        private set

    /** What the caller of the pane says itself. It goes before what is kept here. */
    internal var told by mutableStateOf<State<ToldPane>?>(null)

    /** Where the divider is under a finger, until it lets go. */
    private var dragged by mutableStateOf<DraggedPane?>(null)

    internal val isDragged: Boolean get() = dragged != null

    private val restingWidth: Dp get() = told?.value?.width ?: keptWidth.floatValue.dp

    private val restingClosed: Boolean get() = told?.value?.closed ?: keptClosed.value

    /** The width a person chose for the first pane. It can get less in a narrow window. */
    internal val width: Dp get() = dragged?.width ?: restingWidth

    /** Whether the first pane is put away. That says nothing where one pane shows at a time. */
    val closed: Boolean get() = dragged?.closed ?: restingClosed

    /** The pane that shows where there is room for one. */
    val showing: DSSplitPaneSide get() = keptShowing.value

    /** Shows the second pane when something was chosen in the first, or the first one again. It changes nothing while both show. */
    fun show(side: DSSplitPaneSide) {
        keptShowing.value = side
    }

    internal fun moveTo(
        width: Dp,
        all: Dp,
        limits: DSSplitPaneLimits = DSSplitPaneLimits(),
    ) = rest(limits.held(width, all), closed = false)

    /** Closes the first pane, or opens it at its last width. */
    internal fun toggle(limits: DSSplitPaneLimits = DSSplitPaneLimits()) = rest(limits.kept(restingWidth), !restingClosed)

    /** A finger has pulled the divider to [width]. With [follows] the pane goes all the way with it and closes only when it lifts. */
    internal fun drag(
        width: Dp,
        all: Dp,
        limits: DSSplitPaneLimits = DSSplitPaneLimits(),
        follows: Boolean = false,
    ) {
        val away = width < limits.closeAt
        dragged =
            if (follows) {
                DraggedPane(
                    width = width.coerceIn(0.dp, limits.most ?: all),
                    closed = false,
                    endsAt = if (away) limits.kept(restingWidth) else limits.held(width, all),
                    endsClosed = away,
                )
            } else {
                val at = if (away) this.width else limits.held(width, all)
                DraggedPane(at, away, at, away)
            }
    }

    internal fun letGo() {
        held = false
        val end = dragged ?: return
        dragged = null
        rest(end.endsAt, end.endsClosed)
    }

    /** The drag was taken away, so everything is as before it. */
    internal fun forgetDrag() {
        held = false
        dragged = null
    }

    private fun rest(
        width: Dp,
        closed: Boolean,
    ) {
        val changes = width != restingWidth || closed != restingClosed
        keptWidth.floatValue = width.value
        keptClosed.value = closed
        if (changes) told?.value?.onChange?.invoke(width, closed)
    }
}

/** The first pane under a finger, and what becomes of it when that lifts now. */
private data class DraggedPane(
    val width: Dp,
    val closed: Boolean,
    val endsAt: Dp,
    val endsClosed: Boolean,
)

/** What the caller of a [DSSplitPane] keeps of it, null for what it leaves to the state. */
internal class ToldPane(
    val width: Dp?,
    val closed: Boolean?,
    val onChange: ((width: Dp, collapsed: Boolean) -> Unit)?,
)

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

/** Where a Split Pane starts, and how far its keys go. */
internal object PaneWidths {
    val START = 360.dp

    /** How far an arrow key moves the divider, and how far Page Up and a screen reader do. */
    val STEP = 24.dp
    val PAGE = 96.dp
}

/**
 * How wide the first pane of a [DSSplitPane] can be. [most] null is no limit but the window, which leaves the second pane [leastSecond];
 * at 0 the second pane is not held back. Dragged under [closeAt] the first pane closes. The style says them; an app passes its own only
 * for a pane that differs.
 */
@Immutable
data class DSSplitPaneLimits(
    val least: Dp = 280.dp,
    val most: Dp? = null,
    val leastSecond: Dp = 320.dp,
    val closeAt: Dp = least / 2,
) {
    /** Whether the window's width has no say in them. */
    internal val standAlone: Boolean get() = most != null && leastSecond == 0.dp

    /** Whether [all] has no room for both panes. */
    internal fun stacked(all: Dp): Boolean = all - maxOf(leastSecond, 320.dp) < least

    /** The first pane's width where [wished] is asked for and both have [all] together. */
    internal fun held(
        wished: Dp,
        all: Dp,
    ): Dp = maxOf(least, minOf(kept(wished), if (leastSecond > 0.dp) all - leastSecond else Dp.Infinity))

    /** What is remembered of [width], whatever the window has room for now. */
    internal fun kept(width: Dp): Dp = maxOf(least, minOf(width, most ?: Dp.Infinity))
}

@Composable
private fun DSComponentStyle.limits(): DSSplitPaneLimits =
    remember(this) {
        val usual = DSSplitPaneLimits()
        val least = sizeBetween("least") ?: usual.least
        DSSplitPaneLimits(
            least = least,
            most = sizeBetween("most"),
            leastSecond = sizeBetween("leastSecond") ?: usual.leastSecond,
            closeAt = sizeBetween("closeAt") ?: (least / 2),
        )
    }

/**
 * A list, [primary], and what is chosen in it, [secondary], side by side with a divider that moves. Each pane brings its own
 * scrolling and its own Top Bar, usually a `DSScreenScaffold`.
 *
 * Where there is no room for both, one shows at a time. A choice in the list calls [DSSplitPaneState.show] with `secondary`, and
 * the `back` button of the second pane's Top Bar with `primary`, as the system's back does by itself. That button is drawn only
 * then. [primary] is told whether the other pane is `beside` it, since the list marks its choice as selected only then. [stacked] is the
 * caller's own word on whether there is room.
 *
 * [label] names the divider for a screen reader, such as "Width of the list", and [closedLabel] says that the list is put away. Where the
 * style has it heard as a button, [hint] says what a double tap does, and [closedLabel] is not heard.
 *
 * A caller that keeps [width] and [collapsed] itself passes them on every call and takes the new ones from [onChange], which is called
 * once for each thing a person does. [limits] are for a pane that differs from the style's.
 *
 * On a window with a fold, [dividerRoom] is the width of the fold. [locked] leaves out the handle. With an [overflow] of `shown` a pane
 * can draw past its outer side.
 *
 * [hostKeepsPanes] is for an app that moves to the library and has rules of its own for its panes: an aid for the move, as `DSPressHook`
 * is, and no choice of a style. The library then gives the panes their place and their size alone. It takes no insets from them, makes no
 * groups of them for a screen reader or a keyboard, leaves Back and `back` to the app, and a first pane that has closed is no longer there.
 */
@Composable
fun DSSplitPane(
    label: String,
    closedLabel: String = "",
    modifier: Modifier = Modifier,
    state: DSSplitPaneState = rememberDSSplitPaneState(),
    hint: String? = null,
    width: Dp? = null,
    collapsed: Boolean? = null,
    onChange: ((width: Dp, collapsed: Boolean) -> Unit)? = null,
    limits: DSSplitPaneLimits? = null,
    stacked: Boolean? = null,
    dividerRoom: Dp = 0.dp,
    locked: Boolean = false,
    overflow: DSSplitPaneOverflow = DSSplitPaneOverflow.cut,
    hostKeepsPanes: Boolean = false,
    primary: @Composable (beside: Boolean) -> Unit,
    secondary: @Composable () -> Unit,
) {
    val style = DSTheme.component("splitPane")
    val told = rememberUpdatedState(ToldPane(width, collapsed, onChange))
    // Before anything reads the state, so that what the caller says counts in the same frame.
    state.told = told
    // What closes the pane from outside ends a drag.
    LaunchedEffect(state, collapsed) { if (collapsed == true && state.isDragged) state.forgetDrag() }
    val bounds = limits ?: style.limits()
    val words = DividerWords(label, hint, closedLabel)
    val place = DividerPlace(dividerRoom, locked)
    val shown = overflow == DSSplitPaneOverflow.shown
    val edges = if (style.follows() || shown) Modifier else Modifier.clipToBounds()
    val whole = modifier.fillMaxSize().then(edges).saysItsWidth(leastForAnything())
    if (stacked != null && bounds.standAlone && style.option("heardAs") == "button") {
        // Nothing here asks how wide the window is, so nothing is composed anew when that changes.
        Panes(state, bounds, Dp.Infinity, stacked, words, place, shown, hostKeepsPanes, whole, primary, secondary)
    } else {
        BoxWithConstraints(whole) {
            val alone = stacked ?: bounds.stacked(maxWidth)
            Panes(state, bounds, maxWidth, alone, words, place, shown, hostKeepsPanes, Modifier, primary, secondary)
        }
    }
}

/** `closes: release`: the pane goes with the finger down to nothing. */
internal fun DSComponentStyle.follows(): Boolean = option("closes") == "release"

/** Where the first pane ends, and whether anything of it is to be seen. */
private class PaneEdge(
    val at: Density.() -> Dp,
    val shows: State<Boolean>,
)

/** The edge while the pane opens, closes, and goes with a finger. */
@Composable
private fun paneEdge(
    state: DSSplitPaneState,
    limits: DSSplitPaneLimits,
    all: Dp,
): PaneEdge {
    val style = DSTheme.component("splitPane")
    if (style.follows()) {
        val target =
            when {
                state.closed -> 0.dp
                state.isDragged -> state.width
                else -> limits.held(state.width, all)
            }
        val moves = style.move("pane", DSTheme.motion.standardSpec<Dp>())
        val edge = animateDpAsState(target, if (state.isDragged) snap() else moves, label = "pane")
        return remember(edge) { PaneEdge({ edge.value }, derivedStateOf { edge.value > 0.dp }) }
    }
    val opened = animateFloatAsState(if (state.closed) 0f else 1f, style.move("pane", DSTheme.motion.standardSpec()), label = "pane")
    return remember(opened, state, limits, all) {
        PaneEdge(
            at = { (limits.held(state.width, all).roundToPx() * opened.value.coerceIn(0f, 1f)).roundToInt().toDp() },
            shows = derivedStateOf { opened.value > 0f },
        )
    }
}

/** Both panes and what is between them. [all] is the width they share, or without end where no limit asks for it. */
@Composable
private fun Panes(
    state: DSSplitPaneState,
    limits: DSSplitPaneLimits,
    all: Dp,
    stacked: Boolean,
    words: DividerWords,
    place: DividerPlace,
    shown: Boolean,
    bare: Boolean,
    modifier: Modifier,
    primary: @Composable (beside: Boolean) -> Unit,
    secondary: @Composable () -> Unit,
) {
    val style = DSTheme.component("splitPane")
    val edge = paneEdge(state, limits, all)
    val second = state.showing == DSSplitPaneSide.secondary
    val slid = animateFloatAsState(if (second) 1f else 0f, DSTheme.motion.standardSpec(), label = "panes")
    val firstFocus = remember { FocusRequester() }
    val rows = remember { DSPaneFocus() }
    val chosen = remember { ChosenRow() }
    val secondFocus = remember { FocusRequester() }
    val divider = remember { DividerHold() }
    // Which part has the focus: a pane, or the divider.
    val inFirst = remember { mutableStateOf(false) }
    val inside = remember { mutableStateOf(false) }
    val leaves = style.option("closedHandle") == "none"
    if (!bare) {
        MoveFocus(state, stacked, firstFocus, rows, secondFocus)
        LeaveHidden(state, stacked, leaves, { inFirst.value }, { inside.value }, firstFocus, chosen, divider.focus, secondFocus)
        BackHandler(enabled = stacked && second) { state.show(DSSplitPaneSide.primary) }
    }
    LeaveClosed(state.closed && leaves && !stacked, { divider.focused || !bare && inFirst.value }, secondFocus)
    val covers = style.option("closing") == "cover"
    val cut = !stacked && (covers || style.follows())
    val first: @Composable @UiComposable () -> Unit = {
        val frame = if (cut) Modifier.cutTo({ limits.held(state.width, all) }, covers, shown) else Modifier
        if (bare) {
            // As the app has it: what is closed is not there.
            if (stacked || edge.shows.value) Box(frame.fillMaxSize()) { primary(!stacked) }
        } else {
            val hidden = if (stacked) second else state.closed
            Pane(0f, firstFocus, hidden, WindowInsetsSides.End.takeIf { !stacked }, frame, chosen, { inFirst.value = it }) {
                CompositionLocalProvider(LocalDSPaneBeside provides false, LocalDSPaneFocus provides rows) { primary(!stacked) }
            }
        }
    }
    val page: @Composable @UiComposable () -> Unit = {
        if (bare) {
            Box(Modifier.fillMaxSize().focusRequester(secondFocus)) { secondary() }
        } else {
            val beside = !stacked && !state.closed
            Pane(2f, secondFocus, stacked && !second, WindowInsetsSides.Start.takeIf { beside }) {
                CompositionLocalProvider(LocalDSPaneBeside provides !stacked, LocalDSPaneFocus provides null, content = secondary)
            }
        }
    }
    val between: @Composable @UiComposable () -> Unit = {
        if (!stacked) Divider(state, limits, all, words, place, divider, grouped = !bare, lineShows = { !leaves || edge.shows.value })
    }
    val measure = panesPolicy(state, limits, all, edge, slid, stacked, cut, place, leaves)
    Layout(
        contents = listOf(first, between, page),
        modifier = modifier.onFocusChanged { inside.value = it.hasFocus },
        measurePolicy = measure,
    )
}

/**
 * This pane is [content] wide and seen through a frame as wide as its place. It moves out with its end, or stands still, [covered].
 * [open] cuts it on the side of the other pane alone.
 */
private fun Modifier.cutTo(
    content: () -> Dp,
    covered: Boolean,
    open: Boolean,
): Modifier =
    (if (open) clip(OpenAtStart) else clipToBounds()).layout { measurable, constraints ->
        val wide = content().roundToPx()
        val pane = measurable.measure(Constraints.fixed(wide, constraints.maxHeight))
        layout(constraints.maxWidth, constraints.maxHeight) { pane.placeRelative(if (covered) 0 else constraints.maxWidth - wide, 0) }
    }

/** A frame that cuts nothing at its start, for as far as it is wide. */
internal val OpenAtStart =
    object : Shape {
        override fun createOutline(
            size: Size,
            layoutDirection: LayoutDirection,
            density: Density,
        ): Outline {
            val ltr = layoutDirection == LayoutDirection.Ltr
            return Outline.Rectangle(Rect(if (ltr) -size.width else 0f, 0f, if (ltr) size.width else size.width * 2, size.height))
        }
    }

@Composable
private fun panesPolicy(
    state: DSSplitPaneState,
    limits: DSSplitPaneLimits,
    all: Dp,
    edge: PaneEdge,
    slid: State<Float>,
    stacked: Boolean,
    cut: Boolean,
    place: DividerPlace,
    leaves: Boolean,
): MultiContentMeasurePolicy {
    val stroke = place.room.takeIf { it > 0.dp } ?: DSTheme.component("splitPane").stroke("stroke")
    val inset = DSTheme.space.xs
    // Not the width in whole pixels, which is up to half a one off.
    val target = DSTheme.component("splitPane").targetWidth()
    return MultiContentMeasurePolicy { (firsts, dividers, seconds), constraints ->
        if (stacked) return@MultiContentMeasurePolicy stackedPanes(firsts.first(), seconds.first(), slid, constraints)
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val ends = edge.at(this)
        val at = ends.roundToPx().coerceIn(0, width)
        val line = if (leaves && ends <= 0.dp) 0 else stroke.roundToPx().coerceAtMost(width - at)
        val own = limits.held(state.width, all).roundToPx()
        val list = firsts.firstOrNull()?.measure(Constraints.fixed(if (cut) at else own, height))
        val page = seconds.first().measure(Constraints.fixed((width - at - line).coerceAtLeast(0), height))
        val parts =
            dividers.map {
                val part = it.layoutId as DividerPart
                val room = if (part == DividerPart.line) Constraints.fixed(line, height) else Constraints(maxHeight = height)
                part to it.measure(room)
            }
        layout(width, height) {
            if (at > 0) list?.placeRelative(if (cut) 0 else at - own, 0)
            // The focus goes from one to the next in the order they are placed.
            parts.forEach { (part, placeable) ->
                when (part) {
                    // It is as thick as it is whatever room it gets, so one without any would lie half over the edge.
                    DividerPart.line -> if (line > 0) placeable.placeRelative(at, 0)
                    DividerPart.strip -> placeable.placeRelative(at + (line - placeable.width) / 2, 0, zIndex = 1f)
                    DividerPart.handle -> {
                        val middle = Alignment.CenterVertically.align(placeable.height, height)
                        val x = (ends + stroke / 2 - target / 2).roundToPx()
                        // A closed pane's handle stands inside the edge of the window.
                        val inside = if (state.closed) placeable.width / 2 + inset.roundToPx() else 0
                        placeable.placeRelative(x + inside, middle, zIndex = 1f)
                    }
                }
            }
            page.placeRelative(at + line, 0)
        }
    }
}

/** One pane over the other, on its way in or out. */
private fun MeasureScope.stackedPanes(
    first: Measurable,
    second: Measurable,
    slid: State<Float>,
    constraints: Constraints,
): MeasureResult {
    val width = constraints.maxWidth
    val whole = Constraints.fixed(width, constraints.maxHeight)
    val list = first.measure(whole)
    val page = second.measure(whole)
    val moved = slid.value.coerceIn(0f, 1f)
    return layout(width, constraints.maxHeight) {
        if (moved < 1f) list.placeRelative((-width * moved * LIST_MOVES).roundToInt(), 0)
        if (moved > 0f) page.placeRelative((width * (1f - moved)).roundToInt(), 0, zIndex = 1f)
    }
}

/** One pane, read as a whole. Nothing in a [hidden] one takes the focus. [inner] is the side where the other pane is. */
@Composable
private fun Pane(
    place: Float,
    focus: FocusRequester,
    hidden: Boolean,
    inner: WindowInsetsSides?,
    frame: Modifier = Modifier,
    chosen: ChosenRow? = null,
    onFocus: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) = Box(
    modifier =
        frame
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

/** Where a closed pane leaves no handle, the focus that was on what is gone goes to the first control of the second pane. */
@Composable
private fun LeaveClosed(
    gone: Boolean,
    had: () -> Boolean,
    second: FocusRequester,
) {
    val input = LocalInputModeManager.current
    // Asked while the divider and the pane are still there.
    val goes = remember(gone) { gone && had() }
    LaunchedEffect(gone) {
        if (!goes || input.inputMode != InputMode.Keyboard) return@LaunchedEffect
        repeat(FRAMES_TO_PLACE) {
            withFrameNanos {}
            if (second.requestFocus()) return@LaunchedEffect
        }
    }
}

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
 * The focus of a first pane that closes goes to the divider, which brings the pane back, unless it [leaves] too. When there is no more
 * room for two, the focus of the part that goes is taken by the pane that stays: by the chosen row of the list, or by the first control
 * of the other.
 */
@Composable
private fun LeaveHidden(
    state: DSSplitPaneState,
    stacked: Boolean,
    leaves: Boolean,
    inFirst: () -> Boolean,
    inside: () -> Boolean,
    first: FocusRequester,
    chosen: ChosenRow,
    divider: FocusRequester,
    second: FocusRequester,
) {
    val input = LocalInputModeManager.current
    LaunchedEffect(state.closed, stacked) {
        if (state.closed && !stacked && !leaves && inFirst()) {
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

/** How much of its width the list moves aside while the page slides over it. */
private const val LIST_MOVES = 0.25f

private const val FRAMES_TO_PLACE = 5
