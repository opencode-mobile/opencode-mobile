package dev.opencode.mobile.domain.speech

import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.voiceengine.DownloadProgress
import dev.opencode.voiceengine.ModelDownloadException
import dev.opencode.voiceengine.ModelProblem
import dev.opencode.voiceengine.VoiceEngine
import dev.opencode.voiceengine.VoiceEngineApi
import dev.opencode.voiceengine.WaitingForWifiException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import dev.opencode.voiceengine.SpeechModel as EngineModel

/** Creates the voice engine where the phone runs it, once; null where it doesn't ([OnDeviceSpeechGate]). */
fun interface SpeechEngineProvider {
    fun engine(): VoiceEngineApi?
}

/** Whether the phone's own recogniser can dictate (the existing support probe). */
fun interface BuiltInDictationProbe {
    suspend fun available(): Boolean
}

/** Waits for a network that doesn't charge for data. */
fun interface UnmeteredNetworkWatcher {
    suspend fun awaitUnmetered()
}

data class SpeechModelsState(
    val loaded: Boolean = false,
    /** Downloadable models run here. */
    val downloadable: Boolean = false,
    val builtInAvailable: Boolean = false,
    val choice: SpeechModelChoice = SpeechModelChoice(models = emptyList(), spoken = "en"),
    /** The catalogue's Hugging Face repositories and their model ids. */
    val catalogueRepos: Map<String, String> = emptyMap(),
    /** Languages whose no-model card got Not now in a composer. */
    val declinedSetup: Set<String> = emptySet(),
    /** The "Try dictation" pill was closed, or setup was opened: it never shows again. */
    val inviteDismissed: Boolean = false,
) {
    /** The Speech models screen has something to show. */
    val available: Boolean get() = downloadable || builtInAvailable

    /** Dictation uses the phone's recogniser: chosen, or the only thing there is. */
    val usesBuiltIn: Boolean get() = !downloadable || choice.active == SpeechModelCatalogue.BUILT_IN

    /** Mic taps need a download first. */
    val needsSetup: Boolean get() = downloadable && loaded && choice.active == null

    /** No model knows the "I speak" language: the card says so and offers search. */
    val hasNoModel: Boolean get() = choice.model(choice.chosen) == null

    /** "Try dictation" has a model to offer and hasn't been answered yet. */
    val invitesDictation: Boolean get() = needsSetup && !hasNoModel && !inviteDismissed

    /** The composer's no-model card got Not now for this language, so the mic opens Speech models instead. */
    val setupDeclined: Boolean get() = hasNoModel && choice.spoken in declinedSetup
}

sealed interface SpeechModelEvent {
    data class Ready(
        val model: SpeechModel,
    ) : SpeechModelEvent

    data class Failed(
        val model: SpeechModel,
    ) : SpeechModelEvent

    data class Removed(
        val model: SpeechModel,
    ) : SpeechModelEvent
}

/**
 * The app's speech models, shared by Settings and every composer: which models there are, where
 * each is on the phone, which one dictation uses, and the one download at a time. State changes
 * run on [scope] (the main thread in the app); the engine's work runs on [io].
 */
