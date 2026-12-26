package dev.opencode.mobile.ui.sessionchat

import dev.opencode.mobile.domain.message.Message
import dev.opencode.mobile.domain.message.MessagePart
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.domain.message.NoticeModelRef
import dev.opencode.mobile.domain.message.SessionFailure
import dev.opencode.mobile.domain.message.TimelineNotice
import dev.opencode.mobile.ui.text.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A failure that repeats is one row (#1389). */
class SessionChatFailureRunsTest {
    @Test
    fun runsThatFailTheSameWayBecomeTheFirstRunsRow() {
        val rows = merged(failed("a1", LIMIT, at = 1_000), failed("a2", LIMIT, at = 2_000), failed("a3", LIMIT, at = 3_000))

        assertEquals(listOf("a1"), rows.map { it.message.id })
        val line = rows.single().failure()
        assertEquals("a1:failure", line.blockID)
        assertEquals("ChatGPT usage limit reached.", line.text.english())
        assertEquals(SessionChatFailureRepeat(count = 3, firstAtEpochMs = 1_000, lastAtEpochMs = 3_000), line.repeat)
    }

    @Test
    fun aSingleFailureHasNoRepeat() {
        assertNull(merged(failed("a1", LIMIT, at = 1_000)).single().failure().repeat)
    }

    @Test
    fun instructionNoticesBetweenFailedRunsAreDropped() {
        val rows =
            merged(
                failed("a1", LIMIT, at = 1_000),
                instructions("n1"),
                failed("a2", LIMIT, at = 2_000),
                instructions("n2"),
                failed("a3", OVERLOADED, at = 3_000),
            )

        assertEquals(listOf("a1", "a3"), rows.map { it.message.id })
        assertEquals(2, rows.first().repeatCount())
        assertNull(rows.last().failure().repeat)
    }

    @Test
    fun aNoticeAfterTheLastFailedRunStays() {
        val rows = merged(failed("a1", LIMIT, at = 1_000), failed("a2", LIMIT, at = 2_000), instructions("n1"), user("u1"))

        assertEquals(listOf("a1", "n1", "u1"), rows.map { it.message.id })
    }

    @Test
    fun theSameFailureAfterADifferentOneStartsANewRow() {
        val rows = merged(failed("a1", LIMIT, at = 1_000), failed("a2", OVERLOADED, at = 2_000), failed("a3", LIMIT, at = 3_000))

        assertEquals(listOf("a1", "a2", "a3"), rows.map { it.message.id })
        assertEquals(listOf(null, null, null), rows.map { it.failure().repeat })
    }

    @Test
    fun aPromptOrAnotherKindOfNoticeEndsTheRun() {
        val afterPrompt = merged(failed("a1", LIMIT, at = 1_000), user("u1"), failed("a2", LIMIT, at = 2_000))
        val afterModelSwitch = merged(failed("a1", LIMIT, at = 1_000), modelSwitch("n1"), failed("a2", LIMIT, at = 2_000))

        assertEquals(listOf("a1", "u1", "a2"), afterPrompt.map { it.message.id })
        assertEquals(listOf("a1", "n1", "a2"), afterModelSwitch.map { it.message.id })
    }

    @Test
    fun aReplyThatFailedStartsTheRunAndKeepsItsOwnBlocks() {
        val reply =
            DisplayMessageBody(
                message =
                    Message(
                        id = "a1",
                        role = MessageRole.Assistant,
                        text = "Half an answer",
                        failure = LIMIT,
                        completedAtEpochMs = 1_000,
                    ),
                blocks = listOf(SessionChatTimelineBlock.Text(blockID = "a1:text", text = "Half an answer")),
            )
        val rows = merged(reply, failed("a2", LIMIT, at = 2_000))

        assertEquals(listOf("a1:text", "a1:failure"), rows.single().blocks.map { it.blockID })
        assertEquals(2, rows.single().repeatCount())
    }

    @Test
    fun aRunWithOnlyALiveThoughtBesideItsFailureStillFolds() {
        // A live thought paints nothing in the timeline, so the run shows only its failure.
        val thinking =
            DisplayMessageBody(
                message = Message(id = "a2", role = MessageRole.Assistant, text = "", failure = LIMIT, completedAtEpochMs = 2_000),
                blocks = listOf(SessionChatTimelineBlock.Reasoning(blockID = "a2:thought", text = "Checking", isStreaming = true)),
            )
        val rows = merged(failed("a1", LIMIT, at = 1_000), thinking)

        assertEquals(listOf("a1"), rows.map { it.message.id })
        assertEquals(2, rows.single().repeatCount())
    }

    @Test
    fun theRowCarriesWhatTheNewestRunReported() {
        val older = LIMIT.copy(providerBody = "old body")
        val newer = LIMIT.copy(providerBody = "new body", retryAfterMs = 60_000, recordedAtEpochMs = 2_000)
        val line = merged(failed("a1", older, at = 1_000), failed("a2", newer, at = 2_000)).single().failure()

        assertEquals("new body", line.providerBody)
        assertEquals(62_000L, line.retryAtEpochMs)
    }

    private fun merged(vararg bodies: DisplayMessageBody): List<DisplayMessageBody> =
        SessionChatTimelineBlocks.mergeConsecutiveToolOnlyAssistantBodies(bodies.toList(), collapseConsecutiveToolCalls = false)

    private fun DisplayMessageBody.failure(): SessionChatTimelineBlock.FailureLine =
        blocks.filterIsInstance<SessionChatTimelineBlock.FailureLine>().single()

    private fun DisplayMessageBody.repeatCount(): Int? = failure().repeat?.count

    private fun failed(
        id: String,
        failure: SessionFailure,
        at: Long,
    ) = DisplayMessageBody(
        message = Message(id = id, role = MessageRole.Assistant, text = "", failure = failure, completedAtEpochMs = at),
        blocks = emptyList(),
    )

    private fun user(id: String) =
        DisplayMessageBody(
            message = Message(id = id, role = MessageRole.User, text = "continue"),
            blocks = listOf(SessionChatTimelineBlock.Text(blockID = "$id:text", text = "continue")),
        )

    private fun instructions(id: String) = notice(id, TimelineNotice.InstructionsUpdated(listOf("AGENTS.md")))

    private fun modelSwitch(id: String) =
        notice(id, TimelineNotice.ModelChanged(NoticeModelRef(providerId = "acme", modelId = "acme-coder-2"), previous = null))

    private fun notice(
        id: String,
        notice: TimelineNotice,
    ) = DisplayMessageBody(
        message = Message(id = id, role = MessageRole.Notice, text = "", parts = listOf(MessagePart.Notice(id, notice))),
        blocks = listOf(SessionChatTimelineBlock.Notice(blockID = id, notice = notice)),
    )

    private companion object {
        /** A limit reported inside a stream that had already answered 200: no status in the caption. */
        val LIMIT = SessionFailure(type = "provider.chatgpt-limit", message = "ChatGPT usage limit reached.", status = 200)
        val OVERLOADED = SessionFailure(type = "provider.overloaded", message = "The server is overloaded.", status = 503)
    }
}
