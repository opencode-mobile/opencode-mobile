package dev.opencode.mobile.domain.model

import kotlin.math.abs

/**
 * Catalog rules shared by both protocols and both apps, after the official desktop picker
 * (`session-view/src/pickers`): which models show by default, how speed variants fold into their
 * standard model, and the order providers and models are listed in.
 */
object ModelCatalogRules {
    /** Desktop's `popularProviders`: they lead the list in this order, the rest follow A–Z. */
    val PopularProviders: List<String> =
        listOf(
            "opencode-go",
            "opencode",
            "google-ai-plan",
            "openai",
            "anthropic",
            "claude-agent",
            "github-copilot",
            "google",
            "openrouter",
            "vercel",
        )

    /** Six months of 30.436875 days, as desktop measures "recent". */
    const val RECENT_WINDOW_MS: Long = (6.0 * 30.436875 * 24 * 3600 * 1000).toLong()

    /** A model as the server lists it, before speed variants fold into their standard model. */
    data class Listed(
        val option: ModelSelectionOption,
        /** `experimental.speed`: the standard model's id and the speed's name. */
        val speedBase: String? = null,
        val speedId: String? = null,
        val speedFaster: Boolean = true,
    )

    /**
     * The catalog's options: speed variants whose standard model is listed fold into it as
     * [ModelSelectionOption.speeds], each option says whether it is [ModelSelectionOption.hiddenByDefault],
     * and the list is in picker order ([sorted]).
     */
    fun build(
        listed: List<Listed>,
        nowMs: Long,
    ): List<ModelSelectionOption> {
        val present = listed.map { it.option.providerId to it.option.modelId }.toSet()
        val folds = listed.filter { it.foldsInto(present) }
        val shown = shownByDefault(listed, present, nowMs)
        val options =
            listed
                .filterNot { it.foldsInto(present) }
                .map { entry ->
                    val option = entry.option
                    val speeds =
                        folds
                            .filter { it.option.providerId == option.providerId && it.speedBase == option.modelId }
                            .map { fold ->
                                ModelSpeed(
                                    id = fold.speedId.orEmpty(),
                                    modelId = fold.option.modelId,
                                    faster = fold.speedFaster,
                                    inputCostPerMillion = fold.option.inputCostPerMillion,
                                    outputCostPerMillion = fold.option.outputCostPerMillion,
                                )
                            }
                    option.copy(speeds = speeds, hiddenByDefault = option.preferenceKey !in shown)
                }
        return sorted(options)
    }

    /**
     * Desktop's `shown_models`: per provider, the newest model of each (family, free, speed tier)
     * released in the last six months; OpenCode's free models; and models with no release date.
     * A folded speed variant never takes its standard model's place.
     */
    fun shownByDefault(
        listed: List<Listed>,
        present: Set<Pair<String, String>>,
        nowMs: Long,
    ): Set<String> {
        val shown = mutableSetOf<String>()
        val newest = linkedMapOf<List<Any>, Pair<Long, String>>()
        for (entry in listed) {
            if (entry.foldsInto(present)) continue
            val option = entry.option
            val key = option.preferenceKey
            val released = option.releasedAtEpochMs?.takeIf { it != 0L }
            if (released == null) {
                shown += key
                continue
            }
            if (option.isFree) shown += key
            if (abs(nowMs - released) >= RECENT_WINDOW_MS) continue
            val bucket = listOf(option.providerId, option.family.orEmpty(), option.isFree, entry.speedId ?: speedTierOfId(option.modelId))
            val current = newest[bucket]
            // A tie keeps the first listed.
            if (current == null || released > current.first) newest[bucket] = released to key
        }
        shown += newest.values.map { it.second }
        return shown
    }

