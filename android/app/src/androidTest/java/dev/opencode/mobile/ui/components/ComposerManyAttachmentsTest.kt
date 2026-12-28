package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.opencode.mobile.theme.OpenCodeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ComposerManyAttachmentsTest {
    @get:Rule
    val rule = createComposeRule()

    private var count by mutableIntStateOf(14)
    private var height by mutableStateOf(600.dp)

    private fun show() {
        rule.setContent {
            OpenCodeTheme {
                Box(Modifier.size(width = 360.dp, height = height).testTag("screen"), contentAlignment = Alignment.BottomCenter) {
                    OpenCodeSessionComposer(
                        state =
                            OpenCodeSessionComposerState.Prompt(
                                text = "",
                                attachments =
                                    (1..count).map {
                                        OpenCodeAttachmentPresentation("$it", "shot-$it.png", OpenCodeAttachmentVariant.Image)
                                    },
                                selectedModelLabel = "Model",
                                selectedModeLabel = "Build",
                                selectedVariantLabel = "Default",
                                showVariant = false,
                                sendEnabled = true,
                                showStop = false,
                                stopEnabled = false,
                            ),
                        onAction = {},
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
    fun manyAttachments_scrollAndKeepTheInputOnScreen() {
        show()
        assertInputAndButtonsShown()
        rule.onNodeWithText("shot-1.png").assertIsDisplayed()
        rule.onNodeWithText("shot-14.png").assertIsNotDisplayed()

        rule.onNodeWithText("shot-14.png").performScrollTo().assertIsDisplayed()
        assertInputAndButtonsShown()
    }

    @Test
    fun shortScreen_shrinksTheAttachmentsFirst() {
        height = 220.dp
        show()
        assertInputAndButtonsShown()
        val tray = rule.onNodeWithTag("sessionComposerAttachments").getUnclippedBoundsInRoot().height
        assertTrue("tray was $tray", tray < 100.dp)
    }

    @Test
    fun addingAnAttachment_scrollsToIt() {
        show()
        rule.runOnIdle { count = 15 }
        rule.onNodeWithText("shot-15.png").assertIsDisplayed()
    }
}
