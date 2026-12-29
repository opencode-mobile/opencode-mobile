package dev.opencode.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsKind
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Sizes that only a drawn component shows. */
class PartSizeTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")

    private fun height(tag: String) = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().height

    @Test
    fun aProportionWithoutValuesIsOnlyAsTallAsItsWord() {
        rule.setContent {
            DSTheme(style) {
                Column(Modifier.width(300.dp)) {
                    DSCharts(emptyList(), "Bars", Modifier.testTag("bar"), emptyText = "Nothing yet")
                    DSCharts(emptyList(), "Parts", Modifier.testTag("proportion"), DSChartsKind.proportion, emptyText = "Nothing yet")
                }
            }
        }
        assertEquals(120f, height("bar").value, 1f)
        assertTrue("${height("proportion")}", height("proportion") < 60.dp)
    }

    @Test
    fun theSpinnerOfAMiniButtonIsAsLargeAsItsGlyph() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            DSTheme(style) {
                DSButton("Save", {}, Modifier.testTag("button"), DSButtonEmphasis.tertiary, DSButtonSize.mini, loading = true)
            }
        }
        // Over a whole turn the ring reaches its full width.
        val widest =
            (0 until 12).maxOf {
                rule.mainClock.advanceTimeBy(80)
                val pixels = rule.onNodeWithTag("button").captureToImage().toPixelMap()
                val page = pixels[0, 0]
                val drawn = (0 until pixels.width).filter { x -> (0 until pixels.height).any { y -> pixels[x, y] != page } }
                drawn.last() - drawn.first() + 1
            }
        assertEquals(12f, with(rule.density) { widest.toDp() }.value, 1.5f)
    }
}
