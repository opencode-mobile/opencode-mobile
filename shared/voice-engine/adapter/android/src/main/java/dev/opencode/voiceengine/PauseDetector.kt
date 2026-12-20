package dev.opencode.voiceengine

/**
 * A stretch of speech the detector closed: the take's samples [start] to [end], closed once [heard] samples of the take
 * had been fed to it. The pause after the speech runs from [end] to at least [heard].
 */
data class SpeechSpan(
    val start: Long,
    val end: Long,
    val heard: Long,
)

/**
 * What the detector made of the samples it was just fed: the stretches of speech that closed with them, and the speech
 * probability of each whole [PauseDetector.WINDOW] of the take they completed, in order from the take's start.
 */
class Detected(
    val spans: List<SpeechSpan>,
    val probabilities: FloatArray,
)

/**
 * Finds the speaker's pauses in one take, fed as it records (app-plan.md, Dictation › Locked takes): Silero VAD on
 * transcribe.cpp scores each 32 ms window, and [SpanTracker] turns the scores into stretches of speech with spike S3's
 * settings. A stretch of speech closes after a 1.0 s pause; one longer than 12 s closes at the next short dip (a 0.1 s
 * dip below 0.9). Not thread safe: feed it from one thread, and [close] it there.
 */
class PauseDetector internal constructor(
    model: String,
) : AutoCloseable {
    private val handle: Long

    init {
        NativeSpeech.require()
        handle = Transcribe.vadOpen(model)
        check(handle != 0L) { "The pause detector didn't load." }
        val frame = Transcribe.vadFrame(handle)
        if (frame != WINDOW) {
            Transcribe.vadFree(handle)
            error("The pause detector reads $frame samples at a time, not $WINDOW.")
        }
    }

    private val tracker = SpanTracker()

    /** Samples fed so far. */
    val heard: Long get() = tracker.heard

    /** Feeds the next samples of the take. */
    fun accept(samples: FloatArray): Detected {
        if (samples.isEmpty()) return Detected(emptyList(), FloatArray(0))
        val probabilities = Transcribe.vadFeed(handle, samples, samples.size) ?: error("The pause detector failed.")
        return Detected(tracker.accept(samples.size, probabilities), probabilities)
    }

    override fun close() = Transcribe.vadFree(handle)

    companion object {
        /** Speech probability above which a window counts as speech, and as speech heard. */
        const val THRESHOLD = 0.5f

        /** The pause that ends a part. */
        const val MIN_SILENCE_S = 1.0f

        /** Shorter sounds don't start a stretch of speech. */
        const val MIN_SPEECH_S = 0.25f

        /** A part longer than this ends at the next short dip. */
        const val MAX_SPEECH_S = 12f

        /** Silero reads 512 samples (32 ms) at a time at 16 kHz. */
        const val WINDOW = 512
    }
}

/**
 * Turns per-window speech probabilities into stretches of speech, the way sherpa-onnx's detector did for the same
 * settings: speech starts after [PauseDetector.MIN_SPEECH_S] of windows at [PauseDetector.THRESHOLD] or more (taken back
 * two windows, so the first sound is kept), and ends after [PauseDetector.MIN_SILENCE_S] of windows below it. A
 * stretch past [PauseDetector.MAX_SPEECH_S] ends at the first 0.1 s of windows below 0.9. Plain Kotlin, for tests.
 */
internal class SpanTracker(
    private val rate: Int = VoiceEngine.SAMPLE_RATE,
) {
    private val window = PauseDetector.WINDOW
    private val minSpeechWindows = windowsFor(PauseDetector.MIN_SPEECH_S)
    private val minSilenceWindows = windowsFor(PauseDetector.MIN_SILENCE_S)
    private val dipWindows = windowsFor(0.1f)
    private val maxSpeechSamples = (PauseDetector.MAX_SPEECH_S * rate).toLong()

    /** Samples fed so far. */
    var heard = 0L
        private set

    /** Windows scored so far. */
    private var windows = 0L
    private var speechRun = 0
    private var speechRunStart = 0L
    private var start = -1L
    private var silenceRun = 0
    private var silenceStart = 0L

    private fun windowsFor(seconds: Float) = maxOf(1, Math.round(seconds * rate / window))

    /** [count] more samples, and the probabilities of the windows they completed. */
    fun accept(
        count: Int,
        probabilities: FloatArray,
    ): List<SpeechSpan> {
        heard += count
        val spans = mutableListOf<SpeechSpan>()
        for (p in probabilities) {
            val at = windows * window
            windows++
            if (start < 0) {
                if (p >= PauseDetector.THRESHOLD) {
                    if (speechRun++ == 0) speechRunStart = at
                    if (speechRun >= minSpeechWindows) {
                        start = maxOf(0L, speechRunStart - 2L * window)
                        silenceRun = 0
                    }
                } else {
                    speechRun = 0
                }
                continue
            }
            val long = at - start > maxSpeechSamples
            val quiet = if (long) p < LONG_THRESHOLD else p < PauseDetector.THRESHOLD
            if (quiet) {
                if (silenceRun++ == 0) silenceStart = at
                if (silenceRun >= (if (long) dipWindows else minSilenceWindows)) {
                    spans += SpeechSpan(start, silenceStart, heard)
                    start = -1
                    speechRun = 0
                    silenceRun = 0
                }
            } else {
                silenceRun = 0
            }
        }
        return spans
    }

    private companion object {
        /** Past the longest stretch, anything below this is a dip to end it at. */
        const val LONG_THRESHOLD = 0.9f
    }
}
