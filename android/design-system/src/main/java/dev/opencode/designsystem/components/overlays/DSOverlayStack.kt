package dev.opencode.designsystem.components.overlays

import android.view.View
import android.view.ViewGroup
import java.util.WeakHashMap

/** The children of a window, whose place for a screen reader and for the focus a [DSOverlayStack] changes. */
interface DSStackedWindow<V : Any> {
    /** From the lowest to the one on top. */
    fun children(): List<V>

    fun accessibility(child: V): Int

    fun setAccessibility(
        child: V,
        value: Int,
    )

    /** Null for a child that holds none itself. */
    fun focusability(child: V): Int?

    fun setFocusability(
        child: V,
        value: Int,
    )

    /** Hides a child with all that is in it from a screen reader. */
    val hiddenAccessibility: Int

    /** Keeps the focus out of all that is in a child. */
    val blockedFocusability: Int
}

/**
 * The overlays that lie in one window, in the order in which they came. The newest has the window: a screen reader finds nothing else,
 * also not an older overlay on its way out, and while the newest [traps][setTrapFocus] the focus it cannot go elsewhere. Back and Escape
 * go to the newest that is still open.
 *
 * There is one for all overlays of a window. What a child was before is noted once and put back when nothing needs the change any more,
 * so overlays can come and go in any order. If each noted it by itself, one that opens while another leaves would note "blocked" and
 * leave the page so. Only for the main thread.
 *
 * An app that lays overlays of its own in the window puts them on the same stack, from [dsOverlayStack]: [push] once the view is there,
 * [remove] before it leaves, then [dropDSOverlayStackIfEmpty].
 */
class DSOverlayStack<V : Any>(
    private val window: DSStackedWindow<V>,
) {
    private class Entry<V>(
        val overlay: V,
        val openedFrom: V?,
        var trapFocus: Boolean,
        var isOpen: Boolean = true,
        var onDismiss: (() -> Unit)? = null,
    )

    private val entries = mutableListOf<Entry<V>>()
    private val accessibilityBefore = LinkedHashMap<V, Int>()
    private val focusabilityBefore = LinkedHashMap<V, Int>()

    val isEmpty: Boolean get() = entries.isEmpty()

    /** The newest that is not on its way out, or null when the page has the window. */
    val newestOpen: V? get() = entries.lastOrNull { it.isOpen }?.overlay

    /** Lays [overlay], which the window holds by now, on top. */
    fun push(
        overlay: V,
        trapFocus: Boolean,
    ) {
        entries.removeAll { it.overlay === overlay }
        entries += Entry(overlay, newestOpen, trapFocus)
        apply(leaving = null)
    }

    fun setTrapFocus(
        overlay: V,
        trapFocus: Boolean,
    ) {
        val entry = entry(overlay) ?: return
        if (entry.trapFocus == trapFocus) return
        entry.trapFocus = trapFocus
        apply(leaving = null)
    }

    /** One that is no longer [open][isOpen] is on its way out. Without [onDismiss] it answers Back and Escape itself. */
    fun update(
        overlay: V,
        isOpen: Boolean,
        onDismiss: (() -> Unit)?,
    ) {
        val entry = entry(overlay) ?: return
        entry.isOpen = isOpen
        entry.onDismiss = onDismiss
    }

    /** Asks the newest that is open to close, and no other. Says whether there was one that takes the question. */
    fun dismissNewest(): Boolean {
        val dismiss = entries.lastOrNull { it.isOpen }?.onDismiss ?: return false
        dismiss()
        return true
    }

    /**
     * What had the window when [overlay] came: an older overlay, or null for the page. Once it has gone the focus goes back there, but
     * only if that is the [newestOpen] again and no other one has come meanwhile.
     */
    fun openedFrom(overlay: V): V? = entry(overlay)?.openedFrom

    /** Takes [overlay] off before it leaves the window. */
    fun remove(overlay: V) {
        if (!entries.removeAll { it.overlay === overlay }) return
        restore(overlay)
        apply(leaving = overlay)
    }

    private fun entry(overlay: V): Entry<V>? = entries.firstOrNull { it.overlay === overlay }

    private fun apply(leaving: V?) {
        val top = entries.lastOrNull()
        val children = window.children()
        for (child in children) {
            if (child === leaving) continue
            val isCovered = top != null && child !== top.overlay
            setHidden(child, isCovered)
            setBlocked(child, isCovered && top?.trapFocus == true)
        }
        // One that has left the window in another way is forgotten.
        accessibilityBefore.keys.retainAll { child -> children.any { it === child } }
        focusabilityBefore.keys.retainAll { child -> children.any { it === child } }
    }

    private fun setHidden(
        child: V,
        on: Boolean,
    ) {
        if (on) {
            accessibilityBefore.getOrPut(child) { window.accessibility(child) }
            window.setAccessibility(child, window.hiddenAccessibility)
        } else {
            accessibilityBefore.remove(child)?.let { window.setAccessibility(child, it) }
        }
    }

    private fun setBlocked(
        child: V,
        on: Boolean,
    ) {
        val now = window.focusability(child) ?: return
        if (on) {
            focusabilityBefore.getOrPut(child) { now }
            window.setFocusability(child, window.blockedFocusability)
        } else {
            focusabilityBefore.remove(child)?.let { window.setFocusability(child, it) }
        }
    }

    private fun restore(child: V) {
        setHidden(child, on = false)
        setBlocked(child, on = false)
    }
}

private class ViewWindow(
    private val root: ViewGroup,
) : DSStackedWindow<View> {
    override fun children(): List<View> = List(root.childCount) { root.getChildAt(it) }

    override fun accessibility(child: View): Int = child.importantForAccessibility

    override fun setAccessibility(
        child: View,
        value: Int,
    ) {
        child.importantForAccessibility = value
    }

    override fun focusability(child: View): Int? = (child as? ViewGroup)?.descendantFocusability

    override fun setFocusability(
        child: View,
        value: Int,
    ) {
        (child as? ViewGroup)?.descendantFocusability = value
    }

    override val hiddenAccessibility: Int = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    override val blockedFocusability: Int = ViewGroup.FOCUS_BLOCK_DESCENDANTS
}

/** A stack holds its window, so it is [dropped][dropDSOverlayStackIfEmpty] with its last overlay. */
private val stacks = WeakHashMap<ViewGroup, DSOverlayStack<View>>()

/** The one stack of the window whose outermost view is [root], for the library's overlays and an app's own. */
fun dsOverlayStack(root: ViewGroup): DSOverlayStack<View> = stacks.getOrPut(root) { DSOverlayStack(ViewWindow(root)) }

/** The same where there may be none, because no overlay is there. */
internal fun overlayStackOrNull(root: ViewGroup): DSOverlayStack<View>? = stacks[root]

/** To be called once an overlay has been taken off. */
fun dropDSOverlayStackIfEmpty(root: ViewGroup) {
    if (stacks[root]?.isEmpty == true) stacks.remove(root)
}
