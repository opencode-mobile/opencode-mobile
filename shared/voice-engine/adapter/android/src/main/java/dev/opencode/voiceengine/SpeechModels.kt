package dev.opencode.voiceengine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import dev.opencode.voiceengine.hex.ModelStore as FileStore

/** One file of a speech model, pinned to a revision and checked by its size and SHA-256. */
data class ModelFile(
    val name: String,
    val url: String,
    val bytes: Long,
    val sha256: String,
)

/**
 * A speech model the app can run, from `assets/lab/models.json`.
 * [engine] says what runs it: "transcribe.cpp" (one GGUF file) or "android" (the phone's own recognizer, nothing to
 * download). [family] is transcribe.cpp's model family ("parakeet", "whisper" or "silero_vad") and [kind] the weights'
 * quantization ("Q8_0"). [languages] are the short codes it transcribes. The word error rates are published ones
 * (LibriSpeech test-clean and FLEURS English), in percent, for comparison only. [wifiFirst] downloads wait for a
 * network that doesn't charge for data unless the person chooses mobile data ([VoiceEngine.useMobileData]).
 */
data class SpeechModel(
    val id: String,
    val title: String,
    val engine: String,
    val kind: String,
    val params: Long,
    val license: String,
    val source: String,
    val note: String,
    val librispeechWer: Double?,
    val fleursWer: Double?,
    val files: List<ModelFile>,
    val family: String = "",
    val languages: List<String> = emptyList(),
    val revision: String = "",
    val wifiFirst: Boolean = false,
) {
    val bytes: Long get() = files.sumOf { it.bytes }
}

/** A test recording with the text a good transcript would have, from `assets/lab/clips.json`. */
data class TestClip(
    val id: String,
    val file: String,
    val seconds: Double,
    val voice: String,
    val reference: String,
)

object SpeechModels {
    const val TRANSCRIBE_CPP = "transcribe.cpp"
    const val PARAKEET = "parakeet"
    const val WHISPER = "whisper"
    const val SILERO_VAD = "silero_vad"

    /**
     * What dictation uses until someone picks another model: Parakeet TDT 0.6B V2, the model the iPhone runs, as a Q8_0
     * GGUF on transcribe.cpp.
     */
    const val DICTATION_DEFAULT = "parakeet-v2-q8"

    /**
     * The pause detector that cuts a locked take into parts while it records (app-plan.md, Dictation › Locked takes):
     * Silero VAD v6.2 on transcribe.cpp. Pinned to a Hugging Face revision and checked by its SHA-256 like the speech
     * models, and fetched with dictation's model; it isn't one the lab lists.
     */
    val PAUSES =
        SpeechModel(
            id = "silero-vad-v6.2",
            title = "Silero VAD v6.2",
            engine = TRANSCRIBE_CPP,
            kind = "F32",
            params = 309_633,
            license = "MIT",
            source = "https://huggingface.co/handy-computer/silero-vad-v6.2-gguf",
            note = "Finds the pauses a locked take is cut at.",
            librispeechWer = null,
            fleursWer = null,
            files =
                listOf(
                    ModelFile(
                        "silero-vad-v6.2-F32.gguf",
                        "https://huggingface.co/handy-computer/silero-vad-v6.2-gguf/resolve/a9b2d61c20ae4ddf3644edb34969e8185a485448/silero-vad-v6.2-F32.gguf",
                        1_241_056,
                        "0d871a800c420fdd5d1b17a3aea4296d1c39608f0ff4a9295eb76457eb1c88e6",
                    ),
                ),
            family = SILERO_VAD,
            revision = "a9b2d61c20ae4ddf3644edb34969e8185a485448",
        )

    fun load(context: Context): List<SpeechModel> =
        parse(
            context.assets
                .open("lab/models.json")
                .bufferedReader()
                .readText(),
        )

    /** Reads a `models.json` (`{"models": [...]}`). */
    fun parse(json: String): List<SpeechModel> {
        val models = JSONObject(json).getJSONArray("models")
        return (0 until models.length()).map { i -> fromJson(models.getJSONObject(i)) }
    }

