package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

/**
 * Loads the page again when its [content] is pulled down from the top. Put it round everything in the page that [scroll] moves.
 * [onRefresh] starts the work, and the caller keeps [refreshing] true until it is done and then says what came of it.
 *
 * Without the gesture there is a button called [refreshLabel] before the content. A screen reader always finds it, and it is drawn
 * while the keyboard is on it. [refreshingLabel] is announced when the work starts.
 */
@Composable
fun DSPullToRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    refreshLabel: String,
    refreshingLabel: String,
    scroll: ScrollState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val held = LocalHeldPull.current
    val pull = remember { Animatable(held ?: if (refreshing) PULL else 0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val speed = DSTheme.motion.standardSpec<Float>()
    val busy by rememberUpdatedState(refreshing)
    val start by rememberUpdatedState(onRefresh)
    LaunchedEffect(refreshing) { if (held == null) pull.animateTo(if (refreshing) PULL else 0f, speed) }
    val pulls =
        Modifier.pointerInput(scroll) {
            awaitPull(
                ready = { !busy && scroll.value == 0 },
                move = {
                    val now = pullFor(it)
                    if (now >= PULL && pull.value < PULL) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    scope.launch { pull.snapTo(now) }
                },
                letGo = { gone ->
                    if (gone != null && pullFor(gone) >= PULL) start() else scope.launch { pull.animateTo(0f, speed) }
                },
            )
        }
    val over = DSTheme.component("pullToRefresh").option("placement") == "over"
    val row = DSTheme.size.row
    Box(modifier.fillMaxWidth().then(pulls).semantics { isTraversalGroup = true }) {
        RefreshButton(refreshLabel) { if (!refreshing) onRefresh() }
        Indicator({ pull.value }, refreshing, refreshingLabel, over, row)
        Box(
            Modifier.fillMaxWidth().layout { measurable, constraints ->
                val room = if (over) 0 else (pull.value / PULL * row.toPx()).toInt()
                val body = measurable.measure(constraints)
                layout(body.width, body.height + room) { body.place(0, room) }
            },
        ) { content() }
    }
}

/** Follows one finger that pulls the page down from its top, in units. The page keeps every other movement. */
private suspend fun PointerInputScope.awaitPull(
    ready: () -> Boolean,
    move: (Float) -> Unit,
    letGo: (Float?) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    if (!ready()) return@awaitEachGesture
    val slop = viewConfiguration.touchSlop
    var pulls = false
    var gone = 0f
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id }
        if (change == null || event.changes.size > 1) {
            if (pulls) letGo(null)
            return@awaitEachGesture
        }
        if (!change.pressed) {
            if (pulls) {
                change.consume()
                letGo(gone)
            }
            return@awaitEachGesture
        }
        val by = change.position - down.position
        if (!pulls) {
            if (change.isConsumed) return@awaitEachGesture
            if (by.getDistance() > slop) {
                if (by.y <= abs(by.x) || !ready()) return@awaitEachGesture
                pulls = true
            } else {
                // Something else, such as a swiped row, may take the finger.
                val later = awaitPointerEvent(PointerEventPass.Final)
                if (later.changes.any { it.isConsumed }) return@awaitEachGesture
                continue
            }
        }
        gone = ((by.y - slop) / density).coerceAtLeast(0f)
        change.consume()
        move(gone)
    }
}

/** How far the page comes after a finger that went [gone] units: less and less, and never more than [FAR]. */
internal fun pullFor(gone: Float): Float = FAR * (1 - exp(-gone.coerceAtLeast(0f) / FAR))

/** What shows how far the pull is: in the gap over the page, or [over] it on a disc. */
@Composable
private fun BoxScope.Indicator(
    pull: () -> Float,
    refreshing: Boolean,
    refreshingLabel: String,
    over: Boolean,
    row: Dp,
) {
    val style = DSTheme.component("pullToRefresh")
    val shown by remember(pull) { derivedStateOf { pull() > 0f } }
    if (!shown && !refreshing) return
    val armed by remember(pull) { derivedStateOf { pull() >= PULL } }
    val part = { (pull() / PULL).coerceIn(0f, 1f) }
    val words =
        Modifier.clearAndSetSemantics {
            if (refreshing) {
                contentDescription = refreshingLabel
                liveRegion = LiveRegionMode.Polite
            }
        }
    val side = DSTheme.size.controlMd
    if (over) {
        DSContainer(
            fill = dsFill("raised"),
            shape = dsShape(DSTheme.shape.full),
            modifier =
                words
                    .align(Alignment.TopCenter)
                    .zIndex(1f)
                    .graphicsLayer {
                        alpha = part()
                        // The disc takes no height, and a layer that is faded as a whole is cut to its bounds.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        translationY = part() * row.toPx() - side.toPx()
                    }.floating(side),
            elevation = style.elevation("elevation"),
            contentAlignment = Alignment.Center,
        ) { Mark(part, armed, refreshing, LocalDSContentColor.current) }
    } else {
        Box(
            words
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .clipToBounds()
                .layout { measurable, constraints ->
                    val height = (pull() / PULL * row.toPx()).toInt()
                    val mark = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                    layout(mark.width, height) { mark.place(IntOffset(0, (height - mark.height) / 2)) }
                }.graphicsLayer { alpha = part() },
            Alignment.Center,
        ) { Box(Modifier.size(side), Alignment.Center) { Mark(part, armed, refreshing, DSTheme.colors.textMuted) } }
    }
}

