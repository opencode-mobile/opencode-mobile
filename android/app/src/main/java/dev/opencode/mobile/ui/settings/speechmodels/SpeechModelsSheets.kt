package dev.opencode.mobile.ui.settings.speechmodels

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue
import dev.opencode.mobile.domain.speech.SpeechModelSearchGroup
import dev.opencode.mobile.domain.speech.SpeechModelSearchRow
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.BottomSheetEntryDecorator
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntry
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetKeyboard
import dev.opencode.mobile.ui.components.OpenCodeInlineNotice
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeAction
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeTone
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeVariant
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeTextInput
import dev.opencode.mobile.ui.components.OpenCodeTextInputKind
import dev.opencode.mobile.ui.components.openCodeBottomSheetContentInset
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/** "I speak": one language, named in the app's language and sorted by that name. */
@Composable
fun SpeechLanguageSheet(
    visible: Boolean,
    state: SpeechModelsUiState,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val appLocale = LocalConfiguration.current.locales[0]
    val languages =
        remember(state.spokenLanguages, appLocale) {
            state.spokenLanguages.map { it to languageName(it, appLocale) }.sortedBy { it.second.lowercase(appLocale) }
        }
    OpenCodeBottomSheet(
        visible = visible,
        title = stringResource(R.string.speech_models_spoken_language),
        onDismissRequest = onDismiss,
        height = OpenCodeBottomSheetHeight.Half,
        scrollTargetKey = state.spoken,
    ) {
        languages.forEach { (code, name) ->
            OpenCodeBottomSheetEntry(
                title = name,
                selected = code == state.spoken,
                onClick = { onSelect(code) },
                modifier = Modifier.testTag("speechLanguage_$code"),
            )
        }
    }
}

/** Model: the models that know the spoken language, Suggested and On this phone, then Find more models. */
@Composable
fun SpeechModelPickerSheet(
    visible: Boolean,
    state: SpeechModelsUiState,
    onPick: (String) -> Unit,
    onFindMore: () -> Unit,
    onDismiss: () -> Unit,
) {
    OpenCodeBottomSheet(
        visible = visible,
        title = stringResource(R.string.speech_models_model),
        onDismissRequest = onDismiss,
    ) {
        Text(
            text =
                if (state.pickerRows.any { !it.model.builtIn }) {
                    spokenLanguageLine(R.string.speech_models_for_language, state.spoken)
                } else {
                    spokenLanguageLine(R.string.speech_models_no_model, state.spoken, SPEECH_MODELS_DEVICE_NAME)
                },
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-weak"),
            modifier = Modifier.openCodeBottomSheetContentInset().padding(bottom = 8.dp),
        )
        state.pickerRows.forEach { row ->
            OpenCodeBottomSheetEntry(
                title = speechModelName(row.model),
                subtitle = speechModelAbout(row.model, row.onPhone),
                tag = stringResource(R.string.speech_models_suggested).takeIf { row.suggested },
                selected = row.selected,
                onClick = { onPick(row.model.id) },
                modifier = Modifier.testTag("speechModelRow_${row.model.id}"),
            )
        }
        OpenCodeBottomSheetEntry(
            title = stringResource(R.string.speech_models_find_more),
            startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.Search),
            onClick = onFindMore,
            modifier = Modifier.testTag("speechModelsFindMore"),
        )
    }
}

/** Find more models: Hugging Face models that run on this phone, the trusted publisher first. */
@Composable
fun SpeechModelSearchSheet(
    visible: Boolean,
    state: SpeechModelsUiState,
    onQueryChange: (String) -> Unit,
    onChoose: (SpeechModelSearchRow) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    OpenCodeBottomSheet(
        visible = visible,
        title = stringResource(R.string.speech_models_find_more),
        onDismissRequest = onDismiss,
        height = OpenCodeBottomSheetHeight.Half,
        keyboard = OpenCodeBottomSheetKeyboard.Expand,
        pinnedTop = {
            OpenCodeTextInput(
                value = state.query,
                onValueChange = onQueryChange,
                hint = stringResource(R.string.speech_models_search_hint),
                kind = OpenCodeTextInputKind.Search,
                modifier = Modifier.openCodeBottomSheetContentInset().padding(bottom = 8.dp).testTag("speechModelsSearch"),
            )
        },
    ) {
        val noteModifier =
            Modifier.openCodeBottomSheetContentInset().padding(vertical = 8.dp).semantics {
                liveRegion =
                    LiveRegionMode.Polite
            }
        when (val search = state.search) {
            SpeechModelsSearch.Searching -> SearchNote(stringResource(R.string.speech_models_searching), noteModifier)
            SpeechModelsSearch.Failed ->
                OpenCodeInlineNotice(
                    message = stringResource(R.string.speech_models_search_failed),
                    tone = OpenCodeInlineNoticeTone.Error,
                    variant = OpenCodeInlineNoticeVariant.Banner,
                    action = OpenCodeInlineNoticeAction(stringResource(R.string.dictation_action_try_again), onRetry),
                    modifier = noteModifier,
                )
            is SpeechModelsSearch.Empty -> SearchNote(stringResource(R.string.speech_models_no_matches, search.query), noteModifier)
            is SpeechModelsSearch.Results ->
                search.groups.forEach { group ->
                    OpenCodeSectionHeader(title = groupTitle(group.header))
                    group.rows.forEach { row -> SearchRow(row, state, onChoose) }
                }
        }
        SearchNote(
            stringResource(R.string.speech_models_compatible_only),
            Modifier.openCodeBottomSheetContentInset().padding(vertical = 12.dp),
        )
    }
}

@Composable
private fun groupTitle(header: SpeechModelSearchGroup.Header): String =
    when (header) {
        is SpeechModelSearchGroup.Header.ForLanguage -> spokenLanguageLine(R.string.speech_models_for_language, header.code)
        is SpeechModelSearchGroup.Header.Publisher -> header.name
        SpeechModelSearchGroup.Header.OtherPublishers -> stringResource(R.string.speech_models_other_publishers)
    }

@Composable
private fun SearchRow(
    row: SpeechModelSearchRow,
    state: SpeechModelsUiState,
    onChoose: (SpeechModelSearchRow) -> Unit,
) {
    val model = row.model
    val tag =
        when {
            row.untested -> stringResource(R.string.speech_models_not_tested)
            row.onPhone -> stringResource(R.string.speech_models_on_phone)
            row.listedId != null -> stringResource(R.string.speech_models_in_picker)
            else -> null
        }
    val coverage = speechModelCoverage(SpeechModelCatalogue.coverageOf(model.languages, catalogue = false))
    OpenCodeBottomSheetEntry(
        title = if (row.untested) joinedSpeechText(listOf(row.title, model.publisher)) else row.title,
        subtitle =
            joinedSpeechText(
                listOfNotNull(
                    speechModelSize(model.bytes),
                    coverage.takeIf { it.isNotBlank() },
                    spokenLanguageLine(R.string.speech_models_no_support, state.spoken).takeIf { !row.knowsSpoken },
                ),
            ),
        tag = tag,
        enabled = row.knowsSpoken,
        selected = row.listedId != null && row.listedId == state.chosen?.id,
        onClick = { onChoose(row) },
        modifier = Modifier.testTag("speechModelResult_${model.repo}"),
    )
}

@Composable
private fun SearchNote(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = openCodeColor("text-weak"), modifier = modifier)
}
