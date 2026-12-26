package dev.opencode.mobile.ui.sessionchat

import dev.opencode.mobile.domain.message.MessagePart
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.domain.message.TimelineNotice

/**
 * How often one failure ended a run in a row, and when the first and the last of them
 * happened. The caption shows it as a second line ("5 times · 15:30 – 15:40").
 */
data class SessionChatFailureRepeat(
    val count: Int,
    val firstAtEpochMs: Long?,
    val lastAtEpochMs: Long?,
)

/**
 * Shows a failure that repeats once (#1389). A session that cannot run (its model is out of
 * usage, say) fails again each time a finished background command wakes it, with nothing new to
 * say. Runs that fail the same way one after another become the first one's row with a
 * [SessionChatFailureRepeat]; a different failure, a reply or a user message starts over.
 * "Instructions updated" notices between failed runs are dropped: they describe a run that
 * produced nothing.
 */
internal object SessionChatFailureRuns {
    fun fold(bodies: List<DisplayMessageBody>): List<DisplayMessageBody> {
        if (bodies.none(::isFailureOnly)) return bodies
        val folded = ArrayList<DisplayMessageBody>(bodies.size)
        var index = 0
        while (index < bodies.size) {
            val first = bodies[index]
            val key = key(first)
            if (key == null) {
                folded += first
                index += 1
                continue
            }
            var count = 1
            var latest = first
            // Notices seen since the last failed run; they stay only if no failed run follows them.
            val notices = ArrayList<DisplayMessageBody>()
            var next = index + 1
            while (next < bodies.size) {
                val body = bodies[next]
                when {
                    isInstructionsNotice(body) -> notices += body
                    isFailureOnly(body) && key(body) == key -> {
                        count += 1
                        latest = body
                        notices.clear()
                    }
                    else -> break
                }
                next += 1
            }
            folded += if (count == 1) first else repeated(first, latest, count)
            if (next >= bodies.size || !isFailureOnly(bodies[next])) folded += notices
            index = next
        }
        return folded
    }

    /** When [body]'s failure happened. */
    fun failedAt(body: DisplayMessageBody): Long? =
        body.failedAtEpochMs ?: body.message.completedAtEpochMs ?: body.message.sentAtEpochMs

    /** The first run's row, counting every run and carrying what the newest one reported. */
    private fun repeated(
        first: DisplayMessageBody,
        latest: DisplayMessageBody,
        count: Int,
    ): DisplayMessageBody {
        val newest = failureLine(latest)
        return first.copy(
            blocks =
                first.blocks.map { block ->
                    if (block !is SessionChatTimelineBlock.FailureLine) return@map block
                    block.copy(
                        providerBody = newest?.providerBody ?: block.providerBody,
                        retryAtEpochMs = newest?.retryAtEpochMs,
                        repeat =
                            SessionChatFailureRepeat(
                                count = count,
                                firstAtEpochMs = failedAt(first),
                                lastAtEpochMs = failedAt(latest),
                            ),
                    )
                },
        )
    }

    /** What makes two failures the same: the server's type and what the caption says. */
    private fun key(body: DisplayMessageBody): Pair<String?, String>? {
        val failure = body.message.failure ?: return null
        if (failureLine(body) == null) return null
        return failure.type?.trim()?.lowercase() to failure.line()
    }

    private fun failureLine(body: DisplayMessageBody): SessionChatTimelineBlock.FailureLine? =
        body.blocks.lastOrNull() as? SessionChatTimelineBlock.FailureLine

    /** A run that produced nothing but its failure. */
    private fun isFailureOnly(body: DisplayMessageBody): Boolean =
        body.message.role == MessageRole.Assistant &&
            body.message.failure != null &&
            body.blocks.count { it.paintsInTimeline } == 1 &&
            failureLine(body) != null

    private fun isInstructionsNotice(body: DisplayMessageBody): Boolean =
        body.message.role == MessageRole.Notice &&
            body.message.parts.isNotEmpty() &&
            body.message.parts.all { it is MessagePart.Notice && it.notice is TimelineNotice.InstructionsUpdated }
}
