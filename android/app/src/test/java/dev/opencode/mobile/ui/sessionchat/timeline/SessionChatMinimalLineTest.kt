package dev.opencode.mobile.ui.sessionchat

import dev.opencode.mobile.domain.message.Message
import dev.opencode.mobile.domain.message.MessagePart
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.domain.message.ToolStatus
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.OpenCodeActivityLineState
import dev.opencode.mobile.ui.text.english
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Minimal timeline (#1403): what a run's muted line says, and that it is the activity card
 * drawn differently. iOS's twin is `SessionChatMinimalLineTests`.
 */
class SessionChatMinimalLineTest {
    // Summary

    @Test
    fun summary_ordersGroupsWhateverTheStepOrder() {
        val card =
            run(
                fetch("f1", "https://example.com/a"),
                tool("s1", "skill", "name" to "feature"),
                grep("g1"),
                read("r1", "/repo/data/orders.json"),
                child("c1"),
                bash("b1"),
                edit("e1", "/repo/InvoiceTotals.kt"),
            )
        assertEquals(
            "Edited 1 file · Ran 1 command · Used 1 agent · Read 1 file" +
                " · Searched 1 time · Fetched 1 page · Used 1 tool",
            summary(card),
        )
    }

    @Test
    fun summary_countsSeveralOfAGroup() {
        val card =
            run(
                edit("e1", "/repo/A.kt"),
                edit("e2", "/repo/B.kt"),
                bash("b1"),
                bash("b2"),
                child("c1"),
                child("c2"),
                read("r1", "/repo/A.kt"),
                read("r2", "/repo/C.kt"),
                read("r3", "/repo/D.kt"),
                grep("g1"),
                grep("g2"),
                fetch("f1", "https://example.com/a"),
                fetch("f2", "https://example.com/b"),
                tool("m1", "lint_files"),
                tool("m2", "lint_files"),
            )
        assertEquals(
            "Edited 2 files · Ran 2 commands · Used 2 agents · Read 3 files · Searched 2 times · Fetched 2 pages · Used 2 tools",
            summary(card),
        )
    }

    @Test
    fun summary_countsFilesNotCalls() {
        val sameFile = run(edit("e1", "/repo/A.kt"), edit("e2", "/repo/A.kt"), read("r1", "/repo/A.kt"), read("r2", "/repo/A.kt"))
        assertEquals("Edited 1 file · Read 1 file", summary(sameFile))
        assertEquals("Read 2 files", summary(run(read("r1", "/repo/a/index.ts"), read("r2", "/repo/b/index.ts"))))
    }

    @Test
    fun summary_unnamedStepsFallBackToTheirCount() {
        assertEquals("Read 1 file", summary(run(tool("r1", "read"))))
        assertEquals("Searched 1 time", summary(run(tool("g1", "grep"))))
        assertEquals("Fetched 1 page", summary(run(tool("f1", "webfetch"))))
        assertEquals("Ran command", summary(run(tool("b1", "bash"))))
    }

    @Test
    fun summary_onlyThoughtsSaysThought() {
        assertEquals("Thought", summary(run(thought("t1"))))
        assertEquals("Thought 2 times", summary(run(thought("t1"), thought("t2"))))
    }

    @Test
    fun summary_namesTheOnlyThingARunDid() {
        assertEquals("Read A.kt", summary(run(thought("t1"), read("r1", "/repo/A.kt"))))
        assertEquals("Edited A.kt", summary(run(edit("e1", "/repo/A.kt"), edit("e2", "/repo/A.kt"))))
        assertEquals("Used Explore", summary(run(thought("t1"), child("c1"), thought("t2"))))
        assertEquals("Searched roundTotal", summary(run(grep("g1"))))
        assertEquals("Fetched example.com", summary(run(fetch("f1", "https://example.com/a"))))
        assertEquals("Skill feature", summary(run(tool("s1", "skill", "name" to "feature"))))
    }

    @Test
    fun summary_countsThoughtsLastWhenTheRunDidSeveralThings() {
        val mixed = run(thought("t1"), bash("b1"), thought("t2"), child("c1"), child("c2"), child("c3"), child("c4"))
        assertEquals("Ran 1 command · Used 4 agents · Thought 2 times", summary(mixed))
        assertEquals("Ran 2 commands · Thought 1 time", summary(run(thought("t1"), bash("b1"), bash("b2"))))
    }

    @Test
    fun failedCount_leavesOutStepsTheUserStopped() {
        val card =
            run(
                bash("b1", status = ToolStatus.Error, error = "exit 1"),
                bash("b2", status = ToolStatus.Error, error = "aborted", interrupted = true),
                read("r1", "/repo/A.kt"),
            )
        val line = SessionChatMinimalLine.of(card)
        assertEquals(OpenCodeActivityLineState.Finished(failedCount = 1), line.run?.state)
        // The failed and the stopped command both still ran.
        assertEquals("Ran 2 commands · Read 1 file", line.run?.text?.english())

        val stopped = run(bash("b1", status = ToolStatus.Error, error = "aborted", interrupted = true))
        assertEquals(OpenCodeActivityLineState.Finished(failedCount = 0), SessionChatMinimalLine.of(stopped).run?.state)
    }

    // One step

    @Test
    fun oneStepRun_isALineNotAToolCard() {
        for (part in listOf(bash("b1"), thought("t1"), read("r1", "/repo/A.kt"), child("c1"))) {
            val card = run(part)
            assertSame(card, SessionChatTimelineBlocks.settledActivityBlock(card))
        }
        assertEquals("Ran npm test", summary(run(bash("b1"))))
    }

    // Running

    @Test
    fun running_showsTheCurrentStepAndItsStart() {
        val card = run(read("r1", "/repo/A.kt"), bash("b1", status = ToolStatus.Running, startedAt = T0)).copy(isLive = true)
        val line = SessionChatMinimalLine.of(card, footer = SessionChatActivityFooter.desired(card.steps))
        assertEquals("Running npm test", line.run?.text?.english())
        assertEquals(OpenCodeActivityLineState.Running(T0), line.run?.state)
        assertTrue(line.children.isEmpty())
    }

    @Test
    fun running_summaryReplacesTheStepWhenNothingRuns() {
        val card = run(read("r1", "/repo/A.kt"), bash("b1")).copy(isLive = true)
        val idle = SessionChatMinimalLine.of(card, footer = SessionChatActivityFooter.desired(card.steps))
        assertEquals("Ran 1 command · Read 1 file", idle.run?.text?.english())
        assertEquals(OpenCodeActivityLineState.Finished(failedCount = 0), idle.run?.state)
        // The footer hold still names the step that just ended: it no longer runs.
        assertEquals(idle, SessionChatMinimalLine.of(card, footer = SessionChatActivityFooter.settled(card.steps[1])))
    }

    @Test
    fun running_holdKeepsShortStepsReadable() {
        val card = run(read("r1", "/repo/A.kt"), bash("b1", status = ToolStatus.Running, startedAt = T0)).copy(isLive = true)
        // The hold still shows the finished read, so the new command waits for it.
        val held = SessionChatMinimalLine.of(card, footer = SessionChatActivityFooter.settled(card.steps[0]))
        assertEquals("Read A.kt", held.run?.text?.english())
        // With nothing finished there is no summary to show, so the running step shows at once.
        val first = run(bash("b1", status = ToolStatus.Running, startedAt = T0)).copy(isLive = true)
        val idle = SessionChatActivityFooter.Idle(UiText.verbatim("Thinking"))
        assertEquals("Running npm test", SessionChatMinimalLine.of(first, footer = idle).run?.text?.english())
        assertEquals("Running npm test", SessionChatMinimalLine.of(first).run?.text?.english())
    }

    @Test
    fun running_neverSummarisesARunThatFinishedNothing() {
        // A pending tool is named like a running one, whatever the footer holds.
        val pending = run(bash("b1", status = ToolStatus.Pending)).copy(isLive = true)
        val idle = SessionChatActivityFooter.Idle(UiText.verbatim("Thinking"))
        for (footer in listOf(null, idle, SessionChatActivityFooter.desired(pending.steps))) {
            val line = SessionChatMinimalLine.of(pending, footer = footer)
            assertEquals("Running npm test", line.run?.text?.english())
            assertEquals(OpenCodeActivityLineState.Running(null), line.run?.state)
        }

        // A thought still being written is no step yet, so it makes no run.
        val streaming = MessagePart.Reasoning(id = "t1", text = "Plan", isStreaming = true, timeStartEpochMs = 1_000)
        assertEquals(emptyList<SessionChatTimelineBlock>(), blocks(listOf(streaming), SessionChatActivityCardStyle.Minimal))

        // A step in flight that cannot be named gives no line, not an empty summary ("Thought").
        val unnamed =
            SessionChatStep(
                id = "t1",
                kind = SessionChatStepKind.Thought,
                status = SessionChatStepStatus.Running,
                title = UiText.verbatim("Thought"),
            )
        val live =
            SessionChatTimelineBlock.ActivityCard(
                blockID = "ac:t1",
                steps = listOf(unnamed),
                isLive = true,
                style = SessionChatActivityCardStyle.Minimal,
            )
        assertNull(SessionChatMinimalLine.of(live).run)
        assertNull(SessionChatMinimalLine.of(live, footer = SessionChatActivityFooter.desired(live.steps)).run)
    }

    @Test
    fun staleRunningStep_joinsTheSummaryOutsideALiveTurn() {
        val card =
            run(edit("e1", "/repo/A.kt"), bash("b1", status = ToolStatus.Running), child("c1", status = ToolStatus.Running))
        val line = SessionChatMinimalLine.of(card)
        assertEquals("Edited 1 file · Ran 1 command · Used 1 agent", line.run?.text?.english())
        assertTrue(line.children.isEmpty())
    }

    // Child sessions

    @Test
    fun runningChild_hasItsOwnLineUntilItFinishes() {
        val running =
            run(edit("e1", "/repo/A.kt"), child("c1", status = ToolStatus.Running, startedAt = T0)).copy(isLive = true)
        val searching =
            SessionChatTimelineBlocks.toolSteps(
                listOf(message("m", listOf(tool("g", "grep", "pattern" to "roundTotal", status = ToolStatus.Running)))),
            )
        val line = SessionChatMinimalLine.of(running, childActivity = mapOf("ses-child" to SessionChatChildActivity(searching)))
        assertEquals("Edited A.kt", line.run?.text?.english())
        assertEquals(listOf("c1"), line.children.map { it.id })
        assertEquals(listOf("Explore: Searching roundTotal"), line.children.map { it.text.english() })
        assertEquals(T0, line.children.single().startedAtMs)
        // Without an observed action the line names the task.
        assertEquals("Explore: Find callers", SessionChatMinimalLine.of(running).children.single().text.english())

        val joined = SessionChatMinimalLine.of(run(edit("e1", "/repo/A.kt"), child("c1")).copy(isLive = true))
        assertTrue(joined.children.isEmpty())
        assertEquals("Edited 1 file · Used 1 agent", joined.run?.text?.english())
    }

    @Test
    fun onlyRunningChildren_leaveNoLineOfTheirOwnRun() {
        val card = run(child("c1", status = ToolStatus.Running), child("c2", status = ToolStatus.Running)).copy(isLive = true)
        val line = SessionChatMinimalLine.of(card)
        assertNull(line.run)
        assertEquals(listOf("c1", "c2"), line.children.map { it.id })
    }

    // Identity and other styles

    @Test
    fun identity_staysWhileStepsArriveAndTheRunSettles() {
        val first = run(bash("b1", status = ToolStatus.Running))
        val grown = run(bash("b1"), read("r1", "/repo/A.kt", status = ToolStatus.Running))
        val settled = run(bash("b1"), read("r1", "/repo/A.kt"))
        assertEquals(listOf("ac:b1", "ac:b1", "ac:b1"), listOf(first, grown, settled).map { it.blockID })

        fun marked(isTurnActive: Boolean) =
            SessionChatStepRail
                .markLive(
                    listOf(
                        SessionChatMessageItem(
                            id = "a",
                            role = MessageRole.Assistant,
                            text = "",
                            metadataLabel = "",
                            blocks = listOf(first),
                        ),
                    ),
                    isTurnActive = isTurnActive,
                ).single()
                .blocks
                .single() as SessionChatTimelineBlock.ActivityCard
        assertEquals("ac:b1" to SessionChatActivityCardStyle.Minimal, marked(true).let { it.blockID to it.style })
        assertEquals("ac:b1" to SessionChatActivityCardStyle.Minimal, marked(false).let { it.blockID to it.style })
    }

    @Test
    fun mergedToolOnlyMessages_keepTheStyle() {
        val bodies =
            listOf("a1" to listOf(bash("b1")), "a2" to listOf(read("r1", "/repo/A.kt"))).map { (id, parts) ->
                DisplayMessageBody(message = message(id, parts), blocks = blocks(parts, SessionChatActivityCardStyle.Minimal))
            }
        val merged =
            SessionChatTimelineBlocks.mergeConsecutiveToolOnlyAssistantBodies(
                bodies,
                collapseConsecutiveToolCalls = false,
                activityCard = true,
                activityCardStyle = SessionChatActivityCardStyle.Minimal,
            )
        val card = merged.single().blocks.single() as SessionChatTimelineBlock.ActivityCard
        assertEquals(SessionChatActivityCardStyle.Minimal, card.style)
        assertEquals("ac:b1", card.blockID)
        assertEquals("Ran 1 command · Read 1 file", summary(card))
    }

    /** Minimal is the activity card with another style; every other output stays as it was. */
    @Test
    fun otherStyles_areUnchanged() {
        val parts = listOf(bash("b1"), MessagePart.Text(text = "Done", id = "x1"), read("r1", "/repo/A.kt"))
        val cards = blocks(parts, SessionChatActivityCardStyle.Card)
        val minimal = blocks(parts, SessionChatActivityCardStyle.Minimal)
        assertEquals(cards.map { it.blockID }, minimal.map { it.blockID })
        assertEquals(
            "only the style differs",
            cards,
            minimal.map { if (it is SessionChatTimelineBlock.ActivityCard) it.copy(style = SessionChatActivityCardStyle.Card) else it },
        )
        val run = cards.first() as SessionChatTimelineBlock.ActivityCard
        assertTrue(SessionChatTimelineBlocks.settledActivityBlock(run) is SessionChatTimelineBlock.ToolCard)

        // The style alone changes nothing while the Activity Card pipeline is off.
        for (stepRail in listOf(false, true)) {
            assertEquals(
                SessionChatTimelineBlocks.build(MessageRole.Assistant, parts, stepRail = stepRail),
                SessionChatTimelineBlocks.build(
                    MessageRole.Assistant,
                    parts,
                    stepRail = stepRail,
                    activityCardStyle = SessionChatActivityCardStyle.Minimal,
                ),
            )
        }
    }

    // Helpers

    private fun summary(card: SessionChatTimelineBlock.ActivityCard): String? =
        SessionChatMinimalLine
            .of(card)
            .run
            ?.text
            ?.english()

    private fun blocks(
        parts: List<MessagePart>,
        style: SessionChatActivityCardStyle,
    ): List<SessionChatTimelineBlock> =
        (
            SessionChatTimelineBlocks.build(MessageRole.Assistant, parts, activityCard = true, activityCardStyle = style)
                as SessionChatTimelineBlocksResult.Ok
        ).blocks

    /** The one run [parts] build in Minimal. */
    private fun run(vararg parts: MessagePart): SessionChatTimelineBlock.ActivityCard =
        blocks(parts.toList(), SessionChatActivityCardStyle.Minimal).single() as SessionChatTimelineBlock.ActivityCard

    private fun message(
        id: String,
        parts: List<MessagePart>,
    ) = Message(id = id, role = MessageRole.Assistant, text = "", parts = parts)

    private fun tool(
        id: String,
        name: String,
        vararg input: Pair<String, String>,
        status: ToolStatus = ToolStatus.Completed,
        startedAt: Long? = null,
        error: String? = null,
        interrupted: Boolean = false,
        metadata: JsonObject? = null,
    ) = MessagePart.Tool(
        toolName = name,
        status = status,
        id = id,
        input = JsonObject(input.associate { (key, value) -> key to JsonPrimitive(value) }),
        metadata = metadata,
        error = error,
        timeStartEpochMs = startedAt,
        isInterrupted = interrupted,
    )

    private fun read(
        id: String,
        path: String,
        status: ToolStatus = ToolStatus.Completed,
    ) = tool(id, "read", "filePath" to path, status = status)

    private fun edit(
        id: String,
        path: String,
    ) = tool(id, "edit", "filePath" to path)

    private fun grep(id: String) = tool(id, "grep", "pattern" to "roundTotal")

    private fun fetch(
        id: String,
        url: String,
    ) = tool(id, "webfetch", "url" to url)

    private fun bash(
        id: String,
        status: ToolStatus = ToolStatus.Completed,
        error: String? = null,
        interrupted: Boolean = false,
        startedAt: Long? = null,
    ) = tool(id, "bash", "command" to "npm test", status = status, startedAt = startedAt, error = error, interrupted = interrupted)

    private fun child(
        id: String,
        status: ToolStatus = ToolStatus.Completed,
        startedAt: Long? = null,
    ) = tool(
        id,
        "task",
        "subagent_type" to "explore",
        "description" to "Find callers",
        status = status,
        startedAt = startedAt,
        metadata = buildJsonObject { put("sessionId", "ses-child") },
    )

    private fun thought(id: String) = MessagePart.Reasoning(id = id, text = "Plan", timeStartEpochMs = 1_000, timeEndEpochMs = 2_000)

    private companion object {
        const val T0 = 1_760_000_000_000L
    }
}
