package dev.opencode.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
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
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.actions.DSSplitButton
import dev.opencode.designsystem.components.actions.DSSplitButtonEmphasis
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsKind
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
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

    /** The library's own ring, whose turn is as long as the style says. The platform's has a cycle of its own. */
    private val ringed = style.withSettings(mapOf("spinner" to mapOf("kind" to "ring")))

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

    /** The strength of the wash is a size of Button alone, and asking another component for it is an error in a debug build. */
    @Test
    fun aQuietSplitButtonIsDrawnWithTheWashOfButton() {
        rule.setContent {
            DSTheme(style) {
                DSSplitButton(
                    label = "Send",
                    onClick = {},
                    menuLabel = "More",
                    onMenuClick = {},
                    modifier = Modifier.testTag("split"),
                    emphasis = DSSplitButtonEmphasis.secondary,
                    look = DSButtonLook.own("quiet"),
                )
            }
        }
        assertTrue(height("split") > 0.dp)
    }

    @Test
    fun theSpinnerOfAMiniButtonIsAsLargeAsItsGlyph() {
        assertEquals(12f, spinnerWidth { DSButton("Save", {}, it, DSButtonEmphasis.tertiary, DSButtonSize.mini, loading = true) }, 1.5f)
    }

    @Test
    fun theSpinnerOfALargeIconButtonIsAsLargeAsItsGlyph() {
        val glyph = style.size.iconLg.value
        val drawn =
            spinnerWidth {
                DSIconButton(DSGlyph.map, "Map", {}, it, DSIconButtonEmphasis.tertiary, DSIconButtonSize.large, loading = true)
            }
        assertEquals(glyph, drawn, 1.5f)
    }

    /** The widest that the spinner of a [button] without a fill gets, over a whole turn. */
    private fun spinnerWidth(button: @Composable (Modifier) -> Unit): Float {
        rule.mainClock.autoAdvance = false
        rule.setContent { DSTheme(ringed) { button(Modifier.testTag("button")) } }
        val widest =
            (0 until 12).maxOf {
                rule.mainClock.advanceTimeBy(80)
                val pixels = rule.onNodeWithTag("button").captureToImage().toPixelMap()
                val page = pixels[0, 0]
                val drawn = (0 until pixels.width).filter { x -> (0 until pixels.height).any { y -> pixels[x, y] != page } }
                drawn.last() - drawn.first() + 1
            }
        return with(rule.density) { widest.toDp() }.value
    }
}
