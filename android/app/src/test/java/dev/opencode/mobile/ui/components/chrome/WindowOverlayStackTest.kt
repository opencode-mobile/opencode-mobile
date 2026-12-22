package dev.opencode.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowOverlayStackTest {
    private class Child(
        val name: String,
        val group: Boolean = true,
        var accessibility: Int = AUTO,
        var focusability: Int = AFTER,
    ) {
        override fun toString() = name
    }

    private class FakeWindow : OverlayWindow<Child> {
        val children = mutableListOf<Child>()

        override fun children(): List<Child> = children.toList()

        override fun accessibility(child: Child) = child.accessibility

        override fun setAccessibility(
            child: Child,
            value: Int,
        ) {
            child.accessibility = value
        }

        override fun focusability(child: Child): Int? = if (child.group) child.focusability else null

        override fun setFocusability(
            child: Child,
            value: Int,
        ) {
            check(child.group) { "$child is not a group" }
            child.focusability = value
        }

        override val hiddenAccessibility = HIDDEN
        override val blockedFocusability = BLOCKED
    }

    private val window = FakeWindow()
    private val content = Child("content").also { window.children += it }
    private val stack = WindowOverlayStack(window)

    private fun overlay(name: String) = Child(name).also { window.children += it }

    private fun detach(child: Child) {
        window.children.remove(child)
    }

    private fun assertOpen(vararg children: Child) {
        children.forEach {
            assertEquals("$it accessibility", AUTO, it.accessibility)
            assertEquals("$it focusability", AFTER, it.focusability)
        }
    }

    @Test
    fun oneTrappingSheet_coversTheWindow_thenRestoresIt() {
        val sheet = overlay("sheet")
        stack.push(sheet, trapFocus = true)

        assertEquals(HIDDEN, content.accessibility)
        assertEquals(BLOCKED, content.focusability)
        assertOpen(sheet)

        stack.remove(sheet)
        detach(sheet)
        assertOpen(content, sheet)
        assertTrue(stack.isEmpty)
    }

    @Test
    fun sheetOpeningWhileAnotherExits_leavesTheWindowOpen_inEitherCloseOrder() {
        // The reported bug: A closes and B opens in one update, A finishes exiting first.
        val a = overlay("a")
        stack.push(a, trapFocus = true)
        val b = overlay("b")
        stack.push(b, trapFocus = true)
        stack.remove(a)
        detach(a)
        stack.remove(b)
        detach(b)
        assertOpen(content)

        // Nested order: the newer sheet goes first.
        val c = overlay("c")
        stack.push(c, trapFocus = true)
        val d = overlay("d")
        stack.push(d, trapFocus = true)
        stack.remove(d)
        detach(d)
        assertEquals(BLOCKED, content.focusability)
        stack.remove(c)
        detach(c)
        assertOpen(content)
    }

    @Test
    fun duringTheOverlap_theNewestSheetOwnsTheWindow() {
        val a = overlay("a")
        stack.push(a, trapFocus = true)
        val b = overlay("b")
        stack.push(b, trapFocus = true)
        stack.remove(a)

        // The content stays covered while B shows, even though A has let go.
        assertEquals(HIDDEN, content.accessibility)
        assertEquals(BLOCKED, content.focusability)
        assertOpen(b)
    }

    @Test
    fun anExitingSheet_isCoveredByTheNewOne_andGetsItsValuesBackWhenRemoved() {
        val a = overlay("a")
        stack.push(a, trapFocus = true)
        val b = overlay("b")
        stack.push(b, trapFocus = true)

        assertEquals(HIDDEN, a.accessibility)
        assertEquals(BLOCKED, a.focusability)

        stack.remove(a)
        assertOpen(a)
    }

    @Test
    fun aKeepKeyboardSheetOnTop_hidesButDoesNotBlock() {
        val a = overlay("a")
        stack.push(a, trapFocus = true)
        val keep = overlay("keep")
        stack.push(keep, trapFocus = false)

        assertEquals(HIDDEN, content.accessibility)
        assertEquals(AFTER, content.focusability)
        assertEquals(AFTER, a.focusability)
    }

    @Test
    fun aLowerSheetSwitchingPolicy_doesNotTouchTheSheetAboveIt() {
        val a = overlay("a")
        stack.push(a, trapFocus = false)
        val b = overlay("b")
        stack.push(b, trapFocus = true)

        stack.setTrapFocus(a, trapFocus = true)
        stack.setTrapFocus(a, trapFocus = false)

        assertOpen(b)
        assertEquals(BLOCKED, content.focusability)
    }

    @Test
    fun theTopSheetSwitchingPolicy_blocksAndUnblocksTheContent() {
        val sheet = overlay("sheet")
        stack.push(sheet, trapFocus = false)
        assertEquals(AFTER, content.focusability)

        stack.setTrapFocus(sheet, trapFocus = true)
        assertEquals(BLOCKED, content.focusability)

        stack.setTrapFocus(sheet, trapFocus = false)
        assertEquals(AFTER, content.focusability)
        assertEquals(HIDDEN, content.accessibility)
    }

    @Test
    fun theContentsOwnValues_comeBack() {
        content.accessibility = YES
        content.focusability = BEFORE
        val a = overlay("a")
        stack.push(a, trapFocus = true)
        val b = overlay("b")
        stack.push(b, trapFocus = true)
        stack.remove(a)
        detach(a)
        stack.remove(b)
        detach(b)

        assertEquals(YES, content.accessibility)
        assertEquals(BEFORE, content.focusability)
    }

    @Test
    fun removingTwice_orAnUnknownOverlay_doesNothing() {
        val a = overlay("a")
        stack.push(a, trapFocus = true)
        val b = overlay("b")
        stack.push(b, trapFocus = true)
        stack.remove(a)
        stack.remove(a)
        stack.remove(Child("stranger"))

        assertEquals(BLOCKED, content.focusability)
        stack.remove(b)
        assertOpen(content)
    }

    @Test
    fun childrenThatAreNotGroups_onlyChangeAccessibility() {
        val leaf = Child("leaf", group = false).also { window.children += it }
        val sheet = overlay("sheet")
        stack.push(sheet, trapFocus = true)
        assertEquals(HIDDEN, leaf.accessibility)

        stack.remove(sheet)
        assertEquals(AUTO, leaf.accessibility)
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
