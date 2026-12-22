package dev.opencode.mobile.ui.settings.speechmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.speech.FoundSpeechModel
import dev.opencode.mobile.domain.speech.SpeechModel
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue
import dev.opencode.mobile.domain.speech.SpeechModelChoice
import dev.opencode.mobile.domain.speech.SpeechModelEvent
import dev.opencode.mobile.domain.speech.SpeechModelPhase
import dev.opencode.mobile.domain.speech.SpeechModelProblem
import dev.opencode.mobile.domain.speech.SpeechModelSearchClient
import dev.opencode.mobile.domain.speech.SpeechModelSearchFilter
import dev.opencode.mobile.domain.speech.SpeechModelSearchGroup
import dev.opencode.mobile.domain.speech.SpeechModelSearchGroups
import dev.opencode.mobile.domain.speech.SpeechModelSearchRow
import dev.opencode.mobile.domain.speech.SpeechModelsState
import dev.opencode.mobile.domain.speech.SpeechModelsStore
import dev.opencode.mobile.ui.components.ComposerDictationUiState
import dev.opencode.mobile.ui.components.DictationNotice
import dev.opencode.mobile.ui.components.OpenCodeDictationUnavailableReason
import dev.opencode.mobile.ui.sessionchat.dictation.ComposerDictationRegion
import dev.opencode.voiceengine.VoiceEngineApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/** The one main card of the Speech models screen: the only place to download, follow, retry or try a model. */
sealed interface SpeechModelsCard {
    /** No model knows the spoken language (not reached with the Android catalogue, kept for parity). */
    data class Gap(
        val builtInAvailable: Boolean,
    ) : SpeechModelsCard

    /** The chosen model isn't on the phone: Download · size. */
    data class Offer(
        val model: SpeechModel,
        val inUse: SpeechModel?,
    ) : SpeechModelsCard

    data class Downloading(
        val model: SpeechModel,
        val fraction: Float,
        val inUse: SpeechModel?,
    ) : SpeechModelsCard

    /** Held on a network that charges for data: Use mobile data. */
    data class WaitingForWifi(
        val model: SpeechModel,
        val fraction: Float,
        val inUse: SpeechModel?,
    ) : SpeechModelsCard

    data class Failed(
        val model: SpeechModel,
        val problem: SpeechModelProblem,
        val inUse: SpeechModel?,
    ) : SpeechModelsCard

    /** Installed, or built-in dictation: Try it. */
    data class Ready(
        val model: SpeechModel,
    ) : SpeechModelsCard
}

data class SpeechModelsPickerRow(
    val model: SpeechModel,
    val selected: Boolean,
    val suggested: Boolean,
    val onPhone: Boolean,
)

data class SpeechModelsStorageRow(
    val model: SpeechModel,
    val inUse: Boolean,
)

/** The remove dialog: what it frees and what dictation does after. */
data class SpeechModelsRemoval(
    val model: SpeechModel,
    val inUse: Boolean,
    val next: SpeechModel?,
)

enum class SpeechModelsSheet { Language, Picker, Search }

sealed interface SpeechModelsSearch {
    data object Searching : SpeechModelsSearch

    data class Results(
        val groups: List<SpeechModelSearchGroup>,
    ) : SpeechModelsSearch

    data class Empty(
        val query: String,
    ) : SpeechModelsSearch

    data object Failed : SpeechModelsSearch
}

sealed interface SpeechModelsSnackbar {
    val id: Long

    data class Ready(
        val name: String,
        override val id: Long,
    ) : SpeechModelsSnackbar

    data class Removed(
        val name: String,
        override val id: Long,
    ) : SpeechModelsSnackbar
}

/** Try it: the normal dictation card on the chosen model, inserting nothing. */
data class SpeechModelsTryOut(
    val model: SpeechModel,
    val spoken: String,
    val dictation: ComposerDictationUiState,
)

data class SpeechModelsUiState(
    val loaded: Boolean = false,
    val downloadable: Boolean = false,
    val spoken: String = "en",
    /** Codes "I speak" offers; the view sorts them by their names. */
    val spokenLanguages: List<String> = emptyList(),
    val card: SpeechModelsCard? = null,
    val chosen: SpeechModel? = null,
    val pickerRows: List<SpeechModelsPickerRow> = emptyList(),
    val storage: List<SpeechModelsStorageRow> = emptyList(),
    val sheet: SpeechModelsSheet? = null,
    val query: String = "",
    val search: SpeechModelsSearch = SpeechModelsSearch.Searching,
    val removal: SpeechModelsRemoval? = null,
    val snackbar: SpeechModelsSnackbar? = null,
    val tryOut: SpeechModelsTryOut? = null,
    /** What the last try-out take ended with, such as no speech; outlives the card. */
    val tryOutNotice: DictationNotice? = null,
    /** Dictation runs on the phone's recogniser rather than a downloaded model. */
    val usesBuiltIn: Boolean = false,
) {
    val storageBytes: Long get() = storage.sumOf { it.model.bytes }
}

