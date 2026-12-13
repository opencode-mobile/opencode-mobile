package dev.opencode.mobile.ui.sessionchat.view

import dev.opencode.mobile.domain.model.ModelPickerContent
import dev.opencode.mobile.domain.model.ModelPreferences
import dev.opencode.mobile.domain.model.ModelSelectionOption
import dev.opencode.mobile.domain.model.ModelVisibilityOverride
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelPickerLocationTest {
    private val sonnet = ModelSelectionOption("anthropic", "Anthropic", "sonnet", "Sonnet")
    private val gpt = ModelSelectionOption("openai", "OpenAI", "gpt", "GPT")
    private val options = listOf(sonnet, gpt)

    @Test
    fun noFavorites_landsOnTheProvidersList_notInTheCurrentProvider() {
        val content = ModelPickerContent.build(options, ModelPreferences(), selected = sonnet)

        assertEquals(ModelPickerLocation(tab = ModelPickerTab.Providers, providerId = null), ModelPickerLocation.opening(content))
    }

    @Test
    fun onlyHiddenFavorites_landsOnTheProvidersList() {
        val preferences =
            ModelPreferences(
                favorites = setOf(gpt.preferenceKey),
                visibility = mapOf(gpt.preferenceKey to ModelVisibilityOverride.Hide),
            )

        val location = ModelPickerLocation.opening(ModelPickerContent.build(options, preferences, selected = sonnet))

        assertEquals(ModelPickerLocation(tab = ModelPickerTab.Providers), location)
    }

    @Test
    fun aVisibleFavorite_landsOnFavorites() {
        val preferences = ModelPreferences(favorites = setOf(gpt.preferenceKey))

        val location = ModelPickerLocation.opening(ModelPickerContent.build(options, preferences, selected = sonnet))

        assertEquals(ModelPickerLocation(tab = ModelPickerTab.Favorites), location)
    }

    @Test
    fun editModeBelongsToTheFavoritesSegmentOnly() {
        assertEquals(true, ModelPickerLocation(tab = ModelPickerTab.Favorites).onFavorites)
        assertEquals(false, ModelPickerLocation(tab = ModelPickerTab.Providers).onFavorites)
        assertEquals(false, ModelPickerLocation(tab = ModelPickerTab.Favorites, managing = true).onFavorites)
        assertEquals(false, ModelPickerLocation(tab = ModelPickerTab.Favorites, providerId = "openai").onFavorites)
        // Opening the sheet never starts in edit mode.
        val content = ModelPickerContent.build(options, ModelPreferences(favorites = setOf(gpt.preferenceKey)), selected = sonnet)
        assertEquals(false, ModelPickerLocation.opening(content).editingFavorites)
    }
}
