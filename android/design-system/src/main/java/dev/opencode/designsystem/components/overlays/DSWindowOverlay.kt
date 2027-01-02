package dev.opencode.designsystem.components.overlays

import android.content.Context
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.draw.passesFocusOn
import dev.opencode.designsystem.theme.KeepTextSize

/**
 * A layer without a look over everything in the window of the [LocalDSOverlayHost], there as long as this is composed. For what an app
 * draws itself and wants in the one stack with its Bottom Sheets. While it is not [open] it is on its way out, and Back and Escape go to
 * the one below. Without [onDismiss] it answers them itself.
 *
 * With [trapFocus] it takes the focus, puts the keyboard away and keeps the focus in. Without, a text field of the page keeps the focus
 * and its keyboard. Once it has gone, the focus is back on the control that opened it, unless another overlay has come meanwhile.
 * [paneTitle] is said when it opens, for content that says none. Where there is no host the content is drawn in its place.
 */
@Composable
fun DSWindowOverlay(
    open: Boolean = true,
    onDismiss: (() -> Unit)? = null,
    trapFocus: Boolean = true,
    paneTitle: String? = null,
    content: @Composable () -> Unit,
) {
    val host = LocalDSOverlayHost.current
    val root = remember(host) { host?.root }
    if (host == null || root == null) {
        Box(Modifier.fillMaxSize()) { content() }
        return
    }
    val layer = remember(host, root) { WindowLayer(host, root) }
    val context = LocalContext.current
    val parent = rememberCompositionContext()
    val shows = rememberLayerContent(layer, open, trapFocus, content)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    BackHandler(enabled = open && onDismiss != null) { layer.dismissNewest() }
    DisposableEffect(layer, parent) {
        layer.clearFocus = { focus.clearFocus(force = true) }
        layer.hideKeyboard = { keyboard?.hide() }
        layer.lay(context, parent, paneTitle, trapFocus, keyboardIsUp = ime.getBottom(density) > 0, shows)
        onDispose { layer.lift() }
    }
    SideEffect { layer.update(open, onDismiss, paneTitle) }
}

/** What the view of a [layer] shows: the [content] with what a view of its own would otherwise start afresh. */
@Composable
private fun rememberLayerContent(
    layer: WindowLayer,
    open: Boolean,
    trapFocus: Boolean,
    content: @Composable () -> Unit,
): @Composable () -> Unit {
    val isOpen by rememberUpdatedState(open)
    val traps by rememberUpdatedState(trapFocus)
    val inner by rememberUpdatedState(content)
    val density by rememberUpdatedState(LocalDensity.current)
    val direction by rememberUpdatedState(LocalLayoutDirection.current)
    val registry by rememberUpdatedState(LocalSaveableStateRegistry.current)
    return remember<@Composable () -> Unit>(layer) {
        {
            KeepTextSize(density) {
                CompositionLocalProvider(LocalLayoutDirection provides direction, LocalSaveableStateRegistry provides registry) {
                    layer.host.around { LayerFocus(layer, isOpen, traps) { inner() } }
                }
            }
        }
    }
}

/** The view of one overlay in the window, and what had the focus before. */
internal class WindowLayer(
    val host: DSOverlayHost,
    private val root: ViewGroup,
) {
    private var view: ComposeView? = null
    private var opener: (() -> Unit)? = null
    private var hasTrap = false

    /** Both of the page. */
    var clearFocus: () -> Unit = {}
    var hideKeyboard: () -> Unit = {}

    fun lay(
        context: Context,
        parent: CompositionContext,
        paneTitle: String?,
        trapFocus: Boolean,
        keyboardIsUp: Boolean,
        content: @Composable () -> Unit,
    ) {
        // Who types on the screen goes on in the field that has the focus.
        val leavesFocus = !trapFocus && (keyboardIsUp || takesText())
        if (trapFocus) takeFocusFromPage()
        hasTrap = trapFocus
        val view = layerView(context, parent, content)
        this.view = view
        setPaneTitle(paneTitle)
        val fill = ViewGroup.LayoutParams.MATCH_PARENT
        root.addView(view, ViewGroup.LayoutParams(fill, fill))
        dsOverlayStack(root).push(view, trapFocus)
        host.comes()
        if (!leavesFocus) view.requestFocus()
    }

    /**
     * Whether a field was tapped. For about 200 ms after that the system says nothing of the keyboard that is coming, neither a height nor
     * that it will be visible.
     */
    private fun takesText(): Boolean = root.isInTouchMode && root.findFocus()?.onCheckIsTextEditor() == true

    fun update(
        open: Boolean,
        onDismiss: (() -> Unit)?,
        paneTitle: String?,
    ) {
        view?.let { dsOverlayStack(root).update(it, open, onDismiss) }
        setPaneTitle(paneTitle)
    }

    /** For one that changes its mind while it is open. What had the focus gives it up as on opening. */
    fun setTrapFocus(on: Boolean) {
        if (on == hasTrap) return
        if (on) takeFocusFromPage()
        hasTrap = on
        view?.let { dsOverlayStack(root).setTrapFocus(it, on) }
    }

    /** Asks the overlay that Back and Escape are for, which can be another one than this. */
    fun dismissNewest() {
        overlayStackOrNull(root)?.dismissNewest()
    }

    fun lift() {
        val view = view ?: return
        this.view = null
        val stack = dsOverlayStack(root)
        val from = stack.openedFrom(view)
        stack.remove(view)
        dropDSOverlayStackIfEmpty(root)
        removeQuietly(view)
        host.goes()
        val back = opener ?: return
        opener = null
        // The focus can move once the view has gone, and by then another overlay may have come.
        root.post { if (overlayStackOrNull(root)?.newestOpen === from) back() }
    }

    private fun takeFocusFromPage() {
        if (opener == null) opener = host.opener()
        // With a keyboard a plain clear would let the system put the focus on the first control.
        if (opener == null || !host.letGo()) clearFocus()
        hideKeyboard()
    }

    /** Without this the system gives the focus to the first field that it finds below, which opens the keyboard. */
    private fun removeQuietly(view: View) {
        val before = root.descendantFocusability
        root.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        try {
            root.removeView(view)
        } finally {
            root.descendantFocusability = before
        }
    }

    private fun setPaneTitle(title: String?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val view = view ?: return
        if (view.accessibilityPaneTitle != title) view.accessibilityPaneTitle = title
    }
}

