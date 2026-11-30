package dev.opencode.mobile.domain.feedback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackIssuePollerTest {
    private val sleeps = mutableListOf<Long>()
    private val asked = mutableListOf<String>()

    @Test
    fun postedOnTheThirdCallStopsPolling() =
        runTest {
            val posted = FeedbackIssueStatus.Posted(1142, "https://github.com/opencode-mobile/opencode-mobile/issues/1142")
            val poller = poller(FeedbackIssueStatus.Pending, FeedbackIssueStatus.Pending, posted)

            assertEquals(posted, poller.await("report-1"))
            assertEquals(3, asked.size)
            assertEquals(listOf(1_500L, 1_500L, 1_500L), sleeps)
            assertTrue(asked.all { it == "report-1" })
        }

    @Test
    fun stillPendingAfterTenCallsIsPending() =
        runTest {
            val poller = poller(*Array(20) { FeedbackIssueStatus.Pending })

            assertEquals(FeedbackIssueStatus.Pending, poller.await("report-1"))
            assertEquals(10, asked.size)
            assertEquals(15_000L, sleeps.sum())
        }

    @Test
    fun unavailableStopsAtOnce() =
        runTest {
            val poller = poller(FeedbackIssueStatus.Unavailable, FeedbackIssueStatus.Pending)

            assertEquals(FeedbackIssueStatus.Unavailable, poller.await("report-1"))
            assertEquals(1, asked.size)
        }

    @Test
    fun cancellationStopsPolling() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val poller =
                FeedbackIssuePoller(
                    submitter = submitter { FeedbackIssueStatus.Pending },
                    sleep = { ms ->
                        sleeps += ms
                        if (sleeps.size == 2) gate.await()
                    },
                )
            var cancelled = false
            val job =
                launch {
                    try {
                        poller.await("report-1")
                    } catch (error: CancellationException) {
                        cancelled = true
                        throw error
                    }
                }
            runCurrent()
            job.cancel()
            runCurrent()

            assertTrue(cancelled)
            assertEquals(1, asked.size)
            assertEquals(2, sleeps.size)
        }

    private fun poller(vararg statuses: FeedbackIssueStatus): FeedbackIssuePoller {
        val queue = ArrayDeque(statuses.toList())
        return FeedbackIssuePoller(
            submitter = submitter { queue.removeFirst() },
            sleep = { sleeps += it },
        )
    }

    private fun submitter(next: () -> FeedbackIssueStatus) =
        object : FeedbackSubmitter {
            override suspend fun submit(report: FeedbackReport): FeedbackSubmitResult = error("not used")

            override suspend fun issueStatus(reportId: String): FeedbackIssueStatus {
                asked += reportId
                return next()
            }
        }
}
