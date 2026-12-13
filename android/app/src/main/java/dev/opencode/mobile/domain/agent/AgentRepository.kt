package dev.opencode.mobile.domain.agent

interface AgentRepository {
    suspend fun listSelectableAgents(directory: String? = null): List<SelectableAgent>

    suspend fun listMentionableAgents(directory: String? = null): List<MentionableAgent>

    /** Every agent that is not hidden, primary agents first, for Settings › Agents. */
    suspend fun listConfigurableAgents(directory: String? = null): List<ConfigurableAgent> = emptyList()

    /**
     * Sets [agentId]'s default model in the server's global config (v2 `PATCH
     * /api/experimental/config`). [model] null removes it. Throws [AgentError].
     */
    suspend fun setAgentModel(
        agentId: String,
        model: AgentModelRef?,
    ): Unit = throw AgentError.Unsupported
}