    /** Popular providers first in their order, then the rest by label; models newest first. */
    fun sorted(options: List<ModelSelectionOption>): List<ModelSelectionOption> =
        options.sortedWith(
            compareBy<ModelSelectionOption> { providerRank(it.providerId) }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { if (providerRank(it.providerId) < PopularProviders.size) "" else it.providerLabel }
                .thenBy { it.providerId }
                .thenByDescending { it.releasedAtEpochMs ?: Long.MIN_VALUE }
                .thenComparator { a, b -> compareVersionsDescending(a.modelLabel, b.modelLabel) }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.modelLabel },
        )

    fun providerRank(providerId: String): Int = PopularProviders.indexOf(providerId).takeIf { it >= 0 } ?: PopularProviders.size

    /** Higher version numbers in the name first: "GPT-5.5" before "GPT-5". */
    internal fun compareVersionsDescending(
        a: String,
        b: String,
    ): Int {
        val left = versionNumbers(a)
        val right = versionNumbers(b)
        for (index in 0 until maxOf(left.size, right.size)) {
            val l = left.getOrNull(index) ?: -1L
            val r = right.getOrNull(index) ?: -1L
            if (l != r) return r.compareTo(l)
        }
        return 0
    }

    private val numberPattern = Regex("\\d+")

    private fun versionNumbers(name: String): List<Long> =
        numberPattern
            .findAll(name)
            .mapNotNull { it.value.take(12).toLongOrNull() }
            .toList()

    private val speedSuffixes =
        listOf(
            "ultra-fast" to "ultrafast",
            "ultrafast" to "ultrafast",
            "ultra-speed" to "ultraspeed",
            "ultraspeed" to "ultraspeed",
            "high-speed" to "highspeed",
            "highspeed" to "highspeed",
            "fast" to "fast",
            "priority" to "priority",
            "flex" to "flex",
            "standby" to "standby",
        )

    private val snapshotSuffixes =
        listOf(
            Regex("-latest$", RegexOption.IGNORE_CASE),
            Regex("-\\d{4}-\\d{2}-\\d{2}$"),
            Regex("-\\d{8}$"),
            Regex("-\\d{2}-\\d{2}$"),
            Regex("-\\d{4}$"),
        )

    /** Desktop's `speed_tier_of_id`: the speed a model id names by suffix, or "" for standard. */
    fun speedTierOfId(id: String): String {
        var stem = id.substringAfterLast('/')
        while (true) {
            val next = snapshotSuffixes.firstNotNullOfOrNull { pattern -> pattern.find(stem)?.let { stem.substring(0, it.range.first) } }
            if (next == null || next.isEmpty()) break
            stem = next
        }
        for ((suffix, tier) in speedSuffixes) {
            for (separator in listOf("-", ":")) {
                val full = separator + suffix
                if (stem.length > full.length && stem.endsWith(full, ignoreCase = true)) return tier
            }
        }
        return ""
    }

    private fun Listed.foldsInto(present: Set<Pair<String, String>>): Boolean {
        val base = speedBase?.takeIf { it.isNotBlank() } ?: return false
        if (speedId.isNullOrBlank() || base == option.modelId) return false
        return (option.providerId to base) in present
    }
}

/** On-device model preferences of one Connection Profile. Keys are [ModelSelectionOption.preferenceKey]. */
data class ModelPreferences(
    val favorites: Set<String> = emptySet(),
    /** Manual visibility; a model without an entry follows its default. */
    val visibility: Map<String, ModelVisibilityOverride> = emptyMap(),
    /** The speed (`fast`) last chosen per model; standard speed has no entry. */
    val speeds: Map<String, String> = emptyMap(),
) {
    fun isFavorite(option: ModelSelectionOption): Boolean = option.preferenceKey in favorites

    fun override(option: ModelSelectionOption): ModelVisibilityOverride? = visibility[option.preferenceKey]

    /** A user override always wins: `visible = override ?: !hiddenByDefault`. */
    fun isVisible(option: ModelSelectionOption): Boolean =
        when (visibility[option.preferenceKey]) {
            ModelVisibilityOverride.Show -> true
            ModelVisibilityOverride.Hide -> false
            null -> !option.hiddenByDefault
        }

    /** The remembered speed, when the model still offers it. */
    fun speed(option: ModelSelectionOption): ModelSpeed? {
        val id = speeds[option.preferenceKey] ?: return null
        return option.speeds.firstOrNull { it.id == id }
    }
}

enum class ModelVisibilityOverride(
    val wireValue: String,
) {
    Show("show"),
    Hide("hide"),
    ;

    companion object {
        fun fromWire(value: String?): ModelVisibilityOverride? = entries.firstOrNull { it.wireValue == value }
    }
}
