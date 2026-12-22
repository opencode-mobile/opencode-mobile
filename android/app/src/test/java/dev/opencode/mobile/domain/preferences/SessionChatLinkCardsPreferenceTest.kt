package dev.opencode.mobile.domain.preferences

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionChatLinkCardsPreferenceTest {
    private val store = InMemoryPreferences()

    @After
    fun tearDown() {
        SessionChatDisplayPreferences.initialize(InMemoryPreferences())
        SessionChatDisplayPreferences.clear()
    }

    @Test
    fun offUntilTurnedOn() {
        SessionChatDisplayPreferences.initialize(store)

        assertFalse(SessionChatDisplayPreferences.linkCards)
    }

    @Test
    fun choiceIsStoredAndReadOnNextLaunch() {
        SessionChatDisplayPreferences.initialize(store)
        SessionChatDisplayPreferences.updateLinkCards(true)

        SessionChatDisplayPreferences.initialize(store)

        assertTrue(SessionChatDisplayPreferences.linkCards)
        assertEquals(true, store.values["link_cards"])
    }

    @Test
    fun clearAllDataTurnsItOff() {
        SessionChatDisplayPreferences.initialize(store)
        SessionChatDisplayPreferences.updateLinkCards(true)

        SessionChatDisplayPreferences.clear()

        assertFalse(SessionChatDisplayPreferences.linkCards)
        assertFalse(store.values.containsKey("link_cards"))
    }

    @Test
    fun sandboxRestoresTheRealChoice() {
        SessionChatDisplayPreferences.initialize(store)
        val sandbox = SessionChatDisplayPreferences.sandbox()
        SessionChatDisplayPreferences.updateLinkCards(true)

        assertFalse(store.values.containsKey("link_cards"))
        sandbox.close()
        assertFalse(SessionChatDisplayPreferences.linkCards)
    }
}
