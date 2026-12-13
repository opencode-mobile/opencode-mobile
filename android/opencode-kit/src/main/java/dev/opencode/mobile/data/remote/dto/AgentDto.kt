package dev.opencode.mobile.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AgentDto(
    val name: String,
    val description: String? = null,
    val mode: String,
    val hidden: Boolean? = null,
    /** The agent's configured model. */
    val model: AgentModelDto? = null,
    /** The agent's configured variant (reasoning effort). */
    val variant: String? = null,
)

@Serializable
data class AgentModelDto(
    @SerialName("modelID") val modelId: String? = null,
    @SerialName("providerID") val providerId: String? = null,
)
