package dev.opencode.mobile.ui.components

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.mobile.ui.components.layout.alongLayout
import dev.opencode.mobile.ui.components.layout.arrowAlongLayout
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenCodeLayoutDirectionTest {
    @Test
    fun `a physical distance keeps its sign left to right and flips right to left`() {
        assertEquals(-12f, LayoutDirection.Ltr.alongLayout(-12f), 0f)
        assertEquals(12f, LayoutDirection.Rtl.alongLayout(-12f), 0f)
    }

    @Test
    fun `left and right arrows swap only right to left`() {
        assertEquals(Key.DirectionLeft, LayoutDirection.Ltr.arrowAlongLayout(Key.DirectionLeft))
        assertEquals(Key.DirectionRight, LayoutDirection.Rtl.arrowAlongLayout(Key.DirectionLeft))
        assertEquals(Key.DirectionLeft, LayoutDirection.Rtl.arrowAlongLayout(Key.DirectionRight))
        assertEquals(Key.Enter, LayoutDirection.Rtl.arrowAlongLayout(Key.Enter))
    }
}
