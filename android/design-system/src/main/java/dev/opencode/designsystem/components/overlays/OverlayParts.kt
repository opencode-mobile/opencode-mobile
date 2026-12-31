package dev.opencode.designsystem.components.overlays

import android.graphics.Region
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.LocalDSBarSpot
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.LocalDSRowFields
import dev.opencode.designsystem.draw.DSGlassPlace
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.LocalDSOverPage
import dev.opencode.designsystem.draw.ScrollStop
import dev.opencode.designsystem.draw.passesFocusOn
import dev.opencode.designsystem.draw.settle
import dev.opencode.designsystem.spec.DSMotion
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.KeepTextSize
import dev.opencode.designsystem.theme.LocalDSStrongTitles
import kotlinx.coroutines.flow.first

/**
 * A button in a Bottom Sheet or Dialog. [onClick] closes the overlay itself when it should close; one that does not leaves it open, which
 * is the catalogue's `closes: false`. Without an [emphasis] it is `primary`, or `secondary` as the leading action. What the one that
 * [cancels] does, a screen reader's own way out of a Dialog does too.
 */
class DSOverlayAction(
    val label: String,
    val emphasis: DSButtonEmphasis? = null,
    val enabled: Boolean = true,
    val cancels: Boolean = false,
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
    DSButton(
        label = action.label,
        onClick = action.onClick,
        modifier = modifier,
        emphasis = action.emphasis ?: usual,
        size = size,
        width = width,
        enabled = action.enabled,
    )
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
    val dragging: Boolean,
    val viewerZoomed: Boolean,
)

internal val LocalInlineOverlay = compositionLocalOf<InlineOverlay?> { null }

/**
 * Draws the overlays inside in their parent box, open and at rest, instead of over the window. [dragging] holds a
 * Bottom Sheet or a Navigation Drawer as if pulled back, and [viewerZoomed] starts an Image Viewer zoomed in. Open rows of Swipe Actions stay open here
 * when the page scrolls. For galleries and captures, not for app code.
 */
@Composable
fun DSInlineOverlays(
    dragging: Boolean = false,
    viewerZoomed: Boolean = false,
    content: @Composable () -> Unit,
) {
    val inline = remember(dragging, viewerZoomed) { InlineOverlay(dragging, viewerZoomed) }
    CompositionLocalProvider(LocalInlineOverlay provides inline, content = content)
}

private val LocalOverlayArea = compositionLocalOf { WHOLE_WINDOW }

/** Whether something beside the area has overlays of its own that are open at the same time. */
private val LocalOverlayShares = compositionLocalOf { false }

private val WHOLE_WINDOW = DpRect(0.dp, 0.dp, Dp.Infinity, Dp.Infinity)

/**
 * Keeps the overlays inside in this [area] of the window, where a gallery has controls of its own beside them or shows a phone in a
 * wide window. A right or bottom edge of `Dp.Infinity` is the window's own. With [shares], a touch outside the area goes to the
 * overlay under it, which another area has open. Not for app code.
 */
@Composable
fun DSOverlaysWithin(
    area: DpRect,
    shares: Boolean = false,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalOverlayArea provides area, LocalOverlayShares provides shares, content = content)

/** How far an overlay has come in: 0 gone, 1 there. The easing can overshoot, so the drawing clamps it where it must. */
internal class OverlayMotion(
    private val progress: State<Float>?,
    private val scrim: State<Float>? = progress,
) {
    val fraction: Float get() = progress?.value ?: 1f
    val opacity: Float get() = fraction.coerceIn(0f, 1f)

    /** How far the scrim has come in, which can be faster than the panel. */
    val dimmed: Float get() = (scrim?.value ?: 1f).coerceIn(0f, 1f)
}

/** How an overlay and its scrim come and go, by the style's `moves`. */
internal class OverlayMoves(
    val enter: FiniteAnimationSpec<Float>,
    val leave: FiniteAnimationSpec<Float> = enter,
)

