package dev.opencode.mobile.ui.components

import android.view.View
import android.view.ViewGroup
import java.util.WeakHashMap

/**
 * The window children an overlay stack manages: read and write each child's accessibility
 * importance and, for view groups, its descendant focusability.
 */
internal interface OverlayWindow<V : Any> {
    /** The window's direct children, bottom to top. */
    fun children(): List<V>

    fun accessibility(child: V): Int

    fun setAccessibility(
        child: V,
        value: Int,
    )

    /** Null when [child] cannot hold descendants (not a view group). */
    fun focusability(child: V): Int?

    fun setFocusability(
        child: V,
        value: Int,
    )

    /** The value that hides a child and its descendants from accessibility. */
    val hiddenAccessibility: Int

    /** The value that keeps focus out of a child's descendants. */
    val blockedFocusability: Int
}

/**
 * Every window-level overlay (bottom sheet, full-screen cover) shown in one window, in the order
 * they were added. The newest overlay owns the window: every other child, including older
 * overlays still running their exit motion, is hidden from accessibility, and kept from taking
 * focus while the newest overlay traps focus.
 *
 * One stack per window records each child's own value the first time it changes it and puts that
 * value back once nothing needs the change, so overlays may come and go in any order. Overlays
 * that each saved and restored the window themselves broke when one sheet closed while the next
 * opened: the second saved the first one's "blocked" state and restored it last, which left the
 * app unable to focus any text field until it restarted.
 *
 * Main-thread only.
 */
internal class WindowOverlayStack<V : Any>(
    private val window: OverlayWindow<V>,
) {
    private class Entry<V>(
        val overlay: V,
        var trapFocus: Boolean,
    )

    private val entries = mutableListOf<Entry<V>>()
    private val originalAccessibility = LinkedHashMap<V, Int>()
    private val originalFocusability = LinkedHashMap<V, Int>()

    val isEmpty: Boolean
        get() = entries.isEmpty()

    /** Adds [overlay], already a child of the window, on top of the stack. */
    fun push(
        overlay: V,
        trapFocus: Boolean,
    ) {
        entries.removeAll { it.overlay === overlay }
        entries += Entry(overlay, trapFocus)
        apply(leaving = null)
    }

    fun setTrapFocus(
        overlay: V,
        trapFocus: Boolean,
    ) {
        val entry = entries.firstOrNull { it.overlay === overlay } ?: return
        if (entry.trapFocus == trapFocus) return
        entry.trapFocus = trapFocus
        apply(leaving = null)
    }

    /**
     * Takes [overlay] off the stack before it leaves the window: its own values come back and the
     * rest of the window follows the overlay now on top, or returns to its own values. Removing an
     * overlay that is not on the stack does nothing.
     */
    fun remove(overlay: V) {
        if (!entries.removeAll { it.overlay === overlay }) return
        restore(overlay)
        apply(leaving = overlay)
    }

    private fun apply(leaving: V?) {
        val top = entries.lastOrNull()
        val children = window.children()
        for (child in children) {
            if (child === leaving) continue
            val covered = top != null && child !== top.overlay
            if (covered) {
                originalAccessibility.getOrPut(child) { window.accessibility(child) }
                window.setAccessibility(child, window.hiddenAccessibility)
            } else {
                originalAccessibility.remove(child)?.let { window.setAccessibility(child, it) }
            }
            val focusability = window.focusability(child) ?: continue
            if (covered && top?.trapFocus == true) {
                originalFocusability.getOrPut(child) { focusability }
                window.setFocusability(child, window.blockedFocusability)
            } else {
                originalFocusability.remove(child)?.let { window.setFocusability(child, it) }
            }
        }
        // A child that left the window some other way keeps nothing alive here.
        originalAccessibility.keys.retainAll { child -> children.any { it === child } }
        originalFocusability.keys.retainAll { child -> children.any { it === child } }
    }

    private fun restore(child: V) {
        originalAccessibility.remove(child)?.let { window.setAccessibility(child, it) }
        originalFocusability.remove(child)?.let { window.setFocusability(child, it) }
    }
}

private class DecorOverlayWindow(
    private val root: ViewGroup,
) : OverlayWindow<View> {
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

/** Main-thread only, like the views it manages; weak, so a destroyed window drops its stack. */
private val decorOverlayStacks = WeakHashMap<ViewGroup, WindowOverlayStack<View>>()

/** The overlay stack of the window whose decor view is [root]. */
internal fun decorOverlayStack(root: ViewGroup): WindowOverlayStack<View> =
    decorOverlayStacks.getOrPut(root) { WindowOverlayStack(DecorOverlayWindow(root)) }

/** Drops [root]'s stack once its last overlay is gone. */
internal fun releaseDecorOverlayStackIfEmpty(root: ViewGroup) {
    if (decorOverlayStacks[root]?.isEmpty == true) decorOverlayStacks.remove(root)
}
