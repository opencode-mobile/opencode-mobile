package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSChatMessage
import dev.opencode.designsystem.components.data.DSChatMessageKind
import dev.opencode.designsystem.components.data.DSChatThread
import dev.opencode.designsystem.components.data.DSChatThreadEarlier
import dev.opencode.designsystem.components.data.DSChatThreadItem
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** A Chat Thread that opens in the middle stays there when a keyboard is taken up or left. */
class ThreadOpensAtTest {
    @get:Rule
    val rule = createComposeRule()

    private class Mode : InputModeManager {
        override var inputMode by mutableStateOf(InputMode.Touch)

        @ExperimentalComposeUiApi
        override fun requestInputMode(inputMode: InputMode): Boolean = false
    }

    @Test
    fun aKeyboardMovesNothing() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        val mode = Mode()
        var last by mutableStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalInputModeManager provides mode) {
                DSTheme(style) {
                    key(last) {
                        val items =
                            remember {
                                (1..last).map {
                                    DSChatThreadItem.Message("$it", DSChatMessageKind.reply, "Robin") { _ ->
                                        DSChatMessage(Modifier.testTag("message $it"), text = "Message $it")
                                    }
                                }
                            }
                        Box(Modifier.height(300.dp).testTag("page")) {
                            DSChatThread(items, "New", earlier = DSChatThreadEarlier("Earlier") {}, newBelow = true, opensAt = "2")
                        }
                    }
                }
            }
        }

        fun top() =
            rule
                .onNodeWithTag("message 2", useUnmergedTree = true)
                .fetchSemanticsNode()
                .positionInRoot.y / rule.density.density
        val seen = mutableListOf<String>()
        var first = 0f
        for (start in listOf(InputMode.Touch, InputMode.Keyboard)) {
            for (count in listOf(6, 7, 9)) {
                last = 0
                mode.inputMode = start
                rule.waitForIdle()
                last = count
                rule.waitForIdle()
                if (seen.isEmpty()) first = top()
                repeat(3) {
                    seen += "$count from $start in ${mode.inputMode}: ${runCatching { top() }.getOrNull()}"
                    mode.inputMode = if (mode.inputMode == InputMode.Touch) InputMode.Keyboard else InputMode.Touch
                    rule.waitForIdle()
                }
            }
        }
        assertEquals(seen.joinToString("\n"), emptyList<String>(), seen.filter { !it.endsWith(": $first") })
        // At the end the button that leads there goes.
        rule.onNodeWithContentDescription("New").assertExists()
        rule.onNodeWithTag("page").performTouchInput { swipeUp() }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("New").assertDoesNotExist()
    }
}
