package dev.opencode.mobile.domain.preferences

import dev.opencode.mobile.domain.home.RecentsPromoPolicy
import dev.opencode.mobile.domain.home.RecentsPromoState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDisplayPreferencesRecentsPromoTest {
    private val store = InMemoryPreferences()

    @After
    fun tearDown() {
        HomeDisplayPreferences.initialize(InMemoryPreferences())
        HomeDisplayPreferences.clear()
    }

    private fun shows(
        listLoaded: Boolean = true,
        whatsNew: Boolean = false,
    ): Boolean {
        val state = HomeDisplayPreferences.recentsPromo ?: return false
        return RecentsPromoPolicy.shouldShow(
            state = state,
            pendingAtLaunch = HomeDisplayPreferences.recentsPromoPendingAtLaunch,
            homeStyle = HomeDisplayPreferences.homeStyle,
            listLoaded = listLoaded,
            homeIdle = true,
            whatsNewOfferedThisLaunch = whatsNew,
        )
    }

    /** A new process reading [store], as a cold start does. */
    private fun relaunch(existingInstall: Boolean) {
        HomeDisplayPreferences.initialize(InMemoryPreferences())
        HomeDisplayPreferences.initialize(store)
        HomeDisplayPreferences.resolveRecentsPromo(existingInstall)
    }

    @Test
    fun updatedInstall_isOfferedOnItsFirstLaunch() {
        relaunch(existingInstall = true)

        assertEquals(RecentsPromoState.Pending, HomeDisplayPreferences.recentsPromo)
        assertTrue(shows())
    }

    @Test
    fun freshInstall_waitsForALoadedHomeThenTheNextLaunch() {
        relaunch(existingInstall = false)
        assertEquals(RecentsPromoState.AwaitingHome, HomeDisplayPreferences.recentsPromo)

        HomeDisplayPreferences.noteHomeLoadedForRecentsPromo()
        assertEquals(RecentsPromoState.Pending, HomeDisplayPreferences.recentsPromo)
        assertFalse(shows())

        relaunch(existingInstall = true)
        assertTrue(shows())
    }

    @Test
    fun showsOnlyOverALoadedListAndNotWithWhatsNew() {
        relaunch(existingInstall = true)

        assertFalse(shows(listLoaded = false))
        assertFalse(shows(whatsNew = true))
    }

    @Test
    fun showingIt_endsItForGood() {
        relaunch(existingInstall = true)
        HomeDisplayPreferences.finishRecentsPromo()
        assertFalse(shows())

        relaunch(existingInstall = true)
        assertEquals(RecentsPromoState.Done, HomeDisplayPreferences.recentsPromo)
        assertEquals("done", store.values["recents_promo"])
    }

    @Test
    fun choosingAHomeStyle_endsIt() {
        relaunch(existingInstall = true)
        HomeDisplayPreferences.updateHomeStyle(HomeStyle.TimeLadder)

        assertEquals(RecentsPromoState.Done, HomeDisplayPreferences.recentsPromo)
    }

    @Test
    fun aHomeStyleChosenBeforeTheUpdate_skipsIt() {
        store.values["home_style"] = "recents"
        relaunch(existingInstall = true)

        assertEquals(RecentsPromoState.Done, HomeDisplayPreferences.recentsPromo)
    }

    @Test
    fun clearAllData_startsOverAsAFreshInstall() {
        relaunch(existingInstall = true)
        HomeDisplayPreferences.finishRecentsPromo()

        HomeDisplayPreferences.clear()
        HomeDisplayPreferences.resolveRecentsPromo(existingInstall = false)

        assertEquals(RecentsPromoState.AwaitingHome, HomeDisplayPreferences.recentsPromo)
        assertFalse(shows())
    }
}
