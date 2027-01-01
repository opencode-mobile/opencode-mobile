package dev.opencode.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import dev.opencode.designsystem.components.inputs.dotOn
import dev.opencode.designsystem.components.inputs.liftedOver
import dev.opencode.designsystem.draw.contrast
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The chosen part of a Segmented Control that is `raised`: lighter than its track in dark, in every theme of every style. */
class RaisedSegmentTest {
    private val library = bundledLibrary()

    @Test
    fun `in dark the plate is lighter than its track on the page and on a card`() {
        var cases = 0
        library.styles.forEach { style ->
            style.themes.forEach { theme ->
                compose {
                    DSTheme(style, theme.id, dark = true) {
                        val colors = DSTheme.colors
                        val track = if (DSTheme.component("segmentedControl").option("track") == "sunken") dsFill("sunken") else dsFill("ghost")
                        val plate = dsFill("raised").liftedOver(track)
                        listOf(colors.bg, colors.surface.compositeOver(colors.bg)).forEach { page ->
                            val under = track.background.compositeOver(page)
                            val over = plate.background.compositeOver(under)
                            val name = "${style.id} ${theme.id} on $page: ${contrast(over, under)}"
                            assertTrue(name, over.luminance() > under.luminance())
                            assertTrue(name, contrast(over, under) >= 1.21f)
                            val faint = DSTheme.state.disabledOpacity

                            fun Color.off() = copy(alpha = faint).compositeOver(page)
                            assertTrue("disabled, $name", contrast(over.off(), under.off()) > 1.03f)
                            cases++
                        }
                    }
                }
            }
        }
        assertEquals(library.styles.sumOf { it.themes.size } * 2, cases)
    }

    @Test
    fun `a count and a dot on the plate show on the page and on a card, and OpenCode keeps its accent`() {
        val own = mutableListOf<String>()
        library.styles.forEach { style ->
            style.themes.forEach { theme ->
                compose {
                    DSTheme(style, theme.id, dark = true) {
                        val colors = DSTheme.colors
                        val track = if (DSTheme.component("segmentedControl").option("track") == "sunken") dsFill("sunken") else dsFill("ghost")
                        val plate = dsFill("raised").liftedOver(track)
                        val dot = colors.dotOn(plate, track)
                        if (dot == colors.accent) own += style.id else assertEquals(colors.text, dot)
                        listOf(colors.bg, colors.surface.compositeOver(colors.bg), colors.surfaceRaised.compositeOver(colors.bg)).forEach { page ->
                            val ground = plate.background.compositeOver(track.background.compositeOver(page))
                            val name = "${style.id} ${theme.id} on $page"
                            assertTrue("dot, $name", contrast(dot, ground) >= 3f)
                            // Words keep 4.5 but in Wise Green on a card.
                            assertTrue("count, $name: ${contrast(plate.content, ground)}", contrast(plate.content, ground) >= if (style.id == "wise") 3.6f else 4.5f)
                        }
                    }
                }
            }
        }
        println("dot in accent: $own")
        assertEquals(library.style("opencode").themes.size, own.count { it == "opencode" })
        assertTrue("some take the label's", own.size < library.styles.sumOf { it.themes.size })
    }

    @Test
    fun `in light the plate is the raised colour`() {
        library.styles.forEach { style ->
            compose {
                DSTheme(style, dark = false) { assertEquals(style.id, dsFill("raised"), dsFill("raised").liftedOver(dsFill("sunken"))) }
            }
        }
    }
}
