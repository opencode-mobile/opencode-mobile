package dev.opencode.mobile.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.opencode.mobile.theme.OpenCodeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ComposerManyAttachmentsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var attachments by mutableStateOf(shots(14))
    private var height by mutableStateOf(600.dp)

    private fun shots(count: Int) =
        (1..count).map { OpenCodeAttachmentPresentation("$it", "shot-$it.png", OpenCodeAttachmentVariant.Image) }

    private fun show() {
        rule.setContent {
            OpenCodeTheme {
                Box(Modifier.size(width = 360.dp, height = height).testTag("screen"), contentAlignment = Alignment.BottomCenter) {
                    OpenCodeSessionComposer(
                        state =
                            OpenCodeSessionComposerState.Prompt(
                                text = "",
                                attachments = attachments,
                                selectedModelLabel = "Model",
                                selectedModeLabel = "Build",
                                selectedVariantLabel = "Default",
                                showVariant = false,
                                sendEnabled = true,
                                showStop = false,
                                stopEnabled = false,
                            ),
                        onAction = { action ->
                            when (action) {
                                is OpenCodeSessionComposerAction.RemoveAttachment ->
                                    attachments = attachments.filterNot { it.id == action.id }
                                OpenCodeSessionComposerAction.RemoveAllAttachments -> attachments = emptyList()
                                else -> Unit
                            }
                        },
                    )
                }
            }
        }
    }

    private fun assertInputAndButtonsShown() {
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
        rule.onNodeWithContentDescription("Send").assertIsDisplayed()
        rule.onNodeWithContentDescription("Add attachment").assertIsDisplayed()
    }

    @Test
    fun manyAttachments_keepTheInputOnScreenAndOpenInFull() {
        show()
        assertInputAndButtonsShown()
        rule.onNodeWithContentDescription("Remove shot-4.png").assertIsDisplayed()
        rule.onNodeWithContentDescription("Remove shot-5.png").assertDoesNotExist()

        rule.onNodeWithContentDescription("Show all, 14 attachments").performClick()
        rule.onNodeWithText("14 attachments").assertIsDisplayed()
        rule.onNodeWithContentDescription("Remove shot-14.png").performScrollTo().performClick()
        rule.onNodeWithText("13 attachments").assertIsDisplayed()
    }

    @Test
    fun fewAttachments_showInFull() {
        attachments = shots(5)
        show()
        rule.onNodeWithContentDescription("Remove shot-5.png").performClick()
        rule.onNodeWithContentDescription("Remove shot-5.png").assertDoesNotExist()
        rule.onNodeWithContentDescription("Remove shot-4.png").assertIsDisplayed()
    }

    @Test
    fun shortScreen_shrinksTheAttachmentsFirst() {
        height = 190.dp
        show()
        assertInputAndButtonsShown()
        val tray = rule.onNodeWithTag("sessionComposerAttachments").getUnclippedBoundsInRoot().height
        assertTrue("tray was $tray", tray < 56.dp)
    }

    @Test
    fun removeAll_asksFirstAndClosesTheSheet() {
        show()
        rule.onNodeWithContentDescription("Show all, 14 attachments").performClick()
        rule.onNodeWithText("Remove all").performClick()
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(14, attachments.size)

        rule.onNodeWithText("Remove all").performClick()
        // The confirming button is in the dialog, over the sheet's own "Remove all".
        rule.onAllNodesWithText("Remove all").onLast().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Remove all").fetchSemanticsNodes().isEmpty() }
        assertEquals(0, attachments.size)
        assertInputAndButtonsShown()
    }
}
