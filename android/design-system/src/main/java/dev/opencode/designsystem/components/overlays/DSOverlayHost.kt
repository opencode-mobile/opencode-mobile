package dev.opencode.designsystem.components.overlays

import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.TraversableNode.Companion.TraverseDescendantsAction
import androidx.compose.ui.node.traverseDescendants
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalView
import dev.opencode.designsystem.draw.FocusShapeKey
import dev.opencode.designsystem.draw.FocusShapeNode

/**
 * What an app that keeps count of its focus says to the overlays in its window. Without it they look for the library's own controls,
 * and leave alone what has the focus and is none.
 */
interface DSOverlayFocus {
    /** How to give the focus back to the control that a keyboard has put it on, or null when there is none. */
    fun opener(): (() -> Unit)?

    /** Takes the focus from the page without the system giving it to another control. Says whether it could. */
    fun letGo(): Boolean
}

/**
 * The place for overlays that lie in the window of the page, over its other views, and not in one of their own: a text field of the page
 * can then keep the focus, and the keyboard stays. See [DSOverlaysInWindow].
 */
@Stable
class DSOverlayHost internal constructor(
    private val view: View,
) {
    private val holders = mutableListOf<HoldsOpenersNode>()
    private var count by mutableIntStateOf(0)
    private val park = FocusRequester()

    /** Only while it is asked, so that Tab does not stop at the page as a whole. */
    private var parks by mutableStateOf(false)
    private var isParked = false
    private var hasPage = false
    internal var focus by mutableStateOf<DSOverlayFocus?>(null)
    internal var around by mutableStateOf<@Composable (@Composable () -> Unit) -> Unit>({ it() })

    /** Whether an overlay lies over the page, from its opening until it has gone. */
    val covers: Boolean get() = count > 0

    /** The outermost view of the window, or null where there is no window, as in a preview. */
    internal val root: ViewGroup? get() = (view.rootView as? ViewGroup)?.takeIf { it !== view && view.isAttachedToWindow }

    internal fun comes() {
        count++
    }

    internal fun goes() {
        count--
    }

    internal fun add(holder: HoldsOpenersNode) {
        holders += holder
    }

    internal fun remove(holder: HoldsOpenersNode) {
        holders -= holder
    }

    internal fun opener(): (() -> Unit)? {
        focus?.let { return it.opener() }
        if (view.isInTouchMode) return null
        val control = holders.firstNotNullOfOrNull { it.focused() } ?: return null
        return { control.focus() }
    }

    internal fun letGo(): Boolean {
        focus?.let { return it.letGo() }
        if (!hasPage) return false
        parks = true
        return park.requestFocus()
    }

    /** Goes round the page. Escape that nothing in it wants closes the newest overlay, when that has left the focus on the page. */
    internal fun page(): Modifier {
        hasPage = true
        return Modifier
            .onKeyEvent { event ->
                val stack = root?.let(::overlayStackOrNull)
                val closes = event.key == Key.Escape && stack?.newestOpen != null
                if (closes && event.type == KeyEventType.KeyUp) stack?.dismissNewest()
                closes
            }.then(HoldsOpenersElement(this))
            .focusRequester(park)
            .onFocusChanged {
                if (isParked && !it.isFocused) parks = false
                isParked = it.isFocused
            }
            .focusProperties { canFocus = parks }
            .focusTarget()
    }
}

/** Where overlays of this page lie when they are not to have a window of their own. */
val LocalDSOverlayHost = staticCompositionLocalOf<DSOverlayHost?> { null }

/**
 * Lets the Bottom Sheets in [content] lie in the window of the page instead of one of their own. Goes once round everything in an
 * activity. There is one stack for the window: the newest overlay is on top, a screen reader finds only that one, and Back and Escape
 * go to it.
 *
 * [focus] is for an app that keeps count of its focus. An overlay is a view of its own, where the system's clipboard and link handler
 * are the platform's again: [around] puts the app's own round its content.
 */
@Composable
fun DSOverlaysInWindow(
    focus: DSOverlayFocus? = null,
    around: @Composable (@Composable () -> Unit) -> Unit = { it() },
    content: @Composable () -> Unit,
) {
    val host = rememberDSOverlayHost(focus, around)
    CompositionLocalProvider(LocalDSOverlayHost provides host) {
        Box(remember(host) { host.page() }.fillMaxSize(), propagateMinConstraints = true) { content() }
    }
}

/**
 * A host without a page round it, for a component that brings its own: provide it as [LocalDSOverlayHost] round the Bottom Sheet. All
 * hosts of a window share its one stack. [DSOverlayHost.covers] then speaks of what lies in this host only. Without a page and without
 * [focus], Escape is not heard on the page and the focus is taken from it by a plain clear.
 */
@Composable
fun rememberDSOverlayHost(
    focus: DSOverlayFocus? = null,
    around: @Composable (@Composable () -> Unit) -> Unit = { it() },
): DSOverlayHost {
    val view = LocalView.current
    // The height is followed from the first reading on. Read first by an overlay as it opens, it would be 0 with the keyboard up.
    WindowInsets.ime
    // An overlay that is open from the start needs both at once.
    val host =
        remember(view) {
            DSOverlayHost(view).also {
                it.focus = focus
                it.around = around
            }
        }
    SideEffect {
        host.focus = focus
        host.around = around
    }
    return host
}

private data object HoldsOpenersKey

/** Marks what can hold a control that opens an overlay: the page, and each overlay. */
internal data class HoldsOpenersElement(
    val host: DSOverlayHost,
) : ModifierNodeElement<HoldsOpenersNode>() {
    override fun create() = HoldsOpenersNode(host)

    override fun update(node: HoldsOpenersNode) = node.moveTo(host)

    override fun InspectorInfo.inspectableProperties() {
        name = "holdsOpeners"
    }
}

internal class HoldsOpenersNode(
    private var host: DSOverlayHost,
) : Modifier.Node(),
    TraversableNode {
    override val traverseKey: Any = HoldsOpenersKey

    override fun onAttach() = host.add(this)

    override fun onDetach() = host.remove(this)

    fun moveTo(host: DSOverlayHost) {
        if (host === this.host) return
        this.host.remove(this)
        this.host = host
        host.add(this)
    }

    /** The innermost control that has the focus. */
    fun focused(): FocusShapeNode? {
        var found: FocusShapeNode? = null
        traverseDescendants(FocusShapeKey) { node ->
            if (node is FocusShapeNode && node.canTake && node.hasFocus) found = node
            TraverseDescendantsAction.ContinueTraversal
        }
        return found
    }
}
