package dev.opencode.mobile.network

import dev.opencode.mobile.data.remote.narrowRestRebuild
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkActivityTest {
    @Test
    fun rebuildsOnlyWhenNoRestResponseAndNoSseFrameArrivedForFiveSeconds() {
        var now = 100_000L
        val activity = NetworkActivity(nowMs = { now })
        assertTrue("nothing ever arrived", activity.shouldRebuildRestPool())

        activity.markRestResponse()
        now += NetworkActivity.REBUILD_QUIET_WINDOW_MS - 1
        assertFalse(activity.shouldRebuildRestPool())
        now += 1
        assertTrue(activity.shouldRebuildRestPool())

        activity.markSseFrame()
        now += 4_000
        assertFalse(activity.shouldRebuildRestPool())
    }

    @Test
    fun aSlowSseConnectKeepsAHealthyRestPool() {
        var now = 0L
        var rebuilds = 0
        val activity = NetworkActivity(nowMs = { now })
        val onBudgetExceeded = narrowRestRebuild(activity) { rebuilds += 1 }

        activity.markRestResponse()
        onBudgetExceeded()
        assertEquals(0, rebuilds)

        now += 10_000
        onBudgetExceeded()
        assertEquals(1, rebuilds)
    }

    @Test
    fun restClientsAllowSixCallsPerHost() {
        assertEquals(6, KtorClientFactory.MAX_REQUESTS_PER_HOST)
    }
}
