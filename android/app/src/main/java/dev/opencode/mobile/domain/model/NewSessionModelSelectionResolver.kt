package dev.opencode.mobile.domain.model

import dev.opencode.mobile.domain.agent.SelectableAgent
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject

class NewSessionModelSelectionResolver
    @Inject
    constructor(
        private val store: SessionModelSelectionStore,
        private val modelCatalogStore: ModelCatalogStore,
    ) {
        suspend fun resolve(
            profile: ConnectionProfile,
            worktree: String,
        ): SessionModelSelection? {
            val identity = profile.modelSelectionIdentity()
            val (preference, catalog) =
                coroutineScope {
                    val preference =
                        async {
                            runCatching { store.loadNewSessionPreference(identity, worktree) }
                                .onFailure { logW("load new-session preference failed", it) }
                                .getOrNull()
                        }
                    val catalog =
                        async {
                            runCatching { modelCatalogStore.catalog(worktree) }
                                .onFailure { logW("load new-session catalog failed", it) }
                                .getOrNull()
                        }
                    preference.await() to catalog.await()
                }
            catalog ?: return null
            // The agent's own model comes first (#1278), as in the composer.
            val agentId = preference?.agentId ?: SelectableAgent.DefaultId
            val agentModel =
                modelCatalogStore
                    .peek(worktree)
                    ?.selectableAgents
                    ?.firstOrNull { it.id.equals(agentId, ignoreCase = true) }
                    ?.model
            agentModel?.let { catalog.selection(it.providerId, it.modelId, it.variant) }?.let { selection ->
                return SessionModelSelection(
                    providerId = selection.option.providerId,
                    modelId = selection.wireModelId,
                    variant = selection.selectedVariant,
                    agentId = preference?.agentId,
                    savedAtEpochMs = System.currentTimeMillis(),
                )
            }
            val preferred = preference?.let { catalog.selection(it.providerId, it.modelId) }
            val option =
                preferred?.option
                    ?: catalog.serverDefault
                    ?: catalog.options.firstOrNull()
                    ?: return null
            val variant = preference?.variant?.takeIf { it in option.variants }
            return SessionModelSelection(
                providerId = option.providerId,
                modelId = preferred?.wireModelId ?: option.modelId,
                variant = variant,
                savedAtEpochMs = System.currentTimeMillis(),
            )
        }

        suspend fun seedSession(
            profile: ConnectionProfile,
            worktree: String,
            sessionId: String,
            selection: SessionModelSelection,
        ) {
            modelCatalogStore.rememberSelection(worktree, sessionId, selection)
            runCatching {
                store.saveSession(
                    profile.modelSelectionIdentity(),
                    worktree,
                    sessionId,
                    selection,
                )
            }.onFailure { logW("seed session model selection failed", it) }
        }

        private fun logW(
            message: String,
            throwable: Throwable,
        ) {
            DiagnosticLog.warning(DiagnosticLogArea.Chat, message, throwable)
        }
    }
