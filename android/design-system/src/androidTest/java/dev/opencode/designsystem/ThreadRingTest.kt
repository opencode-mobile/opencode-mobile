package dev.opencode.designsystem

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSChatMessage
import dev.opencode.designsystem.components.data.DSChatMessageAction
import dev.opencode.designsystem.components.data.DSChatMessageKind
import dev.opencode.designsystem.components.data.DSChatThread
import dev.opencode.designsystem.components.data.DSChatThreadItem
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A Chat Thread shows the whole focus ring of a button at its edge, in both reading directions. */
class ThreadRingTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theRingAtTheEdgeOfTheListIsWhole() {
        val style =
            DSLibrary
                .load(InstrumentationRegistry.getInstrumentation().targetContext)
                .style("opencode")
                // OpenCode's own ring lies inside, where no list can cut it.
                .withSettings(mapOf("focusRing" to mapOf("place" to "outside")))
        var direction by mutableStateOf(LayoutDirection.Ltr)
        var kind by mutableStateOf(DSChatMessageKind.reply)
        rule.setContent {
            DSTheme(style, dark = false) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Box(
                        Modifier
                            .testTag("page")
                            .background(Color.White)
                            .width(380.dp)
                            .height(300.dp)
                            .padding(ROOM.dp),
                    ) {
                        val copy = DSChatMessageAction("Copy", DSGlyph.copy) {}
                        val item =
                            DSChatThreadItem.Message(
                                "a",
                                kind,
                                "Robin",
                            ) { DSChatMessage(text = "Hello", kind = kind, actions = listOf(copy)) }
                        DSChatThread(listOf(item), "New")
                    }
                }
            }
        }
        for (way in LayoutDirection.entries) {
            for (whose in listOf(DSChatMessageKind.reply, DSChatMessageKind.sent)) {
                direction = way
                kind = whose
                var steps = 0
                do {
                    InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
                    rule.waitForIdle()
                } while (rule.onAllNodes(COPY and isFocused()).fetchSemanticsNodes().isEmpty() && steps++ < 12)
                val node = rule.onNode(COPY and isFocused()).fetchSemanticsNode()
                val button = Rect(node.positionInRoot, node.size.toSize())
                val page = rule.onNodeWithTag("page").captureToImage().toPixelMap()
                val near = (6 * rule.density.density).toInt()

                fun isDrawn(
                    dx: Int,
                    dy: Int,
                ) = (2..near).any { by ->
                    val x = button.center.x + dx * (button.width / 2 + by)
                    val y = button.center.y + dy * (button.height / 2 + by)
                    page[x.toInt(), y.toInt()] != Color.White
                }
                val sides = listOf("left" to isDrawn(-1, 0), "right" to isDrawn(1, 0), "top" to isDrawn(0, -1), "bottom" to isDrawn(0, 1))
                assertTrue("$way $whose: $sides", sides.all { it.second })
            }
        }
    }

    private companion object {
        const val ROOM = 24
        val COPY = hasContentDescription("Copy") or hasText("Copy")
    }
}
