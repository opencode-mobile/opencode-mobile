package dev.opencode.mobile.ui.sessionchat

import dev.opencode.mobile.domain.message.DisplayMessage
import dev.opencode.mobile.domain.message.Message
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.markdown.stableMarkdownSourceHash

/**
 * Content-addressed revision of plain text for decoration / layout gates.
 * Lives with the internal projector seam (UI package) because [DisplayMessageBody]
 * reuses [SessionChatTimelineBlock] and must not create a domain→UI cycle.
 */
data class ContentRevision(
    val textHash: Int,
    val textLength: Int,
) {
    companion object {
        fun of(plain: String): ContentRevision =
            ContentRevision(
                textHash = stableMarkdownSourceHash(plain),
                textLength = plain.length,
            )

        /**
         * A row's revision. A cut user message (#1043) is not hashed whole: it does not change once
         * sent, so its shown parts and its whole length stand for it.
         */
        fun of(
            text: String,
            blocks: List<SessionChatTimelineBlock>,
        ): ContentRevision {
            val shown =
                blocks.mapNotNull { block ->
                    (block as? SessionChatTimelineBlock.Text)?.takeIf { it.limit != null }?.text
                }
            if (shown.isEmpty()) return of(text)
            return ContentRevision(
                textHash = stableMarkdownSourceHash(shown.joinToString("\u0000")),
                textLength = text.length,
            )
        }
    }
}

/**
 * Internal display handoff for the timeline projector.
 * Public observation remains [dev.opencode.mobile.domain.message.DisplayMessageListUpdate].
 */
data class DisplayFrame(
    val sessionKey: String,
    val frameRevision: Long,
    val sourceRevision: Long,
    val messages: List<DisplayMessageBody>,
)

data class DisplayMessageBody(
    val message: Message,
    val blocks: List<SessionChatTimelineBlock>,
    /** Set on a merged turn: when its failing step ended. Other bodies use the message's own times. */
    val failedAtEpochMs: Long? = null,
)

/**
 * Oldest-to-newest by `time.created`, without moving a user the store already
 * placed before an assistant (v2 inbox user rows can be persisted after the reply starts).
 */
internal object TimelineDisplayOrder {
    fun ordered(displayMessages: List<DisplayMessage>): List<DisplayMessage> {
        val inputIndex = displayMessages.mapIndexed { index, display -> display.id to index }.toMap()
        val timeSorted =
            displayMessages
                .withIndex()
                .sortedWith { left, right ->
                    val leftTime = left.value.message.sentAtEpochMs
                    val rightTime = right.value.message.sentAtEpochMs
                    when {
                        leftTime != null && rightTime != null -> {
                            val byTime = leftTime.compareTo(rightTime)
                            if (byTime != 0) {
                                byTime
                            } else {
                                val byId =
                                    left.value.message.id
                                        .compareTo(right.value.message.id)
                                if (byId != 0) byId else left.index.compareTo(right.index)
                            }
                        }
                        leftTime != null -> -1
                        rightTime != null -> 1
                        else -> {
                            val byIndex = left.index.compareTo(right.index)
                            if (byIndex != 0) {
                                byIndex
                            } else {
                                left.value.message.id
                                    .compareTo(right.value.message.id)
                            }
                        }
                    }
                }.map { it.value }

        // A user moves in front of the first earlier assistant the store placed after it. That
        // assistant always has a higher input position than every assistant before it, so only
        // those "leaders" are searched. This runs on every frame: one pass, not one per assistant.
        val inputs = IntArray(timeSorted.size) { inputIndex[timeSorted[it].id] ?: Int.MAX_VALUE }
        val leaderInputs = ArrayList<Int>()
        val leaderPositions = ArrayList<Int>()
        val displaced = HashMap<Int, MutableList<Int>>()
        val moved = BooleanArray(timeSorted.size)
        for (position in timeSorted.indices) {
            val input = inputs[position]
            when (timeSorted[position].message.role) {
                MessageRole.Assistant -> {
                    if (leaderInputs.isEmpty() || input > leaderInputs.last()) {
                        leaderInputs += input
                        leaderPositions += position
                    }
                }
                MessageRole.User -> {
                    var low = 0
                    var high = leaderInputs.size
                    while (low < high) {
                        val middle = (low + high) / 2
                        if (leaderInputs[middle] > input) high = middle else low = middle + 1
                    }
                    if (low < leaderInputs.size) {
                        displaced.getOrPut(leaderPositions[low]) { mutableListOf() } += position
                        moved[position] = true
                    }
                }
                else -> Unit
            }
        }
        if (displaced.isEmpty()) return timeSorted

        val ordered = ArrayList<DisplayMessage>(timeSorted.size)
        for (position in timeSorted.indices) {
            if (moved[position]) continue
            displaced[position]?.sortedBy { inputs[it] }?.forEach { ordered += timeSorted[it] }
            ordered += timeSorted[position]
        }
        return ordered
    }
}
