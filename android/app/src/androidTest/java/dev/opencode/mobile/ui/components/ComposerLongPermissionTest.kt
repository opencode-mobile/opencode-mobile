package dev.opencode.mobile.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.OpenCodeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** #1431: a long permission request scrolls inside its card; the title and the actions stay on screen. */
class ComposerLongPermissionTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val actions = mutableListOf<OpenCodeSessionComposerAction>()

    private fun show(
        patterns: List<String> = emptyList(),
        files: List<String> = emptyList(),
        always: List<String> = listOf("node *"),
        height: Dp = 600.dp,
    ) {
        rule.setContent {
            OpenCodeTheme {
                Box(Modifier.size(width = 360.dp, height = height), contentAlignment = Alignment.BottomCenter) {
                    OpenCodeSessionComposer(
                        state =
                            OpenCodeSessionComposerState.Permission(
                                requestId = "request",
                                sessionId = "session",
                                permission = "bash",
                                patterns = patterns,
                                files = files.map { OpenCodeSessionComposerState.PermissionFile(it, additions = 1, deletions = 1) },
                                alwaysPatterns = always,
                                attribution =
                                    OpenCodeSessionComposerState.RequestAttribution(
                                        sessionId = "child",
                                        letter = "G",
                                        summary = "general · subagent wants to run",
                                    ),
                            ),
                        onAction = { actions += it },
                    )
                }
            }
        }
    }

    private fun assertTitleAndActionsShown() {
        rule.onNodeWithText("Permission requested").assertIsDisplayed()
        rule.onNodeWithContentDescription("Hide permission request").assertIsDisplayed()
        listOf("Deny", "Always", "Allow once").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun longCommand_scrollsAndKeepsTheActionsOnScreen() {
        show(patterns = listOf((1..60).joinToString("\n") { "echo line $it" }))
        assertTitleAndActionsShown()
        rule.onNodeWithText("Always allows", substring = true).assertIsNotDisplayed()
        rule.onNodeWithText("Always allows", substring = true).performScrollTo().assertIsDisplayed()
        assertTitleAndActionsShown()

        rule.onNodeWithText("Allow once").performClick()
        assertEquals(listOf(OpenCodeSessionComposerAction.AllowPermissionOnce("request", "session")), actions)
    }

    @Test
    fun manyFiles_keepTheActionsOnScreen() {
        show(files = (1..60).map { "src/file-$it.ts" })
        assertTitleAndActionsShown()
        rule.onNodeWithText("src/file-60.ts", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun longAlwaysPatterns_keepTheActionsOnScreen() {
        show(patterns = listOf("ls"), always = (1..80).map { "command-$it *" })
        assertTitleAndActionsShown()
    }

    @Test
    fun shortScreen_keepsTheActionsOnScreen() {
        show(patterns = listOf((1..60).joinToString("\n") { "echo line $it" }), height = 260.dp)
        assertTitleAndActionsShown()
    }
}
