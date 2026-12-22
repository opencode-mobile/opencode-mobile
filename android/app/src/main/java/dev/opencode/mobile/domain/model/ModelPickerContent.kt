package dev.opencode.mobile.domain.model

/**
 * What the model sheet lists (#1278), from the catalog in picker order and the profile's
 * preferences. Hidden models leave Favorites and Providers but keep their stars; Manage models
 * lists every model.
 */
data class ModelPickerContent(
    /** Visible favorites, in catalog order. */
    val favorites: List<ModelSelectionOption>,
    /** The session's model, shown above Favorites while it is visible and not starred. */
    val current: ModelSelectionOption?,
    /** Providers with at least one visible model, each listing only its visible models. */
    val providers: List<ModelSelectionProvider>,
    /** Every provider with every model, for Manage models. */
    val allProviders: List<ModelSelectionProvider>,
) {
    /** With no visible favorites the sheet opens on Providers. */
    val opensOnFavorites: Boolean
        get() = favorites.isNotEmpty()

    companion object {
        fun build(
            options: List<ModelSelectionOption>,
            preferences: ModelPreferences,
            selected: ModelSelectionOption?,
        ): ModelPickerContent {
            val catalog = ModelSelectionCatalog(options = options, serverDefault = null)
            val visible = options.filter(preferences::isVisible)
            val favorites = visible.filter(preferences::isFavorite)
            val current =
                selected
                    ?.let { selection -> options.firstOrNull { it.providerId == selection.providerId && it.modelId == selection.modelId } }
                    ?.takeIf { preferences.isVisible(it) && !preferences.isFavorite(it) }
            return ModelPickerContent(
                favorites = favorites,
                current = current,
                providers = ModelSelectionCatalog(options = visible, serverDefault = null).providers,
                allProviders = catalog.providers,
            )
        }
    }
}

/** How Manage models describes a model's visibility. */
enum class ModelVisibilitySource {
    /** Follows the automatic rule and is shown. */
    AutomaticShown,

    /** Follows the automatic rule and is hidden (an older model of its family). */
    AutomaticHidden,

    /** The user turned it on. */
    ShownByUser,

    /** The user turned it off. */
    HiddenByUser,
    ;

    companion object {
        fun of(
            option: ModelSelectionOption,
            preferences: ModelPreferences,
        ): ModelVisibilitySource =
            when (preferences.override(option)) {
                ModelVisibilityOverride.Show -> ShownByUser
                ModelVisibilityOverride.Hide -> HiddenByUser
                null -> if (option.hiddenByDefault) AutomaticHidden else AutomaticShown
            }
    }
}

/**
 * What a provider's header in Manage models says: how many of its models are shown, and which
 * bulk actions would change anything.
 */
data class ProviderVisibilitySummary(
    val shown: Int,
    val total: Int,
    /** The user set the visibility of at least one of the provider's models. */
    val hasOverrides: Boolean,
) {
    /** False for an action that would leave every model as it is. */
    fun allows(action: ProviderVisibilityAction): Boolean =
        when (action) {
            ProviderVisibilityAction.ShowAll -> shown < total
            ProviderVisibilityAction.HideAll -> shown > 0
            ProviderVisibilityAction.Reset -> hasOverrides
        }

    companion object {
        fun of(
            models: List<ModelSelectionOption>,
            preferences: ModelPreferences,
        ): ProviderVisibilitySummary =
            ProviderVisibilitySummary(
                shown = models.count(preferences::isVisible),
                total = models.size,
                hasOverrides = models.any { preferences.override(it) != null },
            )
    }
}

/**
 * The rows Manage models lists for a provider before the user opens its full list: the first few
 * models that were shown when the screen opened. Reading [ModelPreferences] from that moment keeps
 * a row in place when its switch goes off.
 */
object ManageModelsShortList {
    const val SIZE = 3

    /** Every model when a footer would stand in for a single row or none. */
    fun of(
        models: List<ModelSelectionOption>,
        preferencesAtOpen: ModelPreferences,
    ): List<ModelSelectionOption> {
        if (models.size <= SIZE + 1) return models
        return models.filter(preferencesAtOpen::isVisible).take(SIZE)
    }
}

/** Badge values for a model row; each is null when the server gives no data for it. */
object ModelBadges {
    /** Context window as "200K" or "1M"; null when unknown. */
    fun context(option: ModelSelectionOption): String? {
        val tokens = option.contextLimitTokens?.takeIf { it > 0 } ?: return null
        return when {
            tokens >= 1_000_000 -> trimmed(tokens / 1_000_000.0) + "M"
            tokens >= 1_000 -> trimmed(tokens / 1_000.0) + "K"
            else -> tokens.toString()
        }
    }

    /**
     * Input and output price per million tokens as "$3" and "$15"; null when the server gives no
     * price or both are zero (a model without pricing, or a free one, which has its own badge).
     */
    fun price(option: ModelSelectionOption): Pair<String, String>? {
        val input = option.inputCostPerMillion ?: return null
        val output = option.outputCostPerMillion ?: return null
        if (input <= 0.0 && output <= 0.0) return null
        return dollars(input) to dollars(output)
    }

    /**
     * How a speed's price compares with the standard speed, as a factor of the input price
     * (2.0 is twice the price); null when either price is unknown.
     */
    fun speedPriceFactor(
        option: ModelSelectionOption,
        speed: ModelSpeed,
    ): Double? {
        val base = option.inputCostPerMillion?.takeIf { it > 0.0 } ?: return null
        val faster = speed.inputCostPerMillion?.takeIf { it > 0.0 } ?: return null
        return faster / base
    }

    fun factorLabel(factor: Double): String = trimmed(factor)

    private fun dollars(value: Double): String = "$" + trimmed(value)

    private fun trimmed(value: Double): String {
        val rounded = Math.round(value * 100) / 100.0
        return if (rounded == Math.floor(rounded)) {
            rounded.toLong().toString()
        } else {
            rounded.toBigDecimal().stripTrailingZeros().toPlainString()
        }
    }
}
