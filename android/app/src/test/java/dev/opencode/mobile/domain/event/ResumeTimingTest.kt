package dev.opencode.mobile.domain.event

import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogBuffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ResumeTimingTest {
    private val buffer = DiagnosticLogBuffer.shared

    @Before
    fun setUp() = ResumeTiming.reset()

    @After
    fun tearDown() = ResumeTiming.reset()

    private fun syncLines(): List<String> =
        buffer
            .snapshot()
            .entries
            .map { it.message }
            .filter { it.startsWith("sync[") }

    @Test
    fun oneLinePerWindow_sameFormatAsIos_noPaths() {
        val before = syncLines().size
        ResumeTiming.begin(SyncWindowKind.ResumeStopped, 1_000L)
        ResumeTiming.markCachePainted(1_040L)
        ResumeTiming.markRestStarted(1_045L)
        ResumeTiming.countRequest(SyncRouteClass.List)
        ResumeTiming.countRequest(SyncRouteClass.List)
        ResumeTiming.countRequest(SyncRouteClass.Active)
        ResumeTiming.countConfirmRead()
        ResumeTiming.markListsFresh(fresh = 1, total = 2, nowMs = 1_310L)
        ResumeTiming.markStatusesFresh(1_330L)
        ResumeTiming.markListsFresh(fresh = 2, total = 2, nowMs = 1_620L)
        ResumeTiming.markLeases(2_900L, live = 3, total = 3)
        ResumeTiming.finishIfSettled(settled = false, nowMs = 2_950L)
        assertEquals("not settled and under the cap: still open", before, syncLines().size)

        ResumeTiming.finishIfSettled(settled = true, nowMs = 3_000L)

        val line = syncLines().last()
        assertEquals(before + 1, syncLines().size)
        assertEquals(
            "sync[resume-stopped]: cache +40ms, rest start +45ms, first list +310ms, lists 2/2 +620ms, " +
                "statuses +330ms, leases 3/3 +1900ms, confirm reads 1, requests 3 (list=2 active=1), " +
                "list refetch 0 skipped 0 max wait 0ms, done +2000ms",
            line,
        )
        assertEquals(
            DiagnosticLogArea.Sse.wireValue,
            buffer
                .snapshot()
                .entries
                .last { it.message == line }
                .area,
        )
    }

    /** #1263 E2E: a settled session-open window waits for its first painted frame (same as iOS). */
    @Test
    fun aWindowWaitingForItsFirstFrameClosesWhenItIsPainted() {
        val before = syncLines().size
        ResumeTiming.begin(SyncWindowKind.SessionOpen, 0L)
        ResumeTiming.markTranscriptTailFresh(65L)
        assertFalse(ResumeTiming.finishOnceFramePainted(65L))
        assertEquals(before, syncLines().size)
        ResumeTiming.markTranscriptFrame(90L, "rest")
        assertEquals(before + 1, syncLines().size)
        assertTrue(syncLines().last().contains("transcript frame rest +90ms"))
        assertTrue(syncLines().last().contains("done +90ms"))

        ResumeTiming.begin(SyncWindowKind.SessionOpen, 1_000L)
        ResumeTiming.markTranscriptFrame(1_010L, "cache")
        assertTrue(ResumeTiming.finishOnceFramePainted(1_050L))
        assertTrue(syncLines().last().contains("transcript frame cache +10ms"))
        assertFalse(ResumeTiming.isOpen())
    }

    @Test
    fun aWindowThatNeverSettles_isLoggedAfterItsCap() {
        val before = syncLines().size
        ResumeTiming.begin(SyncWindowKind.ColdStart, 0L)
        ResumeTiming.finishIfSettled(settled = false, nowMs = ResumeTiming.MAX_WINDOW_MS - 1)
        assertEquals(before, syncLines().size)
        ResumeTiming.finishIfSettled(settled = false, nowMs = ResumeTiming.MAX_WINDOW_MS)
        assertTrue(syncLines().last().startsWith("sync[cold-start]: "))
        assertFalse(ResumeTiming.isOpen())
    }

    @Test
    fun beginIfIdle_neverReplacesAnOpenWindow_beginFlushesIt() {
        val before = syncLines().size
        assertTrue(ResumeTiming.beginIfIdle(SyncWindowKind.ColdStart, 0L))
        val first = ResumeTiming.openWindowId()
        assertFalse(ResumeTiming.beginIfIdle(SyncWindowKind.SessionOpen, 10L))
        assertEquals(first, ResumeTiming.openWindowId())
        assertEquals(before, syncLines().size)

        ResumeTiming.begin(SyncWindowKind.Reconnect, 50L)
        assertTrue(syncLines().last().startsWith("sync[cold-start]: "))
        assertTrue(ResumeTiming.openWindowId() != first)
        ResumeTiming.countListRefetch(eventWaitMs = 1_150L)
        ResumeTiming.countRefetchSkipped()
        ResumeTiming.markBootstrapDone(80L)
        assertEquals(
            "sync[reconnect]: confirm reads 0, requests 0, list refetch 1 skipped 1 max wait 1150ms, done +30ms",
            syncLines().last(),
        )
    }
}
