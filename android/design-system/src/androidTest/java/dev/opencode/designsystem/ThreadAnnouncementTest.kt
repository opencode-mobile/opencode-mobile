package dev.opencode.designsystem

import android.view.accessibility.AccessibilityEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSChatMessage
import dev.opencode.designsystem.components.data.DSChatMessageKind
import dev.opencode.designsystem.components.data.DSChatMessageState
import dev.opencode.designsystem.components.data.DSChatThread
import dev.opencode.designsystem.components.data.DSChatThreadItem
import dev.opencode.designsystem.components.data.DSChatThreadStart
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** What the system's accessibility service is sent when messages come to a Chat Thread. */
class ThreadAnnouncementTest {
    @get:Rule
    val rule = createComposeRule()

    private val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val heard = CopyOnWriteArrayList<String>()
    private var keys by mutableStateOf(emptyList<String>())
    private var start by mutableStateOf(DSChatThreadStart.bottom)
    private var end = 0

    /** Announcements, and changes of a live region, since a reader hears both. */
    @Before
    fun listen() =
        automation.setOnAccessibilityEventListener { event ->
            when (event.eventType) {
                AccessibilityEvent.TYPE_ANNOUNCEMENT -> heard += event.text.joinToString("")
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ->
                    event.contentDescription?.takeIf { it.startsWith("Robin") || it.startsWith("Said") }?.let { heard += it.toString() }
            }
        }

    @After
    fun stop() = automation.setOnAccessibilityEventListener(null)

    /** A key that ends in "…" is a message that is still being written. */
    private fun item(key: String): DSChatThreadItem {
        val name = key.removeSuffix("…")
        val works = name != key
        return DSChatThreadItem.Message(name, DSChatMessageKind.reply, "Robin", announcement = "Said $name".takeUnless { works }) {
            DSChatMessage(
                text = "Words of $name",
                kind = DSChatMessageKind.reply,
                sender = "Robin",
                state = if (works) DSChatMessageState.working else DSChatMessageState.enabled,
            )
        }
    }

    private fun show() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            DSTheme(style) {
                key(start) {
                    val thread = @androidx.compose.runtime.Composable { DSChatThread(keys.map(::item), "New", start = start) }
                    if (start == DSChatThreadStart.top) {
                        // The end of the thread is far out of view.
                        Box(Modifier.height(120.dp).verticalScroll(rememberScrollState())) { thread() }
                    } else {
                        Box(Modifier.height(300.dp)) { thread() }
                    }
                }
            }
        }
    }

    /** What is heard for these steps. A last announcement of the test's own comes after all that the thread has sent. */
    private fun heardFor(vararg steps: List<String>): List<String> {
        rule.runOnIdle { keys = steps.first() }
        rule.waitForIdle()
        mark()
        heard.clear()
        steps.drop(1).forEach {
            rule.runOnIdle { keys = it }
            rule.waitForIdle()
        }
        mark()
        return heard.filter { !it.startsWith("mark") }
    }

    private fun mark() {
        val word = "mark ${end++}"
        rule.waitForIdle()
        rule.runOnUiThread {
            @Suppress("DEPRECATION")
            rule.activityView().announceForAccessibility(word)
        }
        rule.waitUntil(WAIT) { word in heard }
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.activityView() =
        (this as androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>).activity.window.decorView

    @Test
    fun everyMessageIsSaidOnceWhereverTheThreadStarts() {
        show()
        for (place in DSChatThreadStart.entries) {
            fun check(
                what: String,
                said: List<String>,
                vararg steps: List<String>,
            ) {
                // A new thread for each.
                rule.runOnIdle { keys = emptyList() }
                rule.runOnIdle { start = DSChatThreadStart.entries.first { it != place } }
                rule.waitForIdle()
                rule.runOnIdle {
                    keys = steps.first()
                    start = place
                }
                assertEquals("$what, $place", said.map { "Said $it" }, heardFor(*steps))
            }
            val old = (1..9).map { "old $it" }
            check("the first of an empty thread", listOf("a"), emptyList(), listOf("a"))
            check("two at once", listOf("a", "b"), old, old + "a" + "b")
            check("one whole and one not", listOf("a", "b"), old, old + "a" + "b…", old + "a" + "b")
            check("two overlapping", listOf("b", "a"), old, old + "a…" + "b…", old + "a…" + "b", old + "a" + "b")
            check("two right after each other", listOf("a", "b"), old, old + "a", old + "a" + "b")
            check("history", emptyList(), old, listOf("older", "oldest") + old)
        }
    }

    private companion object {
        const val WAIT = 5_000L
    }
}
