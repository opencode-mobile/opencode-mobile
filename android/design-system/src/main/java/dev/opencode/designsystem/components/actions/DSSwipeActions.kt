package dev.opencode.designsystem.components.actions

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.input.pointer.util.VelocityTracker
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
import dev.opencode.designsystem.components.feedback.animationsAreOff
import dev.opencode.designsystem.components.layout.LocalDSScreenColor
import dev.opencode.designsystem.components.lists.DSRowInset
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
import dev.opencode.designsystem.spec.DSSwipeActionsLook
import dev.opencode.designsystem.spec.weighted
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

enum class DSSwipeActionsEdge { trailing, leading }

enum class DSSwipeActionsTone { neutral, accent, success, warning, danger }

/**
 * One action under a row. A screen reader offers it on the row by its [label], or by [accessibilityLabel] where the label does not say what
 * it acts on. Without a [glyph] it shows its label in every style.
 */
class DSSwipeAction(
    val glyph: DSGlyph?,
    val label: String,
    val tone: DSSwipeActionsTone = DSSwipeActionsTone.neutral,
    val accessibilityLabel: String? = null,
    val onClick: () -> Unit,
) {
    internal val spoken: String get() = accessibilityLabel ?: label
}

/** Which side of a row of [DSSwipeActions] is open, and how far it has been swiped. */
@Stable
class DSSwipeActionsState internal constructor(
    open: DSSwipeActionsEdge?,
    /** Holds the row as if swiped so far that letting go would do the outermost action. */
    internal val held: DSSwipeActionsEdge? = null,
    private val kept: MutableState<DSSwipeActionsEdge?> = mutableStateOf(open),
) {
    /** The side whose actions show, or null while the row is closed. */
    val open: DSSwipeActionsEdge? get() = kept.value

    /** True while the row follows a finger or moves by itself. Otherwise it stands where [open] says, at any width. */
    private var moves by mutableStateOf(false)
    private val shift = Animatable(0f)

    /** Where a finger of an app's own swipe holds the row, or null while none does. */
    private var dragged by mutableStateOf<Float?>(null)
    internal var width = 0

    /** Whether it is known how far a row with an app's own swipe opens. */
    internal var isMeasured by mutableStateOf(false)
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
                dragged == null && !moves -> open
                shiftNow() > 0f -> DSSwipeActionsEdge.leading
                shiftNow() < 0f -> DSSwipeActionsEdge.trailing
                else -> null
            }

    /** How far the row is moved along the reading direction, in pixels. Over 0 shows the leading actions. */
    internal fun shiftNow(): Float {
        val finger = dragged
        return when {
            held != null -> width * held.sign.toFloat()
            finger != null -> finger
            moves -> shift.value
            else -> restOf(open)
        }
    }

    /** True while the row moves by itself. */
    internal val isSettling: Boolean get() = shift.isRunning

    /** Stops the row where it is, for the finger that has caught it. */
    internal suspend fun halt() {
        dragged = shiftNow()
        shift.stop()
    }

    /** One step [by] a finger along the reading direction, see [stepped]. */
    internal fun drag(
        by: Float,
        follows: Float,
    ) {
        dragged = stepped(shiftNow(), by, leadingWidth, trailingWidth, follows)
    }

    /** How much of its way to [edge] the row has gone, from 0 to 1. */
    internal fun shareOpen(edge: DSSwipeActionsEdge): Float {
        val width = widthOf(edge)
        return if (width > 0) (shiftNow() * edge.sign / width).coerceIn(0f, 1f) else 0f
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
        kept.value = edge
        if (!moves || dragged != null) {
            shift.snapTo(from)
            moves = true
            dragged = null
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
    val kept = rememberSaveable { mutableStateOf(open) }
    return remember(kept) { DSSwipeActionsState(open, open.takeIf { committed }, kept) }
}

/**
 * A [row], usually a `DSListItem`, that shows actions when it is swiped sideways: the [leading] ones at its start and the
 * [trailing] ones at its end, both in reading order. The outermost is the first of the leading and the last of the trailing ones;
 * with [fullSwipe] a long swipe does it. A keyboard reaches the actions after the row, and a screen reader finds them on the row.
 * An action closes the row, unless it [staysOpen] for a caller that closes it.
 * An action that destroys something offers Undo or asks first.
 */
@Composable
fun DSSwipeActions(
    modifier: Modifier = Modifier,
    leading: List<DSSwipeAction> = emptyList(),
    trailing: List<DSSwipeAction> = emptyList(),
    fullSwipe: Boolean = false,
    state: DSSwipeActionsState = rememberDSSwipeActionsState(),
    look: DSSwipeActionsLook? = null,
    staysOpen: Boolean = false,
    row: @Composable () -> Unit,
) = SwipedRow(modifier, leading, trailing, fullSwipe, state, look, staysOpen, hosted = null, row)

/**
 * The same with an [open] side that is the caller's: the row opens and closes as it changes, and [onOpenChange] hears when a person
 * opens or closes the row. A row that is drawn again while it is open comes back open without moving.
 */
@Composable
fun DSSwipeActions(
    open: DSSwipeActionsEdge?,
    onOpenChange: (DSSwipeActionsEdge?) -> Unit,
    modifier: Modifier = Modifier,
    leading: List<DSSwipeAction> = emptyList(),
    trailing: List<DSSwipeAction> = emptyList(),
    fullSwipe: Boolean = false,
    look: DSSwipeActionsLook? = null,
    staysOpen: Boolean = false,
    row: @Composable () -> Unit,
) {
    // Not kept by itself: the caller knows whether the row is open.
    val hook = LocalDSSwipeHook.current
    // With an app's own swipe it starts closed and slides open.
    val state = remember { DSSwipeActionsState(open.takeIf { hook == null }) }
    val speed by rememberUpdatedState(openSpeed(look))
    val asked by rememberUpdatedState(open)
    val tell by rememberUpdatedState(onOpenChange)
    LaunchedEffect(state, open) {
        if (state.open == open) return@LaunchedEffect
        // Before the first layout there is no way to go yet, and the row would jump.
        if (hook != null && !state.isMeasured) snapshotFlow { state.isMeasured }.first { it }
        state.settle(open, speed)
    }
    if (hook == null) {
        LaunchedEffect(state) { snapshotFlow { state.open }.drop(1).collect { if (it != asked) tell(it) } }
    }
    SwipedRow(modifier, leading, trailing, fullSwipe, state, look, staysOpen, hook?.let { HostedSwipe(it, open, onOpenChange) }, row)
}

/** The swipe of an app, and what its caller says of the row. */
private class HostedSwipe(
    val hook: DSSwipeHook,
    val open: DSSwipeActionsEdge?,
    val tell: (DSSwipeActionsEdge?) -> Unit,
)

/** The sizes of an action with `shape: card`: README, "Component settings", Swipe Actions. */
@Composable
internal fun DSComponentStyle.cardSizes(): CardSizes =
    CardSizes(
        width = sizeBetween("actionWidth") ?: (DSTheme.size.touch * LEAST_TOUCHES),
        pad = sizeBetween("actionPad") ?: DSTheme.space.md,
        gap = sizeBetween("actionGap") ?: DSTheme.space.sm,
        inset = sizeBetween("actionInset") ?: DSTheme.space.xs,
        radius = sizeBetween("actionRadius") ?: DSTheme.shape.sm,
        shrinksLabel = shrinksLabel,
    )

/** Whether a label that is too wide gets smaller, and its card keeps its width. */
internal val DSComponentStyle.shrinksLabel: Boolean get() = option("shape") == "card" && option("labelFit") == "shrink"

/** How a drag past the actions and the end of a swipe feel, as the style says. */
private fun DSComponentStyle.swipeFeel(): SwipeFeel = SwipeFeel(follows(), flingAt())

internal fun DSComponentStyle.follows(): Float = sizeBetween("resist")?.value ?: FOLLOWS

internal fun DSComponentStyle.flingAt(): Float? =
    if (option("letGo") == "projected") sizeBetween("flingAt")?.value ?: FLING_AT else null

/** How a row goes to where it stays. */
@Composable
private fun openSpeed(look: DSSwipeActionsLook?): FiniteAnimationSpec<Float> =
    DSTheme.component("swipeActions", look).move("open", DSTheme.motion.standardSpec())

@Composable
private fun SwipedRow(
    modifier: Modifier,
    leading: List<DSSwipeAction>,
    trailing: List<DSSwipeAction>,
    fullSwipe: Boolean,
    state: DSSwipeActionsState,
    look: DSSwipeActionsLook?,
    staysOpen: Boolean,
    hosted: HostedSwipe?,
    row: @Composable () -> Unit,
) {
    val style = DSTheme.component("swipeActions", look)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val speed by rememberUpdatedState(openSpeed(look))
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val rowFocus = remember { FocusRequester() }
    val firstAction = remember { FocusRequester() }
    val hasActions = leading.isNotEmpty() || trailing.isNotEmpty()
    val focus = LocalFocusManager.current
    val full by rememberUpdatedState(fullSwipe)
    val feel = remember(style) { style.swipeFeel() }
    val felt by rememberUpdatedState(feel)
    val stays by rememberUpdatedState(staysOpen)
    val sides by rememberUpdatedState(mapOf(DSSwipeActionsEdge.leading to leading, DSSwipeActionsEdge.trailing to trailing))
    OneOpenRow(state) { scope.launch { state.settle(null, speed) } }
    if (hosted == null) {
        FollowFocus(state) { scope.launch { state.settle(it, snap()) } }
        LaunchedEffect(state, state.open) {
            // Closed by a finger elsewhere. In touch mode a row takes no focus, and then nothing has it.
            if (state.open == null && state.focused != null && state.held == null && !rowFocus.requestFocus()) focus.clearFocus()
        }
    }

    fun act(action: DSSwipeAction) {
        if (hosted != null) {
            action.onClick()
            // It moves when the caller says so.
            if (!staysOpen) hosted.tell(null)
            return
        }
        if (staysOpen) {
            action.onClick()
            return
        }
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
                feel = { felt },
                move = { scope.launch { state.follow(it) } },
                armed = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                settle = { scope.launch { state.settle(it, speed) } },
                commit = { edge ->
                    val list = sides[edge].orEmpty()
                    val action = if (edge == DSSwipeActionsEdge.leading) list.first() else list.last()
                    scope.launch { state.settle(edge.takeIf { stays }, speed) }
                    action.onClick()
                },
            )
        }
    val outer = LocalDSThing.current
    val own =
        (leading + trailing).map {
            CustomAccessibilityAction(it.spoken) {
                // Heard on a row that is closed, there is nothing to close.
                if (hosted == null) act(it) else it.onClick()
                true
            }
        }
    val thing = if (hosted == null) DSThing(outer.actionsWith(own), outer?.opens, outer?.held == true, outer?.onPlace) else outer
    val inset = if (hosted == null) rowInset() else DSRowInset(0.dp, 0.dp)
    val block = if (LocalDSInBlock.current) LocalDSRowShape.current else null
    // Asked for at every step of a move, and changes twice.
    val side by remember(state) { derivedStateOf { state.side } }
    val off = side != null
    val isCard = style.option("shape") == "card"
    // The corners of a row under which an action reaches. A card stands beside the row.
    val radius = if (isCard) 0.dp else style.radius("radius")
    val card = if (isCard) style.cardSizes() else null
    val grows = isCard && style.option("reveal") == "grow" && !animationsAreOff()
    val leastWidth = DSTheme.size.touch * LEAST_TOUCHES
    Layout(
        contents =
            listOf(
                {
                    Box(
                        Modifier
                            .focusRequester(rowFocus)
                            .focusProperties {
                                if (hosted != null) return@focusProperties
                                onExit = {
                                    if (hasActions && requestedFocusDirection == FocusDirection.Next && state.held == null) {
                                        state.enters = true
                                        firstAction.requestFocus()
                                        state.enters = false
                                    }
                                }
                            }.focusGroup()
                            .then(
                                when {
                                    !off -> Modifier
                                    // Nothing round to cut.
                                    isCard -> Modifier.background(hosted?.hook?.ground ?: rowGround())
                                    else -> Modifier.openRow(side, radius)
                                },
                            ),
                        propagateMinConstraints = true,
                    ) {
                        CompositionLocalProvider(
                            LocalDSThing provides thing,
                            LocalDSWideRow provides true,
                            LocalDSSwipeHook provides null,
                            content = row,
                        )
                        if (hosted != null && (off || hosted.open != null)) ClosesOnTap { hosted.tell(null) }
                    }
                },
                { Side(style, DSSwipeActionsEdge.leading, leading, state, side, radius, firstAction, hosted != null, ::act) },
                {
                    val first = firstAction.takeIf { leading.isEmpty() }
                    Side(style, DSSwipeActionsEdge.trailing, trailing, state, side, radius, first, hosted != null, ::act)
                },
            ),
        modifier =
            modifier
                .outset(start = inset.outset, end = inset.outset)
                .onGloballyPositioned { state.place = it }
                .onPreviewKeyEvent {
                    if (hosted != null) return@onPreviewKeyEvent false
                    val closes = (it.key == Key.Escape || it.key == Key.Back) && state.focused != null
                    if (closes && it.type == KeyEventType.KeyDown) rowFocus.requestFocus()
                    closes
                }.fillMaxWidth()
                .then(if (off || hosted != null) Modifier.clipToBounds() else Modifier)
                .then(if (off && block != null) Modifier.clip(block) else Modifier)
                // Not on the row, which moves with the finger.
                .then(
                    if (hosted == null) {
                        Modifier.pointerInput(swipes, rtl) { awaitSwipe(swipes, if (rtl) -1 else 1) }
                    } else {
                        Modifier.hookedSwipe(feel, state, hosted.open, rtl, speed, own, hosted.tell)
                    },
                ),
    ) { (rows, leads, trails), constraints ->
        val main = rows.first().measure(constraints.copy(minHeight = 0))
        val tuck = radius.roundToPx()
        val least = leastWidth.roundToPx()
        state.width = main.width
        // Heard of after this layout, when the widths are there.
        if (hosted != null && !state.isMeasured) state.isMeasured = true
        if (card != null) {
            val before = cardWidths(leads, card, main.width)
            val after = cardWidths(trails, card, main.width)
            return@Layout placeCards(main, CardSide(leads, before), CardSide(trails, after), state, card, grows)
        }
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
    side: DSSwipeActionsEdge?,
    radius: Dp,
): Modifier {
    val start = if (side == DSSwipeActionsEdge.leading) radius else 0.dp
    val end = if (side == DSSwipeActionsEdge.trailing) radius else 0.dp
    val shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
    return clip(shape).background(rowGround())
}

@Composable
private fun rowGround(): Color = LocalDSRowGround.current ?: LocalDSScreenColor.current ?: DSTheme.colors.bg

@Composable
private fun Side(
    style: DSComponentStyle,
    edge: DSSwipeActionsEdge,
    actions: List<DSSwipeAction>,
    state: DSSwipeActionsState,
    side: DSSwipeActionsEdge?,
    radius: Dp,
    first: FocusRequester?,
    /** Whether an app has a swipe of its own, which hears of the actions on the row alone. */
    hosted: Boolean,
    onAct: (DSSwipeAction) -> Unit,
) {
    val leads = edge == DSSwipeActionsEdge.leading
    val outer = if (leads) 0 else actions.lastIndex
    val inner = actions.lastIndex - outer
    val shows = side == edge
    val isCard = style.option("shape") == "card"
    val fades = isCard && style.option("reveal") == "fade" && (hosted || !animationsAreOff())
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
        // A closed row takes no press for what it covers.
        val act = { if (state.open == edge || hosted && shows) onAct(action) }
        val takesPart =
            Modifier
                .then(if (index == 0 && first != null) Modifier.focusRequester(first) else Modifier)
                .focusProperties { canFocus = if (hosted) shows else state.takesFocus(edge) }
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
                    when {
                        LocalDSSwipeHook.current?.leavesButtons == true -> Modifier
                        shows && !hosted -> Modifier.semantics { contentDescription = action.spoken }
                        else -> Modifier.clearAndSetSemantics {}
                    },
                )
        if (isCard) {
            // Read while drawing: it changes at every step.
            val strength = if (fades) Modifier.graphicsLayer { alpha = state.shareOpen(edge) } else Modifier
            ActionCard(style, style.cardSizes(), action, fill, takesPart.then(strength), enabled = !hosted || shows, onClick = act)
        } else {
            ActionUnder(
                style = style,
                action = action,
                fill = fill,
                shape = shape,
                start = if (leads) 0.dp else hidden,
                end = if (leads) hidden else 0.dp,
                modifier = takesPart,
                onClick = act,
            )
        }
    }
}

