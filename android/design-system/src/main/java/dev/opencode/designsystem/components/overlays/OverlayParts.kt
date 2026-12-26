package dev.opencode.designsystem.components.overlays

import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsetsController
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.theme.DSTheme

/**
 * A button in a Bottom Sheet or Dialog. [onClick] closes the overlay itself when it should close. Without an [emphasis] it is
 * `primary`, or `secondary` as the leading action.
 */
class DSOverlayAction(
    val label: String,
    val emphasis: DSButtonEmphasis? = null,
    val onClick: () -> Unit,
)

@Composable
internal fun OverlayActionButton(
    action: DSOverlayAction,
    modifier: Modifier = Modifier,
    size: DSButtonSize = DSButtonSize.regular,
    width: DSButtonWidth = DSButtonWidth.fill,
    usual: DSButtonEmphasis = DSButtonEmphasis.primary,
) {
    DSButton(action.label, action.onClick, modifier, emphasis = action.emphasis ?: usual, size = size, width = width)
}

/** The [leading] action at the start of a row and the [actions] at its end, or on lines of their own below. */
@Composable
internal fun SplitActions(
    leading: DSOverlayAction,
    actions: List<DSOverlayAction>,
    modifier: Modifier = Modifier,
    each: (DSOverlayAction) -> Modifier = { Modifier },
) {
    val compact = DSButtonSize.compact
    val hug = DSButtonWidth.hug
    DSSplitRow(
        start = { OverlayActionButton(leading, each(leading), compact, hug, usual = DSButtonEmphasis.secondary) },
        end = { actions.forEach { OverlayActionButton(it, each(it), compact, hug) } },
        modifier = modifier,
    )
}

internal class InlineOverlay(
    val sheetDragging: Boolean,
)

internal val LocalInlineOverlay = compositionLocalOf<InlineOverlay?> { null }

/**
 * Draws the overlays inside in their parent box, open and at rest, instead of over the window. [sheetDragging] holds a
 * Bottom Sheet as if pulled down. For galleries and captures, not for app code.
 */
@Composable
fun DSInlineOverlays(
    sheetDragging: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalInlineOverlay provides InlineOverlay(sheetDragging), content = content)
}

/** How far an overlay has come in: 0 gone, 1 there. The easing can overshoot, so the drawing clamps it where it must. */
internal class OverlayMotion(
    private val progress: State<Float>?,
) {
    val fraction: Float get() = progress?.value ?: 1f
    val opacity: Float get() = fraction.coerceIn(0f, 1f)
}

/**
 * The layer a modal overlay lies on: a window over the whole screen, kept until the way out has played. Back and
 * Escape call [onDismiss]; taps beside the panel are the content's business, see [Scrim].
 */
@Composable
internal fun OverlayWindow(
    open: Boolean,
    onDismiss: () -> Unit,
    duration: OverlaySpeed = OverlaySpeed.Standard,
    content: @Composable BoxScope.(OverlayMotion) -> Unit,
) {
    if (LocalInlineOverlay.current != null) {
        if (open) Box(Modifier.fillMaxSize()) { content(OverlayMotion(null)) }
        return
    }
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = open
    if (!shown.currentState && !shown.targetState) return

    val dark = DSTheme.isDark
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            window ?: return@SideEffect
            // The style draws the scrim and the way in, so the platform's own must not show.
            window.setDimAmount(0f)
            window.setWindowAnimations(0)
            window.setDarkSystemBarIcons(!dark)
        }
        val motion = DSTheme.motion
        val progress =
            rememberTransition(shown, label = "overlay").animateFloat(
                transitionSpec = {
                    when (duration) {
                        OverlaySpeed.Quick -> motion.quickSpec()
                        OverlaySpeed.Standard -> motion.standardSpec()
                        OverlaySpeed.Slow -> motion.slowSpec()
                    }
                },
                label = "overlay",
            ) { if (it) 1f else 0f }
        Box(Modifier.fillMaxSize()) { content(remember(progress) { OverlayMotion(progress) }) }
    }
}

/** The window has bars of its own, so it says again which icons read on the app below. */
private fun Window.setDarkSystemBarIcons(on: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        insetsController?.setSystemBarsAppearance(if (on) bars else 0, bars)
    } else {
        @Suppress("DEPRECATION")
        val status = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        @Suppress("DEPRECATION")
        decorView.systemUiVisibility = with(decorView.systemUiVisibility) { if (on) this or status else this and status.inv() }
    }
}

internal enum class OverlaySpeed { Quick, Standard, Slow }

/** Covers the page behind a modal. A tap on it calls [onTap]. */
@Composable
internal fun BoxScope.Scrim(
    motion: OverlayMotion,
    onTap: () -> Unit,
) {
    val color = DSTheme.colors.scrim
    Box(Modifier.matchParentSize().outsideTap(onTap).drawBehind { drawRect(color, alpha = motion.opacity) })
}

/** Taps for a layer behind a panel. A screen reader uses the panel's dismiss action or Back instead. */
@Composable
internal fun Modifier.outsideTap(onTap: () -> Unit): Modifier {
    val tap by rememberUpdatedState(onTap)
    return pointerInput(Unit) { detectTapGestures { tap() } }
}
