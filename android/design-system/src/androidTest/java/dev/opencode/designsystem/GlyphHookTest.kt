package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.draw.DSGlyphHook
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.LocalDSGlyphHook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

/** An app's own picture of a glyph. */
class GlyphHookTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun thePictureOfTheAppStandsForTheLibrarysLinesInTheLibrarysColour() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        // No line of a glyph reaches the corner of its box, and a picture without a shape fills it.
        val hook = DSGlyphHook { glyph, _ -> if (glyph == DSGlyph.check) ColorPainter(Color.Blue) else null }
        rule.setContent {
            DSTheme(style) {
                CompositionLocalProvider(LocalDSGlyphHook provides hook) {
                    Box(Modifier.testTag("own")) { DSGlyphMark(DSGlyph.check, 24.dp, color = Color.Red) }
                }
            }
        }
        assertEquals(Color.Red, rule.onNodeWithTag("own").captureToImage().toPixelMap()[1, 1])
    }

    @Test
    fun aGlyphWithoutAPictureIsTheLibrarys() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            DSTheme(style) {
                CompositionLocalProvider(LocalDSGlyphHook provides DSGlyphHook { _, _ -> null }) {
                    Box(Modifier.testTag("library")) { DSGlyphMark(DSGlyph.check, 24.dp, color = Color.Red) }
                }
            }
        }
        val pixels = rule.onNodeWithTag("library").captureToImage().toPixelMap()
        assertNotEquals(Color.Red, pixels[1, 1])
        assertEquals("the line itself is drawn", true, (0 until pixels.width).any { x -> (0 until pixels.height).any { y -> pixels[x, y] == Color.Red } })
    }
}
