package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSChatMessage
import dev.opencode.designsystem.components.data.DSChatMessageKind
import dev.opencode.designsystem.components.data.DSMarkdownBlock
import dev.opencode.designsystem.components.data.DSMarkdownDirection
import dev.opencode.designsystem.components.data.DSMarkdownDocument
import dev.opencode.designsystem.components.data.DSMarkdownInline
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The words of a message start where their language does. All else of it stands where the app's does. */
class MessageDirectionTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
    private var app by mutableStateOf(LayoutDirection.Ltr)
    private var kind by mutableStateOf(DSChatMessageKind.sent)
    private var words by mutableStateOf("")
    private var isDocument by mutableStateOf(false)

    private fun box(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun text(text: String) = rule.onNodeWithText(text, useUnmergedTree = true)

    private fun show() =
        rule.setContent {
            DSTheme(style) {
                CompositionLocalProvider(LocalLayoutDirection provides app) {
                    Box(Modifier.width(360.dp).testTag("thread")) {
                        val document =
                            DSMarkdownDocument(
                                listOf(DSMarkdownBlock.Paragraph(listOf(DSMarkdownInline.Text(words)))),
                                if (words == ARABIC) DSMarkdownDirection.rtl else DSMarkdownDirection.ltr,
                            )
                        DSChatMessage(
                            text = words.takeIf { !isDocument },
                            document = document.takeIf { isDocument },
                            kind = kind,
                            time = "9:41",
                            status = "Read",
                            // Wider than the words, so that these have a side to stand at.
                            attachments = { Box(Modifier.size(200.dp, 20.dp).testTag("picture")) },
                        )
                    }
                }
            }
        }

    @Test
    fun theWordsStartWhereTheirLanguageDoes() {
        show()
        for (direction in LayoutDirection.entries) {
            for (message in DSChatMessageKind.entries) {
                for (sample in listOf(ENGLISH, ARABIC, NUMBER, MIXED)) {
                    app = direction
                    kind = message
                    words = sample
                    rule.waitForIdle()
                    val what = "$sample as $message in $direction"
                    val rtl =
                        when (sample) {
                            ARABIC -> true
                            NUMBER -> direction == LayoutDirection.Rtl
                            else -> false
                        }
                    val lines = mutableListOf<TextLayoutResult>()
                    text(sample).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(lines) }
                    val expected = if (rtl) ResolvedTextDirection.Rtl else ResolvedTextDirection.Ltr
                    repeat(lines.single().lineCount) { line ->
                        assertEquals(what, expected, lines.single().getParagraphDirection(lines.single().getLineStart(line)))
                    }
                    val at = text(sample).getUnclippedBoundsInRoot()
                    val thread = box("thread")
                    val picture = box("picture")
                    val room = if (message == DSChatMessageKind.reply) thread else picture
                    if (rtl) {
                        assertEquals(
                            what,
                            room.right.value,
                            at.right.value,
                            1f,
                        )
                    } else {
                        assertEquals(what, room.left.value, at.left.value, 1f)
                    }
                    // The bubble, its other parts and the line under it.
                    val atRight = (message == DSChatMessageKind.sent) == (direction == LayoutDirection.Ltr)
                    assertEquals(what, atRight, (picture.left + picture.right) / 2 > 180.dp)
                    val time = text("9:41").getUnclippedBoundsInRoot()
                    val status = text("Read").getUnclippedBoundsInRoot()
                    assertEquals(what, direction == LayoutDirection.Ltr, time.left < status.left)
                }
            }
        }
    }

    @Test
    fun aDocumentStartsWhereItsLanguageDoes() {
        show()
        isDocument = true
        for (direction in LayoutDirection.entries) {
            for (sample in listOf(ENGLISH, ARABIC)) {
                app = direction
                words = sample
                rule.waitForIdle()
                val at = text(sample).getUnclippedBoundsInRoot()
                val picture = box("picture")
                val what = "$sample in $direction"
                if (sample ==
                    ARABIC
                ) {
                    assertEquals(what, picture.right.value, at.right.value, 1f)
                } else {
                    assertEquals(what, picture.left.value, at.left.value, 1f)
                }
            }
        }
    }

    private companion object {
        const val ENGLISH = "On time"
        const val ARABIC = "\u0627\u0644\u0645\u064a\u0646\u0627\u0621"
        const val NUMBER = "123 456?"
        const val MIXED = "Ferry\n\u0627\u0644\u0645\u064a\u0646\u0627\u0621"
    }
}