class SpeechModelsStore(
    private val engines: SpeechEngineProvider,
    private val preferences: SpeechModelPreferences,
    private val builtInProbe: BuiltInDictationProbe,
    private val network: UnmeteredNetworkWatcher,
    private val deviceLanguage: () -> String,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) {
    private val _state = MutableStateFlow(SpeechModelsState())
    val state: StateFlow<SpeechModelsState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<SpeechModelEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SpeechModelEvent> = _events.asSharedFlow()

    private var engine: VoiceEngineApi? = null
    private var loadJob: Job? = null
    private var downloadJob: Job? = null
    private var wifiJob: Job? = null
    private var downloadingId: String? = null

    /** A stopped download, whose thread may still hold its files for up to a second. */
    private var stopped: Job? = null

    /** Counts downloads started and stopped, so a stopped one's late progress and end are ignored. */
    private var generation = 0L

    private val choice: SpeechModelChoice get() = _state.value.choice

    /** Finds out what the phone runs and what is on it; safe to call again. */
    fun load() {
        if (loadJob != null) return
        loadJob =
            scope.launch {
                val engine = withContext(io) { engines.engine() }
                val builtIn = runCatching { builtInProbe.available() }.getOrDefault(false)
                this@SpeechModelsStore.engine = engine
                val loaded = withContext(io) { engine?.let { initialChoice(it, builtIn) } } ?: builtInOnly(builtIn)
                _state.value =
                    SpeechModelsState(
                        loaded = true,
                        downloadable = engine != null,
                        builtInAvailable = builtIn,
                        choice = loaded,
                        catalogueRepos = engine?.let { SpeechModelCatalogue.catalogueRepos(it.models.map(::entryOf)) }.orEmpty(),
                        declinedSetup = preferences.declinedSetup,
                        inviteDismissed = preferences.inviteDismissed,
                    )
                log("speech models loaded downloadable=${engine != null} builtIn=$builtIn onPhone=${loaded.onPhone.size}")
                // A found model only lives on as the chosen one until it is downloaded.
                engine?.let { e -> forgetUnlistedCustomModels(e, loaded) }
            }
    }

    suspend fun awaitLoaded(): SpeechModelsState {
        load()
        return state.first { it.loaded }
    }

    private fun initialChoice(
        engine: VoiceEngineApi,
        builtIn: Boolean,
    ): SpeechModelChoice {
        val saved = preferences.chosenModel
        // A found model stays only once downloaded, or as the chosen one.
        val models =
            SpeechModelCatalogue.models(engine.models.map(::entryOf), builtIn).filter { m ->
                !m.custom || m.id == saved || engineModel(engine, m.id)?.let(engine::isInstalled) == true
            }
        val phases =
            models
                .associate { m ->
                    m.id to
                        if (m.builtIn ||
                            engineModel(engine, m.id)?.let(engine::isInstalled) == true
                        ) {
                            SpeechModelPhase.Installed
                        } else {
                            SpeechModelPhase.None
                        }
                }.filterValues { it != SpeechModelPhase.None }
        return SpeechModelChoice(
            models = models,
            spoken =
                preferences.spokenLanguage
                    ?: SpeechModelCatalogue.defaultSpoken(deviceLanguage(), SpeechModelCatalogue.spokenLanguages(models)),
            phases = phases,
            chosen = saved?.takeIf { id -> models.any { it.id == id } },
            picked = preferences.picked,
        ).settled()
    }

    private fun builtInOnly(builtIn: Boolean): SpeechModelChoice {
        val models = listOfNotNull(SpeechModelCatalogue.builtInModel().takeIf { builtIn })
        return SpeechModelChoice(
            models = models,
            spoken = preferences.spokenLanguage ?: SpeechModelCatalogue.defaultSpoken(deviceLanguage(), emptySet()),
            phases = models.associate { it.id to SpeechModelPhase.Installed },
        ).settled()
    }

    private fun forgetUnlistedCustomModels(
        engine: VoiceEngineApi,
        loaded: SpeechModelChoice,
    ) {
        val stale = engine.models.filter { it.custom && loaded.model(it.id) == null }
        if (stale.isEmpty()) return
        scope.launch { withContext(io) { stale.forEach { runCatching { engine.removeCustomModel(it.id) } } } }
    }

    fun speak(code: String) {
        preferences.spokenLanguage = code
        update { it.speak(code) }
    }

    fun pick(id: String) = update { it.pick(id) }

    /** Not now on the composer's no-model card: it isn't shown again for this language. */
    fun declineSetup() {
        val current = _state.value
        if (!current.hasNoModel) return
        val declined = current.declinedSetup + current.choice.spoken
        preferences.declinedSetup = declined
        _state.value = current.copy(declinedSetup = declined)
    }

    /** The "Try dictation" pill was answered: closed, setup opened, or a download started. [reason] is a token for the log. */
    fun dismissInvite(reason: String) {
        if (_state.value.inviteDismissed) return
        preferences.inviteDismissed = true
        _state.value = _state.value.copy(inviteDismissed = true)
        log("dictation invite dismissed reason=$reason")
    }

    /** Starts the chosen model's download, or tries a failed one again. */
    fun download() {
        val engine = engine ?: return
        dismissInvite(reason = "download")
        update { it.startDownload() }
        val id = choice.chosen ?: return
        if (choice.phaseOf(id) is SpeechModelPhase.Downloading && downloadJob?.isActive != true) run(engine, id)
    }

    /** The person chose to download the waiting model on mobile data. Try Again never does this. */
    fun useMobileData() {
        val engine = engine ?: return
        val id = choice.chosen ?: return
        val waiting = choice.phaseOf(id) as? SpeechModelPhase.WaitingForWifi ?: return
        engineModel(engine, id)?.let(engine::allowMobileData)
        update { it.withPhase(id, SpeechModelPhase.Downloading(waiting.done, waiting.total)) }
        run(engine, id)
    }

    fun cancel() = update { it.cancel() }

    fun remove(id: String) {
        val engine = engine ?: return
        val model = choice.model(id) ?: return
        val file = engineModel(engine, id)
        update { it.removed(id) }
        scope.launch {
            withContext(io) {
                file?.let {
                    runCatching { engine.delete(it) }.onFailure { e ->
                        log("speech model remove failed ${e.javaClass.simpleName}")
                    }
                }
                if (model.custom) runCatching { engine.removeCustomModel(id) }
            }
            _events.tryEmit(SpeechModelEvent.Removed(model))
        }
    }

    /** Picks a search result: a catalogue model by its id, or a found one registered with the engine first. */
    suspend fun choose(
        found: FoundSpeechModel,
        listedId: String?,
    ) {
        if (listedId != null) return pick(listedId)
        val engine = engine ?: return
        val registered =
            withContext(io) { engine.addCustomModel(found.url, found.sha256, found.family, found.bytes, found.name, found.languages) }
        val model = SpeechModelCatalogue.foundModel(entryOf(registered))
        update { it.adding(model).pick(model.id) }
    }

    /**
     * Clear All Data, as on a new install: stops a download, deletes every downloaded and found model and partial
     * download (the engine unloads first), and forgets the language, the choice and declined setup cards.
     */
    fun clearAll(): Job {
        preferences.clear()
        stopDownload()
        return scope.launch {
            val loaded = awaitLoaded()
            stopped?.join()
            val engine = engine
            if (engine != null) {
                try {
                    withContext(io) { engine.removeAll() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log("speech models clear failed ${e.javaClass.simpleName}")
                }
            }
            val builtIn = loaded.builtInAvailable
            val fresh = if (engine != null) withContext(io) { initialChoice(engine, builtIn) } else builtInOnly(builtIn)
            _state.value = _state.value.copy(choice = fresh, declinedSetup = emptySet(), inviteDismissed = false)
            log("speech models cleared")
        }
    }

    /** The engine a take records on, when dictation uses a downloaded model; it may still need [prepareActive]. */
    fun activeEngine(): VoiceEngineApi? {
        val engine = engine ?: return null
        val current = choice
        return engine.takeIf { current.model(current.active)?.builtIn == false && current.installed(current.active) }
    }

    /**
     * Gets the active downloaded model loaded for a take, with the spoken language for Whisper.
     * Null when dictation uses built-in dictation, needs a download, or the model didn't load.
     */
    suspend fun prepareActive(): VoiceEngineApi? {
        val engine = engine ?: return null
        val current = choice
        val model = current.model(current.active)?.takeIf { !it.builtIn } ?: return null
        val file = engineModel(engine, model.id) ?: return null
        val options = engine.options.copy(language = current.spoken.takeIf { model.takesLanguageHint })
        if (engine.activeModel.value.id != file.id || engine.options != options) engine.use(file, options) else engine.prepare()
        return engine.takeIf { it.modelState.value == VoiceEngine.ModelState.Ready }
    }

    private fun run(
        engine: VoiceEngineApi,
        id: String,
    ) {
        val file = engineModel(engine, id) ?: return
        val model = choice.model(id) ?: return
        stopDownload()
        val mine = generation
        val previous = stopped
        downloadingId = id
        log("speech model download start model=$id")
        downloadJob =
            scope.launch {
                // A stopped download lets go of the files within a second; wait, so two never write the same ones.
                previous?.join()
                try {
                    withContext(io) { engine.download(file) { p -> scope.launch { progress(mine, id, p) } } }
                    if (!finish(mine, id, SpeechModelPhase.Installed)) return@launch
                    log("speech model download done model=$id")
                    _events.tryEmit(SpeechModelEvent.Ready(model))
                } catch (e: CancellationException) {
                    log("speech model download stopped model=$id")
                    throw e
                } catch (e: WaitingForWifiException) {
                    val total = file.bytes
                    val onPhone = withContext(io) { engine.bytesOnPhone(file) }
                    if (!finish(mine, id, SpeechModelPhase.WaitingForWifi(onPhone, total), keepWatching = true)) return@launch
                    log("speech model download waiting-for-wifi model=$id")
                    wifiJob =
                        scope.launch {
                            network.awaitUnmetered()
                            val done = withContext(io) { engine.bytesOnPhone(file) }
                            if (choice.phaseOf(id) is SpeechModelPhase.WaitingForWifi) {
                                update { it.withPhase(id, SpeechModelPhase.Downloading(done, total)) }
                                run(engine, id)
                            }
                        }
                } catch (e: ModelDownloadException) {
                    if (!finish(mine, id, SpeechModelPhase.Failed(problemOf(e.problem)))) return@launch
                    log("speech model download failed model=$id problem=${e.problem.name}")
                    _events.tryEmit(SpeechModelEvent.Failed(model))
                } catch (e: Exception) {
                    if (!finish(mine, id, SpeechModelPhase.Failed(SpeechModelProblem.Connection))) return@launch
                    log("speech model download failed model=$id error=${e.javaClass.simpleName}")
                    _events.tryEmit(SpeechModelEvent.Failed(model))
                }
            }
    }

    /** Stops the running download and the wait for Wi-Fi; what they do after is ignored. */
    private fun stopDownload() {
        generation++
        downloadingId = null
        wifiJob?.cancel()
        wifiJob = null
        downloadJob?.let { job ->
            job.cancel()
            stopped = job
        }
        downloadJob = null
    }

    private fun progress(
        generation: Long,
        id: String,
        p: DownloadProgress,
    ) {
        if (generation != this.generation || downloadingId != id || choice.phaseOf(id) !is SpeechModelPhase.Downloading) return
        update { it.withPhase(id, SpeechModelPhase.Downloading(p.done, p.total, p.retryIn)) }
    }

    /**
     * Ends the running download's own job: its last phase, without the reconcile cancelling it mid-way. False, and
     * nothing changes, when that download was stopped or replaced since.
     */
    private fun finish(
        generation: Long,
        id: String,
        phase: SpeechModelPhase,
        keepWatching: Boolean = false,
    ): Boolean {
        if (generation != this.generation) return false
        if (!keepWatching) downloadingId = null
        downloadJob = null
        update { it.withPhase(id, phase) }
        return true
    }

    private fun update(transform: (SpeechModelChoice) -> SpeechModelChoice) {
        val before = choice
        val after = transform(before)
        if (after == before) return
        _state.value = _state.value.copy(choice = after)
        preferences.chosenModel = after.chosen
        preferences.picked = after.picked
        reconcile(before, after)
    }

    /** Applies what a change of choice implies: a dropped found model is forgotten, and an unwanted download stops. */
    private fun reconcile(
        before: SpeechModelChoice,
        after: SpeechModelChoice,
    ) {
        val engine = engine
        val dropped = before.droppedCustomModels(after)
        if (engine != null && dropped.isNotEmpty()) {
            scope.launch { withContext(io) { dropped.forEach { runCatching { engine.removeCustomModel(it.id) } } } }
        }
        val id = downloadingId ?: return
        if (after.phaseOf(id).isBusy) return
        stopDownload()
    }

    private fun engineModel(
        engine: VoiceEngineApi,
        id: String,
    ): EngineModel? = engine.models.firstOrNull { it.id == id }

    private fun log(message: String) = DiagnosticLog.info(DiagnosticLogArea.Chat, message)

    companion object {
        fun entryOf(m: EngineModel): SpeechModelCatalogue.EngineEntry =
            SpeechModelCatalogue.EngineEntry(
                id = m.id,
                title = m.title,
                bytes = m.bytes,
                family = m.family,
                languages = m.languages,
                custom = m.custom,
                url =
                    m.files
                        .firstOrNull()
                        ?.url
                        .orEmpty(),
            )

        fun problemOf(problem: ModelProblem): SpeechModelProblem =
            when (problem) {
                ModelProblem.Storage -> SpeechModelProblem.Storage
                ModelProblem.Damaged -> SpeechModelProblem.Damaged
                ModelProblem.Missing -> SpeechModelProblem.Missing
                ModelProblem.Load -> SpeechModelProblem.Setup
                ModelProblem.Connection, ModelProblem.Server, ModelProblem.WaitingForWifi -> SpeechModelProblem.Connection
            }
    }
}
