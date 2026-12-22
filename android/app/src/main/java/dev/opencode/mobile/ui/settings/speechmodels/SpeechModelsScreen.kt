package dev.opencode.mobile.ui.settings.speechmodels

import android.Manifest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.opencode.mobile.R
import dev.opencode.mobile.platform.rememberGuardedLauncher
import dev.opencode.mobile.theme.OpenCodeLargeShape
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.DictationNotice
import dev.opencode.mobile.ui.components.OpenCodeDictationCard
import dev.opencode.mobile.ui.components.OpenCodeDictationCardActions
import dev.opencode.mobile.ui.components.OpenCodeDictationNoticeRow
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeReadableColumn
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeSnackbarHost
import dev.opencode.mobile.ui.components.OpenCodeSnackbarMessage
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneDetailControl
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.components.dictationNoticeTitle
import dev.opencode.mobile.ui.components.openCodeDetailLeading
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.sessionchat.dictation.DictationSessionEffects
import dev.opencode.mobile.ui.sessionchat.dictation.EngineComposerDictationSession
import dev.opencode.mobile.ui.sessionchat.dictation.SystemComposerDictationSession
import dev.opencode.mobile.ui.sessionchat.dictation.hasRecordAudioPermission
import dev.opencode.mobile.ui.sessionchat.dictation.rememberDictationElapsedSeconds
import dev.opencode.mobile.ui.text.resolve
import kotlinx.coroutines.delay

/** Settings › Speech models, wired to its Screen Model. */
@Composable
fun SpeechModelsRoute(
    viewModel: SpeechModelsViewModel,
    onNavigateBack: () -> Unit,
    onOpenStorage: () -> Unit,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
    /** Opened from the composer's Find more models: the search sheet opens once, not again after a rotation. */
    openSearch: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var searchOpened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openSearch) {
        if (openSearch && !searchOpened) {
            searchOpened = true
            viewModel.openSearch()
        }
    }
    val context = LocalContext.current
    val languageLabel = spokenLanguageName(state.spoken)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.endTryOut() }
    val permission =
        rememberGuardedLauncher(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) viewModel.startTryOut(languageLabel) else viewModel.tryOutDenied(languageLabel)
        }
    Box(Modifier.fillMaxSize()) {
        SpeechModelsScreen(
            state = state,
            onNavigateBack = onNavigateBack,
            detailControl = detailControl,
            onOpenLanguages = viewModel::openLanguages,
            onOpenPicker = viewModel::openPicker,
            onOpenStorage = onOpenStorage,
            cardActions =
                SpeechModelsCardActions(
                    onDownload = viewModel::download,
                    onCancel = viewModel::cancelDownload,
                    onUseMobileData = viewModel::useMobileData,
                    onTryIt = {
                        if (hasRecordAudioPermission(
                                context,
                            )
                        ) {
                            viewModel.startTryOut(languageLabel)
                        } else {
                            permission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onUseBuiltIn = viewModel::useBuiltIn,
                    onFindMore = viewModel::openSearch,
                    onChangeLanguage = viewModel::openLanguages,
                ),
        )
        SpeechLanguageSheet(state.sheet == SpeechModelsSheet.Language, state, viewModel::speak, viewModel::closeSheet)
        SpeechModelPickerSheet(
            state.sheet == SpeechModelsSheet.Picker,
            state,
            viewModel::pick,
            viewModel::openSearch,
            viewModel::closeSheet,
        )
        SpeechModelSearchSheet(
            visible = state.sheet == SpeechModelsSheet.Search,
            state = state,
            onQueryChange = viewModel::setQuery,
            onChoose = viewModel::choose,
            onRetry = viewModel::retrySearch,
            onDismiss = viewModel::closeSheet,
        )
        SpeechModelsTryOutDock(viewModel, state, Modifier.align(Alignment.BottomCenter))
        SpeechModelsSnackbar(
            snackbar = state.snackbar?.takeIf { it is SpeechModelsSnackbar.Ready },
            onDismissed = viewModel::consumeSnackbar,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        // A take that heard nothing closes the card; the reason stays as a snackbar.
        OpenCodeSnackbarHost(
            message = state.tryOutNotice?.takeIf { state.tryOut == null }?.let { tryOutNoticeMessage(it) },
            onDismissed = viewModel.tryOutDictation::dismissNotice,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun tryOutNoticeMessage(notice: DictationNotice): OpenCodeSnackbarMessage =
    OpenCodeSnackbarMessage(
        text = listOfNotNull(dictationNoticeTitle(notice.kind).resolve(), notice.detail?.resolve()).joinToString("\n"),
        id = notice.id,
    )

@Composable
fun SpeechModelsScreen(
    state: SpeechModelsUiState,
    onNavigateBack: () -> Unit,
    onOpenLanguages: () -> Unit,
    onOpenPicker: () -> Unit,
    onOpenStorage: () -> Unit,
    cardActions: SpeechModelsCardActions,
    modifier: Modifier = Modifier,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
) {
    Column(modifier = modifier.fillMaxSize()) {
        OpenCodeTopBar(
            title = stringResource(R.string.speech_models_title),
            leading = openCodeDetailLeading(detailControl, onNavigateBack),
            showDivider = true,
        )
        OpenCodeReadableColumn(modifier = Modifier.weight(1f)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!state.loaded) return@Column
                val rowModifier = Modifier.padding(horizontal = 16.dp)
                OpenCodeSectionHeader(title = stringResource(R.string.speech_models_section_dictation))
                val speakTitle = stringResource(R.string.speech_models_spoken_language)
                OpenCodeListItem(
                    title = speakTitle,
                    subtitle = spokenLanguageName(state.spoken),
                    style = OpenCodeListItemStyle.Card,
                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Language, speakTitle),
                    accessory = OpenCodeListItemAccessory.Disclosure,
                    onClick = onOpenLanguages,
                    modifier = rowModifier.testTag("speechModelsLanguage"),
                )
                state.card?.let { SpeechModelsCardView(it, state.spoken, cardActions, rowModifier) }
                OpenCodeSectionHeader(
                    title = stringResource(R.string.speech_models_section_models),
                    modifier = Modifier.padding(top = 12.dp),
                )
                val modelTitle = stringResource(R.string.speech_models_model)
                OpenCodeListItem(
                    title = modelTitle,
                    subtitle = state.chosen?.let { speechModelName(it) } ?: stringResource(R.string.speech_models_find_more),
                    style = OpenCodeListItemStyle.Card,
                    startDecorator = StartDecorator.Icon(OpenCodeIcons.List, modelTitle),
                    accessory = OpenCodeListItemAccessory.Disclosure,
                    onClick = onOpenPicker,
                    modifier = rowModifier.testTag("speechModelsModel"),
                )
                if (state.storage.isNotEmpty()) {
                    val storageTitle = stringResource(R.string.speech_models_storage)
                    OpenCodeListItem(
                        title = storageTitle,
                        subtitle = speechModelTotals(state.storage.size, state.storageBytes),
                        style = OpenCodeListItemStyle.Card,
                        startDecorator = StartDecorator.Icon(OpenCodeIcons.Archive, storageTitle),
                        accessory = OpenCodeListItemAccessory.Disclosure,
                        onClick = onOpenStorage,
                        modifier = rowModifier.testTag("speechModelsStorage"),
                    )
                }
            }
        }
    }
}

/** Try it: the dictation card docked at the bottom, as in a composer, on the chosen model. */
@Composable
private fun SpeechModelsTryOutDock(
    viewModel: SpeechModelsViewModel,
    state: SpeechModelsUiState,
    modifier: Modifier = Modifier,
) {
    val tryOut = state.tryOut ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session =
        remember(state.usesBuiltIn) {
            if (state.usesBuiltIn) {
                SystemComposerDictationSession(
                    context,
                )
            } else {
                EngineComposerDictationSession(scope, viewModel::tryOutEngine, viewModel::prepareTryOut)
            }
        }
    DictationSessionEffects(
        session = session,
        dictation = tryOut.dictation,
        languageTag = tryOut.spoken,
        sink = viewModel.tryOutDictation,
    )
    // Leaving the dock (Back to models, Discard, leaving the screen) ends the take with it.
    DisposableEffect(session) { onDispose { session.stop() } }
    val label =
        stringResource(R.string.speech_models_trying, speechModelName(tryOut.model), spokenLanguageName(tryOut.spoken))
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(12.dp)
                .navigationBarsPadding()
                .testTag("speechModelsTryOut"),
        shape = OpenCodeLargeShape,
        color = openCodeColor("surface-raised-base"),
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.tryOutNotice?.let { TryOutNoticeRow(it, viewModel) }
            TryOutCard(tryOut, label, viewModel)
        }
    }
}

