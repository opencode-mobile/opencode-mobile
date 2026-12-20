package dev.opencode.voiceengine

import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs the native engines on a phone or arm64 emulator: each model on the bundled technical clips, Whisper on a German
 * clip, and the pause detector on two clips with a pause between them. Models aren't downloaded here: push their GGUF
 * files (the names in models.json) to /data/local/tmp/ve/ first; a model whose file isn't there is skipped. A German
 * clip at /data/local/tmp/ve/de.wav is optional. Results go to logcat under VoiceEngineTest. The instrumentation
 * argument `variant` (armv8, dotprod) loads that CPU variant of the library instead of the one the CPU picks.
 */
@RunWith(AndroidJUnit4::class)
class NativeEngineTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val store = ModelStore(context)
    private val models = SpeechModels.load(context)

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use {
            it.readBytes().toString(Charsets.UTF_8)
        }

    /** Copies a pushed file into the test app (the shell can read /data/local/tmp; the app can't). */
    private fun pushed(
        name: String,
        target: File,
    ): Boolean {
        val source = "/data/local/tmp/ve/$name"
        if (shell("ls $source").trim() != source) return false
        target.parentFile?.mkdirs()
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("cat $source")).use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
        return true
    }

    private fun install(model: SpeechModel): Boolean =
        model.files.all { f ->
            val target = store.file(model, f.name)
            target.length() == f.bytes || (pushed(f.name, target) && target.length() == f.bytes)
        }

    private fun log(line: String) {
        Log.i(TAG, line)
    }

    private fun run(
        id: String,
        options: EngineOptions = EngineOptions(),
        maxErrorRate: Double,
    ) = runBlocking {
        assumeTrue("libvoiceengine.so needs arm64", NativeSpeech.isSupported)
        val model = models.first { it.id == id }
        assumeTrue("push ${model.files.single().name} to /data/local/tmp/ve/", install(model))
        val loadStarted = System.nanoTime()
        val engine = openEngine(context, store, model, options, Cores.read())
        log("$id loaded in ${(System.nanoTime() - loadStarted) / 1_000_000} ms")
        var words = 0
        var errors = 0
        var audio = 0.0
        var waited = 0.0
        try {
            for (clip in SpeechModels.clips(context)) {
                val pcm = SpeechModels.clipAudio(context, clip)
                val started = System.nanoTime()
                val text = engine.transcribe(pcm).trim()
                val ms = (System.nanoTime() - started) / 1e6
                val e = Wer.errors(clip.reference, text)
                words += Wer.words(clip.reference).size
                errors += e
                audio += clip.seconds
                waited += ms
                log("$id ${clip.id} ${"%.1f".format(clip.seconds)}s ${ms.toInt()}ms errors=$e | $text")
            }
        } finally {
            engine.close()
        }
        val rate = 100.0 * errors / words
        log("$id TOTAL words=$words errors=$errors wer=${"%.1f".format(rate)}% audio=${"%.1f".format(audio)}s wait=${waited.toInt()}ms")
        assertTrue("$id word errors $rate%", rate <= maxErrorRate)
    }

    /** The library loaded is the variant the test asked for, or else the fastest one the CPU reports it can run. */
    @Test
    fun loadsTheVariantForThisCpu() {
        assumeTrue(NativeSpeech.isSupported)
        val loaded = NativeLibrary.require()
        val caps = NativeLibrary.cpuFeatures()!!
        val expected = variant ?: NativeLibrary.pick(caps[0], caps[1]).name
        log("libvoiceengine variant ${loaded.name} (${loaded.library}), hwcap=${caps[0].toString(16)} hwcap2=${caps[1].toString(16)}")
        assertEquals(expected, loaded.name)
    }

    @Test
    fun parakeetV2() = run("parakeet-v2-q8", maxErrorRate = 10.0)

    @Test
    fun parakeet110m() = run("parakeet-110m-q8", maxErrorRate = 15.0)

    @Test
    fun whisperBase() = run("whisper-base-q8", EngineOptions(language = "en"), maxErrorRate = 25.0)

    @Test
    fun whisperGerman() =
        runBlocking {
            assumeTrue(NativeSpeech.isSupported)
            val model = models.first { it.id == "whisper-base-q8" }
            assumeTrue(install(model))
            val clip = File(context.cacheDir, "de.wav")
            assumeTrue("push de.wav to /data/local/tmp/ve/", pushed("de.wav", clip))
            val pcm = VoiceEngine.readWav(clip)
            for (language in listOf("de", null)) {
                val engine = openEngine(context, store, model, EngineOptions(language = language), Cores.read())
                try {
                    val text = engine.transcribe(pcm).trim()
                    log("whisper-base-q8 de.wav language=${language ?: "auto"} | $text")
                    assertTrue(text, text.contains("Datei", ignoreCase = true))
                } finally {
                    engine.close()
                }
            }
        }

    /**
     * A custom model end to end, over the network: registered by URL and SHA-256 alone (its size asked of the server),
     * downloaded through Hex's ModelStore, checked and run. Whisper Tiny, 46 MB. Skipped unless the instrumentation
     * argument `customModel` is `true`.
     */
    @Test
    fun customModelFromUrl() =
        runBlocking {
            assumeTrue(NativeSpeech.isSupported)
            assumeTrue(InstrumentationRegistry.getArguments().getString("customModel") == "true")
            val engine = VoiceEngine(context)
            val model =
                engine.addCustomModel(
                    "https://huggingface.co/handy-computer/whisper-tiny-gguf/resolve/1bd61cda36bbd22c88fc5a33842498a6e1d30f45/whisper-tiny-Q8_0.gguf",
                    "325b9c7997cd1eff81ef709d55766565e71be696130cc3a3d444713798706834",
                    SpeechModels.WHISPER,
                )
            log("custom ${model.id} ${model.bytes} bytes, listed=${engine.models.any { it.id == model.id }}")
            engine.store.useMobileData(model)
            val started = System.nanoTime()
            engine.store.download(model) { _, _ -> }
            log("custom downloaded in ${(System.nanoTime() - started) / 1_000_000} ms, verified=${engine.store.verified(model)}")
            val clip = SpeechModels.clips(context).first { it.id == "tests" }
            val asr = openEngine(context, engine.store, model, EngineOptions(language = "en"), Cores.read())
            try {
                val text = asr.transcribe(SpeechModels.clipAudio(context, clip)).trim()
                log("custom ${model.id} tests | $text")
                assertTrue(text, text.contains("unit tests", ignoreCase = true))
            } finally {
                asr.close()
                engine.removeCustomModel(model.id)
                engine.close()
            }
            assertTrue(engine.models.none { it.id == model.id })
        }

    @Test
    fun pausesSplitTwoClips() {
        assumeTrue(NativeSpeech.isSupported)
        val pauses = SpeechModels.PAUSES
        assumeTrue("push ${pauses.files.single().name} to /data/local/tmp/ve/", install(pauses))
        val clips = SpeechModels.clips(context).associateBy { it.id }
        val first = SpeechModels.clipAudio(context, clips.getValue("hook"))
        val second = SpeechModels.clipAudio(context, clips.getValue("tests"))
        val silence = FloatArray(VoiceEngine.SAMPLE_RATE * 2)
        val take = first + silence + second + silence
        val spans = mutableListOf<SpeechSpan>()
        var windows = 0
        PauseDetector(store.file(pauses, pauses.files.single().name).path).use { detector ->
            // Fed as a recording would be, 50 ms at a time.
            var at = 0
            while (at < take.size) {
                val n = minOf(800, take.size - at)
                val detected = detector.accept(take.copyOfRange(at, at + n))
                spans += detected.spans
                windows += detected.probabilities.size
                at += n
            }
        }
        val rate = VoiceEngine.SAMPLE_RATE.toDouble()
        log(
            "pauses: ${take.size / rate}s take, first clip ends at ${first.size / rate}s, second starts at " +
                "${(first.size + silence.size) / rate}s; windows=$windows spans=" +
                spans.joinToString { "%.2f-%.2f (closed at %.2f)".format(it.start / rate, it.end / rate, it.heard / rate) },
        )
        assertTrue("one window per 512 samples", windows == take.size / PauseDetector.WINDOW)
        assertTrue("two stretches of speech: $spans", spans.size == 2)
        assertTrue("the first ends in the pause", spans[0].end in first.size.toLong()..(first.size + silence.size).toLong())
        assertTrue("the second starts after the pause", spans[1].start >= first.size.toLong())
    }

    @Test
    fun pausesInTheLongClip() {
        assumeTrue(NativeSpeech.isSupported)
        val pauses = SpeechModels.PAUSES
        assumeTrue(install(pauses))
        val clip = SpeechModels.clips(context).first { it.id == "long" }
        val take = SpeechModels.clipAudio(context, clip) + FloatArray(VoiceEngine.SAMPLE_RATE * 2)
        val spans = mutableListOf<SpeechSpan>()
        PauseDetector(store.file(pauses, pauses.files.single().name).path).use { detector ->
            var at = 0
            while (at < take.size) {
                val n = minOf(800, take.size - at)
                spans += detector.accept(take.copyOfRange(at, at + n)).spans
                at += n
            }
        }
        val rate = VoiceEngine.SAMPLE_RATE.toDouble()
        log("pauses in long (${clip.seconds}s): " + spans.joinToString { "%.2f-%.2f".format(it.start / rate, it.end / rate) })
        assertTrue(spans.isNotEmpty())
    }

    companion object {
        private const val TAG = "VoiceEngineTest"

        private val variant: String? = InstrumentationRegistry.getArguments().getString("variant")

        /** Before anything loads the library: the variant asked for, if any. */
        @BeforeClass
        @JvmStatic
        fun forceVariant() {
            NativeLibrary.forced = variant
        }
    }
}
