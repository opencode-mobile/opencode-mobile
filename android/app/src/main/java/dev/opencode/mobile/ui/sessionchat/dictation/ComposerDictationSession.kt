package dev.opencode.mobile.ui.sessionchat.dictation

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.OpenCodeDictationUnavailableReason
import kotlin.math.sqrt

/**
 * One take of listening. [finish] ends it with a final text; a batch engine fits the same
 * shape by sending only [Listener.onLevel] while it listens and the text at the end.
 */
interface ComposerDictationSession {
    /** [languageTag] is the recognizer pack from the probe; null uses the device locale. */
    fun start(
        listener: Listener,
        languageTag: String? = null,
    )

    /** Stops listening. The take's final text then arrives once through [Listener.onFinished]. */
    fun finish()

    /** Drops the take: no more callbacks. */
    fun stop()

    interface Listener {
        /** Live text so far. Optional: an engine without partials never calls it. */
        fun onPartial(
            committed: String,
            volatile: String,
        ) = Unit

        fun onLevel(level: Float) = Unit

        /** The take's final text, possibly empty. Ends the take. */
        fun onFinished(text: String)

        /** The take failed. Ends the take. */
        fun onUnavailable(
            reason: OpenCodeDictationUnavailableReason,
            message: UiText?,
        )
    }
}

/**
 * On-device [SpeechRecognizer] session. Create, listen, and [destroy] on the main thread.
 *
 * Listening uses a segmented session, so a pause commits a segment without closing the mic.
 * A recognizer without segmented sessions ends each utterance on a pause instead. A take keeps
 * listening until [finish] or [stop], so every finished utterance or session is committed and
 * listening restarts. [finish] asks for the last utterance's result and reports everything heard.
 */
class SystemComposerDictationSession(
    private val context: Context,
) : ComposerDictationSession {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var languageTag: String? = null
    private var listener: ComposerDictationSession.Listener? = null
    private var committed: String = ""
    private var volatileHypothesis: String = ""
    private var acceptCallbacks: Boolean = false
    private var restartFailures: Int = 0
    private var finishing: Boolean = false
    private val restartRunnable = Runnable { startListening() }
    private val finishTimeout = Runnable { deliverFinal() }

    override fun start(
        listener: ComposerDictationSession.Listener,
        languageTag: String?,
    ) {
        if (Looper.myLooper() != Looper.getMainLooper()) return
        stop()
        if (Build.VERSION.SDK_INT < 31) {
            listener.onUnavailable(OpenCodeDictationUnavailableReason.RecognizerError, null)
            return
        }
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            listener.onUnavailable(OpenCodeDictationUnavailableReason.RecognizerError, null)
            return
        }
        val recognizer =
            try {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } catch (_: RuntimeException) {
                listener.onUnavailable(OpenCodeDictationUnavailableReason.RecognizerError, null)
                return
            }
        this.listener = listener
        this.recognizer = recognizer
        this.languageTag = languageTag
        committed = ""
        volatileHypothesis = ""
        restartFailures = 0
        finishing = false
        acceptCallbacks = true
        recognizer.setRecognitionListener(recognitionListener)
        startListening()
    }

    override fun finish() {
        if (!acceptCallbacks || finishing) return
        finishing = true
        mainHandler.removeCallbacks(restartRunnable)
        val recognizer = recognizer
        if (recognizer == null || volatileHypothesis.isBlank()) return deliverFinal()
        // The recognizer still holds the last utterance; its final result beats the partial.
        try {
            recognizer.stopListening()
        } catch (_: RuntimeException) {
            return deliverFinal()
        }
        mainHandler.postDelayed(finishTimeout, FINISH_TIMEOUT_MS)
    }

    override fun stop() {
        acceptCallbacks = false
        finishing = false
        listener = null
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.removeCallbacks(finishTimeout)
        releaseRecognizer()
    }

    /** Commit what the user saw, then listen for the next utterance. */
    private fun continueListening(
        utterance: String,
        delayMs: Long = 0L,
    ) {
        if (finishing) {
            commitUtterance(utterance)
            return deliverFinal()
        }
        commitUtterance(utterance)
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun commitUtterance(utterance: String) {
        committed = appendDictationUtterance(committed, utterance)
        volatileHypothesis = ""
        listener?.onPartial(committed, "")
    }

    private fun startListening() {
        if (!acceptCallbacks) return
        val recognizer = recognizer ?: return
        try {
            recognizer.startListening(dictationRecognitionIntent(context, languageTag))
        } catch (_: RuntimeException) {
            fail(OpenCodeDictationUnavailableReason.RecognizerError, null)
        }
    }

    private fun fail(
        reason: OpenCodeDictationUnavailableReason,
        message: UiText?,
    ) {
        val current = listener
        stop()
        current?.onUnavailable(reason, message)
    }

    /** Ends the take with everything heard so far, including the unconfirmed tail. */
    private fun deliverFinal() {
        val current = listener
        val text = appendDictationUtterance(committed, volatileHypothesis)
        stop()
        current?.onFinished(text)
    }

    private fun releaseRecognizer() {
        val current = recognizer
        recognizer = null
        if (current == null) return
        try {
            current.destroy()
        } catch (_: RuntimeException) {
            // Already destroyed.
        }
    }

    private val recognitionListener =
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit

            override fun onBeginningOfSpeech() {
                restartFailures = 0
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (!acceptCallbacks || finishing) return
                listener?.onLevel(dictationLevelFromRmsDb(rmsdB))
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (!acceptCallbacks) return
                listener?.onLevel(0f)
            }

            override fun onError(error: Int) {
                if (!acceptCallbacks) return
                if (finishing) return deliverFinal()
                when (dictationErrorAction(error, restartFailures, hasTranscript())) {
                    DictationErrorAction.Restart -> continueListening(volatileHypothesis)
                    DictationErrorAction.RetryLater -> {
                        restartFailures += 1
                        continueListening(volatileHypothesis, delayMs = RetryDelayMs * restartFailures)
                    }
                    // The recognizer gave up, but what it heard is the take's text.
                    DictationErrorAction.KeepTranscript -> deliverFinal()
                    DictationErrorAction.PermissionDenied ->
                        fail(OpenCodeDictationUnavailableReason.PermissionDenied, null)
                    DictationErrorAction.Fail ->
                        fail(OpenCodeDictationUnavailableReason.RecognizerError, recognizerErrorMessage(error))
                }
            }

            override fun onResults(results: Bundle) {
                if (!acceptCallbacks) return
                // A pause ends the recognizer's utterance, not the user's dictation.
                continueListening(firstHypothesis(results).ifEmpty { volatileHypothesis })
            }

            // Segmented session: a pause yields a segment while the mic stays open.
            override fun onSegmentResults(segmentResults: Bundle) {
                if (!acceptCallbacks) return
                commitUtterance(firstHypothesis(segmentResults).ifEmpty { volatileHypothesis })
            }

            override fun onEndOfSegmentedSession() {
                if (!acceptCallbacks) return
                continueListening(volatileHypothesis)
            }

            override fun onPartialResults(partialResults: Bundle) {
                if (!acceptCallbacks || finishing) return
                val hypothesis = firstHypothesis(partialResults)
                if (hypothesis.isEmpty()) return
                volatileHypothesis = hypothesis
                listener?.onPartial(committed, dictationVolatileTail(committed, hypothesis))
            }

            override fun onEvent(
                eventType: Int,
                params: Bundle?,
            ) = Unit
        }

    private fun hasTranscript(): Boolean = appendDictationUtterance(committed, volatileHypothesis).isNotBlank()

    private companion object {
        const val RetryDelayMs = 250L

        /** How long [finish] waits for the last result before using the partial it has. */
        const val FINISH_TIMEOUT_MS = 3_000L
    }
}