@Composable
private fun ActionUnder(
    style: DSComponentStyle,
    action: DSSwipeAction,
    fill: DSFill,
    shape: Shape,
    start: Dp,
    end: Dp,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val space = DSTheme.space
    val beside = style.option("label") == "beside"
    val pad = if (beside) space.xl else space.md
    // The ring goes round the part that shows.
    DSPressable(onClick, fill, shape, modifier, joined = true, ringShape = TuckedShape(shape, start, end)) {
        FittingAction(style, action, pad, start, end)
    }
}

/** The glyph and the label of an action, as the style places them. */
@Composable
internal fun ActionWords(
    style: DSComponentStyle,
    action: DSSwipeAction,
    color: Color,
) {
    val glyph = @Composable { if (action.glyph != null) DSGlyphMark(action.glyph, DSTheme.size.iconMd, color = color) }
    when {
        action.glyph == null -> ActionLabel(style, action, color)
        style.option("label") == "hidden" -> glyph()
        style.option("label") == "beside" ->
            Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm), verticalAlignment = Alignment.CenterVertically) {
                glyph()
                ActionLabel(style, action, color)
            }
        else ->
            Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs), horizontalAlignment = Alignment.CenterHorizontally) {
                glyph()
                ActionLabel(style, action, color)
            }
    }
}

