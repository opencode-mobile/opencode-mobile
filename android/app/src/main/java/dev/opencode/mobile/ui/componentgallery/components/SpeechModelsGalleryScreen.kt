package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.speech.FoundSpeechModel
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue
import dev.opencode.mobile.domain.speech.SpeechModelChoice
import dev.opencode.mobile.domain.speech.SpeechModelPhase
import dev.opencode.mobile.domain.speech.SpeechModelProblem
import dev.opencode.mobile.domain.speech.SpeechModelSearchGroups
import dev.opencode.mobile.ui.components.ComposerDictationPhase
import dev.opencode.mobile.ui.components.ComposerDictationUiState
import dev.opencode.mobile.ui.components.DictationRecording
import dev.opencode.mobile.ui.components.OpenCodeChoiceBadge
import dev.opencode.mobile.ui.components.OpenCodeDictationCard
import dev.opencode.mobile.ui.components.OpenCodeDictationCardActions
import dev.opencode.mobile.ui.components.OpenCodeFloatingPill
import dev.opencode.mobile.ui.components.OpenCodeFloatingPillLayout
import dev.opencode.mobile.ui.components.OpenCodeFloatingPillState
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.settings.speechmodels.SpeechLanguageSheet
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelPickerSheet
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelSearchSheet
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsCard
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsCardActions
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsCardView
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsRemoval
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsRemovalDialog
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsScreen
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsSearch
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsStorageRow
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsStorageScreen
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsUiState
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsViewModel
import dev.opencode.mobile.ui.settings.speechmodels.speechModelName
import dev.opencode.mobile.ui.settings.speechmodels.spokenLanguageName

internal enum class SpeechModelsGallerySample(
    val label: String,
) {
    Offer("Offer"),
    Downloading("Downloading"),
    WaitingForWifi("Waiting for Wi-Fi"),
    Failed("Failed"),
    Ready("Ready"),
    UntilReady("Using until ready"),
    BuiltIn("Built-in"),
    Gap("No model"),
    Language("I speak"),
    Picker("Model picker"),
    Search("Search"),
    SearchResults("Search results"),
    SearchEmpty("Search empty"),
    SearchFailed("Search failed"),
    Storage("Storage"),
    StorageEmpty("Storage empty"),
    Remove("Remove"),
    TryOut("Try it"),
    SetupOffer("Setup card"),
    SetupDownloading("Setup, downloading"),
    SetupFailed("Setup, failed"),
    Pills("Pills"),
}

private val GalleryWhisperLanguages = listOf("en", "de", "fr", "es", "it", "ja", "zh", "pt", "nl", "pl", "ru", "uk")

/** The catalogue's shape with its published sizes; ids and names are the app's own. */
private val GalleryModels =
    SpeechModelCatalogue.models(
        listOf(
            galleryEntry(SpeechModelCatalogue.PARAKEET_110M, 135_373_280, "parakeet", listOf("en")),
            galleryEntry(SpeechModelCatalogue.PARAKEET_V2, 729_574_912, "parakeet", listOf("en")),
            galleryEntry(SpeechModelCatalogue.PARAKEET_ULTRA, 740_363_168, "parakeet", SpeechModelCatalogue.EUROPEAN.toList()),
            galleryEntry(SpeechModelCatalogue.WHISPER_SMALL, 269_751_136, "whisper", GalleryWhisperLanguages),
            galleryEntry(SpeechModelCatalogue.WHISPER_LARGE_TURBO, 886_381_728, "whisper", GalleryWhisperLanguages),
        ),
        builtIn = true,
    )

private fun galleryEntry(
    id: String,
    bytes: Long,
    family: String,
    languages: List<String>,
) = SpeechModelCatalogue.EngineEntry(id, id, bytes, family, languages, custom = false, url = "https://example.com/$id.gguf")

private val GalleryFound =
    listOf(
        FoundSpeechModel(
            "handy-computer/parakeet-tdt-0.6b-v3-gguf",
            "0".repeat(40),
            "model-Q8_0.gguf",
            739_508_576,
            "a".repeat(64),
            "parakeet",
            SpeechModelCatalogue.EUROPEAN.toList(),
        ),
        FoundSpeechModel(
            "handy-computer/whisper-medium-gguf",
            "0".repeat(40),
            "model-Q5_0.gguf",
            539_212_000,
            "b".repeat(64),
            "whisper",
            GalleryWhisperLanguages,
        ),
        FoundSpeechModel(
            "example-publisher/parakeet-example-gguf",
            "0".repeat(40),
            "model-Q8_0.gguf",
            640_000_000,
            "c".repeat(64),
            "parakeet",
            listOf("en"),
        ),
        FoundSpeechModel(
            "example-publisher/parakeet-ja-example-gguf",
            "0".repeat(40),
            "model-Q8_0.gguf",
            620_000_000,
            "d".repeat(64),
            "parakeet",
            listOf("ja"),
        ),
    )

