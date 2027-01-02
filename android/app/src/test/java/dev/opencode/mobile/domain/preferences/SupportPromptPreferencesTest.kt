package dev.opencode.mobile.domain.preferences

import dev.opencode.mobile.domain.home.SupportPromptPolicy.DELAY_MS
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportPromptPreferencesTest {
    private val prefs = InMemoryPreferences()
    private val day1 = 1_785_967_200_000L

    @After
    fun tearDown() {
        SupportPromptPreferences.initialize(InMemoryPreferences(), "1.0")
        SupportPromptPreferences.clear()
    }

    /** A new process reading [prefs], as a cold start does. */
    private fun launch(
        version: String,
        existingInstall: Boolean = true,
        at: Long = day1,
    ) {
        SupportPromptPreferences.initialize(prefs, version)
        SupportPromptPreferences.resolve(existingInstall, at)
    }

    private fun shows(
        at: Long,
        listLoaded: Boolean = true,
    ) = SupportPromptPreferences.shouldShow(listLoaded, at)

    @Test
    fun update_isOfferedOnceADayHasPassed() {
        launch("1.7.0")
        assertFalse(shows(day1))
        assertFalse(shows(day1 + DELAY_MS - 1))
        assertFalse(shows(day1 + DELAY_MS, listLoaded = false))
        assertTrue(shows(day1 + DELAY_MS))
    }

    @Test
    fun waitsForTheNextLaunch_howeverLate() {
        launch("1.7.0")
        launch("1.7.0", at = day1 + 9 * DELAY_MS)
        assertTrue(shows(day1 + 9 * DELAY_MS))
    }

    @Test
    fun freshInstall_isOfferedOnlyAfterItsFirstUpdate() {
        launch("1.7.0", existingInstall = false)
        launch("1.7.0", at = day1 + 5 * DELAY_MS)
        assertFalse(shows(day1 + 9 * DELAY_MS))

        val updated = day1 + 10 * DELAY_MS
        launch("1.8.0", at = updated)
        assertFalse(shows(updated))
        assertTrue(shows(updated + DELAY_MS))
    }

    @Test
    fun onceDone_laterUpdatesNeverOfferItAgain() {
        launch("1.7.0")
        SupportPromptPreferences.finish()
        launch("1.8.0", at = day1 + 30 * DELAY_MS)
        assertFalse(shows(day1 + 60 * DELAY_MS))
    }

    @Test
    fun anotherUpdateDoesNotRestartTheWait() {
        launch("1.7.0")
        launch("1.7.1", at = day1 + DELAY_MS / 2)
        assertTrue(shows(day1 + DELAY_MS))
    }

    @Test
    fun anotherOneTimeSheet_keepsItAwayForADay() {
        launch("1.7.0")
        val later = day1 + 3 * DELAY_MS
        launch("1.8.0", at = later)
        SupportPromptPreferences.noteOtherSheet(later)
        assertFalse(shows(later))
        SupportPromptPreferences.noteOtherSheet(later + DELAY_MS)
        assertTrue(shows(later + DELAY_MS))
    }

    @Test
    fun aClockSetBack_doesNotStretchTheWait() {
        launch("1.7.0", at = day1 + 100 * DELAY_MS)
        launch("1.7.0", at = day1)
        assertTrue(shows(day1 + DELAY_MS))
    }

    @Test
    fun clearAllData_startsOverAsAFreshInstall() {
        launch("1.7.0")
        SupportPromptPreferences.finish()
        SupportPromptPreferences.clear()
        SupportPromptPreferences.resolve(existingInstall = false, nowMs = day1)
        assertEquals("1.7.0", SupportPromptPreferences.record.lastVersion)
        assertFalse(SupportPromptPreferences.record.done)
        assertFalse(shows(day1 + DELAY_MS))
    }
}
