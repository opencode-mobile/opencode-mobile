package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSChatMessage
import dev.opencode.designsystem.components.data.DSChatMessageGroup
import dev.opencode.designsystem.components.data.DSChatMessageKind
import dev.opencode.designsystem.components.data.DSChatThread
import dev.opencode.designsystem.components.data.DSChatThreadItem
import dev.opencode.designsystem.components.data.DSChatThreadStart
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The avatar and the lines of a group in a Chat Thread. */
class GroupAvatarTest {
    @get:Rule
    val rule = createComposeRule()

    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private var scale by mutableStateOf(1f)
    private var wide by mutableStateOf(320)
    private var words by mutableStateOf("Yes")

    private fun show(items: () -> List<DSChatThreadItem>) {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalLayoutDirection provides direction, LocalDensity provides Density(density, scale)) {
                DSTheme(style) {
                    Box(Modifier.width(wide.dp).testTag("page")) { DSChatThread(items(), "New", start = DSChatThreadStart.top) }
                }
            }
        }
    }

    /** How far the content of a message is from the side where the thread starts. */
    private fun indent(tag: String): Float {
        val page = rule.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot
        val part = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return (if (direction == LayoutDirection.Ltr) part.left - page.left else page.right - part.right) / rule.density.density
    }

    @Test
    fun theRestOfAGroupKeepsTheRoomOfTheFirstAvatar() {
        show {
            listOf("one", "two", "three").map { key ->
                val avatar = @androidx.compose.runtime.Composable { Box(Modifier.size(32.dp).testTag("avatar")) }
                DSChatThreadItem.Message(key, DSChatMessageKind.received, "Robin", avatar = avatar.takeIf { key == "one" }) { group ->
                    DSChatMessage(
                        text = words,
                        kind = DSChatMessageKind.received,
                        group = group,
                        content = { Box(Modifier.size(8.dp).testTag(key)) },
                    )
                }
            }
        }
        for (way in LayoutDirection.entries) {
            direction = way
            scale = 1f
            wide = 320
            words = "Yes"
            rule.waitForIdle()
            rule.onAllNodesWithTag("avatar", useUnmergedTree = true).assertCountEquals(1)
            assertEquals("$way, the avatar at the side", 0f, indent("avatar"), 1f)
            assertTrue("$way, room for it: ${indent("one")}", indent("one") > 40f)
            assertEquals("$way, the second", indent("one"), indent("two"), 0.5f)
            assertEquals("$way, the third", indent("one"), indent("three"), 0.5f)
            // Now it stands above the words, and nothing needs its room.
            scale = 2f
            wide = 240
            words = "Neighbourhoodwide"
            rule.waitForIdle()
            assertTrue("$way, no room beside: ${indent("one")}", indent("one") < 32f)
            assertEquals("$way, the second at 200%", indent("one"), indent("two"), 0.5f)
            assertEquals("$way, the third at 200%", indent("one"), indent("three"), 0.5f)
        }
    }

    @Test
    fun aReplyIsAloneWhateverItIsTold() {
        show {
            listOf("one", "two").map { key ->
                DSChatThreadItem.Message(key, DSChatMessageKind.reply, "Robin", group = DSChatMessageGroup.middle) {
                    // As the caller says it, and not as the thread does.
                    DSChatMessage(
                        Modifier.testTag(key),
                        text = "Words $key",
                        kind = DSChatMessageKind.reply,
                        group = DSChatMessageGroup.middle,
                        sender = "Robin $key",
                        time = "9:41 $key",
                        status = "Delivered $key",
                    )
                }
            }
        }
        for (part in listOf("Robin", "9:41", "Delivered")) rule.onNodeWithText("$part two", useUnmergedTree = true).assertExists()
        val one = rule.onNodeWithTag("one").fetchSemanticsNode().boundsInRoot
        val two = rule.onNodeWithTag("two").fetchSemanticsNode().boundsInRoot
        val gap =
            DSLibrary
                .load(InstrumentationRegistry.getInstrumentation().targetContext)
                .style("opencode")
                .space.xl
        assertEquals("the gap between groups", gap.value, (two.top - one.bottom) / rule.density.density, 0.5f)
    }
}
