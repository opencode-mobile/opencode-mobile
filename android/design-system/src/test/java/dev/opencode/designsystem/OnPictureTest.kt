package dev.opencode.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.OverlaidPlaces
import dev.opencode.designsystem.components.data.cornerWidths
import dev.opencode.designsystem.components.data.overlayPlaces
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.onPicture
import dev.opencode.designsystem.draw.shade
import dev.opencode.designsystem.spec.DSColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Words on a picture" and the places of a Picture Overlay. */
class OnPictureTest {
    private fun places(
        words: Int,
        topRow: Int = 0,
        bottomRow: Int = 0,
        atTop: Boolean = false,
    ) = overlayPlaces(height = 200, words, topRow, bottomRow, padTop = 12, padBottom = 12, gap = 8, atTop)

    @Test
    fun `words stand at their edge, past the corners there, on a shade that reaches a little further`() {
        assertEquals(OverlaidPlaces(areUnder = false, words = 138, shade = 70), places(words = 50))
        assertEquals(OverlaidPlaces(areUnder = false, words = 98, shade = 110), places(words = 50, bottomRow = 32))
        assertEquals(OverlaidPlaces(areUnder = false, words = 52, shade = 110), places(words = 50, topRow = 32, atTop = true))
    }

    @Test
    fun `words go under a picture when they take more than 60 percent of it, or the corners leave no room`() {
        assertEquals(listOf(false, true), listOf(120, 121).map { places(it).areUnder })
        assertEquals(listOf(false, true), listOf(96, 97).map { places(it, topRow = 32, bottomRow = 32).areUnder })
        assertEquals(false, places(words = 0).areUnder)
    }

    @Test
    fun `corners that would touch keep to their own half`() {
        assertEquals(300 to 300, cornerWidths(start = 100, end = 192, room = 300, gap = 8))
        assertEquals(100 to 192, cornerWidths(start = 100, end = 193, room = 300, gap = 8))
        assertEquals(192 to 100, cornerWidths(start = 193, end = 100, room = 300, gap = 8))
        assertEquals(146 to 146, cornerWidths(start = 193, end = 193, room = 300, gap = 8))
        assertEquals(300 to 300, cornerWidths(start = 290, end = 0, room = 300, gap = 8))
        // Dots in the middle keep both clear.
        assertEquals(112 to 112, cornerWidths(start = 20, end = 20, room = 300, gap = 8, between = 60))
    }

    @Test
    fun `no button on a picture is see-through`() {
        eachTheme { colors ->
            listOf(Color.Transparent, colors.text.copy(alpha = 0.1f), colors.surface).forEach { background ->
                val fill = DSFill(background, colors.text, underline = true).onPicture(colors, 1.dp)
                assertEquals(1f, fill.background.alpha, 0f)
            }
            assertEquals(false, DSFill(Color.Transparent, colors.text, underline = true).onPicture(colors, 1.dp).underline)
        }
    }

    @Test
    fun `words on the shade can be read over any picture`() {
        eachTheme { colors ->
            listOf(Color.White, Color.Black).forEach { picture ->
                val light = listOf(colors.text, colors.shade.compositeOver(picture)).map { it.luminance() + 0.05f }.sorted()
                val ratio = light[1] / light[0]
                assertTrue("$ratio over $picture", ratio >= 4.5)
            }
        }
    }

    private fun eachTheme(check: (DSColors) -> Unit) =
        bundledLibrary().styles.forEach { style ->
            style.themes.forEach { theme -> listOf(false, true).forEach { check(theme.colors(it)) } }
        }
}
