package dev.opencode.mobile.ui.components

import androidx.compose.ui.graphics.Color
import dev.opencode.mobile.ui.sessionchat.dictation.spliceDictationText
import org.junit.Assert.assertEquals
import org.junit.Test

class DictationRecordingTextTest {
    private val recording = DictationRecording(id = 1, text = "Run the tests.", durationSeconds = 2.0)

    private fun text(
        heard: String,
        before: String = "",
        after: String = "",
        recordings: List<DictationRecording> = emptyList(),
        listening: String? = "Listening…",
    ) = dictationRecordingText(
        recordings = recordings,
        take = DictationTake(id = 9, committed = heard, startedAtEpochMs = 0),
        draftBefore = before,
        draftAfter = after,
        listening = listening,
        strong = Color.White,
        base = Color.White,
        weak = Color.Gray,
    )

    @Test
    fun dictationContinuesTheDraftAtTheCursor() {
        assertEquals("I had never seen it Listening…", text("seen it", before = "I had never").text.text)
        assertEquals(
            spliceDictationText("Hello there", 5, "big").first,
            text("big", before = "Hello", after = " there", listening = null).text.text,
        )
        assertEquals("Hi\nbig", text("big", before = "Hi\n", listening = null).text.text)
    }

    @Test
    fun listeningTakesItsOwnLineUntilSomethingIsHeard() {
        assertEquals("I had never \nListening…", text("", before = "I had never").text.text)
        assertEquals("Hi\nListening…", text("", before = "Hi\n").text.text)
        assertEquals("Run the tests.\nListening…", text("", recordings = listOf(recording)).text.text)
        assertEquals("Listening…", text("").text.text)
        assertEquals("Fix the Listening… please", text("", before = "Fix the", after = " please").text.text)
    }

    @Test
    fun theLiveEndStopsBeforeTheRestOfTheDraft() {
        val result = text("big", before = "Hello", after = " there", listening = null)
        assertEquals("Hello big", result.text.text.take(result.liveEnd))
    }

    @Test
    fun recordingSpansStartAfterTheDraft() {
        val lead = dictationDraftLead("Hello")
        assertEquals(listOf(DictationSpan(1, 6, 20)), dictationSpans(listOf(recording), start = lead.length))
    }
}
