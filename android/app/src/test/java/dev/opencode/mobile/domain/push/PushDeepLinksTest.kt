package dev.opencode.mobile.domain.push

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushDeepLinksTest {
    @Test
    fun onlyAFreshLaunchOpensItsNotification() {
        val launchedFromHistory = 0x00100000
        val newTask = 0x10000000
        assertTrue(PushDeepLinks.isFreshLaunch(intentFlags = 0, restored = false))
        assertTrue(PushDeepLinks.isFreshLaunch(intentFlags = newTask, restored = false))
        // Reopened from recents: the system hands back the intent of the first start.
        assertFalse(PushDeepLinks.isFreshLaunch(intentFlags = newTask or launchedFromHistory, restored = false))
        assertFalse(PushDeepLinks.isFreshLaunch(intentFlags = 0, restored = true))
    }
}