/** Settings › Speech models: the spoken language, the dictation card, the model picker, search and storage. */
@HiltViewModel
class SpeechModelsViewModel
    @Inject
    constructor(
        private val store: SpeechModelsStore,
        private val search: SpeechModelSearchClient,
    ) : ViewModel() {
        private val _state = MutableStateFlow(SpeechModelsUiState())
        val state: StateFlow<SpeechModelsUiState> = _state.asStateFlow()

        private var searchJob: Job? = null
        private var found: List<FoundSpeechModel> = emptyList()
        private var snackbarSequence = 0L
        private var tryOutModel: SpeechModel? = null

        /** The try-out card's dictation, the same logic as a composer's; its Insert ends the try-out. */
        val tryOutDictation =
            ComposerDictationRegion(
                nowMs = System::currentTimeMillis,
                logArea = DiagnosticLogArea.Chat,
                onChange = ::publishTryOut,
                onCommit = { tryOutModel = null },
            )

        /** Debounce before a typed query goes out, so each keystroke doesn't. */
        internal var searchDelayMs = SEARCH_DELAY_MS

        init {
            store.load()
            viewModelScope.launch { store.state.collect(::publish) }
            viewModelScope.launch {
                store.events.collect { event ->
                    val snackbar =
                        when (event) {
                            is SpeechModelEvent.Ready -> SpeechModelsSnackbar.Ready(event.model.name, ++snackbarSequence)
                            is SpeechModelEvent.Removed -> SpeechModelsSnackbar.Removed(event.model.name, ++snackbarSequence)
                            is SpeechModelEvent.Failed -> null
                        }
                    if (snackbar != null) _state.value = _state.value.copy(snackbar = snackbar)
                }
            }
        }

        private fun publish(models: SpeechModelsState) {
            val choice = models.choice
            val current = _state.value
            _state.value =
                current.copy(
                    loaded = models.loaded,
                    downloadable = models.downloadable,
                    spoken = choice.spoken,
                    spokenLanguages = SpeechModelCatalogue.spokenLanguages(choice.models).toList(),
                    card = cardOf(choice),
                    chosen = choice.model(choice.chosen),
                    pickerRows = pickerRowsOf(choice),
                    storage = choice.onPhone.map { SpeechModelsStorageRow(it, inUse = it.id == choice.active) },
                    usesBuiltIn = models.usesBuiltIn,
                    search =
                        if (current.search is SpeechModelsSearch.Results) {
                            SpeechModelsSearch.Results(
                                groupsOf(current.query, choice),
                            )
                        } else {
                            current.search
                        },
                )
        }

        fun openLanguages() = openSheet(SpeechModelsSheet.Language)

        fun openPicker() = openSheet(SpeechModelsSheet.Picker)

        fun openSearch() {
            openSheet(SpeechModelsSheet.Search)
            setQuery("", immediately = true)
        }

        fun closeSheet() {
            searchJob?.cancel()
            _state.value = _state.value.copy(sheet = null)
        }

        private fun openSheet(sheet: SpeechModelsSheet) {
            _state.value = _state.value.copy(sheet = sheet)
        }

        fun speak(code: String) {
            closeSheet()
            store.speak(code)
        }

        fun pick(id: String) {
            closeSheet()
            store.pick(id)
        }

        fun useBuiltIn() = store.pick(SpeechModelCatalogue.BUILT_IN)

        fun download() = store.download()

        fun cancelDownload() = store.cancel()

        fun useMobileData() = store.useMobileData()

        fun askRemove(id: String) {
            val choice = store.state.value.choice
            val model = choice.model(id) ?: return
            val inUse = choice.active == id
            _state.value = _state.value.copy(removal = SpeechModelsRemoval(model, inUse, choice.nextAfterRemoving(id).takeIf { inUse }))
        }

        fun dismissRemoval() {
            _state.value = _state.value.copy(removal = null)
        }

        fun confirmRemoval() {
            val removal = _state.value.removal ?: return
            _state.value = _state.value.copy(removal = null)
            store.remove(removal.model.id)
        }

        /** Try it: starts a take on the chosen, ready model. The caller holds RECORD_AUDIO. */
        fun startTryOut(languageLabel: String) {
            val card = _state.value.card as? SpeechModelsCard.Ready ?: return
            tryOutModel = card.model
            tryOutDictation.startTake(languageLabel)
        }

        /** Try it without the microphone: the card says so, as a composer's would. */
        fun tryOutDenied(languageLabel: String) {
            val card = _state.value.card as? SpeechModelsCard.Ready ?: return
            tryOutModel = card.model
            tryOutDictation.showUnavailable(OpenCodeDictationUnavailableReason.PermissionDenied, languageLabel = languageLabel)
        }

        fun endTryOut() {
            tryOutModel = null
            tryOutDictation.discardAll("tryout")
            publishTryOut()
        }

        /** The engine a try-out take records on. */
        fun tryOutEngine(): VoiceEngineApi? = store.activeEngine()

        /** Loads the model a try-out take runs on; false when it can't. */
        suspend fun prepareTryOut(): Boolean = store.prepareActive() != null

        private fun publishTryOut() {
            val model = tryOutModel
            val region = tryOutDictation.state.value
            val dictation = region.dictation
            if (dictation == null) tryOutModel = null
            _state.value =
                _state.value.copy(
                    tryOut = if (model != null && dictation != null) SpeechModelsTryOut(model, _state.value.spoken, dictation) else null,
                    tryOutNotice = region.notice,
                )
        }

        override fun onCleared() {
            tryOutDictation.dispose()
        }

        fun consumeSnackbar() {
            _state.value = _state.value.copy(snackbar = null)
        }

        fun setQuery(query: String) = setQuery(query, immediately = false)

        fun retrySearch() = setQuery(_state.value.query, immediately = true)

        private fun setQuery(
            query: String,
            immediately: Boolean,
        ) {
            searchJob?.cancel()
            _state.value = _state.value.copy(query = query, search = SpeechModelsSearch.Searching)
            searchJob =
                viewModelScope.launch {
                    if (!immediately && query.isNotBlank()) delay(searchDelayMs)
                    runSearch(query.trim())
                }
        }

        private suspend fun runSearch(query: String) {
            val result =
                try {
                    find(query)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            if (result == null) {
                _state.value = _state.value.copy(search = SpeechModelsSearch.Failed)
                return
            }
            found = result
            val groups = groupsOf(query, store.state.value.choice)
            _state.value =
                _state.value.copy(
                    search =
                        if (groups.isEmpty() &&
                            query.isNotEmpty()
                        ) {
                            SpeechModelsSearch.Empty(query)
                        } else {
                            SpeechModelsSearch.Results(groups)
                        },
                )
        }

        /** Before typing, the trusted publisher's models; after, whatever matches. Details are fetched for candidates only. */
        private suspend fun find(query: String): List<FoundSpeechModel> {
            val author = SpeechModelCatalogue.TRUSTED_PUBLISHER.takeIf { query.isEmpty() }
            val candidates = search.search(query, author).filter(SpeechModelSearchFilter::isCandidate)
            val permits = Semaphore(DETAILS_AT_ONCE)
            return coroutineScope {
                candidates
                    .map { summary ->
                        async {
                            permits.withPermit {
                                try {
                                    SpeechModelSearchFilter.compatible(search.details(summary.id))
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    // One repository that won't answer doesn't fail the search.
                                    null
                                }
                            }
                        }
                    }.awaitAll()
                    .filterNotNull()
            }
        }

        private fun groupsOf(
            query: String,
            choice: SpeechModelChoice,
        ): List<SpeechModelSearchGroup> = SpeechModelSearchGroups.of(query, found, choice, store.state.value.catalogueRepos)

        /** Picking a result chooses it; the sheet closes and the card offers Download. */
        fun choose(row: SpeechModelSearchRow) {
            if (!row.knowsSpoken) return
            closeSheet()
            viewModelScope.launch {
                try {
                    store.choose(row.model, row.listedId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _state.value = _state.value.copy(sheet = SpeechModelsSheet.Search, search = SpeechModelsSearch.Failed)
                }
            }
        }

        companion object {
            const val SEARCH_DELAY_MS = 400L
            private const val DETAILS_AT_ONCE = 6

            fun cardOf(choice: SpeechModelChoice): SpeechModelsCard? {
                val model = choice.model(choice.chosen) ?: return SpeechModelsCard.Gap(choice.models.any { it.builtIn })
                val inUse = choice.model(choice.active)?.takeIf { it.id != model.id }
                return when (val phase = choice.phaseOf(model.id)) {
                    SpeechModelPhase.Installed -> SpeechModelsCard.Ready(model)
                    SpeechModelPhase.None -> SpeechModelsCard.Offer(model, inUse)
                    is SpeechModelPhase.Downloading -> SpeechModelsCard.Downloading(model, phase.fraction, inUse)
                    is SpeechModelPhase.WaitingForWifi ->
                        SpeechModelsCard.WaitingForWifi(
                            model,
                            if (phase.total >
                                0
                            ) {
                                (phase.done.toFloat() / phase.total).coerceIn(0f, 1f)
                            } else {
                                0f
                            },
                            inUse,
                        )
                    is SpeechModelPhase.Failed -> SpeechModelsCard.Failed(model, phase.problem, inUse)
                }
            }

            fun pickerRowsOf(choice: SpeechModelChoice): List<SpeechModelsPickerRow> {
                val suggested = choice.suggested()?.id
                return choice.models.filter { choice.fits(it.id) }.map {
                    SpeechModelsPickerRow(
                        it,
                        selected = it.id == choice.chosen,
                        suggested = it.id == suggested,
                        onPhone =
                            !it.builtIn && choice.installed(it.id),
                    )
                }
            }
        }
    }
