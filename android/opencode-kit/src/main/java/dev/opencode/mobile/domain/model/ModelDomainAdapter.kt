package dev.opencode.mobile.domain.model

import dev.opencode.mobile.data.remote.HttpBodyResponseException
import dev.opencode.mobile.data.remote.dto.ConfigProvidersResponseDto
import dev.opencode.mobile.data.remote.dto.ProviderModelDto
import dev.opencode.mobile.data.remote.dto.V2ModelCostDto
import dev.opencode.mobile.data.remote.dto.V2ModelInfoDto
import dev.opencode.mobile.data.remote.dto.V2ProviderInfoDto
import io.ktor.client.plugins.ResponseException
import io.ktor.serialization.JsonConvertException
import kotlinx.serialization.json.JsonNull
import java.time.LocalDate
import java.time.ZoneOffset

class ModelDomainAdapter(
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    /**
     * v1 `GET /config/providers`. [configModel] is the config's `model` (`provider/model`), which
     * the server runs a session with before any per-provider default.
     */
    fun toCatalog(
        dto: ConfigProvidersResponseDto,
        configModel: String? = null,
    ): ModelSelectionCatalog {
        val listed =
            dto.providers.flatMap { provider ->
                provider.models
                    .filterValues(::isUsable)
                    .map { (key, model) ->
                        val modelId = model.id ?: key
                        val input = model.cost?.input
                        ModelCatalogRules.Listed(
                            option =
                                ModelSelectionOption(
                                    providerId = provider.id,
                                    providerName = provider.name ?: provider.id,
                                    modelId = modelId,
                                    modelName = model.name ?: modelId,
                                    variants = ModelVariants.sortedByEffort(model.variants?.keys.orEmpty()),
                                    contextLimitTokens = model.limit?.context,
                                    supportsImageInput = model.capabilities?.input?.image ?: true,
                                    supportsPdfInput = model.capabilities?.input?.pdf ?: true,
                                    family = model.family?.takeIf { it.isNotBlank() },
                                    releasedAtEpochMs = releaseDateMs(model.releaseDate),
                                    inputCostPerMillion = input,
                                    outputCostPerMillion = model.cost?.output,
                                    isFree = provider.id == OPENCODE_PROVIDER && (model.cost == null || input == 0.0),
                                ),
                            speedBase = model.experimental?.speed?.base,
                            speedId = model.experimental?.speed?.id,
                            speedFaster = model.experimental?.speed?.faster ?: true,
                        )
                    }
            }
        val options = ModelCatalogRules.build(listed, nowMs())
        return ModelSelectionCatalog(
            options = options,
            serverDefault = configOption(configModel, options) ?: defaultOption(dto.default, options),
        )
    }

    fun toCatalog(
        providers: List<V2ProviderInfoDto>,
        models: List<V2ModelInfoDto>,
        defaultModel: V2ModelInfoDto? = null,
    ): ModelSelectionCatalog {
        val providerNames = providers.associate { it.id to (it.name ?: it.id) }
        val disabledProviders = providers.filter { it.disabled == true }.map { it.id }.toSet()
        val listed =
            models
                .filter { model -> isUsable(model) && model.providerId !in disabledProviders }
                .map { model ->
                    val inputs =
                        model.capabilities
                            ?.input
                            .orEmpty()
                            .map { it.lowercase() }
                    val cost = baseCost(model.cost)
                    ModelCatalogRules.Listed(
                        option =
                            ModelSelectionOption(
                                providerId = model.providerId,
                                providerName = providerNames[model.providerId] ?: model.providerId,
                                modelId = model.id,
                                modelName = model.name ?: model.id,
                                // v2 lists variants in the model's own order (low → medium → high).
                                variants =
                                    model.variants
                                        .mapNotNull { it.id?.takeIf(String::isNotBlank) }
                                        .distinct(),
                                contextLimitTokens = model.limit?.context,
                                supportsImageInput = inputs.isEmpty() || "image" in inputs,
                                supportsPdfInput = inputs.isEmpty() || "pdf" in inputs,
                                family = model.family?.takeIf { it.isNotBlank() },
                                releasedAtEpochMs = model.time?.released?.toLong()?.takeIf { it > 0 },
                                inputCostPerMillion = cost?.input,
                                outputCostPerMillion = cost?.output,
                                isFree = model.providerId == OPENCODE_PROVIDER && (cost == null || cost.input == 0.0),
                            ),
                        speedBase = model.experimental?.speed?.base,
                        speedId = model.experimental?.speed?.id,
                        speedFaster = model.experimental?.speed?.faster ?: true,
                    )
                }
        val options = ModelCatalogRules.build(listed, nowMs())
        return ModelSelectionCatalog(
            options = options,
            serverDefault = defaultOption(defaultModel, options),
        )
    }

    fun mapError(throwable: Throwable): ModelSelectionError =
        when (throwable) {
            is ModelSelectionError -> throwable
            is HttpBodyResponseException -> ModelSelectionError.Http(throwable.response.status.value, throwable.bodyText)
            is ResponseException -> ModelSelectionError.Http(throwable.response.status.value, throwable.message)
            is JsonConvertException -> ModelSelectionError.Decoding(throwable)
            else -> ModelSelectionError.Transport(throwable)
        }

    private fun isUsable(model: ProviderModelDto): Boolean = model.disabled != true && model.status?.lowercase() != "deprecated"

    private fun isUsable(model: V2ModelInfoDto): Boolean = model.enabled != false && model.status?.lowercase() != "deprecated"

    /** The untiered price (desktop's `is_free` reads the same entry), else the first listed. */
    private fun baseCost(costs: List<V2ModelCostDto>): V2ModelCostDto? =
        costs.firstOrNull { it.tier == null || it.tier is JsonNull } ?: costs.firstOrNull()

    private fun releaseDateMs(value: String?): Long? {
        val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching {
            LocalDate
                .parse(text.take(10))
                .atStartOfDay()
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli()
        }.getOrNull()
    }

    private fun configOption(
        configModel: String?,
        options: List<ModelSelectionOption>,
    ): ModelSelectionOption? {
        val value = configModel?.substringBefore('#')?.takeIf { '/' in it } ?: return null
        val providerId = value.substringBefore('/')
        val modelId = value.substringAfter('/')
        return options.firstOrNull { it.providerId == providerId && it.modelId == modelId }
    }

    private fun defaultOption(
        defaults: Map<String, String>,
        options: List<ModelSelectionOption>,
    ): ModelSelectionOption? =
        defaults
            .toSortedMap()
            .entries
            .firstNotNullOfOrNull { (providerId, modelId) ->
                options.firstOrNull { it.providerId == providerId && it.modelId == modelId }
            }

    private fun defaultOption(
        defaultModel: V2ModelInfoDto?,
        options: List<ModelSelectionOption>,
    ): ModelSelectionOption? {
        val model = defaultModel ?: return null
        val ids = setOfNotNull(model.id.takeIf { it.isNotBlank() }, model.modelId?.takeIf { it.isNotBlank() })
        return options.firstOrNull { option ->
            option.providerId == model.providerId && (option.modelId in ids || option.speeds.any { it.modelId in ids })
        }
    }

    private companion object {
        const val OPENCODE_PROVIDER = "opencode"
    }
}
