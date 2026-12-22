package dev.opencode.voiceengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pause detector's spans from per-window speech probabilities, without the native model. */
class SpanTrackerTest {
    private val window = PauseDetector.WINDOW
    private val rate = VoiceEngine.SAMPLE_RATE

    private fun windows(seconds: Double) = (seconds * rate / window).toInt()

    /** Feeds [p] for [seconds] of windows, [chunk] windows at a time, and returns the spans that closed. */
    private fun SpanTracker.feed(
        seconds: Double,
        p: Float,
        chunk: Int = 5,
    ): List<SpeechSpan> {
        val spans = mutableListOf<SpeechSpan>()
        var left = windows(seconds)
        while (left > 0) {
            val n = minOf(chunk, left)
            spans += accept(n * window, FloatArray(n) { p })
            left -= n
        }
        return spans
    }

    @Test
    fun aPauseOfASecondClosesTheSpeechBeforeIt() {
        val tracker = SpanTracker()
        assertTrue(tracker.feed(0.5, 0.05f).isEmpty())
        assertTrue(tracker.feed(2.0, 0.95f).isEmpty())
        // Less than the pause: still one stretch.
        assertTrue(tracker.feed(0.6, 0.05f).isEmpty())
        assertTrue(tracker.feed(1.0, 0.9f).isEmpty())
        val spans = tracker.feed(1.2, 0.05f)
        assertEquals(1, spans.size)
        val span = spans.single()
        // Starts two windows before the first speech, ends where the closing pause began.
        assertEquals(windows(0.5).toLong() * window - 2 * window, span.start)
        assertEquals((windows(0.5) + windows(2.0) + windows(0.6) + windows(1.0)).toLong() * window, span.end)
        assertTrue(span.heard >= span.end + rate)
        assertTrue(span.heard <= tracker.heard)
    }

    @Test
    fun aClickShorterThanAQuarterSecondIsNotSpeech() {
        val tracker = SpanTracker()
        tracker.feed(0.1, 0.99f)
        assertTrue(tracker.feed(2.0, 0.01f).isEmpty())
    }

    @Test
    fun speechPastTwelveSecondsClosesAtTheNextShortDip() {
        val tracker = SpanTracker()
        assertTrue(tracker.feed(13.0, 0.95f).isEmpty())
        // 0.85 counts as speech before 12 s, but past it anything below 0.9 for 0.1 s ends the stretch.
        val spans = tracker.feed(0.2, 0.85f)
        assertEquals(1, spans.size)
        assertEquals(windows(13.0).toLong() * window, spans.single().end)
        // The next stretch starts afresh.
        assertTrue(tracker.feed(1.0, 0.95f).isEmpty())
        assertEquals(1, tracker.feed(1.1, 0.0f).size)
    }
}
