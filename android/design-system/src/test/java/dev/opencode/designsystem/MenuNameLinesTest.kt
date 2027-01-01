package dev.opencode.designsystem

import androidx.compose.ui.unit.Density
import dev.opencode.designsystem.components.overlays.nameLines
import dev.opencode.designsystem.draw.lineStep
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

/** The lines of a menu's name that wraps, in every style, on many screens and at many text sizes. */
class MenuNameLinesTest {
    private val library = bundledLibrary()

    @Test
    fun `lines are closer, never closer than 1_375 text sizes, and one line stays where it was`() {
        var closer = 0
        library.styles.forEach { style ->
            compose {
                DSTheme(style, dark = false) {
                    val type = DSTheme.component("menu").text("text").text
                    for (density in listOf(1f, 1.5f, 2f, 2.625f, 2.75f, 3f, 3.5f)) {
                        for (scale in listOf(0.85f, 1f, 1.15f, 1.3f, 2f)) {
                            with(Density(density, scale)) {
                                val name = "${style.id} at $density and $scale"
                                val own = lineStep(type)
                                val lines = nameLines(type)
                                val least = type.fontSize.toPx() * 1.375f
                                assertTrue(name, lines.line <= own + 0.02f || lines.room > 0)
                                if (lines.room > 0) {
                                    closer++
                                    assertEquals(name, ceil(own - 0.01f), lines.line + 2 * lines.room, 0f)
                                    assertTrue("$name: ${lines.line} of $least", lines.line >= least - 0.03f && lines.line < least + 2.01f)
                                } else {
                                    assertEquals(name, own, lines.line, 0f)
                                }
                            }
                        }
                    }
                }
            }
        }
        assertTrue("$closer", closer > 30)
    }
}