@Composable
private fun ActionLabel(
    style: DSComponentStyle,
    action: DSSwipeAction,
    color: Color,
) = DSLabel(
    text = action.label,
    type = style.text("text").weighted(style.option("weight")),
    modifier = Modifier.clearAndSetSemantics {},
    color = color,
    maxLines = 1,
    minScale = if (style.shrinksLabel) LEAST_LABEL else 1f,
    wraps = !style.shrinksLabel,
    clips = LocalDSSwipeHook.current?.clipsLabel == true,
)

/** What the glyph and the label are drawn in: the colour of the fill, or `onAccent` where the style wants it on every solid one. */
@Composable
internal fun labelColor(
    style: DSComponentStyle,
    action: DSSwipeAction,
): Color {
    val solid = style.option("fill") == "solid" && action.tone != DSSwipeActionsTone.neutral
    return if (solid && style.option("labelColor") == "onAccent") DSTheme.colors.onAccent else LocalDSContentColor.current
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
 * Draws the [action] in the middle, or its glyph alone where the words are too wide or too high; without a glyph the words are cut. With
 * `labelFit: shrink` words that are too wide get smaller, and only those that are too high leave the glyph alone. The
 * parts at the [start] and the [end] that lie under the row do not count. Asked how wide it wants to be, it says all of it with [pad]
 * at both sides.
 */
@Composable
internal fun FittingAction(
    style: DSComponentStyle,
    action: DSSwipeAction,
    pad: Dp,
    start: Dp = 0.dp,
    end: Dp = 0.dp,
) {
    val color = labelColor(style, action)
    val whole = @Composable { ActionWords(style, action, color) }
    val bare = @Composable {
        if (action.glyph == null) ActionLabel(style, action, color) else DSGlyphMark(action.glyph, DSTheme.size.iconMd, color = color)
    }
    Layout(listOf(whole, bare), Modifier.fillMaxSize()) { (wholes, bares), constraints ->
        val large = wholes.first()
        // Words that shrink have no width that they want.
        val wanted = if (style.shrinksLabel) 0 else large.maxIntrinsicWidth(Constraints.Infinity)
        if (!constraints.hasBoundedWidth) return@Layout layout(wanted + (pad * 2).roundToPx(), constraints.minHeight) {}
        // Asked how high it wants to be. The row decides that.
        if (!constraints.hasBoundedHeight) return@Layout layout(constraints.maxWidth, constraints.minHeight) {}
        val height = constraints.maxHeight
        val from = start.roundToPx()
        val width = (constraints.maxWidth - from - end.roundToPx()).coerceAtLeast(0)
        val shrunk =
            if (style.shrinksLabel) large.measure(Constraints(maxWidth = (width - (pad * 2).roundToPx()).coerceAtLeast(0))) else null
        val fits = shrunk == null && wanted <= width && large.maxIntrinsicHeight(Constraints.Infinity) <= height
        val part =
            when {
                shrunk != null && shrunk.height <= height -> shrunk
                fits -> large.measure(Constraints())
                action.glyph == null -> bares.first().measure(Constraints(maxWidth = width))
                else -> bares.first().measure(Constraints())
            }
        layout(constraints.maxWidth, height) { part.placeRelative(from + (width - part.width) / 2, (height - part.height) / 2) }
    }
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

/** What a style says of a swipe itself. */
@Immutable
internal class SwipeFeel(
    /** How much of a drag past the last action the row follows. */
    val follows: Float,
    /** `letGo: projected`: the part of the actions' room that the row would have to come to rest past. Null is `speed`. */
    val flingAt: Float?,
)

private class SwipeCalls(
    val state: DSSwipeActionsState,
    val has: (DSSwipeActionsEdge) -> Boolean,
    val full: () -> Boolean,
    val feel: () -> SwipeFeel,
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
    val flingAt = calls.feel().flingAt
    val tracker = if (flingAt == null) null else VelocityTracker()
    tracker?.addPosition(down.uptimeMillis, down.position)
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id }
        val by = if (change == null) Offset.Zero else change.position - down.position
        if (change != null) tracker?.addPosition(change.uptimeMillis, change.position)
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
                    flingAt != null && tracker != null -> {
                        val velocity = tracker.calculateVelocity().x * reading * edge.sign
                        calls.settle(edge.takeIf { restsOpen(abs(now), velocity, state.widthOf(edge).toFloat(), flingAt) })
                    }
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
                else -> resisted(asked, state.widthOf(edge), calls.feel().follows)
            }
        val commits = calls.has(edge) && calls.full() && abs(now) > state.width * FULL_PART
        if (commits && !state.committed) calls.armed()
        state.committed = commits
        calls.move(now)
    }
}

