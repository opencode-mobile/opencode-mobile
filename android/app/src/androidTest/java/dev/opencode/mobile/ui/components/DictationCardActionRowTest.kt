package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.opencode.mobile.theme.OpenCodeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The card's hosts dock it to the bottom of the screen, so its action row must stay where it is
 * while the card changes height above it, and a header that is fading out keeps what it showed.
 */
class DictationCardActionRowTest {
    @get:Rule
    val rule = createComposeRule()

    private val take = DictationTake(id = 1, startedAtEpochMs = 0, endedAtEpochMs = 3_000)
    private val recording = DictationRecording(id = 1, text = "Open a pull request", durationSeconds = 3.0)
    private val transcribing = ComposerDictationUiState(phase = ComposerDictationPhase.Transcribing, take = take)
    private val review = ComposerDictationUiState(phase = ComposerDictationPhase.Review, recordings = listOf(recording))
    private val recordingMore =
        ComposerDictationUiState(
            phase = ComposerDictationPhase.Recording,
            recordings = listOf(recording),
            take = DictationTake(id = 2, startedAtEpochMs = 0),
        )
    private val stopped =
        ComposerDictationUiState(
            phase = ComposerDictationPhase.Unavailable(OpenCodeDictationUnavailableReason.RecognizerError),
            recordings = listOf(recording),
        )

    private var state by mutableStateOf(transcribing)

    private fun bounds(tag: String) = rule.onNodeWithTag(tag).getBoundsInRoot()

    private val rowTop get() = bounds("dictationActionRow").top.value
    private val cardHeight get() = bounds("card").height.value

    private fun showDockedCard() {
        // The dot field animates for as long as it shows, so the tests step the clock themselves.
        rule.mainClock.autoAdvance = false
        rule.setContent {
            OpenCodeTheme {
                Box(Modifier.width(360.dp).height(640.dp), contentAlignment = Alignment.BottomStart) {
                    OpenCodeDictationCard(
                        state = state,
                        elapsedSeconds = 3,
                        actions = OpenCodeDictationCardActions(),
                        modifier = Modifier.testTag("card"),
                    )
                }
            }
        }
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
    }

    @Test
    fun actionRowStaysPutWhileTheDockedCardChangesHeight() {
        showDockedCard()
        val docked = rowTop

        listOf(review, recordingMore, stopped, review).forEach { next ->
            val heightBefore = cardHeight
            rule.runOnUiThread { state = next }
            repeat(60) { frame ->
                rule.mainClock.advanceTimeByFrame()
                assertEquals("frame $frame of the change to ${next.phase}", docked, rowTop, 0.5f)
            }
            assertTrue("the card changed height on the way to ${next.phase}", cardHeight != heightBefore)
        }
    }

    @Test
    fun headerOnItsWayOutKeepsItsStatus() {
        showDockedCard()
        listOf(review, stopped).forEach { next ->
            rule.runOnUiThread { state = transcribing }
            repeat(60) { rule.mainClock.advanceTimeByFrame() }
            rule.runOnUiThread { state = next }
            rule.mainClock.advanceTimeByFrame()
            // Still fading: it must not turn into "Recording" for the frames it has left.
            rule.onNodeWithContentDescription("Transcribing").assertExists()
            rule.onNodeWithContentDescription("Recording").assertDoesNotExist()
            repeat(60) { rule.mainClock.advanceTimeByFrame() }
            rule.onNodeWithContentDescription("Transcribing").assertDoesNotExist()
        }
    }
}
