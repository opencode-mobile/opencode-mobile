package dev.opencode.designsystem.playground.screens

import android.graphics.Path
import android.graphics.Region
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.annotation.RequiresApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.opencode.designsystem.playground.tool.BUBBLE
import dev.opencode.designsystem.playground.tool.BubbleState
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.awaitCancellation

/**
 * Draws the [bubble] over an open overlay, which is a window of its own, so this is one too. It takes the touches in the circle and
 * leaves the others, the focus and Back to the overlay, until its panel is open.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
internal fun BubbleWindow(
    bubble: BubbleState,
    content: @Composable () -> Unit,
) {
    val takesKeys = bubble.isOpen || bubble.hasKeys
    val dark = DSTheme.isDark
    Dialog(
        onDismissRequest = { if (bubble.isOpen) bubble.open(false) else bubble.hasKeys = false },
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val density = LocalDensity.current
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@Dialog
        SideEffect {
            window.setDimAmount(0f)
            window.setWindowAnimations(0)
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
            val unfocused = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            if (takesKeys) window.clearFlags(unfocused) else window.addFlags(unfocused)
        }
        // The top window decides the colour of the system bars' icons, and the overlay below has chosen it.
        LaunchedEffect(window, dark) {
            repeat(FRAMES_TO_CHOOSE) { withFrameNanos {} }
            val below = viewBelow(window.decorView) ?: return@LaunchedEffect
            window.insetsController?.setSystemBarsAppearance(below.windowInsetsController?.systemBarsAppearance ?: 0, BARS)
        }
        LaunchedEffect(view) {
            // The view has a surface once it is drawn.
            while (view.rootSurfaceControl == null) withFrameNanos {}
            snapshotFlow { bubble.centre.takeIf { !bubble.isOpen } }.collect { centre ->
                view.rootSurfaceControl?.setTouchableRegion(centre?.let { with(density) { circle(it, BUBBLE.dp.toPx() / 2, 1.dp.toPx()) } })
            }
        }
        KeysFrom(bubble, window.decorView, content)
    }
}

/** What lies right under the window of [mine]. */
@RequiresApi(Build.VERSION_CODES.Q)
private fun viewBelow(mine: View): ViewGroup? =
    WindowInspector.getGlobalWindowViews().lastOrNull { it !== mine && it.isAttachedToWindow } as? ViewGroup

/**
 * Lets a keyboard reach the [bubble] in the window of [mine] from the overlay under it, after its last part and before its first, and go
 * back the same way. The overlay gets one more place for the focus, which hands it on.
 */
@Composable
internal fun KeysFrom(
    bubble: BubbleState,
    mine: View,
    content: @Composable () -> Unit,
) {
    val byKeys = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val focus = LocalFocusManager.current
    var stop by remember { mutableStateOf<View?>(null) }

    fun leave(direction: Int) {
        bubble.hasKeys = false
        focus.clearFocus()
        stop?.let { it.focusSearch(direction)?.requestFocus(direction) }
    }
    LaunchedEffect(mine) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@LaunchedEffect
        repeat(FRAMES_TO_CHOOSE) { withFrameNanos {} }
        val below = viewBelow(mine) ?: return@LaunchedEffect
        val place = View(below.context)
        place.isFocusable = true
        place.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        place.setOnFocusChangeListener { _, has -> if (has) bubble.hasKeys = true }
        below.addView(place, ViewGroup.LayoutParams(1, 1))
        stop = place
        try {
            awaitCancellation()
        } finally {
            below.removeView(place)
            bubble.hasKeys = false
        }
    }
    LaunchedEffect(bubble.hasKeys) {
        if (!bubble.hasKeys) return@LaunchedEffect
        while (!mine.hasWindowFocus()) withFrameNanos {}
        bubble.button.requestFocus()
    }
    // A finger on the overlay means its window again, for what is typed next.
    LaunchedEffect(byKeys) { if (!byKeys) bubble.hasKeys = false }
    Box(
        Modifier.onlyWithKeys(bubble).onPreviewKeyEvent {
            val goesOn = !bubble.isOpen && bubble.hasKeys
            val isTab = it.key == Key.Tab && it.type == KeyEventType.KeyDown
            // When the key is let go: the overlay would hear that otherwise, and close.
            val isEscape = it.key == Key.Escape && it.type == KeyEventType.KeyUp
            if (goesOn && (isTab || isEscape)) leave(if (it.isShiftPressed) View.FOCUS_BACKWARD else View.FOCUS_FORWARD)
            goesOn && (it.key == Key.Tab || it.key == Key.Escape)
        },
    ) { content() }
}

/** Keeps the focus out while the overlay has the keyboard. A view that gives it up gets it back from the system otherwise. */
private fun Modifier.onlyWithKeys(bubble: BubbleState): Modifier =
    focusProperties { onEnter = { if (!bubble.isOpen && !bubble.hasKeys) cancelFocusChange() } }.focusGroup()

/** A round region with its middle at [centre], which is in units of [unit] pixels. */
private fun circle(
    centre: Offset,
    radius: Float,
    unit: Float,
): Region {
    val x = centre.x * unit
    val y = centre.y * unit
    val path = Path().apply { addCircle(x, y, radius, Path.Direction.CW) }
    val round = Region((x - radius).toInt(), (y - radius).toInt(), (x + radius).toInt() + 1, (y + radius).toInt() + 1)
    return Region().apply { setPath(path, round) }
}

@RequiresApi(Build.VERSION_CODES.R)
private const val BARS =
    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS

private const val FRAMES_TO_CHOOSE = 3