private fun galleryChoice(
    chosen: String? = SpeechModelCatalogue.PARAKEET_V2,
    active: String? = null,
    phase: SpeechModelPhase = SpeechModelPhase.None,
    installed: List<String> = emptyList(),
): SpeechModelChoice =
    SpeechModelChoice(
        models = GalleryModels,
        spoken = "en",
        phases =
            installed.associateWith { SpeechModelPhase.Installed as SpeechModelPhase } + listOfNotNull(chosen?.let { it to phase }).toMap(),
        chosen = chosen,
        active = active,
    )

internal fun speechModelsGalleryState(sample: SpeechModelsGallerySample): SpeechModelsUiState {
    val choice =
        when (sample) {
            SpeechModelsGallerySample.Downloading, SpeechModelsGallerySample.SetupDownloading ->
                galleryChoice(phase = SpeechModelPhase.Downloading(306_000_000, 729_574_912))
            SpeechModelsGallerySample.WaitingForWifi -> galleryChoice(phase = SpeechModelPhase.WaitingForWifi(109_000_000, 729_574_912))
            SpeechModelsGallerySample.Failed, SpeechModelsGallerySample.SetupFailed ->
                galleryChoice(phase = SpeechModelPhase.Failed(SpeechModelProblem.Connection))
            SpeechModelsGallerySample.Ready,
            SpeechModelsGallerySample.TryOut,
            SpeechModelsGallerySample.Storage,
            SpeechModelsGallerySample.Remove,
            ->
                galleryChoice(
                    active = SpeechModelCatalogue.PARAKEET_V2,
                    phase = SpeechModelPhase.Installed,
                    installed = listOf(SpeechModelCatalogue.WHISPER_SMALL),
                )
            SpeechModelsGallerySample.UntilReady ->
                galleryChoice(
                    chosen = SpeechModelCatalogue.PARAKEET_V2,
                    active = SpeechModelCatalogue.PARAKEET_110M,
                    phase = SpeechModelPhase.Downloading(290_000_000, 729_574_912),
                    installed = listOf(SpeechModelCatalogue.PARAKEET_110M),
                )
            SpeechModelsGallerySample.BuiltIn ->
                galleryChoice(
                    chosen = SpeechModelCatalogue.BUILT_IN,
                    active = SpeechModelCatalogue.BUILT_IN,
                )
            else -> galleryChoice()
        }
    val card =
        if (sample == SpeechModelsGallerySample.BuiltIn) {
            SpeechModelsCard.Ready(SpeechModelCatalogue.builtInModel())
        } else if (sample == SpeechModelsGallerySample.Gap) {
            SpeechModelsCard.Gap(builtInAvailable = true)
        } else {
            SpeechModelsViewModel.cardOf(choice)
        }
    val search =
        when (sample) {
            SpeechModelsGallerySample.Search -> SpeechModelsSearch.Searching
            SpeechModelsGallerySample.SearchEmpty -> SpeechModelsSearch.Empty("canary")
            SpeechModelsGallerySample.SearchFailed -> SpeechModelsSearch.Failed
            else -> SpeechModelsSearch.Results(SpeechModelSearchGroups.of("parakeet", GalleryFound, choice, emptyMap()))
        }
    return SpeechModelsUiState(
        loaded = true,
        downloadable = true,
        spoken = choice.spoken,
        spokenLanguages = SpeechModelCatalogue.spokenLanguages(choice.models).toList(),
        card = card,
        chosen = choice.model(choice.chosen),
        pickerRows = SpeechModelsViewModel.pickerRowsOf(choice),
        storage =
            if (sample == SpeechModelsGallerySample.StorageEmpty) {
                emptyList()
            } else {
                choice.onPhone.map { SpeechModelsStorageRow(it, inUse = it.id == choice.active) }
            },
        query = if (sample == SpeechModelsGallerySample.SearchEmpty) "canary" else "parakeet",
        search = search,
        usesBuiltIn = sample == SpeechModelsGallerySample.BuiltIn,
    )
}

