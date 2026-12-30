package dev.opencode.designsystem.playground.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.overlays.DSOverlaysWithin
import dev.opencode.designsystem.playground.BubbleControls
import dev.opencode.designsystem.playground.PlaygroundLook
import dev.opencode.designsystem.playground.tool.BubblePlace
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.ToolBubble
import dev.opencode.designsystem.playground.tool.escapeCloses
import dev.opencode.designsystem.playground.tool.rememberBubble
import dev.opencode.designsystem.playground.tool.roomOf
import dev.opencode.designsystem.playground.tool.startsAt
import dev.opencode.designsystem.playground.tool.toolEdge
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * A sample screen over the whole window, so its bars meet the real system bars. The playground's controls are in a bubble over it, which
 * starts at [place], and [bare] there are none. [route] is the screen's id, and the overlay to open after a colon.
 */
@Composable
internal fun SamplePage(
    route: String,
    look: PlaygroundLook,
    bare: Boolean,
    place: BubblePlace,
    onPlace: (BubblePlace) -> Unit,
    onBack: () -> Unit,
) {
    val state = remember { SampleState() }
    val screen = look.screens.screen(route.substringBefore(':'))
    val page = @Composable { PhoneOrWindow(screen?.wide == true) { ScreenPage(route, state, onBack) } }
    if (bare) {
        page()
        return
    }
    val bubble = rememberBubble(place, onPlace)
    val system = WindowInsets.safeDrawing
    val controls: @Composable ColumnScope.() -> Unit = { BubbleControls(screen?.title ?: route, look, onBack, state::reset) }
    val over = windowOver(state)
    Box(Modifier.fillMaxSize().escapeCloses(bubble).then(if (over == null) Modifier.startsAt(bubble) else Modifier)) {
        // First, for the focus. It lies on top all the same.
        if (over == null) ToolBubble(bubble, system, Modifier.zIndex(1f), controls)
        Box(Modifier.fillMaxSize().behindPanel(bubble.isOpen)) { WithoutCursor(bubble.isOpen, page) }
    }
    // After the screen's own, so that it hears Back first.
    BackHandler(bubble.isOpen) { bubble.open(false) }
    if (over == null) return
    key(over) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !smallBubbleWindow) {
            BubbleWindow(bubble) { ToolBubble(bubble, system.union(WindowInsets.safeDrawing), Modifier.escapeCloses(bubble), controls) }
        } else {
            val window = LocalWindowInfo.current.containerSize
            val room = LocalDensity.current.roomOf(window.width, window.height, system, LocalLayoutDirection.current)
            SmallBubbleWindow(bubble, room) { ToolBubble(bubble, system, Modifier.escapeCloses(bubble), controls) }
        }
    }
}

/** Uses the window for the versions before Android 13 on a later one, for a test. */
@VisibleForTesting
internal var smallBubbleWindow = false

/**
 * Tells a page that its window has no focus while the panel [isOpen], since the handle of a text field's cursor is a window that lies
 * over the panel. The field hides its cursor for that time and keeps the focus and its text.
 */
@Composable
private fun WithoutCursor(
    isOpen: Boolean,
    page: @Composable () -> Unit,
) {
    val window = LocalWindowInfo.current
    val opens by rememberUpdatedState(isOpen)
    val info =
        remember(window) {
            object : WindowInfo by window {
                override val isWindowFocused: Boolean get() = window.isWindowFocused && !opens
            }
        }
    CompositionLocalProvider(LocalWindowInfo provides info, content = page)
}

/** While the panel of the bubble is open, neither the focus nor a screen reader goes to the screen. */
private fun Modifier.behindPanel(isOpen: Boolean): Modifier =
    if (isOpen) {
        clearAndSetSemantics {}.focusProperties { onEnter = { cancelFocusChange() } }.focusGroup()
    } else {
        semantics { isTraversalGroup = true }
    }

/**
 * A screen without a wide form stands in the middle of a wide window as large as a phone, with what opens over it. Everything else
 * fills the window.
 */
@Composable
private fun PhoneOrWindow(
    wide: Boolean,
    screen: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    var place by remember { mutableStateOf(DpRect(0.dp, 0.dp, 0.dp, 0.dp)) }
    // What is under the phone, in pixels, which the keyboard covers before it reaches the screen.
    var below by remember { mutableIntStateOf(0) }
    val system = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    BoxWithConstraints(Modifier.fillMaxSize().background(Tool.colors.page)) {
        val phone = !wide && maxWidth >= COLUMN_FROM
        val size =
            Modifier
                .padding(vertical = 12.dp)
                .fillMaxSize()
                .wrapContentSize(Alignment.Center)
                .width(PHONE_WIDTH)
                .heightIn(max = PHONE_HEIGHT)
                .fillMaxHeight()
                .onGloballyPositioned {
                    place = it.boundsInWindow().toDpRect(density)
                    below = (it.findRootCoordinates().size.height - it.boundsInRoot().bottom).roundToInt().coerceAtLeast(0)
                }
        // The same parts either way, so a window that changes keeps what a person did. The insets have a part that stays too: a
        // screen does not hear of one that comes later, and keeps the room it had for the status bar.
        Box(
            Modifier
                // The keyboard lies over the phone, as over a real one, and does not make it shorter.
                .windowInsetsPadding(if (phone) system else WindowInsets(0))
                .then(if (phone) size else Modifier.fillMaxSize())
                .consumeWindowInsets(WindowInsets(bottom = if (phone) below else 0))
                .then(if (phone) Modifier.clipToBounds().toolEdge(RectangleShape) else Modifier),
        ) {
            DSOverlaysWithin(if (phone) place else DpRect(0.dp, 0.dp, Dp.Infinity, Dp.Infinity), content = screen)
        }
    }
}

internal fun Rect.toDpRect(density: Density): DpRect = with(density) { DpRect(left.toDp(), top.toDp(), right.toDp(), bottom.toDp()) }

private val COLUMN_FROM = 600.dp
private val PHONE_WIDTH = 402.dp
private val PHONE_HEIGHT = 874.dp

/** Which window the bubble has for itself, to lie over an open overlay. Null while none is open. */
@Composable
private fun windowOver(state: SampleState): Int? {
    val leaving = DSTheme.motion.slow.toLong()
    val cover = state.covers.lastOrNull()
    var isOver by remember { mutableStateOf(false) }
    var window by remember { mutableIntStateOf(0) }
    // A window shows over those opened before it, so another overlay needs a new one. So does another style, which can
    // build the overlay's anchor from other parts and with it open the overlay again.
    LaunchedEffect(cover, DSTheme.style.id, state.round) {
        // The overlay still dims the window below on its way out.
        if (cover == null) delay(leaving) else repeat(FRAMES_TO_OPEN) { withFrameNanos {} }
        isOver = cover != null
        window++
    }
    return window.takeIf { isOver }
}

/** An overlay that opens again has its window by then. */
private const val FRAMES_TO_OPEN = 3
