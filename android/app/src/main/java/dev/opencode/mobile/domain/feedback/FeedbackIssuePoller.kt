package dev.opencode.mobile.domain.feedback

import kotlinx.coroutines.delay

/**
 * Waits for a sent report to become a GitHub issue (#1151): asks [FeedbackSubmitter.issueStatus]
 * every [intervalMs], at most [maxAttempts] times. Stops at the first [FeedbackIssueStatus.Posted]
 * or [FeedbackIssueStatus.Unavailable]; still pending after the last call returns
 * [FeedbackIssueStatus.Pending]. Cancelling the caller stops it between or during calls.
 */
class FeedbackIssuePoller(
    private val submitter: FeedbackSubmitter,
    private val intervalMs: Long = DEFAULT_INTERVAL_MS,
    private val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    suspend fun await(reportId: String): FeedbackIssueStatus {
        repeat(maxAttempts) {
            sleep(intervalMs)
            when (val status = submitter.issueStatus(reportId)) {
                is FeedbackIssueStatus.Posted, FeedbackIssueStatus.Unavailable -> return status
                FeedbackIssueStatus.Pending -> Unit
            }
        }
        return FeedbackIssueStatus.Pending
    }

    companion object {
        const val DEFAULT_INTERVAL_MS = 1_500L
        const val DEFAULT_MAX_ATTEMPTS = 10
    }
}
