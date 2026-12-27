package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import dev.opencode.designsystem.components.overlays.DSOverlaysBelow
import dev.opencode.designsystem.playground.PlaygroundLook
import dev.opencode.designsystem.playground.PlaygroundTopBar
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.delay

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
    if (bare) {
        ScreenPage(route, state, onBack)
        return
    }
    val bar = @Composable {
        // Clear of a camera at the side of a turned phone.
        val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
        Box(Modifier.background(DSTheme.colors.bg).windowInsetsPadding(sides)) {
            PlaygroundTopBar(title = null, look, ruled = true, onBack, onReset = state::reset)
        }
    }
    var barHeight by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(DSTheme.colors.bg)) {
        Box(Modifier.onSizeChanged { barHeight = it.height }) { bar() }
        Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
            DSOverlaysBelow(with(LocalDensity.current) { barHeight.toDp() }) { ScreenPage(route, state, onBack) }
        }
    }
    OverCover(state.covers.lastOrNull(), bar)
}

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
