package dev.opencode.mobile.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelPickerContentTest {
    private fun model(
        providerId: String,
        modelId: String,
        hidden: Boolean = false,
    ) = ModelSelectionOption(
        providerId = providerId,
        providerName = providerId.replaceFirstChar { it.uppercase() },
        modelId = modelId,
        modelName = modelId,
        hiddenByDefault = hidden,
    )

    private val sonnet = model("anthropic", "sonnet")
    private val haiku = model("anthropic", "haiku", hidden = true)
    private val gpt = model("openai", "gpt")
    private val options = listOf(sonnet, haiku, gpt)

    @Test
    fun opensOnProvidersWithoutVisibleFavorites() {
        val content = ModelPickerContent.build(options, ModelPreferences(), selected = sonnet)

        assertFalse(content.opensOnFavorites)
        assertEquals(sonnet, content.current)
        // Hidden models leave the provider list; Manage models still lists them.
        assertEquals(listOf("sonnet"), content.providers.first { it.id == "anthropic" }.models.map { it.modelId })
        assertEquals(listOf("sonnet", "haiku"), content.allProviders.first { it.id == "anthropic" }.models.map { it.modelId })
    }

    @Test
    fun favoritesHideWithTheirModelButKeepTheStar() {
        val starred = ModelPreferences(favorites = setOf(gpt.preferenceKey, haiku.preferenceKey))

        val content = ModelPickerContent.build(options, starred, selected = sonnet)

        assertTrue(content.opensOnFavorites)
        assertEquals(listOf(gpt), content.favorites)
        assertEquals(sonnet, content.current)

        val hiddenGpt = ModelPreferenceEdits.setVisible(starred, gpt, visible = false)
        val afterHide = ModelPickerContent.build(options, hiddenGpt, selected = sonnet)
        assertFalse(afterHide.opensOnFavorites)
        assertTrue(hiddenGpt.isFavorite(gpt))
    }

    @Test
    fun currentIsLeftOutWhenStarredOrHidden() {
        val starred = ModelPreferences(favorites = setOf(sonnet.preferenceKey))
        assertNull(ModelPickerContent.build(options, starred, selected = sonnet).current)
        assertNull(ModelPickerContent.build(options, ModelPreferences(), selected = haiku).current)
    }

    @Test
    fun everyModelHidden_leavesNoProviders() {
        val allHidden = ModelPreferenceEdits.setProvider(ModelPreferences(), options, ProviderVisibilityAction.HideAll)

        val content = ModelPickerContent.build(options, allHidden, selected = sonnet)

        assertTrue(content.providers.isEmpty())
        assertEquals(2, content.allProviders.size)
    }

    @Test
    fun visibilityEditsDistinguishAutomaticFromManual() {
        val shown = ModelPreferenceEdits.setVisible(ModelPreferences(), haiku, visible = true)
        assertEquals(ModelVisibilityOverride.Show, shown.override(haiku))
        assertEquals(ModelVisibilitySource.ShownByUser, ModelVisibilitySource.of(haiku, shown))

        // Back to its default: the override goes, and the automatic rule applies again.
        val back = ModelPreferenceEdits.setVisible(shown, haiku, visible = false)
        assertNull(back.override(haiku))
        assertEquals(ModelVisibilitySource.AutomaticHidden, ModelVisibilitySource.of(haiku, back))

        val hidden = ModelPreferenceEdits.setVisible(ModelPreferences(), sonnet, visible = false)
        assertEquals(ModelVisibilitySource.HiddenByUser, ModelVisibilitySource.of(sonnet, hidden))
        val reset = ModelPreferenceEdits.setProvider(hidden, listOf(sonnet, haiku), ProviderVisibilityAction.Reset)
        assertEquals(ModelVisibilitySource.AutomaticShown, ModelVisibilitySource.of(sonnet, reset))

        val showAll = ModelPreferenceEdits.setProvider(ModelPreferences(), listOf(sonnet, haiku), ProviderVisibilityAction.ShowAll)
        assertTrue(showAll.isVisible(haiku))
        assertNull(showAll.override(sonnet))
    }

    @Test
    fun providerSummaryCountsShownModelsAndGatesBulkActions() {
        val anthropic = listOf(sonnet, haiku)

        // Defaults: sonnet shown, haiku hidden automatically, nothing set by the user.
        val defaults = ProviderVisibilitySummary.of(anthropic, ModelPreferences())
        assertEquals(ProviderVisibilitySummary(shown = 1, total = 2, hasOverrides = false), defaults)
        assertTrue(defaults.allows(ProviderVisibilityAction.ShowAll))
        assertTrue(defaults.allows(ProviderVisibilityAction.HideAll))
        assertFalse(defaults.allows(ProviderVisibilityAction.Reset))

        val allShown =
            ProviderVisibilitySummary.of(
                anthropic,
                ModelPreferenceEdits.setProvider(ModelPreferences(), anthropic, ProviderVisibilityAction.ShowAll),
            )
        assertEquals(2, allShown.shown)
        assertFalse(allShown.allows(ProviderVisibilityAction.ShowAll))
        assertTrue(allShown.allows(ProviderVisibilityAction.Reset))

        val allHidden =
            ProviderVisibilitySummary.of(
                anthropic,
                ModelPreferenceEdits.setProvider(ModelPreferences(), anthropic, ProviderVisibilityAction.HideAll),
            )
        assertEquals(0, allHidden.shown)
        assertFalse(allHidden.allows(ProviderVisibilityAction.HideAll))
    }

    @Test
    fun manageModelsShortListTakesTheFirstModelsShownAtOpen() {
        val models = (1..6).map { sonnet.copy(modelId = "m$it", hiddenByDefault = it == 2) }
        val atOpen = ModelPreferences()

        assertEquals(listOf("m1", "m3", "m4"), ManageModelsShortList.of(models, atOpen).map { it.modelId })

        // Nothing shown at open: the footer alone leads to the models.
        val allHidden = ModelPreferenceEdits.setProvider(atOpen, models, ProviderVisibilityAction.HideAll)
        assertTrue(ManageModelsShortList.of(models, allHidden).isEmpty())
    }

    @Test
    fun manageModelsShortListListsASmallProviderWhole() {
        val models = (1..4).map { sonnet.copy(modelId = "m$it", hiddenByDefault = it == 2) }

        assertEquals(models, ManageModelsShortList.of(models, ModelPreferences()))
    }

    @Test
    fun toggleFavoriteAddsAndRemoves() {
        val once = ModelPreferenceEdits.toggleFavorite(ModelPreferences(), gpt)
        assertTrue(once.isFavorite(gpt))
        assertFalse(ModelPreferenceEdits.toggleFavorite(once, gpt).isFavorite(gpt))
    }

    @Test
    fun badgesShowOnlyWhatTheServerGives() {
        assertNull(ModelBadges.context(sonnet))
        assertNull(ModelBadges.price(sonnet))
        val priced = sonnet.copy(contextLimitTokens = 200_000, inputCostPerMillion = 3.0, outputCostPerMillion = 15.0)
        assertEquals("200K", ModelBadges.context(priced))
        assertEquals("1M", ModelBadges.context(sonnet.copy(contextLimitTokens = 1_000_000)))
        assertEquals("$3" to "$15", ModelBadges.price(priced))
        assertEquals("$0.25" to "$1.25", ModelBadges.price(sonnet.copy(inputCostPerMillion = 0.25, outputCostPerMillion = 1.25)))
        // Zero on both sides is no price to show.
        assertNull(ModelBadges.price(sonnet.copy(inputCostPerMillion = 0.0, outputCostPerMillion = 0.0)))
    }

    @Test
    fun speedPriceFactorComparesInputPrices() {
        val fast = ModelSpeed("fast", "gpt-fast", faster = true, inputCostPerMillion = 5.0)
        val option = gpt.copy(inputCostPerMillion = 2.5, speeds = listOf(fast))

        assertEquals(2.0, ModelBadges.speedPriceFactor(option, fast)!!, 0.0001)
        assertEquals("2", ModelBadges.factorLabel(2.0))
        assertNull(ModelBadges.speedPriceFactor(gpt, fast))
    }

    @Test
    fun boundedKeepsTheNewestEntries() {
        val many = ModelPreferences(favorites = (1..1_005).map { "p/m$it" }.toCollection(LinkedHashSet()))

        val bounded = ModelPreferencesStore.bounded(many)

        assertEquals(ModelPreferencesStore.MAX_ENTRIES, bounded.favorites.size)
        assertTrue("p/m1005" in bounded.favorites)
        assertFalse("p/m1" in bounded.favorites)
    }
}
