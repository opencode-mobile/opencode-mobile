package dev.opencode.mobile.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.model.ModelSelectionCatalog
import dev.opencode.mobile.domain.model.ModelSelectionOption
import dev.opencode.mobile.domain.model.ModelSelectionProvider
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.BottomSheetEntryDecorator
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntry
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeaderAction
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetKeyboard
import dev.opencode.mobile.ui.components.OpenCodeInlineNotice
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeAction
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeVariant
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeReadableColumn
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeSnackbarHost
import dev.opencode.mobile.ui.components.OpenCodeSnackbarMessage
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneDetailControl
import dev.opencode.mobile.ui.components.OpenCodeTextInput
import dev.opencode.mobile.ui.components.OpenCodeTextInputKind
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.openCodeBottomSheetContentInset
import dev.opencode.mobile.ui.components.openCodeDetailLeading
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.sessionchat.SessionChatViewModel
import dev.opencode.mobile.ui.text.resolve

object AgentSettingsTags {
    const val SCREEN = "agentSettingsScreen"
    const val SETTINGS_ROW = "settingsAgentsRow"
    const val READ_ONLY = "agentSettingsReadOnly"

    fun row(agentId: String): String = "agentSettingsRow:$agentId"
}

/** Settings › Agents (#1278) with its Screen Model. */
@Composable
fun AgentSettingsRoute(
    viewModel: AgentSettingsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val message = state.message?.resolve()
    var snackbar by remember { mutableStateOf<OpenCodeSnackbarMessage?>(null) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar = OpenCodeSnackbarMessage(message)
            viewModel.messageShown()
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        AgentSettingsContent(
            state = state,
            onNavigateBack = onNavigateBack,
            detailControl = detailControl,
            onRetry = viewModel::refresh,
            onSaveModel = viewModel::saveModel,
        )
        OpenCodeSnackbarHost(
            message = snackbar,
            onDismissed = { snackbar = null },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** Settings › Agents without its Screen Model, for previews and snapshots. */
@Composable
fun AgentSettingsContent(
    state: AgentSettingsUiState,
    onNavigateBack: () -> Unit,
    onRetry: () -> Unit,
    onSaveModel: (agentId: String, option: ModelSelectionOption?) -> Unit,
    modifier: Modifier = Modifier,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
) {
    var pickingAgentId by remember { mutableStateOf<String?>(null) }
    Column(modifier = modifier.fillMaxSize().testTag(AgentSettingsTags.SCREEN)) {
        OpenCodeTopBar(
            title = stringResource(R.string.settings_agents_title),
            leading = openCodeDetailLeading(detailControl, onNavigateBack),
            showDivider = true,
        )
        OpenCodeReadableColumn(modifier = Modifier.weight(1f)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (state.phase) {
                    AgentSettingsPhase.NoServer -> Notice(stringResource(R.string.settings_agents_no_server))
                    AgentSettingsPhase.Failed ->
                        OpenCodeInlineNotice(
                            message = stringResource(R.string.settings_agents_load_failed),
                            variant = OpenCodeInlineNoticeVariant.Banner,
                            action = OpenCodeInlineNoticeAction(stringResource(R.string.common_retry), onRetry),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    AgentSettingsPhase.Loading -> Unit
                    AgentSettingsPhase.Loaded -> {
                        if (state.canEdit) {
                            Notice(stringResource(R.string.settings_agents_intro))
                        } else {
                            OpenCodeInlineNotice(
                                message = stringResource(R.string.settings_agents_read_only),
                                variant = OpenCodeInlineNoticeVariant.Banner,
                                modifier = Modifier.padding(horizontal = 16.dp).testTag(AgentSettingsTags.READ_ONLY),
                            )
                        }
                        if (state.rows.isEmpty()) Notice(stringResource(R.string.settings_agents_empty))
                        AgentSection(R.string.settings_agents_section_primary, state.primary, state) { pickingAgentId = it }
                        AgentSection(R.string.settings_agents_section_subagents, state.subagents, state) { pickingAgentId = it }
                    }
                }
            }
        }
    }
    val picking = state.rows.firstOrNull { it.id == pickingAgentId }
    AgentModelSheet(
        row = picking,
        models = state.models,
        onDismiss = { pickingAgentId = null },
        onSelect = { option ->
            val agentId = pickingAgentId
            pickingAgentId = null
            if (agentId != null) onSaveModel(agentId, option)
        },
    )
}

@Composable
private fun Notice(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = openCodeColor("text-weak"),
        modifier = Modifier.padding(horizontal = 20.dp),
    )
}

@Composable
private fun AgentSection(
    titleRes: Int,
    rows: List<AgentSettingsRow>,
    state: AgentSettingsUiState,
    onPick: (String) -> Unit,
) {
    if (rows.isEmpty()) return
    OpenCodeSectionHeader(title = stringResource(titleRes))
    rows.forEach { row ->
        val saving = state.savingAgentId == row.id
        OpenCodeListItem(
            title = row.agent.displayName,
            subtitle = agentModelLabel(row),
            style = OpenCodeListItemStyle.Card,
            enabled = !saving,
            accessory = OpenCodeListItemAccessory.Disclosure.takeIf { state.canEdit },
            onClick = if (state.canEdit && state.savingAgentId == null) ({ onPick(row.id) }) else null,
            modifier = Modifier.padding(horizontal = 16.dp).testTag(AgentSettingsTags.row(row.id)),
        )
    }
}

/** The agent's model as the catalog names it, the raw id when the catalog lacks it, or the session default. */
@Composable
private fun agentModelLabel(row: AgentSettingsRow): String {
    val ref = row.agent.model ?: return stringResource(R.string.settings_agents_model_none)
    val option = row.model ?: return stringResource(R.string.settings_agents_model_unavailable, "${ref.providerId}/${ref.modelId}")
    return option.displayLabel
}

/**
 * Where the agent model sheet is: the provider list, or one provider's models. The filter only
 * narrows the provider drilled into; there is no search across providers.
 */
internal data class AgentModelPickerLocation(
    val providerId: String? = null,
    val filter: String = "",
) {
    fun provider(providers: List<ModelSelectionProvider>): ModelSelectionProvider? = providerId?.let { id -> providers.firstOrNull { it.id == id } }

    /** The drilled-in provider's models that match [filter]; empty on the provider list. */
    fun models(providers: List<ModelSelectionProvider>): List<ModelSelectionOption> =
        provider(providers)
            ?.models
            ?.filter { it.matchesFilter(filter) }
            .orEmpty()

    /** The filter shows inside a provider long enough to need it, as in the composer's picker. */
    fun showsFilter(providers: List<ModelSelectionProvider>): Boolean =
        (provider(providers)?.models?.size ?: 0) > SessionChatViewModel.ModelFilterThreshold
}

/** Picks an agent's default model provider by provider, or the session default. */
@Composable
private fun AgentModelSheet(
    row: AgentSettingsRow?,
    models: List<ModelSelectionOption>,
    onDismiss: () -> Unit,
    onSelect: (ModelSelectionOption?) -> Unit,
) {
    var location by remember(row?.id) { mutableStateOf(AgentModelPickerLocation()) }
    val providers = remember(models) { ModelSelectionCatalog(models, serverDefault = null).providers }
    val provider = location.provider(providers)
    val showsFilter = location.showsFilter(providers)
    val current = row?.agent?.model
    OpenCodeBottomSheet(
        visible = row != null,
        title =
            provider?.label
                ?: row?.let { stringResource(R.string.settings_agents_pick_title, it.agent.displayName) }.orEmpty(),
        onDismissRequest = onDismiss,
        headerLeadingAction =
            provider?.let {
                OpenCodeBottomSheetHeaderAction(
                    imageVector = OpenCodeIcons.ArrowBack,
                    contentDescription = stringResource(R.string.session_chat_sheet_picker_back_to_providers),
                    onClick = { location = AgentModelPickerLocation() },
                )
            },
        height = if (showsFilter) OpenCodeBottomSheetHeight.Half else OpenCodeBottomSheetHeight.FitContent,
        keyboard = if (showsFilter) OpenCodeBottomSheetKeyboard.Keep else OpenCodeBottomSheetKeyboard.Dismiss,
        pinnedTop = {
            if (showsFilter) {
                OpenCodeTextInput(
                    value = location.filter,
                    onValueChange = { location = location.copy(filter = it) },
                    hint = stringResource(R.string.session_chat_sheet_picker_filter_models_hint),
                    kind = OpenCodeTextInputKind.Filter,
                    modifier = Modifier.openCodeBottomSheetContentInset().padding(bottom = 8.dp),
                )
            }
        },
    ) {
        if (provider == null) {
            OpenCodeBottomSheetEntry(
                title = stringResource(R.string.settings_agents_use_session_default),
                selected = current == null,
                onClick = { onSelect(null) },
            )
            providers.forEach { entry ->
                OpenCodeBottomSheetEntry(
                    title = entry.label,
                    selected = current?.providerId == entry.id,
                    endDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.ChevronRight),
                    onClick = { location = AgentModelPickerLocation(providerId = entry.id) },
                )
            }
        } else {
            val matching = location.models(providers)
            if (matching.isEmpty()) {
                OpenCodeBottomSheetEntry(
                    title = stringResource(R.string.session_chat_sheet_picker_no_models_match),
                    enabled = false,
                    onClick = {},
                )
            }
            matching.forEach { option ->
                OpenCodeBottomSheetEntry(
                    title = option.modelLabel,
                    selected = current != null && current.providerId == option.providerId && current.modelId == option.modelId,
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}