/**
 * The layer a modal overlay lies on: a window over the whole screen, kept until the way out has played. Back and
 * Escape call [onDismiss], unless [closesOnBack] says no; taps beside the panel are the content's business, see [Scrim].
 */
@Composable
internal fun OverlayWindow(
    open: Boolean,
    onDismiss: () -> Unit,
    duration: OverlaySpeed = OverlaySpeed.Standard,
    scrim: OverlaySpeed = duration,
    moves: OverlayMoves? = null,
    closesOnBack: Boolean = true,
    content: @Composable BoxScope.(OverlayMotion) -> Unit,
) {
    if (LocalInlineOverlay.current != null) {
        if (open) {
            Box(Modifier.fillMaxSize()) {
                OutsideAnyPart { content(OverlayMotion(null)) }
            }
        }
        return
    }
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = open
    if (!shown.currentState && !shown.targetState) return

    val dark = DSTheme.isDark
    // The window would keep the state inside it by itself, apart from the page it belongs to.
    val registry = LocalSaveableStateRegistry.current
    val density = LocalDensity.current
    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                dismissOnBackPress = closesOnBack,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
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
        if (LocalOverlayShares.current) TouchesOnlyIn(LocalOverlayArea.current, view, window)
        val motion = DSTheme.motion
        val transition = rememberTransition(shown, label = "overlay")
        val progress = transition.animateFloat({ moves.at(targetState) ?: duration.spec(motion) }, label = "overlay") { if (it) 1f else 0f }
        val dim = transition.animateFloat({ moves.at(targetState) ?: scrim.spec(motion) }, label = "scrim") { if (it) 1f else 0f }
        Box(Modifier.passesFocusOn().within(LocalOverlayArea.current).fillMaxSize()) {
            KeepTextSize(density) {
                // What opens from here lies over this window, not under it in that of the page.
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry, LocalDSOverlayHost provides null) {
                    OutsideAnyPart { content(remember(progress, dim) { OverlayMotion(progress, dim) }) }
                }
            }
        }
    }
}

internal fun OverlayMoves?.at(open: Boolean): FiniteAnimationSpec<Float>? = if (open) this?.enter else this?.leave

/** An overlay over a glass surface or a bar is not inside it, wherever the control that opens it stands. */
@Composable
internal fun OutsideAnyPart(content: @Composable () -> Unit) =
    CompositionLocalProvider(
        LocalDSGlassPlace provides DSGlassPlace.outside,
        LocalDSStrongTitles provides true,
        LocalDSBarSpot provides null,
        LocalDSRowFields provides null,
        LocalDSOverPage provides false,
        content = content,
    )

/** Lets touches outside the [area] through to the window below. Before Android 13 the topmost window takes them all. */
@Composable
private fun TouchesOnlyIn(
    area: DpRect,
    view: View,
    window: Window?,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || window == null) return
    val region =
        with(LocalDensity.current) { Region(area.left.roundToPx(), area.top.roundToPx(), area.right.roundToPx(), area.bottom.roundToPx()) }
    LaunchedEffect(view, window, region) {
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        // The view has a surface once it is drawn.
        while (view.rootSurfaceControl == null) withFrameNanos {}
        view.rootSurfaceControl?.setTouchableRegion(region)
    }
}

@Composable
private fun Modifier.within(area: DpRect): Modifier {
    if (area == WHOLE_WINDOW) return this
    val below = padding(top = area.top).consumeWindowInsets(WindowInsets(top = area.top))
    if (area.right == Dp.Infinity) return below
    // A phone in the middle of the window touches none of the system's bars. The keyboard covers what is under it first.
    val under = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height - area.bottom.roundToPx()).coerceAtLeast(0) }
    val system = WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets(bottom = under))
    return fillMaxSize()
        .absolutePadding(left = area.left, top = area.top)
        .wrapContentSize(AbsoluteAlignment.TopLeft)
        .size(area.width, area.height)
        .consumeWindowInsets(system)
        .clipToBounds()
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

internal enum class OverlaySpeed {
    Quick,
    Standard,
    Slow,
    ;

