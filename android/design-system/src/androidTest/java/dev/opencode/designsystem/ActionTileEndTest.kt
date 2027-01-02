package dev.opencode.designsystem

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSActionTile
import dev.opencode.designsystem.components.actions.DSActionTileLayout
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Where the parts of an inline Action Tile stand when a button is at its end. */
class ActionTileEndTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
    private val near = style.space.xs

    private fun show(
        width: Dp,
        size: DSButtonSize,
    ) = rule.setContent {
        DSTheme(style, dark = false) {
            DSActionTile(
                DSGlyph.map,
                LABEL,
                {},
                Modifier.width(width).testTag(TILE),
                DSActionTileLayout.inline,
            ) { DSButton("Open", {}, Modifier.testTag(BUTTON), DSButtonEmphasis.secondary, size) }
        }
    }

    private fun bounds(tag: String): DpRect = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()

    private fun words(): DpRect = rule.onNodeWithText(LABEL, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private val DpRect.middle: Dp get() = (top + bottom) / 2

    /** The middle of what is drawn between the start of the tile and its words. */
    private fun glyphMiddle(): Dp {
        val pixels = rule.onNodeWithTag(TILE).captureToImage().toPixelMap()
        return with(rule.density) {
            val across = style.space.md.roundToPx()..(style.space.md + style.size.iconLg).roundToPx()
            val rows = (0 until pixels.height).filter { y -> across.any { x -> pixels[x, y].red < 0.5f } }
            ((rows.first() + rows.last() + 1) / 2f).toDp()
        }
    }

    private fun near(
        what: String,
        expected: Dp,
        actual: Dp,
    ) = assertEquals(what, expected.value, actual.value, 1f)

    @Test
    fun aButtonBelowTheWordsLeavesTheGlyphBesideThem() {
        show(200.dp, DSButtonSize.compact)
        val tile = bounds(TILE)
        val button = bounds(BUTTON)
        assertTrue("the button is below the words", button.top >= words().bottom)
        near("glyph", words().middle, glyphMiddle())
        near("end", tile.right - near, button.right)
        near("bottom", tile.bottom - near, button.bottom)
    }

    @Test
    fun aButtonBesideTheWordsStandsCloseToTheEdgeAndDoesNotMakeTheTileTaller() {
        show(340.dp, DSButtonSize.regular)
        val tile = bounds(TILE)
        val button = bounds(BUTTON)
        near("tile", style.size.iconLg + style.space.md * 2, tile.height)
        near("button", style.size.touch - near * 2, button.height)
        near("end", tile.right - near, button.right)
        near("glyph", tile.middle, glyphMiddle())
        near("words", tile.middle, words().middle)
    }

    @Test
    fun aGridCanAskATileHowNarrowItCanBe() {
        rule.setContent {
            DSTheme(style, dark = false) {
                DSGrid(Modifier.width(340.dp)) {
                    DSActionTile(DSGlyph.map, LABEL, {}, Modifier.testTag(TILE), DSActionTileLayout.inline)
                    DSActionTile(DSGlyph.map, "Two", {}, Modifier.testTag("second"), DSActionTileLayout.inline)
                    DSActionTile(DSGlyph.map, "Three", {}, layout = DSActionTileLayout.inline) {
                        DSButton("Open", {}, Modifier.testTag(BUTTON), DSButtonEmphasis.secondary, DSButtonSize.compact)
                    }
                }
            }
        }
        near("the second tile is beside the first", bounds(TILE).top, bounds("second").top)
        assertTrue("the third tile is under them", bounds(BUTTON).top >= bounds(TILE).bottom)
        assertTrue("a row is only as tall as its words: ${bounds(TILE).height}", bounds(TILE).height < 80.dp)
    }

    private companion object {
        const val LABEL = "Plan a trip"
        const val TILE = "tile"
        const val BUTTON = "button"
    }
}
