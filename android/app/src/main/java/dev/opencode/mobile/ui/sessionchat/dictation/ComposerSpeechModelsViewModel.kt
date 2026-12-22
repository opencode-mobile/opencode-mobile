package dev.opencode.mobile.ui.sessionchat.dictation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue
import dev.opencode.mobile.domain.speech.SpeechModelEvent
import dev.opencode.mobile.domain.speech.SpeechModelPhase
import dev.opencode.mobile.domain.speech.SpeechModelsState
import dev.opencode.mobile.domain.speech.SpeechModelsStore
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsCard
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsCardActions
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsViewModel
import dev.opencode.voiceengine.VoiceEngineApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The pill above the composer while the card is closed. */
sealed interface ComposerSpeechPill {
    /** "Speech model 42%"; a tap opens the card again. */
    data class Downloading(
        val fraction: Float,
    ) : ComposerSpeechPill

    /** "Download interrupted"; a tap opens the card again. */
    data object Failed : ComposerSpeechPill

    /** "Dictation ready", briefly; a tap starts a take. */
    data object Ready : ComposerSpeechPill

    /** "Try dictation", until it is closed or setup opens; a tap opens the setup card. */
    data object Invite : ComposerSpeechPill
}

/** What the mic does when tapped. */
enum class ComposerMicRoute {
    /** The phone's recogniser, as in phase 1: no downloadable models here, or built-in dictation chosen. */
    System,

    /** A take on the downloaded model. */
    Engine,

    /** No usable model yet: the setup card opens in the composer's place. */
    Setup,

    /** No model for the language and its card already got Not now: Settings › Speech models opens instead. */
    SpeechModels,
}

data class ComposerSpeechModelsUiState(
    val loaded: Boolean = false,
    /** Downloadable models run on this phone, so the mic shows even without a system recogniser. */
    val downloadable: Boolean = false,
    /** Takes run on a downloaded model. */
    val usesEngine: Boolean = false,
    /** The "I speak" language. */
    val spoken: String = "en",
    /** The setup card in the composer's place; null while closed. */
    val setup: SpeechModelsCard? = null,
    val pill: ComposerSpeechPill? = null,
    /** The mic's "Speech model N%" while a first model downloads. */
    val micProgress: Float? = null,
)

/**
 * First use from the composer: the mic with no usable model opens the setup card (Download, Not
 * now, Speech models). The download carries on with the card closed, shown as a pill; when it
 * finishes, "Dictation ready" shows briefly and the mic starts takes on the model. With no model
 * for the language, the card shows once per language; after it, the mic opens Speech models.
 */
