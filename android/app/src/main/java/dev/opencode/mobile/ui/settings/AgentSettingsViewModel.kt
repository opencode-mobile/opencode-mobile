package dev.opencode.mobile.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.agent.AgentError
import dev.opencode.mobile.domain.agent.AgentKind
import dev.opencode.mobile.domain.agent.AgentModelRef
import dev.opencode.mobile.domain.agent.AgentRepository
import dev.opencode.mobile.domain.agent.ConfigurableAgent
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.model.ModelCatalogStore
import dev.opencode.mobile.domain.model.ModelSelectionCatalog
import dev.opencode.mobile.domain.model.ModelSelectionOption
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.network.ActiveConnectionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** One agent row in Settings › Agents. */
data class AgentSettingsRow(
    val agent: ConfigurableAgent,
    /** The catalog's model for the agent's configured one; null when it has none or the catalog lacks it. */
    val model: ModelSelectionOption?,
) {
    val id: String get() = agent.id
}

enum class AgentSettingsPhase {
    Loading,
    NoServer,
    Failed,
    Loaded,
}

/** Settings › Agents (#1278): each agent's default model, editable where the server allows it. */
data class AgentSettingsUiState(
    val phase: AgentSettingsPhase = AgentSettingsPhase.Loading,
    val rows: List<AgentSettingsRow> = emptyList(),
    /** v2 servers that declare `agents.<id>.model` on `PATCH /api/experimental/config`. */
    val canEdit: Boolean = false,
    /** Models an agent can be given, in picker order. */
    val models: List<ModelSelectionOption> = emptyList(),
    /** The agent whose model is being saved. */
    val savingAgentId: String? = null,
    /** A one-time message for the snackbar. */
    val message: UiText? = null,
) {
    val primary: List<AgentSettingsRow> get() = rows.filter { it.agent.kind == AgentKind.Primary }
    val subagents: List<AgentSettingsRow> get() = rows.filter { it.agent.kind == AgentKind.Subagent }
}

