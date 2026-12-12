package dev.opencode.mobile.domain.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncRetryBackoffTest {
    @Test
    fun baseSequenceIsHalfOneTwoFourEightAndCapsAtEight() {
        assertEquals(listOf(500L, 1_000L, 2_000L, 4_000L, 8_000L, 8_000L, 8_000L), (0..6).map(SyncRetryBackoff::baseDelayMs))
        assertEquals(8_000L, SyncRetryBackoff.baseDelayMs(40))
    }

    @Test
    fun jitterIsPlusMinusTwentyPercentFromTheInjectedSource() {
        assertEquals(400L, SyncRetryBackoff.delayMs(0, unitRandom = 0.0))
        assertEquals(500L, SyncRetryBackoff.delayMs(0, unitRandom = 0.5))
        assertEquals(600L, SyncRetryBackoff.delayMs(0, unitRandom = 1.0))
        assertEquals(6_400L, SyncRetryBackoff.delayMs(9, unitRandom = 0.0))
        assertEquals(9_600L, SyncRetryBackoff.delayMs(9, unitRandom = 1.0))
    }
}
