package dev.opencode.designsystem.playground

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import dev.opencode.designsystem.playground.screens.drawing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DrawingTest {
    @Test
    fun `it draws the shapes in order, in their colours, and moves a group`() {
        val body =
            """<rect y="4" width="8" height="4" fill="#abc"/>""" +
                """<g transform="translate(3 5)"><circle cx="2" cy="2" r="2" fill="#E4572E"/></g>""" +
                """<path fill="none" stroke="#1F1D3D" stroke-width=".5" opacity=".5" d="M0 0h8"/>"""
        val picture = drawing(8, 6, body, left = 1, top = 2)
        assertEquals(listOf(8f, 6f), listOf(picture.viewportWidth, picture.viewportHeight))
        val whole = picture.root[0] as VectorGroup
        assertEquals(listOf(-1f, -2f), listOf(whole.translationX, whole.translationY))
        val (ground, moved, line) = whole.toList()
        assertEquals(SolidColor(Color(0xFFAABBCC)), (ground as VectorPath).fill)
        assertEquals(listOf(3f, 5f), (moved as VectorGroup).run { listOf(translationX, translationY) })
        assertEquals(SolidColor(Color(0xFFE4572E)), (moved[0] as VectorPath).fill)
        assertEquals(listOf(null, 0.5f, 0.5f), (line as VectorPath).run { listOf(fill, strokeLineWidth, strokeAlpha) })
    }

    @Test
    fun `a shape it does not know fails`() {
        assertThrows(IllegalStateException::class.java) { drawing(8, 8, "<text>no</text>") }
    }
}
