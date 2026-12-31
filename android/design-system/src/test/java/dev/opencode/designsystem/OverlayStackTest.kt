package dev.opencode.designsystem

import dev.opencode.designsystem.components.overlays.DSOverlayStack
import dev.opencode.designsystem.components.overlays.DSStackedWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who has the window when overlays come and go in any order. */
class OverlayStackTest {
    private class Child(
        val name: String,
        val isGroup: Boolean = true,
        var accessibility: Int = AUTO,
        var focusability: Int = AFTER,
    ) {
        override fun toString() = name
    }

    private class Window : DSStackedWindow<Child> {
        val all = mutableListOf<Child>()

        override fun children() = all.toList()

        override fun accessibility(child: Child) = child.accessibility

        override fun setAccessibility(
            child: Child,
            value: Int,
        ) {
            child.accessibility = value
        }

        override fun focusability(child: Child) = if (child.isGroup) child.focusability else null

        override fun setFocusability(
            child: Child,
            value: Int,
        ) {
            check(child.isGroup) { "$child holds nothing" }
            child.focusability = value
        }

        override val hiddenAccessibility = HIDDEN
        override val blockedFocusability = BLOCKED
    }

    private val window = Window()
    private val page = Child("page").also { window.all += it }
    private val stack = DSOverlayStack(window)
    private val asked = mutableListOf<String>()

    private fun open(
        name: String,
        traps: Boolean = true,
    ): Child {
        val overlay = Child(name)
        window.all += overlay
        stack.push(overlay, traps)
        stack.update(overlay, isOpen = true) { asked += name }
        return overlay
    }

    private fun leaves(overlay: Child) = stack.update(overlay, isOpen = false) { asked += overlay.name }

    private fun gone(overlay: Child) {
        stack.remove(overlay)
        window.all -= overlay
    }

    private fun assertFree(vararg children: Child) =
        children.forEach {
            assertEquals("$it for a screen reader", AUTO, it.accessibility)
            assertEquals("$it for the focus", AFTER, it.focusability)
        }

    @Test
    fun `one overlay has the window until it goes`() {
        val sheet = open("sheet")
        assertEquals(HIDDEN, page.accessibility)
        assertEquals(BLOCKED, page.focusability)
        assertFree(sheet)
        gone(sheet)
        assertFree(page)
        assertTrue(stack.isEmpty)
    }

    @Test
    fun `one that opens while another leaves does not keep the page blocked`() {
        val a = open("a")
        leaves(a)
        val b = open("b")
        assertEquals("the one that leaves is covered", HIDDEN, a.accessibility)
        assertEquals(BLOCKED, a.focusability)
        gone(a)
        assertEquals("the page still is", HIDDEN, page.accessibility)
        assertEquals(BLOCKED, page.focusability)
        assertFree(b)
        gone(b)
        assertFree(page)
    }

    @Test
    fun `the newer one can go first`() {
        val a = open("a")
        val b = open("b")
        gone(b)
        assertFree(a)
        assertEquals(BLOCKED, page.focusability)
        gone(a)
        assertFree(page)
    }

    @Test
    fun `one that does not ask for it leaves the focus free and is still alone for a screen reader`() {
        val a = open("a")
        open("keeps", traps = false)
        assertEquals(HIDDEN, page.accessibility)
        assertEquals(HIDDEN, a.accessibility)
        assertEquals(AFTER, page.focusability)
        assertEquals(AFTER, a.focusability)
    }

    @Test
    fun `only the newest decides about the focus, also when it changes its mind`() {
        val a = open("a", traps = false)
        val b = open("b")
        stack.setTrapFocus(a, true)
        stack.setTrapFocus(a, false)
        assertFree(b)
        assertEquals(BLOCKED, page.focusability)
        stack.setTrapFocus(b, false)
        assertEquals(AFTER, page.focusability)
        assertEquals(HIDDEN, page.accessibility)
        stack.setTrapFocus(b, true)
        assertEquals(BLOCKED, page.focusability)
    }

    @Test
    fun `what the page was before comes back`() {
        page.accessibility = YES
        page.focusability = BEFORE
        val a = open("a")
        val b = open("b")
        gone(a)
        gone(b)
        assertEquals(YES, page.accessibility)
        assertEquals(BEFORE, page.focusability)
    }

    @Test
    fun `a child that holds none is only hidden`() {
        val leaf = Child("leaf", isGroup = false).also { window.all += it }
        val sheet = open("sheet")
        assertEquals(HIDDEN, leaf.accessibility)
        gone(sheet)
        assertEquals(AUTO, leaf.accessibility)
    }

    @Test
    fun `removing twice or a stranger does nothing`() {
        val a = open("a")
        val b = open("b")
        gone(a)
        gone(a)
        gone(Child("stranger"))
        assertEquals(BLOCKED, page.focusability)
        assertSame(b, stack.newestOpen)
    }

    @Test
    fun `Back asks only the newest that is open`() {
        assertFalse(stack.dismissNewest())
        val a = open("a")
        val b = open("b")
        assertTrue(stack.dismissNewest())
        assertEquals(listOf("b"), asked)
        leaves(b)
        assertTrue(stack.dismissNewest())
        assertEquals("one on its way out is not asked again", listOf("b", "a"), asked)
        leaves(a)
        assertFalse(stack.dismissNewest())
        assertEquals(2, asked.size)
    }

    @Test
    fun `one that answers Back itself is not passed over`() {
        open("a")
        val cover = open("cover")
        stack.update(cover, isOpen = true, onDismiss = null)
        assertFalse(stack.dismissNewest())
        assertEquals(emptyList<String>(), asked)
    }

    @Test
    fun `the focus goes back to the page that opened it`() {
        val sheet = open("sheet")
        val from = stack.openedFrom(sheet)
        assertNull(from)
        leaves(sheet)
        gone(sheet)
        assertSame(from, stack.newestOpen)
    }

    @Test
    fun `the focus does not go back to the page once another has taken over`() {
        val a = open("a")
        val from = stack.openedFrom(a)
        leaves(a)
        val b = open("b")
        gone(a)
        assertSame(b, stack.newestOpen)
        assertTrue(from !== stack.newestOpen)
    }

    @Test
    fun `the focus goes back into the overlay that opened another`() {
        val a = open("a")
        val b = open("b")
        val from = stack.openedFrom(b)
        assertSame(a, from)
        leaves(b)
        gone(b)
        assertSame(from, stack.newestOpen)
    }

    private companion object {
        const val AUTO = 0
        const val YES = 1
        const val HIDDEN = 4
        const val BEFORE = 0x20000
        const val AFTER = 0x40000
        const val BLOCKED = 0x60000
    }
}
