package dev.opencode.designsystem

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.LocalDSFieldInk
import dev.opencode.designsystem.components.actions.inField
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A button with a see-through fill in a field that is as light as its glyph. */
class InverseFieldTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aSeeThroughFillLiesOverThePage() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("spotify")
        lateinit var before: DSFill
        lateinit var after: DSFill
        var bg = Color.Unspecified
        rule.setContent {
            DSTheme(style, dark = true) {
                bg = DSTheme.colors.bg
                before = dsFill("tonal")
                CompositionLocalProvider(LocalDSFieldInk provides DSTheme.colors.textInverse) { after = before.inField(inPrimary = false) }
            }
        }
        rule.waitForIdle()
        assertTrue("it is see-through in this style", before.background.alpha < 1f)
        assertEquals(before.background.compositeOver(bg), after.background)
        assertEquals("the glyph keeps its colour", before.content, after.content)
    }
}