private fun layerView(
    context: Context,
    parent: CompositionContext,
    content: @Composable () -> Unit,
): ComposeView =
    ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setParentCompositionContext(parent)
        setContent(content)
        // Over what the page lifts. All layers are as high, so that the newest is on top.
        elevation = LAYER_ELEVATION
        // A search for the focus that leaves the content ends here, from where it goes in again.
        isFocusable = true
        isFocusableInTouchMode = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) defaultFocusHighlightEnabled = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        // The content makes its own room for the system's bars and the keyboard.
        setOnApplyWindowInsetsListener { _, insets -> insets }
    }

/** Holds the focus and the keys of one overlay. */
@Composable
private fun LayerFocus(
    layer: WindowLayer,
    open: Boolean,
    trapFocus: Boolean,
    content: @Composable () -> Unit,
) {
    val focus = LocalFocusManager.current
    val view = LocalView.current
    val whole = remember { FocusRequester() }
    val tabs = remember { LayerTabs() }
    LaunchedEffect(trapFocus, open) {
        layer.setTrapFocus(trapFocus)
        if (open && trapFocus) whole.requestFocus()
    }
    Box(
        Modifier
            .fillMaxSize()
            .semantics { dialog() }
            .onPreviewKeyEvent { event ->
                when (event.key) {
                    Key.Tab -> tabs.move(event, focus, view)
                    Key.Escape -> {
                        if (event.type == KeyEventType.KeyUp) layer.dismissNewest()
                        true
                    }
                    else -> false
                }
            }.then(HoldsOpenersElement(layer.host))
            .passesFocusOn()
            .onFocusChanged {
                tabs.isOnWhole = it.isFocused
                tabs.isInside = it.hasFocus
            }.focusRequester(whole)
            .focusTarget(),
    ) { content() }
}

/** Tab in an overlay: round its controls, without a stop at the overlay as a whole, which has the focus only when it opens. */
private class LayerTabs {
    var isOnWhole = false
    var isInside = false

    fun move(
        event: KeyEvent,
        focus: FocusManager,
        view: View,
    ): Boolean {
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        if (event.type != KeyEventType.KeyDown) return true
        val isBack = event.isShiftPressed
        val direction = if (isBack) FocusDirection.Previous else FocusDirection.Next
        focus.moveFocus(direction)
        // Past the last control the view has given the focus up, and takes it at the other end.
        if (!isInside) view.requestFocus(if (isBack) View.FOCUS_BACKWARD else View.FOCUS_FORWARD)
        if (isOnWhole) focus.moveFocus(direction)
        return true
    }
}

/** What [OverlayWindow] is, in the window of the page: kept until the way out has played. [paneTitle] is for content that says none. */
@Composable
internal fun LayerInWindow(
    open: Boolean,
    onDismiss: () -> Unit,
    trapFocus: Boolean,
    enter: FiniteAnimationSpec<Float>,
    leave: FiniteAnimationSpec<Float> = enter,
    paneTitle: String? = null,
    content: @Composable BoxScope.(OverlayMotion) -> Unit,
) {
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = open
    if (!shown.currentState && !shown.targetState) return
    DSWindowOverlay(open, onDismiss, trapFocus, paneTitle) {
        val progress =
            rememberTransition(shown, label = "overlay")
                .animateFloat({ if (targetState) enter else leave }, label = "overlay") { if (it) 1f else 0f }
        Box(Modifier.fillMaxSize()) {
            OutsideAnyPart { content(remember(progress) { OverlayMotion(progress) }) }
        }
    }
}

/** In pixels, as an app's own overlays on the same stack must have it. */
private const val LAYER_ELEVATION = 8f
