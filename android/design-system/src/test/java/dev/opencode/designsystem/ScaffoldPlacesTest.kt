package dev.opencode.designsystem

import androidx.compose.ui.graphics.Color
import dev.opencode.designsystem.components.layout.ScaffoldPlaces
import dev.opencode.designsystem.components.layout.fadeBehindStops
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "The on-screen keyboard" in the Screen Scaffold's reading. A window of 1000 with a head of 100. */
class ScaffoldPlacesTest {
    private fun places(
        foot: Int = 80,
        strip: Int = 0,
        keyboard: Int = 0,
        floats: Boolean = false,
        rises: Boolean = false,
        outside: Int = 0,
        fade: Int = 0,
        fadeOver: Int = 0,
    ) = ScaffoldPlaces(1000, head = 100, foot, strip, outside, keyboard, floats, rises, fade, fadeOver)

    @Test
    fun `the keyboard covers a tab bar with a player and a button, and the page has their room`() {
        val open = places(strip = 60, keyboard = 400)
        assertEquals(920, open.bar)
        assertEquals(500, open.page)
        assertEquals(0, open.covered)
        assertEquals(0, open.over(70))
        assertTrue(open.hides(open.bar))
        assertTrue(open.hides(open.strip))
        assertTrue(open.hides(open.strip - 70))
        assertEquals(600, open.message(open.strip - 70))
    }

    @Test
    fun `a toolbar stands on the keyboard and the page ends at it`() {
        val open = places(keyboard = 400, rises = true)
        assertEquals(520, open.bar)
        assertEquals(420, open.page)
        assertFalse(open.hides(519))
        assertTrue(open.hides(520))
    }

    @Test
    fun `without a bar the page ends at the keyboard`() {
        assertEquals(500, places(foot = 0, keyboard = 400).page)
    }

    @Test
    fun `without a keyboard a docked bar ends the page and a floating one lies over it`() {
        val docked = places(strip = 60)
        assertEquals(820, docked.page)
        assertEquals(60, docked.covered)
        assertEquals(70, docked.over(70))
        assertFalse(docked.hides(docked.bar))
        val floating = places(strip = 60, floats = true, outside = 30)
        assertEquals(900, floating.page)
        assertEquals(170, floating.covered)
        assertEquals(890, floating.bar)
        assertEquals(70, floating.over(70))
    }

    @Test
    fun `a keyboard lower than the bar takes nothing from the page`() {
        val low = places(strip = 60, keyboard = 48)
        assertEquals(places(strip = 60).page, low.page)
        assertEquals(60, low.covered)
        assertFalse(low.hides(low.bar))
    }

    @Test
    fun `a button partly covered lies over the page with the part that shows`() {
        val open = places(foot = 0, keyboard = 50)
        assertEquals(20, open.over(70))
        assertFalse(open.hides(930))
    }

    @Test
    fun `a glass toolbar lies over the page, on the keyboard too`() {
        val rest = places(floats = true, rises = true)
        assertEquals(listOf(900, 80, 920), listOf(rest.page, rest.covered, rest.bar))
        val open = places(keyboard = 400, floats = true, rises = true)
        assertEquals(listOf(500, 80, 520), listOf(open.page, open.covered, open.bar))
        assertEquals(520, open.message(900))
        assertEquals(0, open.over(70))
    }

    @Test
    fun `a page that fades out above a docked bar is gone at its top edge, and still scrolls up to it`() {
        val plain = places(floats = true)
        val faded = places(floats = true, fadeOver = 88)
        assertEquals(listOf(832, 88, 920), listOf(faded.fade, faded.fadeHeight, faded.bar))
        assertEquals(listOf(plain.page, plain.covered), listOf(faded.page, faded.covered))
    }

    @Test
    fun `what the page fades out behind is counted from where the fade begins`() {
        val faded = places(floats = true, fade = 32)
        assertEquals(listOf(900, 112, 888, 920), listOf(faded.page, faded.covered, faded.fade, faded.bar))
        // A player over the bar reaches higher.
        assertEquals(140, places(strip = 60, floats = true, fade = 32).covered)
        val open = places(keyboard = 400, floats = true, fade = 32)
        assertEquals(listOf(500, 0), listOf(open.page, open.covered))
        assertTrue(open.hides(open.bar))
    }

    @Test
    fun `the fade is clear above the bar, nearly full at its edge and full at the bottom`() {
        val stops = fadeBehindStops(Color.Red, 0.25f)
        assertEquals(listOf(0f, 0.25f, 1f), stops.map { it.first })
        assertEquals(listOf(Color.Red.copy(alpha = 0f), Color.Red.copy(alpha = 0.9f), Color.Red), stops.map { it.second })
    }
}
