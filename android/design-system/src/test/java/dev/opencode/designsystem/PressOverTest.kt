package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlassPlace
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSPressHook
import dev.opencode.designsystem.draw.DSTouch
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.LocalDSPressHook
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.hoverOpacity
import dev.opencode.designsystem.draw.hoverOpacityOfWords
import dev.opencode.designsystem.draw.lineLiesOver
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.ofWordsOn
import dev.opencode.designsystem.draw.pressLiesOver
import dev.opencode.designsystem.spec.DSPointer
import dev.opencode.designsystem.spec.DSPressPlace
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** `state.pressPlace`, `hoverOverlay` and `focusOverlay` of a platform: "Press, hover and haptics" in the spec's README. */
class PressOverTest {
    private val library = bundledLibrary()
    private val openCode = library.style("opencode")
    private val catalog = """{ "groups": [], "components": [] }"""

    private fun <T> read(
        style: DSStyle,
        value: @Composable () -> T,
    ): T {
        val results = mutableListOf<T>()
        compose { DSTheme(style, dark = false) { results += value() } }
        return results.single()
    }

    @Test
    fun `OpenCode has the press over its controls, with layers for a mouse and the focus`() {
        val state = openCode.state
        assertEquals(DSPointer.hand, state.pointer)
        assertEquals(DSPressPlace.over, state.pressPlace)
        assertEquals(listOf(0.1f, 0.08f, 0.1f), listOf(state.pressedOverlay, state.hoverOpacity(), state.focusOverlay))
        assertEquals("Behind words there is no layer of a ripple", 0.05f, state.hoverOpacityOfWords(), 0.0001f)
    }

    @Test
    fun `every other style keeps the tint under the content, half as strong for a mouse and none for the focus`() {
        library.styles.filter { it.id != "opencode" }.forEach {
            assertEquals(it.id, DSPressPlace.under, it.state.pressPlace)
            assertNull(it.id, it.state.focusOverlay)
            assertEquals(it.id, it.state.hoverOpacityOfWords(), it.state.hoverOpacity(), 0f)
            assertFalse(it.id, read(it) { pressLiesOver() })
            assertEquals(it.id, DSPointer.arrow, it.state.pointer)
        }
    }

    @Test
    fun `the words count for the platform that says them`() {
        fun state(platform: String) =
            libraryWith(
                catalog,
                """{}, "platforms": { "$platform": { "state": {
                  "pressPlace": "over", "hoverOverlay": 0.03, "focusOverlay": 0.07, "pointer": "hand" } } }""",
            ).defaultStyle.state
        val here = state("android")
        assertEquals(Triple(DSPressPlace.over, 0.03f, 0.07f), Triple(here.pressPlace, here.hoverOverlay, here.focusOverlay))
        assertEquals(DSPointer.hand, here.pointer)
        val there = state("ios")
        assertEquals(DSPointer.arrow, there.pointer)
        assertEquals(Triple(DSPressPlace.under, null, null), Triple(there.pressPlace, there.hoverOverlay, there.focusOverlay))
    }

    @Test
    fun `an app's own press goes before the word, and one that only cuts does not`() {
        fun over(hook: DSPressHook) =
            read(openCode) {
                val results = mutableListOf<Boolean>()
                CompositionLocalProvider(LocalDSPressHook provides hook) { results += pressLiesOver() }
                results.single()
            }
        assertTrue(read(openCode) { pressLiesOver() })
        assertFalse(over(DSPressHook(indication = DSTouch())))
        assertTrue(over(DSPressHook(lineOver = true)))
    }

    @Test
    fun `an app that says the ink has the press over all, and its line where it says`() {
        fun over(
            hook: DSPressHook?,
            line: Color,
        ) = read(openCode) {
            val results = mutableListOf<Pair<Boolean, Boolean>>()
            CompositionLocalProvider(LocalDSPressHook provides hook) {
                results += pressLiesOver(onGlass = true) to DSFill(Color.White, Color.Black, line, 1.dp).lineLiesOver()
            }
            results.single()
        }
        assertEquals(false to true, over(null, Color.Red))
        assertEquals("A line that cannot be seen", false to false, over(null, Color.White))
        assertEquals(true to false, over(DSPressHook(ink = Color.Red), Color.Red))
        assertEquals(true to true, over(DSPressHook(ink = Color.Red, lineOver = true), Color.Red))
    }

    @Test
    fun `the ripple of a filled control is in the colour of its own words, in every style`() {
        library.styles.forEach { style ->
            listOf(false, true).forEach { dark ->
                val inks = mutableListOf<Triple<DSTone, DSFill, DSOverTint?>>()
                compose {
                    DSTheme(style, dark = dark) {
                        listOf(DSTone.primary, DSTone.accent, DSTone.danger).forEach {
                            val fill = dsFill("solid", it)
                            inks += Triple(it, fill, DSOverTint(RectangleShape).offGlass(fill))
                        }
                    }
                }
                inks.forEach { (tone, fill, tint) ->
                    val what = "${style.id} $tone ${if (dark) "dark" else "light"}"
                    assertEquals(what, fill.content, tint?.ink)
                    assertNotEquals("$what cannot be seen", fill.background, tint?.ink)
                }
            }
        }
    }

    @Test
    fun `a colour that is said stays, and a control without one has what is around it`() {
        val fill = DSFill(Color.Black, Color.White)
        assertEquals(Color.Red, DSOverTint(RectangleShape, Color.Red).ofWordsOn(fill).ink)
        assertEquals(Color.White, DSOverTint(RectangleShape).ofWordsOn(fill).ink)
        assertNull(DSOverTint(RectangleShape).ofWordsOn(DSFill(Color.Black, Color.Unspecified)).ink)
    }

    @Test
    fun `an app can have the press over all in the colour of the words`() {
        assertFalse(DSPressHook().covers)
        assertTrue(DSPressHook(ink = Color.Red).covers)
        assertTrue(
            read(openCode) {
                val results = mutableListOf<Boolean>()
                CompositionLocalProvider(LocalDSPressHook provides DSPressHook(covers = true)) { results += pressLiesOver(onGlass = true) }
                results.single()
            },
        )
    }

    @Test
    fun `on glass it stays under`() {
        assertFalse(read(openCode) { pressLiesOver(onGlass = true) })

        fun tint(place: DSGlassPlace) =
            read(openCode) {
                val fill = DSFill(DSTheme.colors.surface.copy(alpha = 0f), DSTheme.colors.text)
                val results = mutableListOf<DSOverTint?>()
                CompositionLocalProvider(LocalDSGlassPlace provides place) { results += DSOverTint(RectangleShape).offGlass(fill) }
                results.single()
            }
        assertNotNull(tint(DSGlassPlace.outside))
        assertNull(tint(DSGlassPlace.onGlass))
    }
}