    fun spec(motion: DSMotion): TweenSpec<Float> =
        when (this) {
            Quick -> motion.quickSpec()
            Standard -> motion.standardSpec()
            Slow -> motion.slowSpec()
        }
}

/** Covers the page behind a modal. A tap on it calls [onTap]. */
@Composable
internal fun BoxScope.Scrim(
    motion: OverlayMotion,
    onTap: () -> Unit,
) = Scrim(motion, strength = null, onTap)

/** With a [strength] from 0 to 1 in place of the theme's. */
@Composable
internal fun BoxScope.Scrim(
    motion: OverlayMotion,
    strength: Float?,
    onTap: () -> Unit,
) {
    val own = DSTheme.colors.scrim
    val color = if (strength == null) own else own.copy(alpha = strength)
    Box(Modifier.matchParentSize().outsideTap(onTap).drawBehind { drawRect(color, alpha = motion.dimmed) })
}

/** Taps for a layer behind a panel. A screen reader uses the panel's dismiss action or Back instead. */
@Composable
internal fun Modifier.outsideTap(onTap: () -> Unit): Modifier {
    val tap by rememberUpdatedState(onTap)
    return pointerInput(Unit) { detectTapGestures { tap() } }
}

/** Any touch or wheel turn on a layer behind a panel: a tap, or the start of a scroll of the page, which it takes for itself. */
@Composable
internal fun Modifier.outsideTouch(onTouch: () -> Unit): Modifier {
    val touch by rememberUpdatedState(onTouch)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitPointerEvent()
            if (down.type == PointerEventType.Scroll) {
                touch()
                return@awaitEachGesture
            }
            val start = down.changes.firstOrNull { it.changedToDown() } ?: return@awaitEachGesture
            start.consume()
            do {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == start.id } ?: break
                val moved = (change.position - start.position).getDistance() > viewConfiguration.touchSlop
                change.consume()
            } while (change.pressed && !moved)
            touch()
        }
    }
}

/**
 * Puts keyboard focus on the first control inside [controls], or on the part that scrolls while its [stop] is on, so that the words
 * before that control are not passed over. Without any control it calls [onNone]. A touch leaves it alone.
 */
@Composable
internal fun FocusOnOpen(
    controls: FocusRequester,
    stop: ScrollStop? = null,
    onNone: suspend () -> Unit = {},
) {
    val input = LocalInputModeManager.current
    val window = LocalWindowInfo.current
    val inline = LocalInlineOverlay.current != null
    LaunchedEffect(Unit) {
        if (inline) return@LaunchedEffect
        // A new window says that there is a keyboard until it has the focus.
        snapshotFlow { window.isWindowFocused }.first { it }
        if (input.inputMode != InputMode.Keyboard) return@LaunchedEffect
        // How much there is to scroll is known once all is laid out.
        if (stop != null) settle()
        if (stop?.isOn == true && stop.focus.requestFocus()) {
            // The window may have given its first control the focus before, and scrolled to it.
            stop.scroll.scrollTo(0)
            return@LaunchedEffect
        }
        // A link in a text can take the focus only once the text is laid out.
        repeat(FRAMES_TO_LAY_OUT) {
            if (controls.requestFocus()) return@LaunchedEffect
            withFrameNanos {}
        }
        onNone()
    }
}

private const val FRAMES_TO_LAY_OUT = 3

/** The first field of a Modal's content, which takes the focus when it opens. */
@Stable
internal class EntryField {
    var first: FocusRequester? = null
        private set

    fun offer(field: FocusRequester) {
        if (first == null) first = field
    }
}

internal val LocalEntryField = staticCompositionLocalOf<EntryField?> { null }

/** Marks a text field that can be the first one of a Modal. */
@Composable
internal fun Modifier.entryField(): Modifier {
    LocalDSRowFields.current?.Note()
    val entry = LocalEntryField.current ?: return this
    val own = remember(entry) { FocusRequester().also(entry::offer) }
    return focusRequester(own)
}
