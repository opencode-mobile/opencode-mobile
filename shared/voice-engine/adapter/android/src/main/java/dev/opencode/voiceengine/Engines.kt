package dev.opencode.voiceengine

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import dev.opencode.voiceengine.hex.Parakeet
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

/**
 * How an engine runs: on the cores [Cores.runMask] picks (the default) or all of them, and for Whisper which language
 * it hears.
 */
data class EngineOptions(
    val allCores: Boolean = false,
    /**
     * Kept for callers of the sherpa-onnx engine, which chose ONNX Runtime's provider here. transcribe.cpp runs on the
     * CPU only, so it is ignored.
     */
    val provider: String = "cpu",
    /** Whisper's language as a short code ("de"), or null to let Whisper detect it. Parakeet is English only. */
    val language: String? = null,
) {
    fun label(model: SpeechModel): String =
        buildList {
            add(if (allCores) "all cores" else "picked cores")
            if (model.family == SpeechModels.WHISPER) add(language ?: "auto")
        }.joinToString(" · ")
}

/** Something that turns 16 kHz mono speech into text. */
interface SpeechEngine {
    /** Transcribes a whole take at once. */
    suspend fun transcribe(pcm: FloatArray): String

    /** Engines that listen while you talk return a session to feed as the take records; the others return null. */
    fun startStream(): SpeechStream? = null

    /** True for engines whose [startStream] returns a session. */
    val listensWhileYouTalk: Boolean get() = false

    fun close()
}

/** A take fed to the engine while it records. [finish] ends it and waits for the text. */
interface SpeechStream {
    fun accept(pcm: FloatArray)

    suspend fun finish(): String

    fun cancel()
}

internal fun openEngine(
    context: Context,
    store: ModelStore,
    model: SpeechModel,
    options: EngineOptions,
    cores: Cores,
): SpeechEngine {
    val threads = if (options.allCores) cores.count.coerceAtMost(Cores.MAX_THREADS) else cores.runCount
    val mask = if (options.allCores) 0L else cores.runMask
    return when (model.engine) {
        SpeechModels.TRANSCRIBE_CPP -> {
            NativeSpeech.require()
            // Hashed once per process before the first load, as Hex does: a damaged file is deleted, to download again.
            check(store.verified(model)) { "${model.title} is damaged on the phone. Download it again." }
            TranscribeEngine(store, model, threads, mask, options.language.takeIf { model.family == SpeechModels.WHISPER })
        }
        "android" -> if (Build.VERSION.SDK_INT >= 33) AndroidSystemEngine(context) else error("Needs Android 13 or later.")
        else -> error("Unknown engine ${model.engine}")
    }
}

/**
 * transcribe.cpp (ggml, CPU): Parakeet or Whisper from one GGUF file, through our JNI bridge ([Transcribe.open], which
 * takes up to [Cores.MAX_THREADS] threads where Hex's [Parakeet.load] stops at 4). ggml starts its worker threads from
 * the thread that decodes, so decoding on the picked cores keeps the workers there too.
 */
private class TranscribeEngine(
    store: ModelStore,
    private val model: SpeechModel,
    private val threads: Int,
    private val mask: Long,
    private val language: String?,
) : SpeechEngine {
    private val handle: Long

    init {
        val path = store.file(model, model.files.single().name).path
        handle = onCores(mask) { Transcribe.open(path, threads) }
        if (handle == 0L) {
            if (Transcribe.openOutOfMemory()) throw IllegalStateException("The phone ran out of memory loading ${model.title}.")
            error("${model.title} didn't load.")
        }
    }

    override suspend fun transcribe(pcm: FloatArray): String {
        if (pcm.isEmpty()) return ""
        return withContext(EngineThread.dispatcher) {
            onCores(mask) {
                Transcribe.pinWorkers(threads, mask)
                val bytes = Transcribe.decode(handle, pcm, pcm.size, language) ?: error("${model.title} couldn't transcribe that.")
                String(bytes, Charsets.UTF_8)
            }
        }
    }

    override fun close() = Transcribe.close(handle)
}

/**
 * The engine's own thread: transcribe.cpp turns one stretch of audio into text at a time, in the order asked, here. It runs
 * at the normal priority, below the microphone's reading thread (`THREAD_PRIORITY_URGENT_AUDIO`), so a recording never
 * waits for a part being transcribed (spike S3, §4).
 */
