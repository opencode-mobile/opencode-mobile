package dev.opencode.mobile.domain.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushLedgerTest {
    private val key = PushLedger.key("3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a", "per_1")
    private val now = 1_000_000L

    @Test
    fun aNewMessageIsShown() {
        val (_, show) = PushLedger().message(key, time = 10, now = now)
        assertTrue(show)
    }

    @Test
    fun aMessageReplacesAnEarlierOneButNotALaterOne() {
        val (afterFirst, _) = PushLedger().message(key, time = 10, now = now)
        assertTrue(afterFirst.message(key, time = 20, now = now).second)
        assertFalse(afterFirst.message(key, time = 5, now = now).second)
    }

    @Test
    fun aMessageDeliveredTwiceIsShownOnce() {
        val (afterFirst, _) = PushLedger().message(key, time = 10, now = now)
        val (afterSecond, show) = afterFirst.message(key, time = 10, now = now + 1)
        assertFalse(show)
        assertEquals(10L, afterSecond.shownTime(key))
    }

    @Test
    fun aRepeatedDeliveryDoesNotBringBackAnAnsweredOrReconciledNotification() {
        val (shown, _) = PushLedger().message(key, time = 10, now = now)
        val dismissed = shown.dismissed(key)
        assertEquals(null, dismissed.shownTime(key))
        assertFalse(dismissed.message(key, time = 10, now = now + 1).second)
        assertFalse(dismissed.message(key, time = 9, now = now + 1).second)
    }

    @Test
    fun aNewerMessageIsShownAfterTheEarlierOneWasDismissed() {
        val (shown, _) = PushLedger().message(key, time = 10, now = now)
        val (after, show) = shown.dismissed(key).message(key, time = 11, now = now + 1)
        assertTrue(show)
        assertEquals(11L, after.shownTime(key))
    }

    @Test
    fun anEntryStoredBeforeSeenTimesStillBlocksItsRepeat() {
        val stored = PushLedger(mapOf(key to PushLedger.Entry(shownTime = 10, touchedAt = now)))
        assertFalse(stored.message(key, time = 10, now = now + 1).second)
        assertFalse(stored.dismissed(key).message(key, time = 10, now = now + 1).second)
        assertTrue(stored.message(key, time = 11, now = now + 1).second)
    }

    @Test
    fun aClearAfterADismissalStillBlocksOnlyWhatIsNotLater() {
        val (shown, _) = PushLedger().message(key, time = 20, now = now)
        val (cleared, _) = shown.dismissed(key).clear(key, time = 10, now = now)
        assertFalse(cleared.message(key, time = 15, now = now).second)
        assertTrue(cleared.message(key, time = 21, now = now).second)
    }

    @Test
    fun aClearRemovesANotificationThatIsNotLater() {
        val (shown, _) = PushLedger().message(key, time = 10, now = now)
        val (afterClear, remove) = shown.clear(key, time = 10, now = now)
        assertTrue(remove)
        assertEquals(null, afterClear.shownTime(key))
        assertTrue(shown.clear(key, time = 15, now = now).second)
    }

    @Test
    fun aClearKeepsALaterNotification() {
        val (shown, _) = PushLedger().message(key, time = 20, now = now)
        val (afterClear, remove) = shown.clear(key, time = 10, now = now)
        assertFalse(remove)
        assertEquals(20L, afterClear.shownTime(key))
    }

    @Test
    fun aRememberedClearBlocksALateMessageThatIsNotLater() {
        val (cleared, _) = PushLedger().clear(key, time = 10, now = now)
        assertFalse(cleared.message(key, time = 10, now = now + 1).second)
        assertFalse(cleared.message(key, time = 9, now = now + 1).second)
        assertTrue(cleared.message(key, time = 11, now = now + 1).second)
    }

    @Test
    fun clearsKeepTheirLatestTime() {
        val (first, _) = PushLedger().clear(key, time = 30, now = now)
        val (second, _) = first.clear(key, time = 10, now = now)
        assertEquals(30L, second.clearTime(key))
    }

    @Test
    fun clearsAreRememberedForAtLeastAnHour() {
        val (cleared, _) = PushLedger().clear(key, time = 10, now = now)
        val hourLater = now + 60 * 60 * 1000L
        assertFalse(cleared.message(key, time = 10, now = hourLater).second)
    }

    @Test
    fun oldEntriesAreForgottenAfterTheKeepWindow() {
        val (cleared, _) = PushLedger().clear(key, time = 10, now = now)
        val (after, show) = cleared.message(key, time = 10, now = now + PushLedger.RETENTION_MS + 1)
        assertTrue(show)
        assertEquals(null, after.clearTime(key))
    }

    @Test
    fun keysOfDifferentServersStayApart() {
        val other = PushLedger.key("a0b1c2d3-e4f5-4a6b-8c7d-9e0f1a2b3c4d", "per_1")
        val (cleared, _) = PushLedger().clear(key, time = 10, now = now)
        assertTrue(cleared.message(other, time = 5, now = now).second)
    }

    @Test
    fun forgetRefDropsOnlyThatServersEntries() {
        val ref = "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a"
        val other = PushLedger.key("a0b1c2d3-e4f5-4a6b-8c7d-9e0f1a2b3c4d", "per_1")
        val ledger =
            PushLedger()
                .message(key, 1, now)
                .first
                .message(other, 1, now)
                .first
        val forgotten = ledger.forgetRef(ref)
        assertEquals(null, forgotten.shownTime(key))
        assertEquals(1L, forgotten.shownTime(other))
    }
}
