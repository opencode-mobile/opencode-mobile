package dev.opencode.designsystem.components.layout

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsetsController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import dev.opencode.designsystem.theme.DSTheme

/** Gives the status bar icons that read on [behind] instead of the app's own. Null, or leaving, brings the app's back. */
@Composable
internal fun StatusBarIcons(behind: Color?) {
    val view = LocalView.current
    // The app chooses its icons again for a new mode, so this does too.
    val page = DSTheme.colors.bg
    DisposableEffect(view, behind, page) {
        val window = view.window()
        if (window == null || behind == null) return@DisposableEffect onDispose {}
        val before = window.darkStatusIcons
        window.darkStatusIcons = darkReadsOn(behind)
        onDispose { window.darkStatusIcons = before }
    }
}

/** Whether black has more contrast with [color] than white has, by WCAG's formula. */
internal fun darkReadsOn(color: Color): Boolean {
    val light = color.luminance() + 0.05f
    return light / 0.05f >= 1.05f / light
}

private fun View.window(): Window? = (parent as? DialogWindowProvider)?.window ?: context.activity()?.window

private tailrec fun Context.activity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

private var Window.darkStatusIcons: Boolean
    get() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val shown = insetsController?.systemBarsAppearance ?: 0
            shown and WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS != 0
        } else {
            @Suppress("DEPRECATION")
            decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR != 0
        }
    set(on) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val status = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            insetsController?.setSystemBarsAppearance(if (on) status else 0, status)
        } else {
            @Suppress("DEPRECATION")
            val status = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            @Suppress("DEPRECATION")
            decorView.systemUiVisibility = with(decorView.systemUiVisibility) { if (on) this or status else this and status.inv() }
        }
    }
