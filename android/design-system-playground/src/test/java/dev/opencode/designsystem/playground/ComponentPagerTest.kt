package dev.opencode.designsystem.playground

import org.junit.Assert.assertEquals
import org.junit.Test

class ComponentPagerTest {
    private val catalog = bundledLibrary().catalog

    @Test
    fun `the pages turn in the order of the list, group by group, from its first component to its last`() {
        val order = componentOrder(catalog) { true }
        assertEquals(catalog.groups.flatMap { group -> catalog.components.filter { it.group == group.id } }.map { it.id }, order)
        assertEquals(order.distinct(), order)
        assertEquals(catalog.components.size, order.size)
    }

    @Test
    fun `a component that is only planned has no page to turn to`() {
        assertEquals(false, "button" in componentOrder(catalog) { it.id != "button" })
    }

    @Test
    fun `a page turns after half its width, or after less when it is let go fast`() {
        assertEquals(4, pageAfter(from = 3, moved = 0.6f, speed = 0f, count = 10))
        assertEquals(3, pageAfter(from = 3, moved = 0.4f, speed = 0f, count = 10))
        assertEquals(4, pageAfter(from = 3, moved = 0.1f, speed = 900f, count = 10))
        assertEquals(2, pageAfter(from = 3, moved = -0.1f, speed = -900f, count = 10))
        assertEquals(3, pageAfter(from = 3, moved = 0.7f, speed = -900f, count = 10))
    }

    @Test
    fun `the first and the last page stay`() {
        assertEquals(0, pageAfter(from = 0, moved = -0.6f, speed = -900f, count = 10))
        assertEquals(9, pageAfter(from = 9, moved = 0.6f, speed = 900f, count = 10))
    }
}
