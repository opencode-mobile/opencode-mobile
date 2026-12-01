package dev.opencode.mobile.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeReadableColumn
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneDetailControl
import dev.opencode.mobile.ui.components.OpenCodeTextInput
import dev.opencode.mobile.ui.components.OpenCodeTextInputKind
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.components.openCodeDetailLeading
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.resolve

/**
 * Settings › Language (#1162): one choice among "Use device language" and the shipped languages.
 * The rows keep one order in every app language, so the app switching language after a pick
 * leaves the picked row where it was. A search field above the list filters it.
 */
@Composable
fun LanguageSettingsScreen(
    state: LanguageSettingsUiState,
    onNavigateBack: () -> Unit,
    onUseDeviceLanguage: () -> Unit,
    onSelect: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
) {
    Column(modifier = modifier.fillMaxSize()) {
        OpenCodeTopBar(
            title = stringResource(R.string.language_title),
            leading = openCodeDetailLeading(detailControl, onNavigateBack),
            showDivider = true,
        )
        OpenCodeReadableColumn(modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.fillMaxSize()) {
                OpenCodeTextInput(
                    value = state.query,
                    onValueChange = onQueryChange,
                    hint = stringResource(R.string.language_search_hint),
                    kind = OpenCodeTextInputKind.Search,
                    modifier =
                        Modifier
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                            .testTag("languageSearch"),
                )
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!state.searching) {
                        val useDeviceTitle = stringResource(R.string.language_use_device_title)
                        OpenCodeListItem(
                            title = useDeviceTitle,
                            subtitle = state.deviceSubtitle.resolve(),
                            style = OpenCodeListItemStyle.Card,
                            startDecorator = StartDecorator.Icon(OpenCodeIcons.Smartphone, useDeviceTitle),
                            onClick = onUseDeviceLanguage,
                            choiceSelected = state.followsDevice,
                            trailing = { RadioIcon(selected = state.followsDevice) },
                            modifier = Modifier.padding(horizontal = 16.dp).testTag("languageUseDevice"),
                        )
                        OpenCodeSectionHeader(
                            title = stringResource(R.string.language_section_languages),
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    val languages = state.visibleLanguages
                    if (languages.isEmpty()) {
                        Text(
                            text = stringResource(R.string.language_search_no_match, state.query.trim()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = openCodeColor("text-weak"),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).testTag("languageNoMatch"),
                        )
                    }
                    languages.forEach { language ->
                        LanguageRow(
                            language = language,
                            selected = state.isSelected(language.tag),
                            onClick = { onSelect(language.tag) },
                        )
                    }

                    if (!state.searching) {
                        Text(
                            text = stringResource(R.string.language_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = openCodeColor("text-weak"),
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageRow(
    language: LanguageOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    OpenCodeListItem(
        // Both names come from the locale data and are shown as is.
        title = language.nativeName,
        subtitle = language.localizedName,
        style = OpenCodeListItemStyle.Card,
        onClick = onClick,
        // The row carries the radio-button role and selected state; the icon stays silent.
        choiceSelected = selected,
        trailing = { RadioIcon(selected = selected) },
        modifier = Modifier.padding(horizontal = 16.dp).testTag("languageRow_${language.tag}"),
    )
}

@Composable
private fun RadioIcon(selected: Boolean) {
    Icon(
        imageVector = if (selected) OpenCodeIcons.RadioButtonChecked else OpenCodeIcons.RadioButtonUnchecked,
        contentDescription = null,
        tint = openCodeColor("text-base"),
    )
}
