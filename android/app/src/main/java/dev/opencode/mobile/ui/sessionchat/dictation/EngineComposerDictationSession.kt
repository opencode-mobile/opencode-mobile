package dev.opencode.mobile.ui.sessionchat.dictation

import dev.opencode.mobile.ui.components.OpenCodeDictationUnavailableReason
import dev.opencode.voiceengine.NoSpeechException
import dev.opencode.voiceengine.SpeechSpan
import dev.opencode.voiceengine.VoiceEngine
import dev.opencode.voiceengine.VoiceEngineApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.coroutines.cancellation.CancellationException

/** Finds the pauses in one take as it records: the closed stretches of speech, in take samples. */
interface DictationPauses : AutoCloseable {
    fun accept(samples: FloatArray): List<SpeechSpan>
}

/**
 * A take on a downloaded speech model: the microphone records on the phone, the level drives the
 * dot field, and text arrives at each pause when the engine's pause detector is ready, else all at
 * Done. Audio stays in memory and is dropped with the take; nothing is written or sent.
 */
class EngineComposerDictationSession(
    private val scope: CoroutineScope,
    /** The engine to record on; null when no downloaded model is in use. */
    private val engineOf: () -> VoiceEngineApi?,
    /** Loads the model while the take records; false when it can't (the take then shows the recogniser error). */
    private val prepare: suspend () -> Boolean,
    private val pausesOf: (VoiceEngineApi) -> DictationPauses? = ::enginePauses,
    /** One thread per take for the pause detector and transcription, which aren't thread safe. */
    private val worker: () -> ExecutorCoroutineDispatcher = { Executors.newSingleThreadExecutor().asCoroutineDispatcher() },
    private val levelTickMs: Long = LEVEL_TICK_MS,
    private val pauseTickMs: Long = PAUSE_TICK_MS,
) : ComposerDictationSession {
    private var job: Job? = null
    private var finishing: CompletableDeferred<Unit>? = null
    private var engine: VoiceEngineApi? = null

    /**
     * The take that owns the engine. A stopped take can still be inside a transcription, which native code doesn't
     * cancel; when it gets out, the engine may be recording the next take, so it touches nothing unless still current.
     */
    private var current = 0L

    override fun start(
        listener: ComposerDictationSession.Listener,
        languageTag: String?,
    ) {
        stop()
        val finish = CompletableDeferred<Unit>()
        finishing = finish
        val id = ++current
        job = scope.launch { take(id, listener, finish) }
    }

    override fun finish() {
        finishing?.complete(Unit)
    }

    override fun stop() {
        current++
        finishing = null
        job?.cancel()
        job = null
        engine?.cancelRecording()
        engine = null
    }

    /** Lets the engine go if take [id] still owns it: its recording stops and the session forgets it. */
    private fun release(
        id: Long,
        engine: VoiceEngineApi,
        cancelRecording: Boolean,
    ) {
        if (id != current) return
        if (cancelRecording) engine.cancelRecording()
        this.engine = null
    }

    private suspend fun take(
        id: Long,
        listener: ComposerDictationSession.Listener,
        finish: CompletableDeferred<Unit>,
    ) {
        val engine = engineOf() ?: return listener.onUnavailable(OpenCodeDictationUnavailableReason.RecognizerError, null)
        try {
            engine.startRecording()
        } catch (_: SecurityException) {
            return listener.onUnavailable(OpenCodeDictationUnavailableReason.PermissionDenied, null)
        } catch (_: Exception) {
            return listener.onUnavailable(OpenCodeDictationUnavailableReason.RecognizerError, null)
        }
        this.engine = engine
        val thread = worker()
        var pauses: DictationPauses? = null
        try {
            val text = StringBuilder()
            var cut = 0
            val all =
                coroutineScope {
                    // The model loads while the microphone already records, so the first words aren't lost.
                    val loaded = async { loads() }
                    val meter =
                        launch {
                            while (isActive) {
                                listener.onLevel(engine.level)
                                delay(levelTickMs)
                            }
                        }
                    launch {
                        if (!loaded.await()) return@launch
                        val detector = withContext(thread) { runCatching { pausesOf(engine) }.getOrNull() } ?: return@launch
                        pauses = detector
                        var fed = 0
                        // Stops at Done once the part in hand is text, so no closed part is lost.
                        while (!finish.isCompleted) {
                            delay(pauseTickMs)
                            if (finish.isCompleted) break
                            val heard =
                                withContext(thread) {
                                    val chunk = engine.samples(fed)
                                    fed += chunk.size
                                    detector.accept(chunk).map { span ->
                                        val end = span.heard.toInt().coerceAtLeast(cut)
                                        val part = engine.samples(cut).copyOf(end - cut)
                                        cut = end
                                        transcribe(engine, part)
                                    }
                                }
                            heard.filter { it.isNotEmpty() }.forEach { part ->
                                text.append(if (text.isEmpty()) part else " $part")
                                listener.onPartial(text.toString(), "")
                            }
                        }
                    }
                    finish.await()
                    meter.cancel()
                    // Stop the mic now, even when a model load or a pause transcription is still running.
                    // The engine keeps the take's samples after it ends, so a pause transcription in flight still reads
                    // them, and coroutineScope joins that worker before we read its final cut below.
                    val samples = checkNotNull(engine.endTake()) { "Missing dictation audio" }
                    check(loaded.await()) { "Dictation model unavailable" }
                    samples
                }
            val rest = if (cut < all.size) all.copyOfRange(cut, all.size) else FloatArray(0)
            if (rest.size >= MIN_PART_SAMPLES) {
                val heard = withContext(thread) { transcribe(engine, rest) }
                if (heard.isNotEmpty()) text.append(if (text.isEmpty()) heard else " $heard")
            }
            release(id, engine, cancelRecording = false)
            listener.onFinished(text.toString())
        } catch (e: CancellationException) {
            // stop() already stopped this take's recording; a scope that ends without it leaves the take current.
            release(id, engine, cancelRecording = true)
            throw e
        } catch (_: Exception) {
            release(id, engine, cancelRecording = true)
            listener.onUnavailable(OpenCodeDictationUnavailableReason.RecognizerError, null)
        } finally {
            // Queued behind a transcription still running on the thread, so the detector closes after it.
            val detector = pauses
            withContext(NonCancellable + thread) { detector?.close() }
            thread.close()
        }
    }

    /** Loads the model; a failure to load is false, not an error, so the take can say so. */
    private suspend fun loads(): Boolean =
        try {
            prepare()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

    private suspend fun transcribe(
        engine: VoiceEngineApi,
        samples: FloatArray,
    ): String =
        try {
            engine.transcribe(samples).trim()
        } catch (_: NoSpeechException) {
            ""
        }

    companion object {
        const val LEVEL_TICK_MS = 50L
        const val PAUSE_TICK_MS = 200L

        /** A quarter second: less after the last pause is a breath, not words. */
        const val MIN_PART_SAMPLES = VoiceEngine.SAMPLE_RATE / 4
    }
}

/** The engine's own pause detector, when it is on the phone and loads. */
private fun enginePauses(engine: VoiceEngineApi): DictationPauses? {
    val detector = engine.pauseDetector() ?: return null
    return object : DictationPauses {
        override fun accept(samples: FloatArray): List<SpeechSpan> = detector.accept(samples).spans

        override fun close() = detector.close()
    }
}
