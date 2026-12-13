package dev.opencode.mobile.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogRulesTest {
    private val day = 24L * 3600 * 1000
    private val now = 1_800_000_000_000L

    private fun model(
        providerId: String,
        modelId: String,
        name: String = modelId,
        family: String? = null,
        releasedDaysAgo: Long? = null,
        free: Boolean = false,
        input: Double? = null,
    ) = ModelSelectionOption(
        providerId = providerId,
        providerName = providerId,
        modelId = modelId,
        modelName = name,
        family = family,
        releasedAtEpochMs = releasedDaysAgo?.let { now - it * day },
        isFree = free,
        inputCostPerMillion = input,
        outputCostPerMillion = input?.times(5),
    )

    private fun listed(vararg options: ModelSelectionOption) = options.map { ModelCatalogRules.Listed(it) }

    @Test
    fun newestOfEachFamilyIsShown_olderAndStaleAreHidden() {
        val options =
            ModelCatalogRules.build(
                listed(
                    model("anthropic", "sonnet-4", family = "sonnet", releasedDaysAgo = 100),
                    model("anthropic", "sonnet-4.5", family = "sonnet", releasedDaysAgo = 10),
                    model("anthropic", "opus-3", family = "opus", releasedDaysAgo = 400),
                    model("anthropic", "local", family = "x"),
                ),
                now,
            )

        val hidden = options.associate { it.modelId to it.hiddenByDefault }
        assertEquals(false, hidden["sonnet-4.5"])
        assertEquals(true, hidden["sonnet-4"])
        assertEquals(true, hidden["opus-3"])
        // No release date: shown.
        assertEquals(false, hidden["local"])
    }

    @Test
    fun freeOpencodeModelsAreShownEvenWhenOld() {
        val options =
            ModelCatalogRules.build(
                listed(model("opencode", "big-pickle", family = "pickle", releasedDaysAgo = 900, free = true)),
                now,
            )

        assertFalse(options.single().hiddenByDefault)
    }

    @Test
    fun speedVariantFoldsIntoItsBaseAndDoesNotEvictIt() {
        val base = model("openai", "gpt-5.5", name = "GPT-5.5", family = "gpt", releasedDaysAgo = 5, input = 2.0)
        val fast = model("openai", "gpt-5.5-fast", name = "GPT-5.5 Fast", family = "gpt", releasedDaysAgo = 1, input = 4.0)
        val options =
            ModelCatalogRules.build(
                listOf(
                    ModelCatalogRules.Listed(base),
                    ModelCatalogRules.Listed(fast, speedBase = "gpt-5.5", speedId = "fast", speedFaster = true),
                ),
                now,
            )

        val option = options.single()
        assertEquals("gpt-5.5", option.modelId)
        assertFalse(option.hiddenByDefault)
        assertEquals(listOf(ModelSpeed("fast", "gpt-5.5-fast", true, 4.0, 20.0)), option.speeds)
        assertEquals("fast", option.fastSpeed?.id)

        val catalog = ModelSelectionCatalog(options, serverDefault = null)
        // The fast wire id still resolves, with its speed.
        assertEquals(option, catalog.option("openai", "gpt-5.5-fast"))
        assertEquals("fast", catalog.speedFor("openai", "gpt-5.5-fast")?.id)
        assertNull(catalog.speedFor("openai", "gpt-5.5"))
        assertEquals("gpt-5.5-fast", catalog.selection("openai", "gpt-5.5-fast")?.wireModelId)
        assertEquals("gpt-5.5", catalog.selection("openai", "gpt-5.5")?.wireModelId)
    }

    @Test
    fun speedVariantWithoutItsBaseStaysListed() {
        val fast = model("openai", "gpt-5.5-fast", releasedDaysAgo = 1)
        val options =
            ModelCatalogRules.build(
                listOf(ModelCatalogRules.Listed(fast, speedBase = "gpt-5.5", speedId = "fast")),
                now,
            )

        assertEquals("gpt-5.5-fast", options.single().modelId)
        assertTrue(options.single().speeds.isEmpty())
    }

    @Test
    fun popularProvidersLeadThenTheRestByLabel_modelsNewestFirst() {
        val options =
            ModelCatalogRules.build(
                listed(
                    model("zeta", "z1", releasedDaysAgo = 1),
                    model("alpha", "a1", releasedDaysAgo = 1),
                    model("anthropic", "old", releasedDaysAgo = 50),
                    model("anthropic", "new", releasedDaysAgo = 2),
                    model("openai", "o1", releasedDaysAgo = 1),
                    model("opencode", "free", releasedDaysAgo = 1),
                ),
                now,
            )

        assertEquals(
            listOf("opencode", "openai", "anthropic", "anthropic", "alpha", "zeta"),
            options.map { it.providerId },
        )
        assertEquals(listOf("new", "old"), options.filter { it.providerId == "anthropic" }.map { it.modelId })
    }

    @Test
    fun sameReleaseBreaksTiesByVersionNumbersInTheName() {
        val options =
            ModelCatalogRules.sorted(
                listOf(
                    model("openai", "a", name = "GPT-5", releasedDaysAgo = 3),
                    model("openai", "b", name = "GPT-5.5", releasedDaysAgo = 3),
                    model("openai", "c", name = "GPT-4.1", releasedDaysAgo = 3),
                ),
            )

        assertEquals(listOf("b", "a", "c"), options.map { it.modelId })
    }

    @Test
    fun speedTierReadsSuffixesAfterSnapshots() {
        assertEquals("fast", ModelCatalogRules.speedTierOfId("gpt-5.5-fast"))
        assertEquals("fast", ModelCatalogRules.speedTierOfId("gpt-5.5-fast-20261212"))
        assertEquals("flex", ModelCatalogRules.speedTierOfId("o3:flex"))
        assertEquals("", ModelCatalogRules.speedTierOfId("gpt-5.5"))
        assertEquals("", ModelCatalogRules.speedTierOfId("fast"))
    }

    @Test
    fun latestIsStrippedFromTheLabel() {
        val option = model("anthropic", "claude", name = "Claude Sonnet (latest)")

        assertTrue(option.isLatest)
        assertEquals("Claude Sonnet", option.modelLabel)
    }

    @Test
    fun overrideWinsOverTheDefault() {
        val hidden = model("a", "old").copy(hiddenByDefault = true)
        val shown = model("a", "new")
        val preferences =
            ModelPreferences(
                visibility =
                    mapOf(
                        hidden.preferenceKey to ModelVisibilityOverride.Show,
                        shown.preferenceKey to ModelVisibilityOverride.Hide,
                    ),
            )

        assertTrue(preferences.isVisible(hidden))
        assertFalse(preferences.isVisible(shown))
        assertTrue(ModelPreferences().isVisible(shown))
        assertFalse(ModelPreferences().isVisible(hidden))
    }
}