@HiltViewModel
class ComposerSpeechModelsViewModel
    @Inject
    constructor(
        private val store: SpeechModelsStore,
    ) : ViewModel() {
        private val setupOpen = MutableStateFlow(false)
        private val readyFlash = MutableStateFlow(false)
        private var flashJob: Job? = null

        /** How long "Dictation ready" stays. */
        internal var readyFlashMs = READY_FLASH_MS

        val state: StateFlow<ComposerSpeechModelsUiState> =
            combine(store.state, setupOpen, readyFlash, ::stateOf)
                .stateIn(viewModelScope, SharingStarted.Eagerly, ComposerSpeechModelsUiState())

        init {
            store.load()
            viewModelScope.launch {
                store.events.collect { event ->
                    if (event is SpeechModelEvent.Ready && store.state.value.choice.active == event.model.id) {
                        setupOpen.value = false
                        flashReady()
                    }
                }
            }
        }

        /** The mic was tapped: where it goes. [ComposerMicRoute.Setup] opens the card. */
        fun micTapped(): ComposerMicRoute {
            val models = store.state.value
            readyFlash.value = false
            return when {
                !models.downloadable || models.usesBuiltIn -> ComposerMicRoute.System
                models.needsSetup && models.setupDeclined -> ComposerMicRoute.SpeechModels
                models.needsSetup -> {
                    setupOpen.value = true
                    store.dismissInvite(reason = "setup")
                    ComposerMicRoute.Setup
                }
                else -> ComposerMicRoute.Engine
            }
        }

        fun download() = store.download()

        fun useMobileData() = store.useMobileData()

        /** Not now: closes the card; nothing downloads. */
        fun notNow() = close()

        /** The "Try dictation" pill's close button. */
        fun dismissInvite() = store.dismissInvite(reason = "closed")

        /** Hide: tucks the card into the pill; the download carries on. */
        fun hide() {
            setupOpen.value = false
        }

        /** The pill: opens the card again. */
        fun openCard() {
            setupOpen.value = true
            store.dismissInvite(reason = "setup")
        }

        fun cancel() {
            store.cancel()
            setupOpen.value = false
        }

        /** The gap card's built-in dictation: chosen, and the mic uses the recogniser from now on. */
        fun useBuiltIn() {
            store.pick(SpeechModelCatalogue.BUILT_IN)
            setupOpen.value = false
        }

        /** Leaving for Speech models (Speech models, Find more models, Change language) closes the card. */
        fun leaveForModels() = close()

        /** The no-model card was seen and closed: the next mic tap for this language goes to Speech models. */
        private fun close() {
            if (setupOpen.value) store.declineSetup()
            setupOpen.value = false
        }

        fun readyShown() {
            flashJob?.cancel()
            readyFlash.value = false
        }

        /** The engine a take records on. */
        fun engine(): VoiceEngineApi? = store.activeEngine()

        /** Loads the model a take runs on; false when it can't. */
        suspend fun prepare(): Boolean = store.prepareActive() != null

        private fun flashReady() {
            flashJob?.cancel()
            readyFlash.value = true
            flashJob =
                viewModelScope.launch {
                    delay(readyFlashMs)
                    readyFlash.value = false
                }
        }

        companion object {
            const val READY_FLASH_MS = 4_000L

            internal fun stateOf(
                models: SpeechModelsState,
                open: Boolean,
                flash: Boolean,
            ): ComposerSpeechModelsUiState {
                val choice = models.choice
                val phase = choice.chosen?.let { choice.phaseOf(it) }
                val card = SpeechModelsViewModel.cardOf(choice).takeIf { models.downloadable }
                val downloading = (phase as? SpeechModelPhase.Downloading)?.fraction
                val closed = !open || card == null
                val pill =
                    when {
                        !closed -> null
                        downloading != null -> ComposerSpeechPill.Downloading(downloading)
                        phase is SpeechModelPhase.WaitingForWifi -> ComposerSpeechPill.Downloading(card.fractionOrZero())
                        phase is SpeechModelPhase.Failed -> ComposerSpeechPill.Failed
                        flash && !models.usesBuiltIn -> ComposerSpeechPill.Ready
                        models.invitesDictation -> ComposerSpeechPill.Invite
                        else -> null
                    }
                return ComposerSpeechModelsUiState(
                    loaded = models.loaded,
                    downloadable = models.downloadable,
                    usesEngine = models.downloadable && !models.usesBuiltIn && choice.active != null,
                    spoken = choice.spoken,
                    setup = card.takeIf { open },
                    pill = pill,
                    micProgress = downloading?.takeIf { models.needsSetup },
                )
            }

            private fun SpeechModelsCard?.fractionOrZero(): Float = (this as? SpeechModelsCard.WaitingForWifi)?.fraction ?: 0f
        }
    }

/**
 * The setup card's buttons in the composer. Speech models and Change language leave for the Speech models screen,
 * Find more models for it with the search sheet open ([onOpenSpeechModels] gets `search = true`).
 */
fun composerSpeechModelsCardActions(
    speechModels: ComposerSpeechModelsViewModel,
    onOpenSpeechModels: (search: Boolean) -> Unit,
): SpeechModelsCardActions {
    fun leave(search: Boolean) {
        speechModels.leaveForModels()
        onOpenSpeechModels(search)
    }
    return SpeechModelsCardActions(
        onDownload = speechModels::download,
        onCancel = speechModels::cancel,
        onUseMobileData = speechModels::useMobileData,
        onUseBuiltIn = speechModels::useBuiltIn,
        onFindMore = { leave(search = true) },
        onChangeLanguage = { leave(search = false) },
        onNotNow = speechModels::notNow,
        onOpenModels = { leave(search = false) },
        onHide = speechModels::hide,
    )
}
