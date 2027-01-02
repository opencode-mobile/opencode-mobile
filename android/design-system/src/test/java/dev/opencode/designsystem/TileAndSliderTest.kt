package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.TileLook
import dev.opencode.designsystem.components.actions.tileLook
import dev.opencode.designsystem.components.inputs.SliderDots
import dev.opencode.designsystem.components.inputs.sliderColor
import dev.opencode.designsystem.components.inputs.sliderMarks
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.ringLiesInside
import dev.opencode.designsystem.draw.ringLiesOverTouch
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What an Action Tile and a Slider draw with where a style follows an app, and that the other styles keep theirs. */
class TileAndSliderTest {
    private val library = bundledLibrary()

    /** OpenCode with a tile and a slider as an app may have them. No shipped style says these. */
    private val openCode =
        openCodeOver(
            """
            {
              "platforms": { "android": {
                "moves": {
                  "actionTile": { "press": { "spring": 162, "damping": 0.62 } }
                },
                "between": {
                  "slider": { "thumb": 22, "track": 2, "tick": 8, "tickDefault": 8 }
                },
                "components": {
                  "slider": { "trackColor": "border", "thumbFill": "surface", "tickPassed": "plain", "defaultMark": "faint", "defaultMarkColor": "textFaint", "thumbShadow": "system" },
                  "actionTile": { "disabledColor": "muted" }
                }
              } },
              "between": {
                "actionTile": { "radius": 14, "padX": 14, "padTop": 18, "padBottom": 16, "disabled": 0.7, "pressScale": 0.97 },
                "slider": { "tick": 6, "tickDefault": 10, "shadow": 4, "shadowStrength": 0.15 }
              },
              "moves": {
                "actionTile": { "press": { "spring": 260, "damping": 0.62 } }
              },
              "components": {
                "actionTile": { "labelText": "body", "press": "ground", "disabledLook": "quiet" },
                "slider": { "color": "text", "trackColor": "borderSoft", "trackEnds": "thumb", "thumbFill": "bg", "tickPassed": "color", "disabledLook": "plain" }
              }
            }
            """,
        )
    private val others = library.styles.filter { it.id != "opencode" }

    private fun <T> look(
        component: String,
        vararg settings: Pair<String, String>,
        style: DSStyle = openCode,
        dark: Boolean = false,
        read: @Composable (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        val changed = style.withSettings(mapOf(component to settings.toMap()))
        compose { DSTheme(changed, dark = dark) { results += read(DSTheme.component(component)) } }
        return results.single()
    }

    @Test
    fun `a quiet disabled tile has weaker colours of its own`() {
        val colors = openCode.themes.first().light

        fun inks(tile: TileLook) = listOf(tile.glyph, tile.label, tile.caption)
        val muted = look("actionTile", "disabledColor" to "muted") { it.tileLook(selected = false, weak = true, labelLines = 1) }
        assertEquals(List(3) { colors.textMuted }, inks(muted))
        val faint = look("actionTile", "disabledColor" to "faint") { it.tileLook(selected = false, weak = true, labelLines = 1) }
        assertEquals(listOf(colors["glyphMuted"], colors.textDisabled, colors.textDisabled), inks(faint))
        assertEquals("The words of the app", openCode.type.body, muted.text)
    }

    @Test
    fun `the tile of every other style has none of the app's sizes`() {
        val keys = listOf("padX", "padTop", "padBottom", "minHeight", "disabled", "pressScale")
        others.forEach { style ->
            look("actionTile", style = style) { tile ->
                assertEquals(style.id, List(keys.size) { null }, keys.map(tile::sizeBetween))
                assertEquals(style.id, listOf("auto", "fade"), listOf(tile.option("press"), tile.option("disabledLook")))
                assertEquals(style.id, style.type.label, tile.text("labelText"))
            }
        }
        assertEquals(listOf(14.dp, 18.dp, 16.dp, 88.dp, 0.7.dp, 0.97.dp), look("actionTile") { keys.map(it::sizeBetween) })
    }

    @Test
    fun `the slider of every other style is the usual one`() {
        others.forEach { style ->
            assertNull(style.id, look("slider", style = style) { it.sliderMarks(defaultStep = 2) })
            assertNull(style.id, look("slider", style = style) { it.sliderBetweenTrack() })
        }
    }

    @Test
    fun `the app's slider has dots of one size, and its thumb a ground that dark turns to text`() {
        val colors = openCode.themes.first().light
        val marks = checkNotNull(look("slider") { it.sliderMarks(defaultStep = 2) })
        assertTrue(marks.endsUnderThumb)
        assertEquals(colors.surface to colors.border, marks.face?.let { it.color to it.line })
        val dots = checkNotNull(marks.dots)
        assertEquals(List(5) { 8.dp }, List(5, dots::sizeOf))
        assertEquals(listOf(colors.border, colors.textFaint), listOf(dots.colorOf(1, isPassed = true), dots.colorOf(2, isPassed = true)))
        assertEquals(colors.text, look("slider") { it.sliderColor() })
        val dark = look("slider", dark = true) { it.sliderMarks(defaultStep = null) }
        assertEquals(openCode.themes.first().dark.text, dark?.face?.color)
    }

    @Test
    fun `the app's thumb is raised by the platform, half as high as its shadow is soft`() {
        assertEquals(2.dp, look("slider") { it.sliderMarks(defaultStep = null) }?.face?.raised)
        assertNull(look("slider", "thumbShadow" to "auto") { it.sliderMarks(defaultStep = null) }?.face?.raised)
    }

    @Test
    fun `a faint mark is one of two colours`() {
        val colors = openCode.themes.first().light
        val marks = look("slider", "defaultMarkColor" to "glyphFaint") { it.sliderMarks(defaultStep = 1) }
        assertEquals(colors["glyphFaint"], marks?.dots?.markedColor)
    }

    @Test
    fun `a focus ring lies inside where a style says so, and nothing keeps room for it`() {
        assertEquals(true to 0.dp, look("focusRing", "place" to "inside") { ringLiesInside() to focusRingRoom() })
        library.styles.forEach { style ->
            val room = style.state.focusWidth + style.state.focusOffset
            assertEquals(style.id, false to room, look("focusRing", style = style) { ringLiesInside() to focusRingRoom() })
        }
        others.forEach { style ->
            assertEquals(style.id, "fade", look("slider", style = style) { it.option("disabledLook") })
        }
    }

    @Test
    fun `a ring lies over the touch where a press does not move the control`() {
        assertEquals(true, look("focusRing", "place" to "inside") { ringLiesOverTouch() })
        library.styles.forEach { style -> assertEquals(style.id, false, look("focusRing", style = style) { ringLiesOverTouch() }) }
    }

    @Test
    fun `a large mark is told by its size, and passed steps take the slider's colour`() {
        val colors = openCode.themes.first().light
        val marks = look("slider", "defaultMark" to "large", "tickPassed" to "color") { it.sliderMarks(defaultStep = 1) }
        val dots: SliderDots = checkNotNull(marks?.dots)
        assertEquals(listOf(colors.text, colors.text, colors.border), listOf(0, 1, 2).map { dots.colorOf(it, isPassed = it < 2) })
        assertNull(dots.markedColor)
    }

    private fun DSComponentStyle.sliderBetweenTrack() = sizeBetween("track")
}
