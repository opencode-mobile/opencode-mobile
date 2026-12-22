package dev.opencode.voiceengine

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.sqrt

/**
 * The voice engine as an app sees it: get the chosen speech model ready, record one take, turn it into text.
 * By default that is Parakeet TDT-CTC 110M on transcribe.cpp ([SpeechModels.DICTATION_DEFAULT]); [use] switches to
 * Parakeet V2 ([SpeechModels.MORE_ACCURATE]) or the speech model lab's others, and the app can add its own ([addCustomModel]). Speech never leaves the phone.
 */
class VoiceEngine(
    context: Context,
) : VoiceEngineApi {
    sealed interface ModelState {
        data object NotLoaded : ModelState

        /**
         * Getting ready, in [stage]. Downloading: [done] of [total] bytes on the phone, at [bytesPerSecond] with about
         * [secondsLeft] to go once the speed is known, and while the connection is down [retryIn], the seconds to the
         * next attempt (0 while it's made). Loading and warming up: [fraction] 1.
         */
        data class Preparing(
            val fraction: Double,
            val detail: String,
            val done: Long = 0,
            val total: Long = 0,
            val secondsLeft: Long? = null,
            val bytesPerSecond: Long? = null,
            val retryIn: Int? = null,
            val stage: Stage = if (total > 0) Stage.Download else Stage.Load,
        ) : ModelState

        data object Ready : ModelState

        /**
         * The model didn't download or load, for [problem]. [done] of [total] bytes were on the phone when it stopped:
         * less than [total] when the download failed. [message] is English, for logs and the lab; an app shows
         * [problem] in its own words.
         */
        data class Failed(
            val message: String,
            val done: Long = 0,
            val total: Long = 0,
            val problem: ModelProblem = ModelProblem.Load,
        ) : ModelState

        /**
         * The steps to ready (app-plan.md, Speech line and dial): download (once per install), load, then one short
         * take of silence so the first real take is as fast as the rest.
         */
        enum class Stage { Download, Load, WarmUp }
    }

    /** The pause detector's own state, for the speech model sheet: not on the phone, downloaded, loading or ready. */
    enum class PausesState { NotOnPhone, Downloaded, Loading, Ready }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("voice", Context.MODE_PRIVATE)
    val store = ModelStore(appContext)
    private val builtIn: List<SpeechModel> = SpeechModels.load(appContext)
    private val custom = MutableStateFlow(store.customModels())

    /** The models the app registered with [addCustomModel], kept across launches. */
    val customModels: StateFlow<List<SpeechModel>> = custom.asStateFlow()

    /** Every model dictation can use: the bundled list, then the custom ones. */
    override val models: List<SpeechModel> get() = builtIn + custom.value

    // With no choice saved, a phone that already has the previous default (Parakeet V2) keeps it rather than download
    // the new one.
    private val active =
        MutableStateFlow(
            models.firstOrNull { it.id == prefs.getString("model", null) }
                ?: models.firstOrNull { it.id == SpeechModels.MORE_ACCURATE }?.takeIf { store.isInstalled(it) }
                ?: models.first { it.id == SpeechModels.DICTATION_DEFAULT },
        )
    override val activeModel: StateFlow<SpeechModel> = active.asStateFlow()
    val modelName: String get() = active.value.title

    override var options: EngineOptions =
        EngineOptions(
            allCores = prefs.getBoolean("allCores", false),
            language = prefs.getString("language", null),
        )
        private set

    private val state = MutableStateFlow<ModelState>(ModelState.NotLoaded)
    override val modelState: StateFlow<ModelState> = state.asStateFlow()

    /** The chosen model's files are all on the phone. */
    val isInstalled: Boolean get() = store.isInstalled(active.value)

    override fun isInstalled(model: SpeechModel): Boolean = store.isInstalled(model)

    override fun bytesOnPhone(model: SpeechModel): Long = store.bytesOnPhone(model)

    override fun allowMobileData(model: SpeechModel) = store.useMobileData(model)

    /** A download waiting to retry after the connection dropped tries again now. */
    fun tryNow() = store.tryNow()

    private val waiting = MutableStateFlow(false)

    /**
     * The chosen model is Wi-Fi-first and the phone is on a network that charges for data, so its download waits:
     * [prepare] again on Wi-Fi, or [useMobileData] to download now.
     */
    val waitingForWifi: StateFlow<Boolean> = waiting.asStateFlow()

    /** Downloads the chosen model on mobile data too (the person chose it), and gets it ready. */
    suspend fun useMobileData() {
        store.useMobileData(active.value)
        prepare()
    }

    /**
     * Registers a custom model: one GGUF file at [url] (HTTPS) for transcribe.cpp, of [family] "parakeet" or "whisper",
     * checked against [sha256] when it downloads. Without [bytes] its size is asked of the server first. Returns the
     * model, which [use] switches dictation to; registering the same file again returns the same model.
     */
    override suspend fun addCustomModel(
        url: String,
        sha256: String,
        family: String,
        bytes: Long?,
        title: String?,
        languages: List<String>,
    ): SpeechModel =
        withContext(Dispatchers.IO) {
            val size =
                bytes ?: SpeechModels.remoteSize(url)
                    ?: throw ModelDownloadException(ModelProblem.Server, "The server didn't say how big the model is.")
            val model = SpeechModels.custom(url, sha256, family, size, title, languages)
            synchronized(custom) {
                val list = custom.value.filter { it.id != model.id } + model
                store.saveCustomModels(list)
                custom.value = list
            }
            model
        }

    /** Forgets a custom model and deletes its file; dictation goes back to the default if it was using it. */
    override suspend fun removeCustomModel(id: String) {
        val model = custom.value.firstOrNull { it.id == id } ?: return
        if (active.value.id == id) use(builtIn.first { it.id == SpeechModels.DICTATION_DEFAULT })
        withContext(Dispatchers.IO) {
            synchronized(custom) {
                val list = custom.value.filter { it.id != id }
                store.saveCustomModels(list)
                custom.value = list
            }
            store.delete(model)
        }
    }

    override suspend fun removeAll() {
        cancelRecording()
        lock.withLock {
            engine.replace(null)
            state.value = ModelState.NotLoaded
            waiting.value = false
            withContext(Dispatchers.IO) {
                synchronized(custom) {
                    store.deleteAll()
                    custom.value = emptyList()
                }
            }
            pausesState.value = PausesState.NotOnPhone
            active.value = builtIn.first { it.id == SpeechModels.DICTATION_DEFAULT }
            options = EngineOptions()
            prefs.edit().clear().apply()
        }
    }

    // The loaded engine, borrowed by each transcription so close() and switching models never free it mid-take.
    private val engine = EngineLease<SpeechEngine> { it.close() }
    private val lock = Mutex()

    // Phones mix fast and slow cores, and most of each step is split evenly across the engine's threads, so a step
    // takes as long as its slowest core. Runs use one thread per picked core ([Cores.runMask]) and stay on them.
    internal val cores: Cores get() = Cores.read()
    private var recorder: AudioRecord? = null
    private var reader: Thread? = null
    private var stream: SpeechStream? = null
    private val samples = FloatBuffer()

    /** Loudness of the current take, 0 to 1, for a meter. */
    @Volatile override var level: Float = 0f
        private set

    val isRecording: Boolean get() = recorder != null

    /** "8 cores, runs on 4" and the chip, for showing next to results. */
    val deviceDetail: String
        get() =
            listOfNotNull(
                if (Build.VERSION.SDK_INT >=
                    31
                ) {
                    Build.SOC_MODEL
                } else {
                    null
                },
                "${cores.count} cores, runs on ${cores.runCount}",
                NativeLibrary.loaded?.let { "${it.name} kernels" },
            ).joinToString(" · ")

    private val pausesState =
        MutableStateFlow(if (store.isInstalled(SpeechModels.PAUSES)) PausesState.Downloaded else PausesState.NotOnPhone)

    /** The pause detector's state ([PausesState]), for the speech model sheet. */
    val pauses: StateFlow<PausesState> = pausesState.asStateFlow()

    /**
     * Whether locked takes can be cut at pauses: the pause detector ([SpeechModels.PAUSES]) is on the phone and loads.
     * It comes with the speech model, but never holds it back: without it a locked take is turned into text whole.
     */
    val pausesReady: Boolean get() = pausesState.value == PausesState.Ready

    /**
     * Downloads the chosen model if needed, loads it and warms it up, with the pause detector. Safe to call again. A
     * first download fetches the detector alongside the model, in the same progress; on a phone that already has the
     * model, the detector is fetched once the model is ready. Warming up turns half a second of silence into text,
     * so the first real take is as fast as the rest (app-plan.md, The speech model › Load); the model is ready after.
     */
    override suspend fun prepare() {
        lock.withLock {
            if (engine.peek() != null) {
                withContext(Dispatchers.IO) { preparePauses() }
                return
            }
            val model = active.value
            withContext(Dispatchers.IO) {
                val job = coroutineContext.job
                var done = model.bytes
                var all = model.bytes
                waiting.value = false
                try {
                    if (!store.isInstalled(model)) {
                        fetch(model, stopped = { !job.isActive }) { p ->
                            done = p.done
                            all = p.total
                            state.value =
                                ModelState.Preparing(
                                    fraction = p.done.toDouble() / p.total,
                                    detail = "Downloading · ${p.done / 1_000_000} of ${p.total / 1_000_000} MB",
                                    done = p.done,
                                    total = p.total,
                                    secondsLeft = p.secondsLeft,
                                    bytesPerSecond = p.bytesPerSecond,
                                    retryIn = p.retryIn,
                                    stage = ModelState.Stage.Download,
                                )
                        }
                    }
                    state.value = ModelState.Preparing(1.0, "Loading the model", stage = ModelState.Stage.Load)
                    val started = SystemClock.elapsedRealtime()
                    val opened = openEngine(appContext, store, model, options, cores)
                    val loaded = SystemClock.elapsedRealtime()
                    state.value = ModelState.Preparing(1.0, "Warming up", stage = ModelState.Stage.WarmUp)
                    try {
                        warmUp(opened)
                        job.ensureActive()
                    } catch (e: Throwable) {
                        // An Error while warming up (out of memory, say), or the caller gone: let the engine go, so
                        // Try again loads it once more instead of finding it kept and leaving speech failed.
                        runCatching { opened.close() }
                        throw e
                    }
                    // Kept only once warmed up, so a failure on the way never leaves an engine behind.
                    engine.replace(opened)
                    Log.i(TAG, "${model.id} loaded in ${loaded - started} ms, warmed up in ${SystemClock.elapsedRealtime() - loaded} ms")
                    state.value = ModelState.Ready
                } catch (e: CancellationException) {
                    // Stopped by the caller: what was downloaded stays for next time, and nothing failed.
                    state.value = ModelState.NotLoaded
                    throw e
                } catch (e: ModelDownloadException) {
                    waiting.value = e is WaitingForWifiException
                    state.value = ModelState.Failed(e.message ?: "Could not download the model", done, all, e.problem)
                } catch (e: Exception) {
                    state.value = ModelState.Failed(e.message ?: "Could not get speech ready", done, all, ModelProblem.Load)
                } catch (e: Error) {
                    // An OutOfMemoryError or a missing native library while loading: speech isn't available, rather
                    // than "Getting speech ready" for good.
                    state.value = ModelState.Failed(e.message ?: "Could not get speech ready", done, all, ModelProblem.Load)
                }
                if (state.value == ModelState.Ready) preparePauses()
            }
        }
    }

    override suspend fun download(
        model: SpeechModel,
        progress: (DownloadProgress) -> Unit,
    ) {
        if (store.isInstalled(model) && store.isInstalled(SpeechModels.PAUSES)) return
        withContext(Dispatchers.IO) {
            val job = coroutineContext.job
            fetch(model, stopped = { !job.isActive }, report = progress)
        }
    }

    /**
     * Downloads [model]'s missing files, then the pause detector if it's missing, in one progress. The detector never
     * holds the model back: a failure to fetch it only leaves takes uncut. Throws [ModelDownloadException], or
     * [CancellationException] once [stopped] says true.
     */
    private fun fetch(
        model: SpeechModel,
        stopped: () -> Boolean,
        report: (DownloadProgress) -> Unit,
    ) {
        val pauses = SpeechModels.PAUSES.takeUnless { store.isInstalled(it) }
        val all = model.bytes + (pauses?.bytes ?: 0)
        var done = store.bytesOnPhone(model)
        var rate = DownloadRate()
        var retryIn: Int? = null
        var estimate: DownloadRate.Estimate? = null
        val send = { report(DownloadProgress(done, all, estimate?.secondsLeft, estimate?.bytesPerSecond, retryIn)) }
        val progress = { bytes: Long ->
            done = bytes
            // Bytes again after a drop: the speed is measured afresh, so the wait doesn't count.
            if (retryIn != null) rate = DownloadRate()
            retryIn = null
            estimate = rate.estimate(bytes, all)
            send()
        }
        val retrying = { seconds: Int ->
            retryIn = seconds
            estimate = null
            send()
        }
        send()
        store.download(model, retrying, stopped) { bytes, _ -> progress(bytes) }
        if (pauses != null) {
            try {
                store.download(pauses, retrying, stopped) { bytes, _ -> progress(model.bytes + bytes) }
                pausesState.value = PausesState.Downloaded
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "the pause detector didn't download: ${e.message}")
            }
        }
        done = all
        send()
    }

    override suspend fun delete(model: SpeechModel) {
        lock.withLock {
            if (active.value.id == model.id && engine.peek() != null) {
                engine.replace(null)
                state.value = ModelState.NotLoaded
            }
            withContext(Dispatchers.IO) { store.delete(model) }
        }
    }

    /** One short take of silence; a failure only means the first real take is a little slower. */
    private suspend fun warmUp(engine: SpeechEngine) {
        try {
            engine.transcribe(FloatArray(SAMPLE_RATE / 2))
        } catch (e: Exception) {
            Log.w(TAG, "warming the model up failed: ${e.message}")
        }
    }

    /** Fetches the pause detector if it's missing and checks that it loads; a failure only leaves takes uncut. */
    private fun preparePauses() {
        if (pausesReady) return
        val pauses = SpeechModels.PAUSES
        try {
            if (!store.isInstalled(pauses)) store.download(pauses) { _, _ -> }
            pausesState.value = PausesState.Loading
            val started = SystemClock.elapsedRealtime()
            PauseDetector(store.file(pauses, pauses.files.single().name).path).close()
            pausesState.value = PausesState.Ready
            Log.i(TAG, "pause detector loaded in ${SystemClock.elapsedRealtime() - started} ms")
        } catch (e: Exception) {
            settlePauses()
            Log.w(TAG, "the pause detector isn't ready, so locked takes are transcribed whole: ${e.message}", e)
        } catch (e: Error) {
            settlePauses()
            Log.w(TAG, "the pause detector didn't load, so locked takes are transcribed whole: ${e.message}", e)
        }
    }

    private fun settlePauses() {
        pausesState.value = if (store.isInstalled(SpeechModels.PAUSES)) PausesState.Downloaded else PausesState.NotOnPhone
    }

    /**
     * A new pause detector for one take (app-plan.md, Dictation › Locked takes), or null when it isn't ready. Each take
     * gets its own, made on the thread that feeds it.
     */
    override fun pauseDetector(): PauseDetector? {
        if (!pausesReady) return null
        val pauses = SpeechModels.PAUSES
        return PauseDetector(store.file(pauses, pauses.files.single().name).path)
    }

    /** Switches dictation to [model] with the current options and gets it ready. */
    suspend fun use(model: SpeechModel) = use(model, options)

    /** Switches dictation to [model] with [options] and gets it ready. */
    override suspend fun use(
        model: SpeechModel,
        options: EngineOptions,
    ) {
        unload()
        active.value = model
        this.options = options
        prefs
            .edit()
            .putString("model", model.id)
            .putBoolean("allCores", options.allCores)
            .putString("language", options.language)
            .apply()
        prepare()
    }

    /**
     * Loads [model] on its own (dictation's model is unloaded first, so two big models never share memory),
     * hands it to [block] with the time loading took, then brings dictation's model back.
     */
    suspend fun <T> withModel(
        model: SpeechModel,
        options: EngineOptions,
        block: suspend (SpeechEngine, Double) -> T,
    ): T {
        try {
            // Held throughout, so a prepare() meanwhile (the app getting dictation ready) waits instead of loading
            // dictation's model next to this one.
            return lock.withLock {
                engine.replace(null)
                state.value = ModelState.NotLoaded
                var opened: SpeechEngine? = null
                val loadMs =
                    withContext(Dispatchers.IO) {
                        SpeechLab.timed { opened = openEngine(appContext, store, model, options, cores) }
                    }
                val e = opened!!
                try {
                    block(e, loadMs)
                } finally {
                    e.close()
                }
            }
        } finally {
            prepare()
        }
    }

    private suspend fun unload() {
        lock.withLock {
            engine.replace(null)
            state.value = ModelState.NotLoaded
        }
    }

    /** Starts a take. The caller must hold RECORD_AUDIO. */
    @SuppressLint("MissingPermission")
    override fun startRecording() {
        if (recorder != null) return
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record =
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, SAMPLE_RATE / 5 * 2),
            )
        samples.clear()
        // engines that listen while you talk get the take as it records
        val live = engine.peek()?.startStream()
        stream = live
        record.startRecording()
        recorder = record
        reader =
            Thread {
                val chunk = ShortArray(SAMPLE_RATE / 20)
                while (recorder === record) {
                    val n = record.read(chunk, 0, chunk.size)
                    if (n <= 0) continue
                    var sum = 0.0
                    val floats = FloatArray(n)
                    for (i in 0 until n) {
                        val v = chunk[i] / 32768f
                        floats[i] = v
                        samples.add(v)
                        sum += v * v
                    }
                    live?.accept(floats)
                    level = (sqrt(sum / n) * 6).toFloat().coerceIn(0f, 1f)
                }
            }.apply { start() }
    }

    /** Ends the take and returns its text. Most engines transcribe after the take, not while you talk. */
    suspend fun stopAndTranscribe(): String {
        val live = stream
        val pcm = stop() ?: error("Nothing is being recorded.")
        stream = null
        if (live != null) return live.finish().trim().ifEmpty { throw NoSpeechException() }
        return transcribe(pcm)
    }

    /** Transcribes 16 kHz mono samples, for takes, checks and tests. */
    override suspend fun transcribe(pcm: FloatArray): String {
        val started = SystemClock.elapsedRealtime()
        val text = engine.use { it.transcribe(pcm) }?.trim() ?: error("${active.value.title} is not ready.")
        // How long, never what: no words reach logcat.
        Log.i(
            TAG,
            "%.1f s of audio in %d ms".format(Locale.ROOT, pcm.size / SAMPLE_RATE.toDouble(), SystemClock.elapsedRealtime() - started),
        )
        return text.ifEmpty { throw NoSpeechException() }
    }

    /**
     * Ends the take now and returns its samples, so the next take can record while [transcribe] turns these into text.
     * Null when nothing is recording. Only for engines that transcribe after the take (a live stream is dropped).
     */
    override fun endTake(): FloatArray? {
        stream?.cancel()
        stream = null
        return stop()
    }

    override fun samples(from: Int): FloatArray = samples.copyFrom(from)

    /** Drops the take without transcribing it. */
    override fun cancelRecording() {
        stream?.cancel()
        stream = null
        stop()
    }

    private fun stop(): FloatArray? {
        val record = recorder ?: return null
        recorder = null
        reader?.join(500)
        reader = null
        record.stop()
        record.release()
        level = 0f
        return samples.toArray()
    }

    /**
     * Lets go of the microphone and the loaded model. Safe at any time and more than once: a transcription running now
     * keeps the model until it ends, and [prepare] loads it again.
     */
    override fun close() {
        cancelRecording()
        engine.replace(null)
        state.value = ModelState.NotLoaded
    }

    companion object {
        const val SAMPLE_RATE = 16_000

        private const val TAG = "VoiceEngine"

        /** Reads a 16-bit mono WAV into samples (debug samples and tests). */
        fun readWav(file: File): FloatArray = readWav(file.readBytes())

        fun readWav(bytes: ByteArray): FloatArray {
            var offset = 12
            while (offset + 8 <= bytes.size) {
                val id = String(bytes, offset, 4)
                val size =
                    (bytes[offset + 4].toInt() and 0xff) or ((bytes[offset + 5].toInt() and 0xff) shl 8) or
                        ((bytes[offset + 6].toInt() and 0xff) shl 16) or ((bytes[offset + 7].toInt() and 0xff) shl 24)
                if (id == "data") {
                    val start = offset + 8
                    val count = minOf(size, bytes.size - start) / 2
                    return FloatArray(count) { i ->
                        val lo = bytes[start + 2 * i].toInt() and 0xff
                        val hi = bytes[start + 2 * i + 1].toInt()
                        ((hi shl 8) or lo).toShort() / 32768f
                    }
                }
                offset += 8 + size + (size and 1)
            }
            error("No audio data in the file")
        }
    }
}

