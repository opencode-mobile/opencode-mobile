package dev.opencode.mobile.ui.settings

import dev.opencode.mobile.domain.model.ModelSelectionCatalog
import dev.opencode.mobile.domain.model.ModelSelectionOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentModelPickerLocationTest {
    private val providers =
        ModelSelectionCatalog(
            listOf(
                ModelSelectionOption("anthropic", "Anthropic", "claude-sonnet", "Claude Sonnet"),
                ModelSelectionOption("anthropic", "Anthropic", "claude-haiku", "Claude Haiku"),
                ModelSelectionOption("openrouter", "OpenRouter", "anthropic/claude-sonnet", "Claude Sonnet"),
            ),
            serverDefault = null,
        ).providers

    @Test
    fun theProviderListOffersNoModels_soThereIsNoSearchAcrossProviders() {
        val root = AgentModelPickerLocation(filter = "sonnet")

        assertNull(root.provider(providers))
        assertTrue(root.models(providers).isEmpty())
        assertFalse(root.showsFilter(providers))
    }

    @Test
    fun theFilterOnlyNarrowsTheProviderDrilledInto() {
        val anthropic = AgentModelPickerLocation(providerId = "anthropic", filter = "sonnet")

        assertEquals(listOf("anthropic" to "claude-sonnet"), anthropic.models(providers).map { it.providerId to it.modelId })
        assertEquals(2, AgentModelPickerLocation(providerId = "anthropic").models(providers).size)
    }
}