internal enum class DictationErrorAction {
    Restart,
    RetryLater,
    KeepTranscript,
    PermissionDenied,
    Fail,
}

private const val MaxRestartFailures = 3

/** Silence keeps listening; a busy recognizer gets a few delayed retries. */
internal fun dictationErrorAction(
    error: Int,
    restartFailures: Int,
    hasTranscript: Boolean,
): DictationErrorAction =
    when (error) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> DictationErrorAction.PermissionDenied
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
        -> DictationErrorAction.Restart
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
        SpeechRecognizer.ERROR_CLIENT,
        ->
            when {
                restartFailures < MaxRestartFailures -> DictationErrorAction.RetryLater
                hasTranscript -> DictationErrorAction.KeepTranscript
                else -> DictationErrorAction.Fail
            }
        else -> if (hasTranscript) DictationErrorAction.KeepTranscript else DictationErrorAction.Fail
    }

/** Append a finished utterance with one space between words. */
internal fun appendDictationUtterance(
    committed: String,
    utterance: String,
): String {
    val next = utterance.trim()
    if (next.isEmpty()) return committed
    if (committed.isEmpty()) return next
    return committed + dictationSeparator(committed) + next
}

/** The volatile hypothesis as shown after committed text. */
internal fun dictationVolatileTail(
    committed: String,
    hypothesis: String,
): String {
    val next = hypothesis.trim()
    if (next.isEmpty() || committed.isEmpty()) return next
    return dictationSeparator(committed) + next
}

private fun dictationSeparator(committed: String): String = if (committed.last().isWhitespace()) "" else " "

/**
 * Map [RecognitionListener.onRmsChanged] dB to 0...1. Recognizers report roughly
 * -2 dB in silence and 8 to 10 dB for normal speech.
 */
internal fun dictationLevelFromRmsDb(rmsdB: Float): Float {
    val normalized = ((rmsdB - SilenceDb) / (LoudDb - SilenceDb)).coerceIn(0f, 1f)
    return sqrt(normalized)
}

private const val SilenceDb = 0f
private const val LoudDb = 10f

private fun firstHypothesis(results: Bundle): String =
    results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

/** Null reads the card's own "Dictation stopped". */
private fun recognizerErrorMessage(error: Int): UiText? =
    when (error) {
        SpeechRecognizer.ERROR_AUDIO -> UiText.resource(R.string.dictation_microphone_failed)
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> UiText.resource(R.string.dictation_busy)
        else -> null
    }
