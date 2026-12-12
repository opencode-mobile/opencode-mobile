package dev.opencode.mobile.domain.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LeaseCoverageTest {
    @Test
    fun loadStartedBeforeLeaseWentLive_needsExactlyOneConfirm() {
        val coverage = LeaseCoverage<String>()
        val started = coverage.beginLoad()
        coverage.updateLive(listOf("event:/a"))
        coverage.recordSuccess("list-a", started)

        assertFalse(coverage.isConfirmed("list-a", "event:/a"))
        assertTrue(coverage.needsConfirm("list-a", "event:/a"))
        coverage.markConfirmIssued("list-a", "event:/a")
        assertFalse(coverage.needsConfirm("list-a", "event:/a"))
    }

    @Test
    fun loadStartedAfterLeaseWentLive_isConfirmed() {
        val coverage = LeaseCoverage<String>()
        coverage.updateLive(listOf("event:/a"))
        coverage.recordSuccess("list-a", coverage.beginLoad())

        assertTrue(coverage.isConfirmed("list-a", "event:/a"))
        assertFalse(coverage.needsConfirm("list-a", "event:/a"))
    }

    @Test
    fun aDropThenReturn_unconfirmsAndAllowsOneMoreConfirm() {
        val coverage = LeaseCoverage<String>()
        coverage.updateLive(listOf("event:/a"))
        coverage.recordSuccess("list-a", coverage.beginLoad())

        val dropped = coverage.updateLive(emptyList())
        assertEquals(setOf("event:/a"), dropped.dropped)
        assertFalse(coverage.isConfirmed("list-a", "event:/a"))
        assertFalse(coverage.needsConfirm("list-a", "event:/a"))

        val back = coverage.updateLive(listOf("event:/a"))
        assertEquals(setOf("event:/a"), back.wentLive)
        assertTrue(coverage.needsConfirm("list-a", "event:/a"))
    }

    @Test
    fun oneLeaseChangingLeavesOtherKeysAlone() {
        val coverage = LeaseCoverage<String>()
        coverage.updateLive(listOf("event:/a", "event:/b"))
        coverage.recordSuccess("list-a", coverage.beginLoad())
        coverage.recordSuccess("list-b", coverage.beginLoad())

        coverage.updateLive(listOf("event:/b"))
        coverage.updateLive(listOf("event:/a", "event:/b"))

        assertTrue(coverage.isConfirmed("list-b", "event:/b"))
        assertFalse(coverage.needsConfirm("list-b", "event:/b"))
        assertTrue(coverage.needsConfirm("list-a", "event:/a"))
    }

    @Test
    fun aKeyNeverLoadedNeedsNoConfirm() {
        val coverage = LeaseCoverage<String>()
        coverage.updateLive(listOf("api/event"))
        assertFalse(coverage.needsConfirm("list", "api/event"))
        assertFalse(coverage.needsConfirm("list", null))
    }
}
