package dev.opencode.designsystem.playground.screens

import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.opencode.designsystem.theme.DSTheme

/**
 * Shows [content] over an open overlay. An overlay is a window of its own, so this is one too. It fills the screen and
 * lets every touch through, and it never takes the focus.
 */
@Composable
internal fun OverWindow(content: @Composable () -> Unit) {
    val dark = DSTheme.isDark
    Dialog({}, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            window ?: return@SideEffect
            // The top window decides the colour of the status bar's icons.
            val bars = WindowCompat.getInsetsController(window, view)
            bars.isAppearanceLightStatusBars = !dark
            bars.isAppearanceLightNavigationBars = !dark
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            window.setDimAmount(0f)
            window.setWindowAnimations(0)
        }
        content()
    }
}
