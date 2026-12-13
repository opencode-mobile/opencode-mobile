package dev.opencode.mobile.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class V2CommandDto(
    val name: String,
    @Serializable(with = LenientOptionalStringSerializer::class)
    val template: String? = null,
    val description: String? = null,
    val agent: String? = null,
    val source: String? = null,
    val subtask: Boolean? = null,
)

@Serializable
data class V2SkillDto(
    val id: String? = null,
    val name: String,
    val description: String? = null,
    val slash: Boolean? = null,
    val location: String? = null,
    val path: String? = null,
    val content: String? = null,
)

@Serializable
data class V2AgentDto(
    val id: String,
    val description: String? = null,
    val mode: String,
    val hidden: Boolean? = null,
    /** The agent's configured model (`Model.Ref`: `id`, `providerID`, `variant`). */
    val model: V2ModelRefDto? = null,
)

@Serializable
data class V2ProviderInfoDto(
    val id: String,
    val name: String? = null,
    val disabled: Boolean? = null,
)

@Serializable
data class V2ModelInfoDto(
    val id: String,
    @SerialName("modelID") val modelId: String? = null,
    @SerialName("providerID") val providerId: String,
    val name: String? = null,
    val enabled: Boolean? = null,
    val status: String? = null,
    val variants: List<V2ModelVariantDto> = emptyList(),
    val capabilities: V2ModelCapabilitiesDto? = null,
    val limit: V2ModelLimitDto? = null,
    val family: String? = null,
    val time: V2ModelTimeDto? = null,
    val cost: List<V2ModelCostDto> = emptyList(),
    val experimental: ModelExperimentalDto? = null,
)

@Serializable
data class V2ModelTimeDto(
    /** Release time in epoch milliseconds; 0 when unknown. */
    val released: Double? = null,
)

/** Price in USD per million tokens. A [tier] entry applies above a context size only. */
@Serializable
data class V2ModelCostDto(
    val input: Double? = null,
    val output: Double? = null,
    val tier: JsonElement? = null,
)

/** `experimental` on a model, on either protocol. */
@Serializable
data class ModelExperimentalDto(
    val speed: ModelSpeedDto? = null,
)

/**
 * Marks a model as another model served faster or slower (`gpt-5.5-fast` for `gpt-5.5`):
 * [base] is the same provider's standard model, [id] the speed's name.
 */
@Serializable
data class ModelSpeedDto(
    val base: String? = null,
    val id: String? = null,
    val faster: Boolean? = null,
)

@Serializable
data class V2ModelVariantDto(
    val id: String? = null,
)

@Serializable
data class V2ModelCapabilitiesDto(
    val tools: Boolean? = null,
    val input: List<String> = emptyList(),
)

@Serializable
data class V2ModelLimitDto(
    val context: Long? = null,
    val output: Long? = null,
)