    internal fun fromJson(m: JSONObject): SpeechModel {
        val files = m.getJSONArray("files")
        val languages = m.optJSONArray("languages") ?: JSONArray()
        return SpeechModel(
            id = m.getString("id"),
            title = m.getString("title"),
            engine = m.getString("engine"),
            kind = m.getString("kind"),
            params = m.optLong("params"),
            license = m.optString("license"),
            source = m.optString("source"),
            note = m.optString("note"),
            librispeechWer = m.optDouble("librispeechWer").takeUnless { it.isNaN() },
            fleursWer = m.optDouble("fleursWer").takeUnless { it.isNaN() },
            files =
                (0 until files.length()).map { j ->
                    val f = files.getJSONObject(j)
                    ModelFile(f.getString("name"), f.getString("url"), f.getLong("bytes"), f.getString("sha256"))
                },
            family = m.optString("family"),
            languages = (0 until languages.length()).map { languages.getString(it) },
            revision = m.optString("revision"),
            wifiFirst = m.optBoolean("wifiFirst"),
        )
    }

    fun clips(context: Context): List<TestClip> =
        parseClips(
            context.assets
                .open("lab/clips.json")
                .bufferedReader()
                .readText(),
        )

    /** Reads a `clips.json`; [prefix] goes in front of each id ("edacc/" for a set copied onto the phone). */
    fun parseClips(
        json: String,
        prefix: String = "",
    ): List<TestClip> {
        val clips = JSONObject(json).getJSONArray("clips")
        return (0 until clips.length()).map { i ->
            val c = clips.getJSONObject(i)
            TestClip(
                prefix + c.getString("id"),
                c.getString("file"),
                c.getDouble("seconds"),
                c.getString("voice"),
                c.getString("reference"),
            )
        }
    }

    fun clipAudio(
        context: Context,
        clip: TestClip,
    ): FloatArray = context.assets.open("lab/${clip.file}").use { VoiceEngine.readWav(it.readBytes()) }
}

/** A Wi-Fi-first download on a network that charges for data: it waits until [VoiceEngine.useMobileData]. */
class WaitingForWifiException(
    val bytes: Long,
) : IOException("Waiting for Wi-Fi to download ${(bytes + 500_000) / 1_000_000} MB.")

/**
 * Where model files live: the app's no-backup folder, `models/<id>/`, each file named after its SHA-256 as Hex's
 * [FileStore] names it. Each file downloads through its own [FileStore]: resumed with an HTTP `Range` after a dropped
 * connection, held back on a network that charges for data when the model is Wi-Fi-first, checked against its size and
 * SHA-256, and moved into place atomically. Debug builds can be filled without downloading: `adb push` to
 * /data/local/tmp, then `adb shell run-as <app id> cp` into that folder, with the names [file] gives.
 */
