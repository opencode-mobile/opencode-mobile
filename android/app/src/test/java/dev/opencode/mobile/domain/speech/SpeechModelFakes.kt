package dev.opencode.mobile.domain.speech

import dev.opencode.voiceengine.DownloadProgress
import dev.opencode.voiceengine.EngineOptions
import dev.opencode.voiceengine.PauseDetector
import dev.opencode.voiceengine.VoiceEngine
import dev.opencode.voiceengine.VoiceEngineApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import dev.opencode.voiceengine.SpeechModel as EngineModel

internal class FakeSpeechModelPreferences : SpeechModelPreferences {
    override var spokenLanguage: String? = null
    override var chosenModel: String? = null
    override var picked: Boolean = false
    override var declinedSetup: Set<String> = emptySet()
    override var inviteDismissed: Boolean = false

    override fun clear() {
        spokenLanguage = null
        chosenModel = null
        picked = false
        declinedSetup = emptySet()
        inviteDismissed = false
    }
}

/** Downloads finish when the test says, through [downloads]. */
internal class FakeSpeechEngine : VoiceEngineApi {
    val installed = mutableSetOf<String>()
    val custom = mutableListOf<EngineModel>()
    val deleted = mutableListOf<String>()
    val removedCustom = mutableListOf<String>()
    val mobileData = mutableListOf<String>()
    val used = mutableListOf<Pair<String, EngineOptions>>()
    var downloads = mutableMapOf<String, CompletableDeferred<Unit>>()
    var downloadCalls = 0
    var cancelled = 0
    var removedAll = 0
    var recordingCancelled = 0

    /**
     * When set, the next download ignores cancellation until this completes, as a download's thread takes up to a
     * second to notice it was stopped, then throws what it was completed with.
     */
    var stubborn: CompletableDeferred<Exception>? = null
    private var running = 0
    var mostAtOnce = 0

    override val models: List<EngineModel> get() = SpeechModelFixtures.engineModels() + custom
    private val active = MutableStateFlow(models.first())
    override val activeModel: StateFlow<EngineModel> = active
    private val state = MutableStateFlow<VoiceEngine.ModelState>(VoiceEngine.ModelState.NotLoaded)
    override val modelState: StateFlow<VoiceEngine.ModelState> = state
    override var options: EngineOptions = EngineOptions()
    override val level: Float = 0f

    override fun isInstalled(model: EngineModel) = model.id in installed

    override fun bytesOnPhone(model: EngineModel) = if (model.id in installed) model.bytes else 0L

    override suspend fun download(
        model: EngineModel,
        progress: (DownloadProgress) -> Unit,
    ) {
        downloadCalls++
        running++
        mostAtOnce = maxOf(mostAtOnce, running)
        try {
            progress(DownloadProgress(model.bytes / 2, model.bytes))
            stubborn?.let { late ->
                stubborn = null
                throw kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { late.await() }
            }
            val gate = downloads.getOrPut(model.id) { CompletableDeferred() }
            try {
                gate.await()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                cancelled++
                throw e
            }
            installed += model.id
        } finally {
            running--
        }
    }

    override fun allowMobileData(model: EngineModel) {
        mobileData += model.id
    }

    override suspend fun use(
        model: EngineModel,
        options: EngineOptions,
    ) {
        used += model.id to options
        active.value = model
        this.options = options
        state.value = VoiceEngine.ModelState.Ready
    }

    override suspend fun prepare() {
        state.value = VoiceEngine.ModelState.Ready
    }

    override suspend fun delete(model: EngineModel) {
        deleted += model.id
        installed -= model.id
    }

    override suspend fun addCustomModel(
        url: String,
        sha256: String,
        family: String,
        bytes: Long?,
        title: String?,
        languages: List<String>,
    ): EngineModel {
        val model =
            SpeechModelFixtures
                .engineModel("custom-${sha256.take(12)}", title.orEmpty(), bytes ?: 0, family, languages, custom = true)
                .let { it.copy(files = listOf(it.files.single().copy(url = url))) }
        custom += model
        return model
    }

    override suspend fun removeCustomModel(id: String) {
        removedCustom += id
        custom.removeAll { it.id == id }
    }

    override suspend fun removeAll() {
        removedAll++
        installed.clear()
        custom.clear()
    }

    override fun startRecording() = Unit

    override fun samples(from: Int) = FloatArray(0)

    override fun endTake(): FloatArray? = null

    override fun cancelRecording() {
        recordingCancelled++
    }

    override suspend fun transcribe(pcm: FloatArray) = ""

    override fun pauseDetector(): PauseDetector? = null

    override fun close() = Unit
}