@HiltViewModel
class AgentSettingsViewModel
    @Inject
    constructor(
        private val agentRepository: AgentRepository,
        private val modelCatalogStore: ModelCatalogStore,
        private val activeConnectionManager: ActiveConnectionManager,
    ) : ViewModel() {
        internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

        private val _state = MutableStateFlow(AgentSettingsUiState())
        val state: StateFlow<AgentSettingsUiState> = _state.asStateFlow()

        private var loadJob: Job? = null
        private var catalog: ModelSelectionCatalog? = null

        fun refresh() {
            loadJob?.cancel()
            loadJob =
                viewModelScope.launch {
                    if (activeConnectionManager.currentProfile() == null) {
                        _state.update { it.copy(phase = AgentSettingsPhase.NoServer, rows = emptyList()) }
                        return@launch
                    }
                    if (_state.value.rows.isEmpty()) _state.update { it.copy(phase = AgentSettingsPhase.Loading) }
                    try {
                        val protocol = withContext(ioDispatcher) { activeConnectionManager.currentProtocolOrProbe() }
                        val canEdit =
                            protocol == ServerProtocol.V2 && activeConnectionManager.currentCapabilities().supportsAgentModelConfig
                        logCapability(protocol, canEdit)
                        val (agents, loadedCatalog) =
                            withContext(ioDispatcher) {
                                coroutineScope {
                                    val agents = async { agentRepository.listConfigurableAgents(directory = null) }
                                    // Without the catalog the rows show raw ids and the picker has nothing to offer.
                                    val models =
                                        async {
                                            try {
                                                modelCatalogStore.catalog(null)
                                            } catch (cancellation: CancellationException) {
                                                throw cancellation
                                            } catch (error: Exception) {
                                                DiagnosticLog.warning(DiagnosticLogArea.Chat, "agent.model.catalog failed", error)
                                                null
                                            }
                                        }
                                    agents.await() to models.await()
                                }
                            }
                        catalog = loadedCatalog
                        _state.update {
                            it.copy(
                                phase = AgentSettingsPhase.Loaded,
                                rows = agents.map { agent -> AgentSettingsRow(agent, agent.model?.let(::optionFor)) },
                                canEdit = canEdit,
                                models = loadedCatalog?.options.orEmpty(),
                            )
                        }
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Exception) {
                        DiagnosticLog.warning(DiagnosticLogArea.Chat, "agent.model.list failed", error)
                        _state.update { it.copy(phase = if (it.rows.isEmpty()) AgentSettingsPhase.Failed else it.phase) }
                    }
                }
        }

        /** Saves [option] as [agentId]'s default model; null removes it (the session default). */
        fun saveModel(
            agentId: String,
            option: ModelSelectionOption?,
        ) {
            val current = _state.value
            val row = current.rows.firstOrNull { it.id == agentId }
            val target = option?.let { "${it.providerId}/${it.modelId}" } ?: "default"
            when {
                row == null -> return logSkipped(agentId, target, "unknown-agent")
                !current.canEdit -> return logSkipped(agentId, target, "unsupported")
                current.savingAgentId != null -> return logSkipped(agentId, target, "in-flight")
                row.agent.model?.let { "${it.providerId}/${it.modelId}" } == option?.let { "${it.providerId}/${it.modelId}" } ->
                    return logSkipped(agentId, target, "unchanged")
            }
            // A model chosen here keeps the agent's variant when the new model has it.
            val variant = row!!.agent.model?.variant?.takeIf { option != null && it in option.variants }
            val ref = option?.let { AgentModelRef(it.providerId, it.modelId, variant) }
            DiagnosticLog.info(DiagnosticLogArea.Chat, "agent.model.save start agent=$agentId model=$target")
            _state.update { it.copy(savingAgentId = agentId) }
            viewModelScope.launch {
                try {
                    withContext(ioDispatcher) { agentRepository.setAgentModel(agentId, ref) }
                    DiagnosticLog.info(DiagnosticLogArea.Chat, "agent.model.save success agent=$agentId model=$target")
                    modelCatalogStore.forgetSelectableAgents()
                    _state.update { state ->
                        state.copy(
                            savingAgentId = null,
                            rows =
                                state.rows.map {
                                    if (it.id == agentId) it.copy(agent = it.agent.copy(model = ref), model = option) else it
                                },
                            message = UiText.resource(R.string.settings_agents_saved, UiText.verbatim(row.agent.displayName)),
                        )
                    }
                } catch (cancellation: CancellationException) {
                    DiagnosticLog.info(DiagnosticLogArea.Chat, "agent.model.save cancelled agent=$agentId")
                    _state.update { it.copy(savingAgentId = null) }
                    throw cancellation
                } catch (error: Exception) {
                    val outcome = if (error is AgentError.Http) "rejected status=${error.statusCode}" else "failed"
                    DiagnosticLog.warning(DiagnosticLogArea.Chat, "agent.model.save $outcome agent=$agentId", error)
                    _state.update {
                        it.copy(savingAgentId = null, message = UiText.resource(R.string.settings_agents_save_failed))
                    }
                }
            }
        }

        fun messageShown() {
            _state.update { it.copy(message = null) }
        }

        private fun optionFor(ref: AgentModelRef): ModelSelectionOption? = catalog?.option(ref.providerId, ref.modelId)

        private fun logCapability(
            protocol: ServerProtocol,
            canEdit: Boolean,
        ) {
            val reason =
                when {
                    canEdit -> "supported"
                    protocol == ServerProtocol.V1 -> "v1"
                    else -> "undeclared"
                }
            DiagnosticLog.info(
                DiagnosticLogArea.Chat,
                "agent.model.capability protocol=${protocol.wireValue} version=${activeConnectionManager.currentServerVersion() ?: "-"} " +
                    "editable=${if (canEdit) 1 else 0} reason=$reason",
            )
        }

        private fun logSkipped(
            agentId: String,
            target: String,
            reason: String,
        ) {
            DiagnosticLog.info(DiagnosticLogArea.Chat, "agent.model.save skipped agent=$agentId model=$target reason=$reason")
        }
    }
