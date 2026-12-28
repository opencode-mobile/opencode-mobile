package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.overlays.DSOverlaysWithin
import dev.opencode.designsystem.playground.PlaygroundArea
import dev.opencode.designsystem.playground.PlaygroundLook
import dev.opencode.designsystem.playground.PlaygroundTopBar
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.toolEdge
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * A sample screen under the playground's own controls. [bare], it is the whole window, so its bars meet the real system
 * bars. [route] is the screen's id, and the overlay to open after a colon.
 */
@Composable
internal fun SamplePage(
    route: String,
    look: PlaygroundLook,
    bare: Boolean,
    onBack: () -> Unit,
) {
    val state = remember { SampleState() }
    val wide = look.screens.screen(route.substringBefore(':'))?.wide == true
    if (bare) {
        PhoneOrWindow(wide, top = 0.dp) { ScreenPage(route, state, onBack) }
        return
    }
    val bar = @Composable {
        // Clear of a camera at the side of a turned phone.
        val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
        Box(Modifier.background(Tool.colors.page).windowInsetsPadding(sides)) {
            PlaygroundTopBar(title = null, look, onBack, backTo = PlaygroundArea.Screens.title, onReset = state::reset)
        }
    }
    var barHeight by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(Tool.colors.page)) {
        Box(Modifier.onSizeChanged { barHeight = it.height }) { bar() }
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
            PhoneOrWindow(wide, with(LocalDensity.current) { barHeight.toDp() }) { ScreenPage(route, state, onBack) }
        }
    }
    OverCover(state.covers.lastOrNull(), bar)
}

/**
 * A screen without a wide form stands in the middle of a wide window as large as a phone, with what opens over it. Everything else
 * fills the window, [top] below its edge.
 */
@Composable
private fun PhoneOrWindow(
    wide: Boolean,
    top: Dp,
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
            DSOverlaysWithin(if (phone) place else DpRect(0.dp, top, Dp.Infinity, Dp.Infinity), content = screen)
        }
    }
}

internal fun Rect.toDpRect(density: Density): DpRect = with(density) { DpRect(left.toDp(), top.toDp(), right.toDp(), bottom.toDp()) }

private val COLUMN_FROM = 600.dp
private val PHONE_WIDTH = 402.dp
private val PHONE_HEIGHT = 874.dp

/** Shows the playground's [bar] over an overlay too, so the style can change while one is open. */
@Composable
private fun OverCover(
    cover: Any?,
    bar: @Composable () -> Unit,
) {
    val leaving = DSTheme.motion.slow.toLong()
    var over by remember { mutableStateOf(false) }
    var window by remember { mutableIntStateOf(0) }
    // A window shows over those opened before it, so another overlay needs a new one. So does another style, which can
    // build the overlay's anchor from other parts and with it open the overlay again.
    LaunchedEffect(cover, DSTheme.style.id) {
        // The overlay still dims the window below on its way out.
        if (cover == null) delay(leaving) else repeat(FRAMES_TO_OPEN) { withFrameNanos {} }
        over = cover != null
        window++
    }
    if (over) key(window) { OverWindow(OverWindowKind.TopBar) { bar() } }
}

/** An overlay that opens again has its window by then. */
private const val FRAMES_TO_OPEN = 3