/** The dock has no room for a snackbar, so a notice sits above the card and dismisses itself. */
@Composable
private fun TryOutNoticeRow(
    notice: DictationNotice,
    viewModel: SpeechModelsViewModel,
) {
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(notice.id) {
        delay(
            accessibility?.calculateRecommendedTimeoutMillis(
                TRY_OUT_NOTICE_MS,
                containsIcons = false,
                containsText = true,
                containsControls = notice.canUndo,
            ) ?: TRY_OUT_NOTICE_MS,
        )
        viewModel.tryOutDictation.dismissNotice()
    }
    OpenCodeDictationNoticeRow(notice = notice, onUndo = viewModel.tryOutDictation::undo)
}

private const val TRY_OUT_NOTICE_MS = 4_000L

@Composable
private fun TryOutCard(
    tryOut: SpeechModelsTryOut,
    label: String,
    viewModel: SpeechModelsViewModel,
) {
    val controls = viewModel.tryOutDictation
    OpenCodeDictationCard(
        state = tryOut.dictation.copy(tryOutLabel = label),
        elapsedSeconds = rememberDictationElapsedSeconds(tryOut.dictation),
        actions =
            OpenCodeDictationCardActions(
                onCancelRecording = controls::cancelRecording,
                onDone = controls::done,
                onDiscard = viewModel::endTryOut,
                onClearSelection = controls::clearSelection,
                onRecordMore = { controls.startTake(tryOut.dictation.languageLabel) },
                onRerecord = { controls.startTake(tryOut.dictation.languageLabel) },
                onInsert = viewModel::endTryOut,
                onSelect = controls::select,
                onDelete = controls::deleteSelected,
                onClear = controls::clear,
                onCancel = viewModel::endTryOut,
            ),
    )
}

@Composable
internal fun SpeechModelsSnackbar(
    snackbar: SpeechModelsSnackbar?,
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val message =
        snackbar?.let {
            OpenCodeSnackbarMessage(
                text =
                    when (it) {
                        is SpeechModelsSnackbar.Ready -> stringResource(R.string.speech_models_model_ready, it.name)
                        is SpeechModelsSnackbar.Removed -> stringResource(R.string.speech_models_removed, it.name)
                    },
                id = it.id,
            )
        }
    OpenCodeSnackbarHost(message = message, onDismissed = onDismissed, modifier = modifier)
}
