package dev.opencode.mobile.domain.home

import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.preferences.HomeStyle
import dev.opencode.mobile.domain.preferences.InMemoryPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class RecentWindowTest {
    @After
    fun tearDown() {
        HomeDisplayPreferences.initialize(InMemoryPreferences())
        HomeDisplayPreferences.clear()
    }

    @Test
    fun options_are4h12h24hAnd3Days_default24h() {
        assertEquals(listOf(4, 12, 24, 72), RecentWindow.OPTIONS_HOURS)
        assertEquals(24, RecentWindow.DEFAULT_HOURS)
        // The time-ladder's Recent section uses the same options.
        assertEquals(RecentWindow.OPTIONS_HOURS, HomeSessionLadder.ALLOWED_WINDOW_HOURS)
        assertEquals(24, HomeSessionLadder.DEFAULT_WINDOW_HOURS)
    }

    @Test
    fun isLongest_onlyForThreeDays() {
        assertTrue(RecentWindow.isLongest(72))
        listOf(4, 12, 24).forEach { assertFalse(RecentWindow.isLongest(it)) }
        // An unknown value reads as the default, 24 hours.
        assertFalse(RecentWindow.isLongest(96))
    }

    @Test
    fun migrate_keepsASavedValueThatIsStillAnOption() {
        RecentWindow.OPTIONS_HOURS.forEach { assertEquals(it, RecentWindow.migrate(it)) }
    }

    @Test
    fun migrate_mapsEveryOtherSavedValueTo24h() {
        listOf(2, 8, 1, 0, -4, 48, 100).forEach { assertEquals(24, RecentWindow.migrate(it)) }
    }

    @Test
    fun cutoff_isTheWindowBeforeNow() {
        assertEquals(1_000_000_000L - TimeUnit.HOURS.toMillis(72), RecentWindow.cutoffEpochMs(72, 1_000_000_000L))
        // An unknown value reads as the default.
        assertEquals(1_000_000_000L - TimeUnit.HOURS.toMillis(24), RecentWindow.cutoffEpochMs(8, 1_000_000_000L))
    }

    @Test
    fun preferences_migrateTheSavedRecentWindowHours() {
        val oldOption = InMemoryPreferences()
        oldOption.edit().putInt("recent_window_hours", 8).apply()
        HomeDisplayPreferences.initialize(oldOption)
        assertEquals(24, HomeDisplayPreferences.recentWindowHours)

        val keptOption = InMemoryPreferences()
        keptOption.edit().putInt("recent_window_hours", 12).apply()
        HomeDisplayPreferences.initialize(keptOption)
        assertEquals(12, HomeDisplayPreferences.recentWindowHours)

        val oldDefault = InMemoryPreferences()
        oldDefault.edit().putInt("recent_window_hours", 4).apply()
        HomeDisplayPreferences.initialize(oldDefault)
        assertEquals(4, HomeDisplayPreferences.recentWindowHours)

        HomeDisplayPreferences.initialize(InMemoryPreferences())
        assertEquals(24, HomeDisplayPreferences.recentWindowHours)
    }

    @Test
    fun preferences_writeTheMigratedRecentWindowBack() {
        val oldOption = InMemoryPreferences()
        oldOption.edit().putInt("recent_window_hours", 8).apply()
        HomeDisplayPreferences.initialize(oldOption)
        assertEquals(24, oldOption.getInt("recent_window_hours", -1))

        val keptOption = InMemoryPreferences()
        keptOption.edit().putInt("recent_window_hours", 12).apply()
        HomeDisplayPreferences.initialize(keptOption)
        assertEquals(12, keptOption.getInt("recent_window_hours", -1))

        // Nothing saved: nothing written.
        val empty = InMemoryPreferences()
        HomeDisplayPreferences.initialize(empty)
        assertFalse(empty.contains("recent_window_hours"))
    }

    @Test
    fun preferences_homeStyleDefaultsToTheTimeLadderAndPersistsRecents() {
        val store = InMemoryPreferences()
        HomeDisplayPreferences.initialize(store)
        assertEquals(HomeStyle.TimeLadder, HomeDisplayPreferences.homeStyle)

        HomeDisplayPreferences.updateHomeStyle(HomeStyle.Recents)
        HomeDisplayPreferences.initialize(InMemoryPreferences())
        HomeDisplayPreferences.initialize(store)
        assertEquals(HomeStyle.Recents, HomeDisplayPreferences.homeStyle)

        HomeDisplayPreferences.clear()
        assertEquals(HomeStyle.TimeLadder, HomeDisplayPreferences.homeStyle)
    }
}
