package dev.opencode.mobile.domain.model

import dev.opencode.mobile.domain.diagnostic.LogSafeCause
import dev.opencode.mobile.domain.message.AttachmentKind
import dev.opencode.mobile.domain.text.TitleCaseIdentifier

data class ModelSelectionCatalog(
    val options: List<ModelSelectionOption>,
    val serverDefault: ModelSelectionOption?,
) {
    val providers: List<ModelSelectionProvider> =
        options
            .fold(mutableListOf<ModelSelectionProvider>()) { providers, option ->
                val index = providers.indexOfFirst { it.id == option.providerId }
                if (index >= 0) {
                    val provider = providers[index]
                    providers[index] = provider.copy(models = provider.models + option)
                } else {
                    providers +=
                        ModelSelectionProvider(
                            id = option.providerId,
                            label = option.providerLabel,
                            models = listOf(option),
                        )
                }
                providers
            }.toList()

    /**
     * The option for a model id the server knows: a listed model, or the standard model a speed
     * variant (`gpt-5.5-fast`) folds into. [speedFor] says which speed such an id runs at.
     */
    fun option(
        providerId: String,
        modelId: String,
    ): ModelSelectionOption? =
        options.firstOrNull { it.providerId == providerId && it.modelId == modelId }
            ?: options.firstOrNull { option -> option.providerId == providerId && option.speeds.any { it.modelId == modelId } }

    /** The speed [modelId] names when it is a folded speed variant; null for a standard model. */
    fun speedFor(
        providerId: String,
        modelId: String,
    ): ModelSpeed? {
        if (options.any { it.providerId == providerId && it.modelId == modelId }) return null
        return options
            .asSequence()
            .filter { it.providerId == providerId }
            .flatMap { it.speeds.asSequence() }
            .firstOrNull { it.modelId == modelId }
    }

    /** The selection a recorded model id stands for, keeping a speed variant's speed. */
    fun selection(
        providerId: String,
        modelId: String,
        variant: String? = null,
    ): ModelSelection? {
        val option = option(providerId, modelId) ?: return null
        return ModelSelection(option, variant?.takeIf { it.isNotBlank() && it in option.variants }, speedFor(providerId, modelId))
    }
}

data class ModelSelectionProvider(
    val id: String,
    val label: String,
    val models: List<ModelSelectionOption>,
)

/** Variant naming rules shared by the catalog adapters and the composer. */
object ModelVariants {
    /** The v2 server records `"default"` on messages and sessions when no variant was chosen. */
    const val SERVER_DEFAULT: String = "default"

    private val effortRank = listOf("none", "minimal", "low", "medium", "high", "xhigh", "max")

    /**
     * A recorded variant that means "no variant": blank, or the server's `"default"` when the
     * model has no variant literally named that.
     */
    fun isDefault(
        variant: String?,
        available: List<String>,
    ): Boolean = variant.isNullOrBlank() || (variant == SERVER_DEFAULT && variant !in available)

    /**
     * Orders variants by reasoning effort (low → medium → high), then by name. Used when the
     * server gives no order (v1 returns variants as an object).
     */
    fun sortedByEffort(variants: Collection<String>): List<String> =
        variants.sortedWith(
            compareBy<String> { name ->
                effortRank.indexOf(name.lowercase()).takeIf { it >= 0 } ?: effortRank.size
            }.thenBy(String.CASE_INSENSITIVE_ORDER) { it },
        )
}

/**
 * A model served at another speed, folded into its standard model. [modelId] is the wire id
 * the server runs it under (`gpt-5.5-fast`); [id] the speed's name (`fast`).
 */
data class ModelSpeed(
    val id: String,
    val modelId: String,
    val faster: Boolean,
    val inputCostPerMillion: Double? = null,
    val outputCostPerMillion: Double? = null,
)

data class ModelSelectionOption(
    val providerId: String,
    val providerName: String,
    val modelId: String,
    val modelName: String,
    val variants: List<String> = emptyList(),
    val contextLimitTokens: Long? = null,
    val supportsImageInput: Boolean = true,
    val supportsPdfInput: Boolean = true,
    /** Model family from the server (`claude-sonnet`), used to pick the newest of each. */
    val family: String? = null,
    /** Release time in epoch milliseconds; null when the server gives none. */
    val releasedAtEpochMs: Long? = null,
    /** USD per million input tokens; null when the server gives no price. */
    val inputCostPerMillion: Double? = null,
    /** USD per million output tokens; null when the server gives no price. */
    val outputCostPerMillion: Double? = null,
    /** An OpenCode model that costs nothing. */
    val isFree: Boolean = false,
    /** Other speeds this model runs at, such as Fast. */
    val speeds: List<ModelSpeed> = emptyList(),
    /** Not listed by default (an older model of its family); the user can still show it. */
    val hiddenByDefault: Boolean = false,
) {
    val id: String = "$providerId:$modelId"

    /** Key for on-device preferences (favorites, visibility, speed). */
    val preferenceKey: String = "$providerId/$modelId"

    /** The server names a moving alias with `(latest)`; the label drops it and [isLatest] says so. */
    val isLatest: Boolean = modelName.contains(LATEST_MARKER, ignoreCase = true)
    val modelLabel: String =
        TitleCaseIdentifier.displayName(
            modelName
                .replace(LATEST_MARKER, "", ignoreCase = true)
                .replace("  ", " ")
                .trim()
                .ifBlank { modelId },
        )
    val providerLabel: String = providerName.ifBlank { providerId }
    val displayLabel: String = "$modelLabel · $providerLabel"
    val supportsVariants: Boolean = variants.isNotEmpty()

    /** The faster speed the model offers as a Fast switch, if any. */
    val fastSpeed: ModelSpeed? = speeds.firstOrNull { it.faster }
    val canAttach: Boolean = supportsImageInput || supportsPdfInput
    val canAttachPhotos: Boolean = supportsImageInput
    val canAttachFiles: Boolean = canAttach

    fun acceptsAttachmentKind(kind: AttachmentKind): Boolean =
        when (kind) {
            AttachmentKind.Image -> supportsImageInput
            AttachmentKind.Pdf -> supportsPdfInput
            AttachmentKind.Text, AttachmentKind.File -> true
        }

    fun matchesFilter(query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return listOf(displayLabel, modelId, providerId, modelName, providerName)
            .any { it.contains(needle, ignoreCase = true) }
    }

    private companion object {
        const val LATEST_MARKER = "(latest)"
    }
}

data class ModelSelection(
    val option: ModelSelectionOption,
    val selectedVariant: String? = null,
    /** The speed the model runs at; null for its standard speed. */
    val speed: ModelSpeed? = null,
) {
    val modelLabel: String = option.modelLabel
    val modelDisplayLabel: String = option.displayLabel
    val variantLabel: String = TitleCaseIdentifier.displayName(selectedVariant ?: DefaultVariantLabel)

    /** The model id sent to the server: the speed variant's own id when one is on. */
    val wireModelId: String = speed?.modelId ?: option.modelId

    @Suppress("ktlint:standard:property-naming")
    companion object {
        const val DefaultVariantLabel = "Default"
    }
}

sealed class ModelSelectionError : Exception() {
    data class Transport(
        override val cause: Throwable,
    ) : ModelSelectionError()

    data class Http(
        val statusCode: Int,
        override val message: String?,
    ) : ModelSelectionError(),
        LogSafeCause {
        override val logCause: String get() = "HTTP $statusCode"
    }

    data class Decoding(
        override val cause: Throwable,
    ) : ModelSelectionError()
}
