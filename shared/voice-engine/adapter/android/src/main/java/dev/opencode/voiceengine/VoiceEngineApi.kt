package dev.opencode.voiceengine

import kotlinx.coroutines.flow.StateFlow

/** Bytes of a model download so far, for a progress bar: [done] of [total], and while the connection is down [retryIn]. */
data class DownloadProgress(
    val done: Long,
    val total: Long,
    val secondsLeft: Long? = null,
    val bytesPerSecond: Long? = null,
    val retryIn: Int? = null,
)

/**
 * What an app uses of [VoiceEngine] to manage speech models and dictate with them, so the app can test its own code
 * against a fake. Speech never leaves the phone.
 */
interface VoiceEngineApi {
    /** Every model dictation can use: the bundled list, then the custom ones. */
    val models: List<SpeechModel>

    /** The model [prepare] loads and takes are turned into text with. */
    val activeModel: StateFlow<SpeechModel>

    val modelState: StateFlow<VoiceEngine.ModelState>

    /** How the active model runs: for Whisper, the language it hears. */
    val options: EngineOptions

    /** Loudness of the current take, 0 to 1, for a meter. */
    val level: Float

    /** All of [model]'s files are on the phone. */
    fun isInstalled(model: SpeechModel): Boolean

    /** What's on the phone of [model] so far, whole files and partial downloads. */
    fun bytesOnPhone(model: SpeechModel): Long

    /**
     * Downloads [model] and the pause detector without loading it, so dictation keeps its model meanwhile. Throws
     * [WaitingForWifiException] or [ModelDownloadException]; cancelling the caller stops it and keeps what it fetched.
     */
    suspend fun download(
        model: SpeechModel,
        progress: (DownloadProgress) -> Unit,
    )

    /** Lets [model] download on mobile data too, until it is installed or deleted. */
    fun allowMobileData(model: SpeechModel)

    /** Switches dictation to [model] with [options] and loads it. */
    suspend fun use(
        model: SpeechModel,
        options: EngineOptions,
    )

    /** Loads the active model if needed; safe to call again. */
    suspend fun prepare()

    /** Deletes [model]'s files, unloading it first when dictation uses it. */
    suspend fun delete(model: SpeechModel)

    /** Registers a GGUF model found by the app; see [VoiceEngine.addCustomModel]. */
    suspend fun addCustomModel(
        url: String,
        sha256: String,
        family: String,
        bytes: Long? = null,
        title: String? = null,
        languages: List<String> = emptyList(),
    ): SpeechModel

    /** Forgets a custom model and deletes its files. */
    suspend fun removeCustomModel(id: String)

    /**
     * Clear All Data: stops a take, unloads the model, deletes every model, partial download, the pause detector and
     * the custom models, and goes back to the default model. Stop downloads first, or they write their files again.
     */
    suspend fun removeAll()

    /** Starts a take. The caller must hold RECORD_AUDIO. */
    fun startRecording()

    /** The take's samples from [from] to now, while it records. */
    fun samples(from: Int): FloatArray

    /** Ends the take and returns its samples; null when nothing is recording. */
    fun endTake(): FloatArray?

    fun cancelRecording()

    /** Turns 16 kHz mono samples into text; throws [NoSpeechException] when there is none. */
    suspend fun transcribe(pcm: FloatArray): String

    /** A new pause detector for one take, or null when it isn't ready. */
    fun pauseDetector(): PauseDetector?

    /** Lets go of the loaded model and the microphone; safe at any time and more than once. */
    fun close()
}