internal object EngineThread {
    val dispatcher =
        Executors
            .newSingleThreadExecutor { task ->
                Thread({
                    Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT)
                    task.run()
                }, "speech-engine")
            }.asCoroutineDispatcher()
}

/** Runs [block] with the calling thread (and the threads it starts) on [mask]'s cores; 0 means any core. */
internal inline fun <T> onCores(
    mask: Long,
    block: () -> T,
): T {
    if (mask == 0L) return block()
    val previous = CpuAffinity.set(mask)
    try {
        return block()
    } finally {
        if (previous != 0L) CpuAffinity.set(previous)
    }
}

/**
 * The phone's own on-device recognizer (Android 13 and later), fed our audio through a pipe rather than its own
 * microphone so it hears exactly what the other engines hear. It works while audio arrives, so a take fed live
 * leaves only its last moment to finish when you let go.
 */
@RequiresApi(33)
private class AndroidSystemEngine(
    private val context: Context,
) : SpeechEngine {
    init {
        check(SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) { "This phone has no on-device speech recognizer." }
    }

    override suspend fun transcribe(pcm: FloatArray): String {
        val stream = startStream()
        withContext(Dispatchers.IO) { stream.accept(pcm) }
        return stream.finish()
    }

    override fun startStream(): SpeechStream = SystemStream(context)

    override val listensWhileYouTalk = true

    override fun close() {}
}

@RequiresApi(33)
private class SystemStream(
    context: Context,
) : SpeechStream {
    private val main = Handler(Looper.getMainLooper())
    private val result = CompletableDeferred<String>()
    private var lastPartial = ""
    private val pipe = ParcelFileDescriptor.createPipe()
    private val output: OutputStream = ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])

    // Writes go through one background thread: the pipe blocks when the recognizer stops reading (it may end
    // a take early), and a block must never reach the caller, which can be the main thread.
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "android-speech-pipe").apply { isDaemon = true } }
    private lateinit var recognizer: SpeechRecognizer

    init {
        val intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, VoiceEngine.SAMPLE_RATE)
                // a take ends when we close the pipe, not at the first pause (Google's service reads these as Int)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 60_000)
                .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 60_000)
        val listener =
            object : RecognitionListener {
                override fun onResults(results: Bundle) {
                    // Google's on-device service ends audio-source sessions with an empty bundle: the text is in
                    // its last partial result
                    val text = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    result.complete(text?.takeIf { it.isNotBlank() } ?: lastPartial)
                }

                override fun onError(error: Int) {
                    result.completeExceptionally(IllegalStateException("Android speech: ${errorName(error)}"))
                }

                override fun onReadyForSpeech(params: Bundle?) {}

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {}

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {}

                override fun onPartialResults(partialResults: Bundle?) {
                    partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { lastPartial = it }
                }

                override fun onEvent(
                    eventType: Int,
                    params: Bundle?,
                ) {}
            }
        // the recognizer must be created and started on the main thread
        val started = CountDownLatch(1)
        val start = {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer.setRecognitionListener(listener)
            recognizer.startListening(intent)
            started.countDown()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) start() else main.post(start)
        started.await()
    }

    override fun accept(pcm: FloatArray) {
        val bytes = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            val v = (pcm[i] * 32767f).toInt().coerceIn(-32768, 32767)
            bytes[2 * i] = v.toByte()
            bytes[2 * i + 1] = (v shr 8).toByte()
        }
        if (!result.isCompleted) writer.execute { runCatching { output.write(bytes) } }
    }

    override suspend fun finish(): String {
        writer.execute { runCatching { output.close() } }
        try {
            return result.await()
        } finally {
            // the recognizer reads our pipe after startListening returns, so its end stays open until the take is over
            // destroying the recognizer and closing our read end also unblocks a write it stopped reading
            main.post {
                recognizer.destroy()
                pipe[0].close()
            }
            writer.shutdown()
        }
    }

    override fun cancel() {
        writer.execute { runCatching { output.close() } }
        writer.shutdown()
        main.post {
            recognizer.cancel()
            recognizer.destroy()
            pipe[0].close()
        }
    }
}

private fun errorName(error: Int) =
    when (error) {
        SpeechRecognizer.ERROR_NO_MATCH -> "no speech recognised"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "English is not supported on this phone"
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "the English speech pack is not downloaded"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "microphone permission is missing"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "the recognizer is busy"
        SpeechRecognizer.ERROR_AUDIO -> "audio error"
        SpeechRecognizer.ERROR_CLIENT -> "client error"
        SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "service error"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no speech heard"
        else -> "error $error"
    }
