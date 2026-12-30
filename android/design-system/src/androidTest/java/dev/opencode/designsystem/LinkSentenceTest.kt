package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.actions.DSLinkEmphasis
import dev.opencode.designsystem.components.actions.DSLinkPlacement
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The words round an inline link, and the link in them. */
class LinkSentenceTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).styles.first()
    private lateinit var colors: DSColors

    private fun sentence(): TextLayoutResult {
        rule.waitForIdle()
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("link").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    /** Whether letters are drawn in this colour: their stems have it in full. */
    private fun isDrawn(color: Color): Boolean {
        val pixels = rule.onNodeWithTag("link").captureToImage().toPixelMap()
        return (0 until pixels.height).any { y -> (0 until pixels.width).any { x -> pixels[x, y] == color } }
    }

    @Test
    fun unlessSaidTheSentenceIsBodyInTheDefaultTone() {
        var body = style.type.body
        rule.setContent {
            DSTheme(style) {
                colors = DSTheme.colors
                body = DSTheme.type.body
                DSLink("Pick another", {}, Modifier.testTag("link"), DSLinkPlacement.inline, before = "Not your jar? ")
            }
        }
        val drawn = sentence().layoutInput.style
        assertEquals(body.text.fontSize, drawn.fontSize)
        assertEquals(colors.text, drawn.color)
    }

    @Test
    fun theToneColoursTheWordsAndNotTheLink() {
        var tone by mutableStateOf(DSTextTone.default)
        var emphasis by mutableStateOf(DSLinkEmphasis.default)
        rule.setContent {
            DSTheme(style) {
                colors = DSTheme.colors
                Box(Modifier.background(colors.bg)) {
                    DSLink(
                        "Pick another",
                        {},
                        Modifier.testTag("link"),
                        DSLinkPlacement.inline,
                        emphasis,
                        before = "Not your jar? ",
                        sentenceRole = DSTextRole.display,
                        sentenceTone = tone,
                    )
                }
            }
        }
        rule.waitForIdle()
        val tones = listOf(DSTextTone.default to colors.text, DSTextTone.muted to colors.textMuted, DSTextTone.danger to colors.dangerText)
        val links = listOf(DSLinkEmphasis.default to colors.accentText, DSLinkEmphasis.quiet to colors.textMuted)
        links.forEach { (kind, own) ->
            tones.forEach { (of, words) ->
                emphasis = kind
                tone = of
                assertEquals("$kind in $of", words, sentence().layoutInput.style.color)
                assertTrue("the words of $kind in $of", isDrawn(words))
                assertTrue("the link of $kind in $of", isDrawn(own))
            }
        }
    }
}