/** A square of [side] that takes no room from the page under it. */
private fun Modifier.floating(side: Dp): Modifier =
    layout { measurable, _ ->
        val length = side.roundToPx()
        val disc = measurable.measure(Constraints.fixed(length, length))
        layout(length, 0) { disc.place(0, 0) }
    }

@Composable
private fun Mark(
    part: () -> Float,
    armed: Boolean,
    refreshing: Boolean,
    usual: Color,
) {
    val style = DSTheme.component("pullToRefresh")
    val color = if (style.option("color") == "accent") DSTheme.colors.accentText else usual
    CompositionLocalProvider(LocalDSContentColor provides color) {
        if (style.option("indicator") == "arrow" && !refreshing) {
            val turn by animateFloatAsState(if (armed) HALF_TURN else 0f, DSTheme.motion.standardSpec(), label = "arrow")
            DSGlyphMark(DSGlyph.chevronDown, DSTheme.size.iconMd, Modifier.graphicsLayer { rotationZ = turn })
        } else {
            CompositionLocalProvider(
                LocalDSStillSpinner provides !refreshing,
                LocalDSContentColor provides if (color == usual) DSTheme.colors.text else color,
            ) {
                DSSpinner(
                    Modifier.graphicsLayer {
                        val size = if (refreshing) 1f else SMALLEST + (1 - SMALLEST) * part()
                        scaleX = size
                        scaleY = size
                    },
                )
            }
        }
    }
}

/** The way to do it without pulling. It takes no room, and shows over the top of the page while the keyboard is on it. */
@Composable
private fun BoxScope.RefreshButton(
    label: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shown = focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    Box(
        Modifier
            .align(Alignment.TopCenter)
            // Under the page until then, so it takes no touches there.
            .zIndex(if (shown) 2f else -1f)
            .layout { measurable, constraints ->
                val button = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(button.width, 0) { button.place(0, 0) }
            }.onFocusChanged { focused = it.hasFocus }
            .drawWithContent { if (shown) drawContent() }
            .then(if (shown) Modifier else Modifier.clearAndSetSemantics {}),
    ) {
        // A style's secondary button can be see-through.
        val ground = Modifier.background(DSTheme.colors.bg, DSTheme.component("button").shape("radius"))
        DSButton(label, onClick, ground, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
        if (!shown) Box(Modifier.matchParentSize().pointerInput(Unit) {})
    }
    if (!shown) ReadButton(label, onClick)
}

/**
 * The button for a screen reader, which leaves out what lies under something else. So this is over the page, takes no touches and is
 * too low to cover anything there.
 */
@Composable
private fun BoxScope.ReadButton(
    label: String,
    onClick: () -> Unit,
) {
    val usual = LocalViewConfiguration.current
    val wide = DSTheme.size.touch
    val exact =
        remember(usual) {
            object : ViewConfiguration by usual {
                override val minimumTouchTargetSize = DpSize.Zero
            }
        }
    CompositionLocalProvider(LocalViewConfiguration provides exact) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .zIndex(2f)
                .layout { measurable, _ ->
                    val strip = measurable.measure(Constraints.fixed(wide.roundToPx(), STRIP.roundToPx()))
                    layout(strip.width, 0) { strip.place(0, 0) }
                }.semantics(mergeDescendants = true) {
                    role = Role.Button
                    traversalIndex = -1f
                    contentDescription = label
                    onClick {
                        onClick()
                        true
                    }
                },
        )
    }
}

internal val LocalHeldPull = compositionLocalOf<Float?> { null }

/** Holds the pages inside as if pulled down by [units], where 72 is far enough. For galleries and captures, not for app code. */
@Composable
fun DSHeldPull(
    units: Float,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalHeldPull provides units, content = content)

/** How far a pull has to go to start the work, and how far it can go, in units. */
private const val PULL = 72f
private const val FAR = 120f

/** The size of the Spinner at the start of a pull. */
private const val SMALLEST = 0.4f
private const val HALF_TURN = 180f

/** The least height a screen reader takes for something visible, and a little more. */
private val STRIP = 8.dp
