package dev.opencode.designsystem.playground.screens

import android.graphics.Path
import android.graphics.Region
import android.os.Build
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.opencode.designsystem.playground.tool.BUBBLE
import dev.opencode.designsystem.playground.tool.BubbleState
import dev.opencode.designsystem.theme.DSTheme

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
    val isOpen = bubble.isOpen
    val dark = DSTheme.isDark
    Dialog(
        onDismissRequest = { bubble.open(false) },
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
            if (isOpen) window.clearFlags(unfocused) else window.addFlags(unfocused)
        }
        // The top window decides the colour of the system bars' icons, and the overlay below has chosen it.
        LaunchedEffect(window, dark) {
            repeat(FRAMES_TO_CHOOSE) { withFrameNanos {} }
            val below = WindowInspector.getGlobalWindowViews().lastOrNull { it !== window.decorView } ?: return@LaunchedEffect
            window.insetsController?.setSystemBarsAppearance(below.windowInsetsController?.systemBarsAppearance ?: 0, BARS)
        }
        LaunchedEffect(view) {
            // The view has a surface once it is drawn.
            while (view.rootSurfaceControl == null) withFrameNanos {}
            snapshotFlow { bubble.centre.takeIf { !bubble.isOpen } }.collect { centre ->
                view.rootSurfaceControl?.setTouchableRegion(centre?.let { with(density) { circle(it, BUBBLE.dp.toPx() / 2, 1.dp.toPx()) } })
            }
        }
        content()
    }
}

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
