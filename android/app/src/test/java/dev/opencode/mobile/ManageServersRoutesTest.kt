package dev.opencode.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

/** Home's "Manage in Settings" lands on Servers (#1250). */
class ManageServersRoutesTest {
    @Test
    fun compact_stacksServersOnSettings() {
        assertEquals(listOf(SettingsHome, ServersHome), manageServersRoutes(useSplitLayout = false))
    }

    @Test
    fun split_opensSettings_whoseDefaultDetailIsServers() {
        assertEquals(listOf(SettingsHome), manageServersRoutes(useSplitLayout = true))
    }
}