/** As far as asked up to the [width] of the actions, and then the part of it that the row still [follows]. */
internal fun resisted(
    asked: Float,
    width: Int,
    follows: Float = FOLLOWS,
): Float {
    val past = abs(asked) - width
    return if (past <= 0) asked else sign(asked) * (width + past * follows)
}

/**
 * `letGo: projected`: whether a row let go [travel] pixels open, at a [velocity] in pixels a second that is over 0 where it opens further,
 * stays open. It does past half of the [width] of its actions, or where it would come to rest past [flingAt] of it. One on its way back
 * has to come to rest past the half.
 */
internal fun restsOpen(
    travel: Float,
    velocity: Float,
    width: Float,
    flingAt: Float,
): Boolean {
    if (width <= 0f) return false
    val rest = exponentialDecay<Float>().calculateTargetValue(travel, velocity)
    return if (velocity < 0f) rest >= width / 2f else travel >= width / 2f || rest >= width * flingAt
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

/** How much of a drag the row follows where there is nothing more to show. */
private const val FOLLOWS = 0.125f

/** The part of the actions' room that a swipe has to come to rest past. */
internal const val FLING_AT = 0.5f

/** How small a label gets, as a share of its size, before it is cut. */
private const val LEAST_LABEL = 0.75f

/** The actions of one side take this part of the row at most. */
internal const val MOST_OF_ROW = 0.7f

/** The least width of an action, in touch sizes. */
private const val LEAST_TOUCHES = 1.5f
