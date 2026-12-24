package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.OpenCodeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DictationTranscriptFollowTest {
    @get:Rule
    val rule = createComposeRule()

    private var words by mutableIntStateOf(10)

    private val range get() = rule.onNode(hasScrollAction()).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    private val offset get() = rule.runOnIdle { range.value() }
    private val end get() = rule.runOnIdle { range.maxValue() }

    @Test
    fun recording_staysAtTheEndUnlessTheUserScrollsBack() {
        rule.setContent {
            OpenCodeTheme {
                DictationRecordingTranscript(
                    recordings = emptyList(),
                    take = DictationTake(id = 1, committed = (1..words).joinToString(" ") { "word$it" }, startedAtEpochMs = 0),
                    transcribing = false,
                    modifier = Modifier.width(320.dp),
                )
            }
        }
        listOf(60, 90, 120).forEach { count ->
            rule.runOnIdle { words = count }
            assertTrue(end > 0f)
            assertEquals(end, offset, 1f)
        }

        rule.onNode(hasScrollAction()).performTouchInput { swipeDown() }
        val scrolledBack = offset
        assertTrue(scrolledBack < end)
        rule.runOnIdle { words = 160 }
        assertEquals(scrolledBack, offset, 1f)

        repeat(4) { rule.onNode(hasScrollAction()).performTouchInput { swipeUp() } }
        rule.runOnIdle { words = 200 }
        assertEquals(end, offset, 1f)
    }
}
