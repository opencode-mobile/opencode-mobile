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
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeReadableColumn
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneDetailControl
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.components.openCodeDetailLeading
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.resolve

/** Settings › Language (#1162): follow the device, or pick one of the shipped languages. */
@Composable
fun LanguageSettingsScreen(
    state: LanguageSettingsUiState,
    onNavigateBack: () -> Unit,
    onFollowsDeviceChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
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
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val useDeviceTitle = stringResource(R.string.language_use_device_title)
                OpenCodeListItem(
                    title = useDeviceTitle,
                    subtitle = state.deviceSubtitle.resolve(),
                    style = OpenCodeListItemStyle.Card,
                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Smartphone, useDeviceTitle),
                    accessory =
                        OpenCodeListItemAccessory.Toggle(
                            checked = state.followsDevice,
                            onCheckedChange = onFollowsDeviceChange,
                        ),
                    modifier = Modifier.padding(horizontal = 16.dp).testTag("languageUseDevice"),
                )

                OpenCodeSectionHeader(
                    title = stringResource(R.string.language_section_languages),
                    modifier = Modifier.padding(top = 12.dp),
                )
                state.languages.forEach { language ->
                    LanguageRow(
                        language = language,
                        selected = language.tag == state.selectedTag,
                        enabled = !state.followsDevice,
                        onClick = { onSelect(language.tag) },
                    )
                }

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

@Composable
private fun LanguageRow(
    language: LanguageOption,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OpenCodeListItem(
        // Both names come from the locale data and are shown as is.
        title = language.nativeName,
        subtitle = language.localizedName,
        style = OpenCodeListItemStyle.Card,
        enabled = enabled,
        onClick = onClick,
        // The row carries the radio-button role and selected state; the icon stays silent.
        choiceSelected = selected,
        trailing = {
            Icon(
                imageVector = if (selected) OpenCodeIcons.RadioButtonChecked else OpenCodeIcons.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (enabled) openCodeColor("text-base") else openCodeColor("text-weaker"),
            )
        },
        modifier = Modifier.padding(horizontal = 16.dp).testTag("languageRow_${language.tag}"),
    )
}
