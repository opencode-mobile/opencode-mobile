package dev.opencode.hexcode.home

import dev.opencode.voiceengine.Detected
import dev.opencode.voiceengine.PauseDetector
import dev.opencode.voiceengine.SpeechSpan
import dev.opencode.voiceengine.VoiceEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

/**
 * A long take made of the speech model lab's clips (shared/voice-engine, the bundled "technical" set), cut as it would
 * be while held: what the engine is given in parts is the take's audio, all of it and nothing twice, cut only where
 * nobody is speaking, and what is left for after release is short however long the take.
 */
class LongTakeFixtureTest {
    private val rate = VoiceEngine.SAMPLE_RATE
    private val window = PauseDetector.WINDOW

    private fun clip(name: String): FloatArray {
        val lab = File("../../shared/voice-engine/adapter/android/src/main/assets/lab")
        return VoiceEngine.readWav(File(lab, "$name.wav"))
    }

    private fun rms(
        samples: FloatArray,
        from: Int,
        to: Int,
    ): Float {
        var sum = 0.0
        for (i in from until to) sum += samples[i] * samples[i]
        return sqrt(sum / (to - from)).toFloat()
    }

    /**
     * Stands in for the pause detector, by loudness: a window is speech when its RMS is over [QUIET], and a stretch of
     * speech closes after [PauseDetector.MIN_SILENCE_S] of quiet, as the detector's does.
     */
    private class LoudnessPauses : Pauses {
        private var heard = 0L
        private var pending = FloatArray(0)
        private var speechStart = -1L
        private var speechEnd = -1L

        override fun accept(samples: FloatArray): Detected {
            val all = pending + samples
            val whole = all.size / PauseDetector.WINDOW
            val probabilities = FloatArray(whole)
            val spans = mutableListOf<SpeechSpan>()
            for (i in 0 until whole) {
                var sum = 0.0
                for (j in i * PauseDetector.WINDOW until (i + 1) * PauseDetector.WINDOW) sum += all[j] * all[j]
                val speech = sqrt(sum / PauseDetector.WINDOW) > QUIET
                probabilities[i] = if (speech) 0.95f else 0.05f
                val at = heard + PauseDetector.WINDOW
                if (speech) {
                    if (speechStart < 0) speechStart = heard
                    speechEnd = at
                } else if (speechStart >= 0 && at - speechEnd >= PauseDetector.MIN_SILENCE_S * VoiceEngine.SAMPLE_RATE) {
                    spans += SpeechSpan(speechStart, speechEnd, at)
                    speechStart = -1
                }
                heard = at
            }
            pending = all.copyOfRange(whole * PauseDetector.WINDOW, all.size)
            return Detected(spans, probabilities)
        }
    }

    /** The clips one after another, [gapSeconds] of silence after each: about 66 s of speech with pauses. */
    private fun take(gapSeconds: Double = 1.5): FloatArray {
        val gap = FloatArray((gapSeconds * rate).toInt())
        return CLIPS.map { clip(it) + gap }.reduce(FloatArray::plus)
    }

    /** Records [take] 50 ms at a time, as the microphone does, cutting as it goes; then ends it. */
    private fun cut(take: FloatArray): List<TakePart> {
        val audio = SampleBuffer()
        val parts = mutableListOf<TakePart>()
        val splitter = TakeSplitter(audio, LoudnessPauses(), { parts += it }, { 0L })
        var at = 0
        while (at < take.size) {
            val next = minOf(take.size, at + rate / 20)
            audio.add(take.copyOfRange(at, next))
            at = next
            splitter.step()
        }
        splitter.finish()
        return parts
    }

    @Test
    fun thePartsAreTheWholeTakeInOrderWithNothingLostOrTwice() {
        val take = take()
        val parts = cut(take)
        assertTrue("a long take is cut more than once", parts.size > 3)
        assertEquals(0, parts.first().start)
        parts.zipWithNext { a, b -> assertEquals(a.start + a.samples.size, b.start) }
        // The audio after the last cut is silence here, so the parts end where the speech does.
        val joined = parts.map { it.samples }.reduce(FloatArray::plus)
        assertArrayEquals(take.copyOf(joined.size), joined, 0f)
        assertTrue(rms(take, joined.size, take.size) <= QUIET)
    }

    @Test
    fun everyCutFallsWhereNobodyIsSpeaking() {
        val take = take()
        val parts = cut(take)
        for (part in parts.dropLast(1)) {
            val at = part.start + part.samples.size
            val around = rms(take, at - window, at + window)
            assertTrue("the cut at %.2f s is in speech (RMS %.4f)".format(at / rate.toDouble(), around), around <= QUIET)
        }
    }

    @Test
    fun aHeldTakeRunsLongWithinItsFirstPartsAndLittleIsLeftForAfterRelease() {
        val take = take()
        // Released mid-sentence, 2 s into the last clip's speech: the audio after the last cut still has to be done.
        val released = take.copyOf(take.size - clip(CLIPS.last()).size - (1.5 * rate).toInt() + 2 * rate)
        val parts = cut(released)
        // The take counts as long at the first part that ends 12 s in or later: here, well inside its first 20 s.
        val long = parts.first { !it.last && it.start + it.samples.size >= LONG_HELD_SAMPLES }
        assertTrue(long.start + long.samples.size <= 20 * rate)
        // What waits for release is the last part alone: a few seconds of a take about a minute long.
        val last = parts.last()
        assertTrue(last.last)
        assertTrue("%.1f s left".format(last.seconds), last.seconds <= 4.0)
        assertTrue(released.size >= 10 * last.samples.size)
        // No part is longer than the cutter's cap, so no part's wait grows with the take either.
        assertTrue(parts.all { it.samples.size <= PartCutter.HARD_CAP + window })
    }

    @Test
    fun runOnSpeechWithNoPauseIsStillCutByItsFirst15s() {
        // The clips back to back, with no silence added: pauses are short or missing.
        val take = take(gapSeconds = 0.0)
        val parts = cut(take)
        assertTrue(parts.first().samples.size <= PartCutter.HARD_CAP)
        assertTrue(parts.all { it.samples.size <= PartCutter.HARD_CAP + window })
        assertArrayEquals(take, parts.map { it.samples }.reduce(FloatArray::plus), 0f)
    }

    private companion object {
        /** Below this RMS a window of the lab's clips (clean text-to-speech) is quiet. */
        const val QUIET = 0.003f

        val CLIPS = listOf("hook", "tests", "migration", "coroutine", "graphql", "pr", "docker", "redis", "search", "ios")
    }
}