class ModelStore(
    context: Context,
) {
    private val app = context.applicationContext
    private val root = File(app.noBackupFilesDir, "models")
    private val files = ConcurrentHashMap<String, FileStore>()
    private val woken = Semaphore(0)

    private fun store(
        model: SpeechModel,
        file: ModelFile,
    ): FileStore =
        files.getOrPut("${model.id}/${file.name}/${file.sha256}") {
            FileStore(
                name = file.name.substringBeforeLast('.'),
                size = file.bytes,
                hash = file.sha256,
                url = file.url,
                extension = file.name.substringAfterLast('.', "bin"),
                wifiFirst = model.wifiFirst,
                dir = { dir(model) },
            )
        }

    private fun fileOf(
        model: SpeechModel,
        name: String,
    ) = model.files.firstOrNull { it.name == name } ?: error("${model.id} has no file $name")

    fun dir(model: SpeechModel) = File(root, model.id)

    /** Where [model]'s file [name] (as in models.json) is kept on the phone. */
    fun file(
        model: SpeechModel,
        name: String,
    ) = File(dir(model), store(model, fileOf(model, name)).fileName)

    fun isInstalled(model: SpeechModel) = model.files.all { store(model, it).installedIn(dir(model)) != null }

    /** Every file is on the phone and matches its SHA-256 (hashed once per process); a file that doesn't is deleted. */
    fun verified(model: SpeechModel) = model.files.all { store(model, it).verifiedIn(dir(model)) != null }

    /** What's on the phone of [model] so far, whole files and `.part`s, for "Stopped at 120 of 640 MB". */
    fun bytesOnPhone(model: SpeechModel): Long =
        model.files.sumOf { f ->
            val s = store(model, f)
            if (s.installedIn(dir(model)) != null) f.bytes else s.partIn(dir(model)).length().coerceAtMost(f.bytes)
        }

    /** A download waiting to retry tries again now. */
    fun tryNow() = woken.release()

    /** Lets [model]'s Wi-Fi-first files download on mobile data too, until they're installed or deleted. */
    fun useMobileData(model: SpeechModel) {
        app
            .getSharedPreferences("models", Context.MODE_PRIVATE)
            .edit()
            .apply { model.files.forEach { putBoolean("${it.name.substringBeforeLast('.')}.mobileData", true) } }
            .apply()
    }

    fun delete(model: SpeechModel) {
        model.files.forEach { store(model, it).deleteIn(dir(model)) }
        dir(model).deleteRecursively()
    }

    /**
     * Deletes what no listed model, nor the pause detector ([SpeechModels.PAUSES]), uses: other models' folders and
     * loose files, and the folder the removed sherpa-onnx and LiteRT engines kept their models in (`files/models`).
     * Returns the names it removed.
     */
    fun removeUnlisted(models: List<SpeechModel>): List<String> {
        val keep = models.map { it.id }.toSet() + SpeechModels.PAUSES.id
        val legacy = File(app.filesDir, "models")
        val removed = mutableListOf<String>()
        if (legacy.exists() && legacy.deleteRecursively()) removed += "files/models"
        root
            .listFiles()
            .orEmpty()
            .filter { !(it.isDirectory && it.name in keep) }
            .forEach {
                it.deleteRecursively()
                removed += it.name
            }
        return removed
    }

    /**
     * Downloads the files that are missing, carrying on a `.part` an earlier attempt left. [progress] gets bytes on the
     * phone and bytes in all. A dropped connection is retried after 1, 2, 4 and 8 s, counted down through [retrying]
     * ([tryNow] cuts the wait short), and an attempt that got further starts that count again. A Wi-Fi-first model on
     * a network that charges for data throws [WaitingForWifiException].
     */
    fun download(
        model: SpeechModel,
        retrying: (Int) -> Unit = {},
        progress: (Long, Long) -> Unit,
    ) {
        dir(model).mkdirs()
        var before = 0L
        for (f in model.files) {
            val s = store(model, f)
            var failures = 0
            var last = s.partIn(dir(model)).length()
            var reported = 0L
            while (true) {
                val state =
                    s.downloadNow(app) { bytes ->
                        val now = System.currentTimeMillis()
                        if (now - reported >= PROGRESS_MS) {
                            reported = now
                            progress(before + bytes, model.bytes)
                        }
                    }
                when (state) {
                    FileStore.State.Ready -> break
                    FileStore.State.WaitingForWifi -> throw WaitingForWifiException(model.bytes - bytesOnPhone(model))
                    is FileStore.State.Loading -> backOff(1_000, retrying)
                    FileStore.State.Available -> throw IOException("The download of ${model.title} was stopped.")
                    is FileStore.State.Retry ->
                        when (state.problem) {
                            FileStore.Problem.Space -> throw IOException("There isn't enough space on the phone for ${model.title}.")
                            FileStore.Problem.Server -> throw IOException("${model.title} didn't download from its server. Try again.")
                            FileStore.Problem.Connection -> {
                                val now = s.partIn(dir(model)).length()
                                if (now > last) failures = 0
                                last = now
                                if (failures >= BACKOFF_MS.size) throw IOException("No connection to download ${model.title}.")
                                backOff(BACKOFF_MS[failures++], retrying)
                            }
                        }
                }
            }
            before += f.bytes
            progress(before, model.bytes)
        }
    }

    /** Waits [ms] a second at a time, telling [retrying] the seconds left, unless [tryNow] ends it sooner. */
    private fun backOff(
        ms: Long,
        retrying: (Int) -> Unit,
    ) {
        woken.drainPermits()
        var left = ms
        while (left > 0) {
            retrying(((left + 999) / 1_000).toInt())
            val step = minOf(left, 1_000)
            if (woken.tryAcquire(step, TimeUnit.MILLISECONDS)) break
            left -= step
        }
        retrying(0)
    }

    companion object {
        /** Waits between failed attempts that got no further: four retries, then the download fails. */
        val BACKOFF_MS = longArrayOf(1_000, 2_000, 4_000, 8_000)
        const val PROGRESS_MS = 250L
    }
}