/** Every state of Settings › Speech models and the composer's first use, on example data. */
@Composable
fun SpeechModelsGalleryScreen(modifier: Modifier = Modifier) {
    var sampleName by rememberSaveable { mutableStateOf(SpeechModelsGallerySample.Offer.name) }
    val sample = SpeechModelsGallerySample.entries.firstOrNull { it.name == sampleName } ?: SpeechModelsGallerySample.Offer
    val state = speechModelsGalleryState(sample)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SpeechModelsGallerySample.entries.forEach { value ->
                OpenCodeChoiceBadge(label = value.label, selected = sample == value, onClick = { sampleName = value.name })
            }
        }
        when (sample) {
            SpeechModelsGallerySample.SetupOffer, SpeechModelsGallerySample.SetupDownloading, SpeechModelsGallerySample.SetupFailed ->
                DictationGalleryChrome {
                    SpeechModelsCardView(
                        state.card ?: return@DictationGalleryChrome,
                        state.spoken,
                        SpeechModelsCardActions(),
                        docked = true,
                    )
                }
            SpeechModelsGallerySample.Pills -> SpeechModelsGalleryPills()
            SpeechModelsGallerySample.TryOut -> SpeechModelsGalleryTryOut(state)
            SpeechModelsGallerySample.Storage, SpeechModelsGallerySample.StorageEmpty ->
                GalleryFrame { SpeechModelsStorageScreen(state = state, onNavigateBack = {}, onRemove = {}) }
            SpeechModelsGallerySample.Remove ->
                GalleryFrame {
                    SpeechModelsStorageScreen(state = state, onNavigateBack = {}, onRemove = {})
                    val active = state.storage.first { it.inUse }.model
                    SpeechModelsRemovalDialog(
                        SpeechModelsRemoval(active, inUse = true, next = state.storage.first { !it.inUse }.model),
                        onConfirm = {},
                        onDismiss = {},
                    )
                }
            else ->
                GalleryFrame {
                    SpeechModelsScreen(
                        state = state,
                        onNavigateBack = {},
                        onOpenLanguages = {},
                        onOpenPicker = {},
                        onOpenStorage = {},
                        cardActions = SpeechModelsCardActions(),
                    )
                    SpeechLanguageSheet(sample == SpeechModelsGallerySample.Language, state, {}, {})
                    SpeechModelPickerSheet(sample == SpeechModelsGallerySample.Picker, state, {}, {}, {})
                    SpeechModelSearchSheet(
                        visible = sample.name.startsWith("Search"),
                        state = state,
                        onQueryChange = {},
                        onChoose = {},
                        onRetry = {},
                        onDismiss = {},
                    )
                }
        }
    }
}

/** A phone-height slot, so full screens lay out as they would on a device. */
@Composable
private fun GalleryFrame(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().height(640.dp).testTag("speechModelsGalleryFrame")) { content() }
}

@Composable
internal fun SpeechModelsGalleryPills() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OpenCodeFloatingPill(
            layout = OpenCodeFloatingPillLayout.Progress(stringResource(R.string.dictation_speech_model_progress, 42), 0.42f),
            state = OpenCodeFloatingPillState.Live,
            onClick = {},
        )
        OpenCodeFloatingPill(
            layout = OpenCodeFloatingPillLayout.Label(stringResource(R.string.dictation_download_interrupted)),
            state = OpenCodeFloatingPillState.Error,
            onClick = {},
        )
        OpenCodeFloatingPill(
            layout = OpenCodeFloatingPillLayout.IconLabel(OpenCodeIcons.Check, stringResource(R.string.dictation_ready)),
            state = OpenCodeFloatingPillState.Ready,
            onClick = {},
        )
        OpenCodeFloatingPill(
            layout = OpenCodeFloatingPillLayout.Closable(stringResource(R.string.dictation_try), OpenCodeIcons.Mic),
            state = OpenCodeFloatingPillState.Ready,
            onClick = {},
            onClose = {},
        )
    }
}

@Composable
internal fun SpeechModelsGalleryTryOut(state: SpeechModelsUiState) {
    val model = state.chosen ?: return
    val label = stringResource(R.string.speech_models_trying, speechModelName(model), spokenLanguageName(state.spoken))
    DictationGalleryChrome {
        OpenCodeDictationCard(
            state =
                ComposerDictationUiState(
                    phase = ComposerDictationPhase.Review,
                    recordings = listOf(DictationRecording(id = 1, text = "Run the tests with a subagent.", durationSeconds = 3.0)),
                    languageLabel = spokenLanguageName(state.spoken),
                    tryOutLabel = label,
                ),
            elapsedSeconds = 3,
            actions = OpenCodeDictationCardActions(),
        )
    }
}