/**
 * The phone's cores and which of them a run uses, from the kernel's per-core capacity (big.LITTLE aware) and the cores
 * the process may run on now ([allowed]: Android's cpuset for the app's state; null means all of them).
 */
internal class Cores(
    val capacities: List<Int>,
    val allowed: Set<Int>? = null,
) {
    val count = capacities.size

    /**
     * The cores a run uses: the strongest k of the allowed ones, for the k with the most k × the capacity of the weakest
     * of the k. Most of a step is split evenly over the threads, so it ends when the slowest core finishes its share.
     * Two of the allowed cores (one on a phone with fewer than 6) stay free for the app's own threads, its UI, rendering
     * and audio: a thread of the run that waits for one of them holds up every other at the step's end. In Hex Code on
     * a Galaxy A15 (2 big, 6 little at a third of their speed) all 8 cores took twice as long per take as 6, though
     * the bench, with nothing else running, was faster on 8. Of equal cores it takes the highest-numbered, as Android
     * keeps background work on the low ones. So a Pixel 9 (1 + 3 big, 4 little) runs on its 4 big cores and an A15 on
     * its 2 big and 4 of its little ones. Android keeps a process that is not on screen off some cores (a Pixel 9's
     * foreground cpuset lacks its strongest core); asking for them anyway would put more threads than cores on the
     * rest.
     */
    val runMask: Long
    val runCount: Int

    init {
        val usable = capacities.indices.filter { allowed == null || it in allowed }.ifEmpty { capacities.indices.toList() }
        val limit = (usable.size - if (usable.size >= 6) 2 else 1).coerceIn(1, MAX_THREADS)
        val strongest = usable.sortedWith(compareByDescending<Int> { capacities[it] }.thenByDescending { it }).take(limit)
        val k = (1..strongest.size).maxByOrNull { it.toLong() * capacities[strongest[it - 1]] } ?: 1
        runMask = strongest.take(k).fold(0L) { mask, i -> mask or (1L shl i) }
        runCount = k
    }

    companion object {
        /** ggml's own default caps its threads here; more costs more in waking them than it gains. */
        const val MAX_THREADS = 8

        /** Read when an engine opens: the cores allowed change as the app comes and goes from the screen. */
        fun read(): Cores {
            val n = Runtime.getRuntime().availableProcessors()
            val caps =
                (0 until n).map { cpu ->
                    runCatching { File("/sys/devices/system/cpu/cpu$cpu/cpu_capacity").readText().trim().toInt() }.getOrDefault(1024)
                }
            val allowed =
                runCatching {
                    File("/proc/self/status").useLines { lines ->
                        lines.firstOrNull { it.startsWith("Cpus_allowed_list:") }?.substringAfter(':')?.let(::cpuList)
                    }
                }.getOrNull()
            return Cores(caps, allowed)
        }

        /** "0-3,6" as {0, 1, 2, 3, 6}; null if it doesn't parse. */
        fun cpuList(text: String): Set<Int>? =
            runCatching {
                text
                    .trim()
                    .split(',')
                    .flatMap { part ->
                        val ends = part.trim().split('-').map { it.trim().toInt() }
                        (ends.first()..ends.last()).toList()
                    }.toSet()
            }.getOrNull()
    }
}

/** A growable float array the recording thread fills. */
private class FloatBuffer {
    private var data = FloatArray(VoiceEngine.SAMPLE_RATE * 10)
    private var size = 0

    @Synchronized fun add(v: Float) {
        if (size == data.size) data = data.copyOf(data.size * 2)
        data[size++] = v
    }

    @Synchronized fun clear() {
        size = 0
    }

    @Synchronized fun toArray(): FloatArray = data.copyOf(size)

    /** The samples from [from] on; empty when there are none yet. */
    @Synchronized fun copyFrom(from: Int): FloatArray = if (from >= size) FloatArray(0) else data.copyOfRange(from.coerceAtLeast(0), size)
}

/** Thread pinning, in libvoiceengine.so (cpu_affinity_jni.c). Does nothing where the library isn't supported. */
internal object CpuAffinity {
    /** Moves the calling thread to the CPUs in [mask] and returns its previous mask (0 if that failed). */
    fun set(mask: Long): Long = if (NativeSpeech.isSupported) setNative(mask) else 0L

    // NativeSpeech.isSupported has loaded the library by the time this runs.
    private external fun setNative(mask: Long): Long
}

/** A take with no speech in it: not a failure of the engine. */
class NoSpeechException : IllegalStateException("No speech was detected.")
