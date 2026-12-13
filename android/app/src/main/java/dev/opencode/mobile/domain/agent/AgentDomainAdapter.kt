package dev.opencode.mobile.domain.agent

import dev.opencode.mobile.data.remote.dto.AgentDto
import dev.opencode.mobile.data.remote.dto.V2AgentDto
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.JsonConvertException

class AgentDomainAdapter {
    fun toSelectableAgents(dtos: List<AgentDto>): List<SelectableAgent> =
        dtos.mapNotNull { dto ->
            selectableAgent(
                id = dto.name,
                mode = dto.mode,
                hidden = dto.hidden,
                description = dto.description,
                model = dto.modelRef(),
            )
        }

    fun toSelectableAgentsFromV2(dtos: List<V2AgentDto>): List<SelectableAgent> =
        dtos.mapNotNull { dto ->
            selectableAgent(
                id = dto.id,
                mode = dto.mode,
                hidden = dto.hidden,
                description = dto.description,
                model = dto.modelRef(),
            )
        }

    fun toConfigurableAgents(dtos: List<AgentDto>): List<ConfigurableAgent> =
        configurable(dtos.map { AgentFields(it.name, it.mode, it.hidden, it.description, it.modelRef()) })

    fun toConfigurableAgentsFromV2(dtos: List<V2AgentDto>): List<ConfigurableAgent> =
        configurable(dtos.map { AgentFields(it.id, it.mode, it.hidden, it.description, it.modelRef()) })

    fun toMentionableAgents(dtos: List<AgentDto>): List<MentionableAgent> =
        dtos.mapNotNull { dto ->
            if (dto.mode.equals("primary", ignoreCase = true)) return@mapNotNull null
            if (dto.hidden == true) return@mapNotNull null
            MentionableAgent(
                name = dto.name,
                description = dto.description?.takeIf { it.isNotBlank() },
            )
        }

    fun toMentionableAgentsFromV2(dtos: List<V2AgentDto>): List<MentionableAgent> =
        dtos.mapNotNull { dto ->
            if (dto.mode.equals("primary", ignoreCase = true)) return@mapNotNull null
            if (dto.hidden == true) return@mapNotNull null
            MentionableAgent(
                name = dto.id,
                description = dto.description?.takeIf { it.isNotBlank() },
            )
        }

    private data class AgentFields(
        val id: String,
        val mode: String,
        val hidden: Boolean?,
        val description: String?,
        val model: AgentModelRef?,
    )

    private fun configurable(agents: List<AgentFields>): List<ConfigurableAgent> =
        agents
            .filter { it.hidden != true }
            .map { agent ->
                val kind =
                    if (agent.mode.equals("subagent", ignoreCase = true)) AgentKind.Subagent else AgentKind.Primary
                ConfigurableAgent(
                    id = agent.id,
                    displayName = SelectableAgent.displayNameFor(agent.id),
                    description = agent.description?.takeIf { it.isNotBlank() },
                    kind = kind,
                    model = agent.model,
                )
            }.sortedBy { it.kind.ordinal }

    private fun selectableAgent(
        id: String,
        mode: String,
        hidden: Boolean?,
        description: String?,
        model: AgentModelRef?,
    ): SelectableAgent? {
        val normalized = mode.lowercase()
        if (normalized != "primary" && normalized != "all") return null
        if (hidden == true) return null
        return SelectableAgent(
            id = id,
            displayName = SelectableAgent.displayNameFor(id),
            description = description?.takeIf { it.isNotBlank() },
            model = model,
        )
    }

    private fun AgentDto.modelRef(): AgentModelRef? {
        val ref = model ?: return null
        val providerId = ref.providerId?.takeIf { it.isNotBlank() } ?: return null
        val modelId = ref.modelId?.takeIf { it.isNotBlank() } ?: return null
        return AgentModelRef(providerId, modelId, variant?.takeIf { it.isNotBlank() })
    }

    private fun V2AgentDto.modelRef(): AgentModelRef? {
        val ref = model ?: return null
        val providerId = ref.providerId?.takeIf { it.isNotBlank() } ?: return null
        val modelId = ref.id?.takeIf { it.isNotBlank() } ?: return null
        return AgentModelRef(providerId, modelId, ref.variant?.takeIf { it.isNotBlank() })
    }

    fun mapError(throwable: Throwable): AgentError =
        when (throwable) {
            is AgentError -> throwable
            is ResponseException ->
                AgentError.Http(
                    statusCode = throwable.response.status.value,
                    message = throwable.message,
                )
            is JsonConvertException -> AgentError.Decoding(throwable)
            else -> AgentError.Transport(throwable)
        }
}
