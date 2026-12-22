package dev.opencode.voiceengine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import dev.opencode.voiceengine.hex.ModelStore as FileStore

/** One file of a speech model, pinned to a revision and checked by its size and SHA-256. */
data class ModelFile(
    val name: String,
    val url: String,
    val bytes: Long,
    val sha256: String,
)

/**
 * A speech model the app can run, from `assets/lab/models.json` or registered by the app ([VoiceEngine.addCustomModel]).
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
    /** Registered by the app rather than listed with the library: it may come from any HTTPS host. */
    val custom: Boolean = false,
) {
    val bytes: Long get() = files.sumOf { it.bytes }
}

/** A test recording with the text a good transcript would have, from `assets/lab/clips.json` (src/lab/assets: Hex Code and tests only). */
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

    /** The families a custom model can be: the ones libvoiceengine.so keeps that turn speech into text. */
    val TRANSCRIBING_FAMILIES = setOf(PARAKEET, WHISPER)

    /**
     * What dictation uses until someone picks another model: Parakeet TDT-CTC 110M as a Q8_0 GGUF on transcribe.cpp.
     * About four times faster than [MORE_ACCURATE] on a Pixel 9 and a Galaxy A15, a 135 MB download instead of 730.
     */
    const val DICTATION_DEFAULT = "parakeet-110m-q8"

    /**
     * Parakeet TDT 0.6B V2, the model the iPhone runs: fewer word errors (2.7% against 8.1% on the technical clips),
     * a larger download, and about four times the wait. It was the default before [DICTATION_DEFAULT].
     */
    const val MORE_ACCURATE = "parakeet-v2-q8"

    /** The models an app offers for dictation, default first. */
    val DICTATION_CHOICES = listOf(DICTATION_DEFAULT, MORE_ACCURATE)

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

    /** Reads a `models.json` (`{"models": [...]}`), the bundled list or the app's custom models. */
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
            custom = m.optBoolean("custom"),
        )
    }

    internal fun toJson(m: SpeechModel): JSONObject =
        JSONObject()
            .put("id", m.id)
            .put("title", m.title)
            .put("engine", m.engine)
            .put("kind", m.kind)
            .put("params", m.params)
            .put("license", m.license)
            .put("source", m.source)
            .put("note", m.note)
            .put("family", m.family)
            .put("languages", JSONArray(m.languages))
            .put("revision", m.revision)
            .put("wifiFirst", m.wifiFirst)
            .put("custom", m.custom)
            .put(
                "files",
                JSONArray(
                    m.files.map {
                        JSONObject()
                            .put("name", it.name)
                            .put("url", it.url)
                            .put("bytes", it.bytes)
                            .put("sha256", it.sha256)
                    },
                ),
            )

    /**
     * A custom model for transcribe.cpp from one GGUF file at [url] (HTTPS), checked against [sha256] and [bytes]. Its
     * id comes from the checksum, so registering the same file twice gives the same model.
     */
    fun custom(
        url: String,
        sha256: String,
        family: String,
        bytes: Long,
        title: String? = null,
        languages: List<String> = emptyList(),
        wifiFirst: Boolean = true,
    ): SpeechModel {
        val hash = sha256.lowercase()
        require(Regex("[0-9a-f]{64}").matches(hash)) { "The SHA-256 must be 64 hexadecimal digits." }
        require(family in TRANSCRIBING_FAMILIES) { "A custom model must be one of ${TRANSCRIBING_FAMILIES.joinToString()}." }
        require(bytes > 0) { "The model's size must be known." }
        val parsed = runCatching { URL(url) }.getOrNull()
        require(parsed != null && parsed.protocol == "https" && parsed.userInfo == null) { "The model's URL must be HTTPS." }
        val fileName =
            parsed.path
                .substringAfterLast('/')
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifEmpty { "model.gguf" }
                .let { if ('.' in it) it else "$it.gguf" }
        return SpeechModel(
            id = "custom-${hash.take(12)}",
            title = title ?: fileName.substringBeforeLast('.'),
            engine = TRANSCRIBE_CPP,
            kind = "custom",
            params = 0,
            license = "",
            source = url,
            note = "Added by URL.",
            librispeechWer = null,
            fleursWer = null,
            files = listOf(ModelFile(fileName, url, bytes, hash)),
            family = family,
            languages = languages.ifEmpty { if (family == PARAKEET) listOf("en") else emptyList() },
            wifiFirst = wifiFirst,
            custom = true,
        )
    }

    /** The size of the file at [url], from a HEAD request that follows redirects; null when the server doesn't say. */
    internal fun remoteSize(url: String): Long? {
        var target = URL(url)
        repeat(6) {
            val http = target.openConnection() as HttpURLConnection
            try {
                http.requestMethod = "HEAD"
                http.instanceFollowRedirects = false
                http.connectTimeout = 15_000
                http.readTimeout = 30_000
                http.setRequestProperty("User-Agent", "VoiceEngineModelDownloader/1")
                http.setRequestProperty("Accept-Encoding", "identity")
                when (http.responseCode) {
                    200 -> return http.contentLengthLong.takeIf { it > 0 }
                    301, 302, 303, 307, 308 -> {
                        // Hugging Face says the size of a large file on its redirect.
                        http.getHeaderField("X-Linked-Size")?.toLongOrNull()?.let { return it }
                        target = URL(target, http.getHeaderField("Location") ?: return null)
                        if (target.protocol != "https") return null
                    }
                    else -> return null
                }
            } finally {
                http.disconnect()
            }
        }
        return null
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

/**
 * Why a speech model isn't ready, as a value an app can put in its own words: its messages are English for logs and the
 * lab only.
 */
enum class ModelProblem {
    /** No connection, or it kept dropping. */
    Connection,

    /** The server sent something other than the file. */
    Server,

    /** Not enough free storage on the phone. */
    Storage,

    /** The file didn't match its SHA-256, twice. */
    Damaged,

    /** The server says the file isn't there, or that it needs a sign-in. */
    Missing,

    /** Downloaded, but it didn't load (out of memory, a file transcribe.cpp can't read, no native library). */
    Load,

    /** A Wi-Fi-first download on a network that charges for data ([WaitingForWifiException]). */
    WaitingForWifi,
}

/** A model download that failed for [problem]. */
open class ModelDownloadException(
    val problem: ModelProblem,
    message: String,
) : IOException(message)

/** A Wi-Fi-first download on a network that charges for data: it waits until [VoiceEngine.useMobileData]. */
class WaitingForWifiException(
    val bytes: Long,
) : ModelDownloadException(ModelProblem.WaitingForWifi, "Waiting for Wi-Fi to download ${(bytes + 500_000) / 1_000_000} MB.")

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
                anyHost = model.custom,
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

    /** Clear All Data: every model's folder and `.part`s, the pause detector, the custom list and mobile-data choices. */
    fun deleteAll() {
        root.deleteRecursively()
        // Each file's checked hash is remembered per process; a file downloaded again is checked again.
        files.clear()
        val choices = app.getSharedPreferences("models", Context.MODE_PRIVATE)
        val allowed = choices.all.keys.filter { it.endsWith(".mobileData") }
        choices.edit().apply { allowed.forEach(::remove) }.apply()
    }

    /**
     * Deletes what no listed model, nor the pause detector ([SpeechModels.PAUSES]), uses: other models' folders and
     * loose files, and the folder the removed sherpa-onnx and LiteRT engines kept their models in (`files/models`).
     * Returns the names it removed.
     */
    fun removeUnlisted(models: List<SpeechModel>): List<String> {
        val keep = models.map { it.id }.toSet() + SpeechModels.PAUSES.id + CUSTOM_LIST
        val legacy = File(app.filesDir, "models")
        val removed = mutableListOf<String>()
        if (legacy.exists() && legacy.deleteRecursively()) removed += "files/models"
        root
            .listFiles()
            .orEmpty()
            .filter { !(it.name in keep && (it.isDirectory || it.name == CUSTOM_LIST)) }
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
     * a network that charges for data throws [WaitingForWifiException], and other failures [ModelDownloadException].
     * Once [stopped] says true the download ends within a second, a stalled read included, and throws [CancellationException], keeping
     * what it fetched so the next call resumes.
     */
    fun download(
        model: SpeechModel,
        retrying: (Int) -> Unit = {},
        stopped: () -> Boolean = { false },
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
                if (stopped()) throw CancellationException("The download of ${model.title} was stopped.")
                val state =
                    s.downloadNow(app, bytes = { bytes ->
                        val now = System.currentTimeMillis()
                        if (now - reported >= PROGRESS_MS) {
                            reported = now
                            progress(before + bytes, model.bytes)
                        }
                    }, stopped = stopped)
                when (state) {
                    FileStore.State.Ready -> break
                    FileStore.State.WaitingForWifi -> throw WaitingForWifiException(model.bytes - bytesOnPhone(model))
                    is FileStore.State.Loading -> backOff(1_000, retrying, stopped)
                    FileStore.State.Available ->
                        if (stopped()) {
                            throw CancellationException("The download of ${model.title} was stopped.")
                        } else {
                            throw ModelDownloadException(ModelProblem.Server, "The download of ${model.title} was deleted.")
                        }
                    is FileStore.State.Retry ->
                        when (state.problem) {
                            FileStore.Problem.Space ->
                                throw ModelDownloadException(
                                    ModelProblem.Storage,
                                    "There isn't enough space on the phone for ${model.title}.",
                                )
                            FileStore.Problem.Server ->
                                throw ModelDownloadException(
                                    ModelProblem.Server,
                                    "${model.title} didn't download from its server. Try again.",
                                )
                            FileStore.Problem.Damaged ->
                                throw ModelDownloadException(ModelProblem.Damaged, "${model.title} didn't match its checksum. Try again.")
                            FileStore.Problem.Missing ->
                                throw ModelDownloadException(ModelProblem.Missing, "${model.title} isn't on its server any more.")
                            FileStore.Problem.Connection -> {
                                val now = s.partIn(dir(model)).length()
                                if (now > last) failures = 0
                                last = now
                                if (failures >= BACKOFF_MS.size) {
                                    throw ModelDownloadException(ModelProblem.Connection, "No connection to download ${model.title}.")
                                }
                                backOff(BACKOFF_MS[failures++], retrying, stopped)
                            }
                        }
                }
            }
            before += f.bytes
            progress(before, model.bytes)
        }
    }

    /**
     * Waits [ms] a second at a time, telling [retrying] the seconds left, unless [tryNow] ends it sooner. Throws
     * [CancellationException] once [stopped] says true.
     */
    private fun backOff(
        ms: Long,
        retrying: (Int) -> Unit,
        stopped: () -> Boolean = { false },
    ) {
        woken.drainPermits()
        var left = ms
        while (left > 0) {
            if (stopped()) throw CancellationException("The download was stopped.")
            retrying(((left + 999) / 1_000).toInt())
            val step = minOf(left, 1_000)
            if (woken.tryAcquire(step, TimeUnit.MILLISECONDS)) break
            left -= step
        }
        retrying(0)
    }

    /** The custom models the app registered ([VoiceEngine.addCustomModel]). */
    internal fun customModels(): List<SpeechModel> =
        runCatching { SpeechModels.parse(File(root, CUSTOM_LIST).readText()) }.getOrDefault(emptyList())

    internal fun saveCustomModels(models: List<SpeechModel>) {
        root.mkdirs()
        val file = File(root, CUSTOM_LIST)
        val temp = File(root, "$CUSTOM_LIST.tmp")
        temp.writeText(JSONObject().put("models", JSONArray(models.map(SpeechModels::toJson))).toString())
        if (!temp.renameTo(file)) throw IOException("Could not save the custom models.")
    }

    companion object {
        /** Waits between failed attempts that got no further: four retries, then the download fails. */
        val BACKOFF_MS = longArrayOf(1_000, 2_000, 4_000, 8_000)
        const val PROGRESS_MS = 250L
        private const val CUSTOM_LIST = "custom.json"
    }
}
