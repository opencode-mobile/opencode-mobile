import Foundation
import Testing
@testable import OpenCode_Mobile

/// Minimal timeline (#1403): what a run's muted line says, and that it is the activity card
/// drawn differently. Android's twin is `SessionChatMinimalLineTest`.
struct SessionChatMinimalLineTests {
    // MARK: - Summary

    @Test func summary_ordersGroupsWhateverTheStepOrder() throws {
        let card = try run([
            fetch("f1", "https://example.com/a"),
            tool("s1", "skill", ["name": .string("feature")]),
            grep("g1"),
            read("r1", "/repo/data/orders.json"),
            child("c1"),
            bash("b1"),
            edit("e1", "/repo/InvoiceTotals.kt"),
        ])
        #expect(summary(card) == "Edited 1 file · Ran 1 command · Used 1 agent · Read 1 file"
            + " · Searched 1 time · Fetched 1 page · Used 1 tool")
    }

    @Test func summary_countsSeveralOfAGroup() throws {
        let card = try run([
            edit("e1", "/repo/A.kt"), edit("e2", "/repo/B.kt"),
            bash("b1"), bash("b2"),
            child("c1"), child("c2"),
            read("r1", "/repo/A.kt"), read("r2", "/repo/C.kt"), read("r3", "/repo/D.kt"),
            grep("g1"), grep("g2"),
            fetch("f1", "https://example.com/a"), fetch("f2", "https://example.com/b"),
            tool("m1", "lint_files"), tool("m2", "lint_files"),
        ])
        #expect(summary(card) == "Edited 2 files · Ran 2 commands · Used 2 agents · Read 3 files"
            + " · Searched 2 times · Fetched 2 pages · Used 2 tools")
    }

    @Test func summary_countsFilesNotCalls() throws {
        let sameFile = try run([edit("e1", "/repo/A.kt"), edit("e2", "/repo/A.kt"), read("r1", "/repo/A.kt"), read("r2", "/repo/A.kt")])
        #expect(summary(sameFile) == "Edited 1 file · Read 1 file")

        let sameName = try run([read("r1", "/repo/a/index.ts"), read("r2", "/repo/b/index.ts")])
        #expect(summary(sameName) == "Read 2 files")
    }

    @Test func summary_unnamedStepsFallBackToTheirCount() throws {
        #expect(summary(try run([tool("r1", "read")])) == "Read 1 file")
        #expect(summary(try run([tool("g1", "grep")])) == "Searched 1 time")
        #expect(summary(try run([tool("f1", "webfetch")])) == "Fetched 1 page")
        #expect(summary(try run([tool("b1", "bash")])) == "Ran command")
    }

    @Test func summary_onlyThoughtsSaysThought() throws {
        #expect(summary(try run([thought("t1")])) == "Thought")
        #expect(summary(try run([thought("t1"), thought("t2")])) == "Thought 2 times")
    }

    @Test func summary_namesTheOnlyThingARunDid() throws {
        #expect(summary(try run([thought("t1"), read("r1", "/repo/A.kt")])) == "Read A.kt")
        #expect(summary(try run([edit("e1", "/repo/A.kt"), edit("e2", "/repo/A.kt")])) == "Edited A.kt")
        #expect(summary(try run([thought("t1"), child("c1"), thought("t2")])) == "Used Explore")
        #expect(summary(try run([grep("g1")])) == "Searched roundTotal")
        #expect(summary(try run([fetch("f1", "https://example.com/a")])) == "Fetched example.com")
        #expect(summary(try run([tool("s1", "skill", ["name": .string("feature")])])) == "Skill feature")
    }

    @Test func summary_countsThoughtsLastWhenTheRunDidSeveralThings() throws {
        let mixed = try run([thought("t1"), bash("b1"), thought("t2"), child("c1"), child("c2"), child("c3"), child("c4")])
        #expect(summary(mixed) == "Ran 1 command · Used 4 agents · Thought 2 times")
        #expect(summary(try run([thought("t1"), bash("b1"), bash("b2")])) == "Ran 2 commands · Thought 1 time")
    }

    @Test func failedCount_leavesOutStepsTheUserStopped() throws {
        let card = try run([
            bash("b1", status: .error, error: "exit 1"),
            bash("b2", status: .error, error: "aborted", interrupted: true),
            read("r1", "/repo/A.kt"),
        ])
        let line = SessionChatMinimalLine(card: card)
        #expect(line.run?.state == .finished(failedCount: 1))
        // The failed and the stopped command both still ran.
        #expect(english(line.run?.text) == "Ran 2 commands · Read 1 file")

        let stopped = try run([bash("b1", status: .error, error: "aborted", interrupted: true)])
        #expect(SessionChatMinimalLine(card: stopped).run?.state == .finished(failedCount: 0))
    }

    // MARK: - One step

    @Test func oneStepRun_isALineNotAToolCard() throws {
        for part in [bash("b1"), thought("t1"), read("r1", "/repo/A.kt"), child("c1")] {
            let card = try run([part])
            #expect(SessionChatTimelineBlocks.activityCardDisplayBlock(card) == .activityCard(blockID: card.id, card: card))
        }
        #expect(summary(try run([bash("b1")])) == "Ran npm test")
    }

    // MARK: - Running

    @Test func running_showsTheCurrentStepAndItsStart() throws {
        let card = try run([read("r1", "/repo/A.kt"), bash("b1", status: .running, startedAt: t0)]).withLive(true)
        let line = SessionChatMinimalLine(card: card, footer: .desired(card.steps))
        #expect(english(line.run?.text) == "Running npm test")
        #expect(line.run?.state == .running(startedAtMs: t0))
        #expect(line.children.isEmpty)
    }

    @Test func running_summaryReplacesTheStepWhenNothingRuns() throws {
        let card = try run([read("r1", "/repo/A.kt"), bash("b1")]).withLive(true)
        let idle = SessionChatMinimalLine(card: card, footer: .desired(card.steps))
        #expect(english(idle.run?.text) == "Ran 1 command · Read 1 file")
        #expect(idle.run?.state == .finished(failedCount: 0))
        // The footer hold still names the step that just ended: it no longer runs.
        let held = SessionChatMinimalLine(card: card, footer: .settled(card.steps[1]))
        #expect(held == idle)
    }

    @Test func running_holdKeepsShortStepsReadable() throws {
        let card = try run([read("r1", "/repo/A.kt"), bash("b1", status: .running, startedAt: t0)]).withLive(true)
        // The hold still shows the finished read, so the new command waits for it.
        let line = SessionChatMinimalLine(card: card, footer: .settled(card.steps[0]))
        #expect(english(line.run?.text) == "Read A.kt")
        // With nothing finished there is no summary to show, so the running step shows at once.
        let first = try run([bash("b1", status: .running, startedAt: t0)]).withLive(true)
        #expect(english(SessionChatMinimalLine(card: first, footer: .idle(.verbatim("Thinking"))).run?.text) == "Running npm test")
        #expect(english(SessionChatMinimalLine(card: first).run?.text) == "Running npm test")
    }

    @Test func running_neverSummarisesARunThatFinishedNothing() throws {
        // A pending tool is named like a running one, whatever the footer holds.
        let pending = try run([bash("b1", status: .pending)]).withLive(true)
        for footer in [nil, .idle(.verbatim("Thinking")), SessionChatActivityFooter.desired(pending.steps)] {
            let line = SessionChatMinimalLine(card: pending, footer: footer)
            #expect(english(line.run?.text) == "Running npm test")
            #expect(line.run?.state == .running(startedAtMs: nil))
        }

        // A thought still being written is no step yet, so it makes no run.
        let streaming = MessagePart.reasoning(ReasoningPart(id: "t1", text: "Plan", isStreaming: true, timeStartEpochMs: 1_000))
        #expect(blocks([streaming], style: .minimal).isEmpty)

        // A step in flight that cannot be named gives no line, not an empty summary ("Thought").
        let unnamed = SessionChatStep(id: "t1", kind: .thought, status: .running, title: .verbatim("Thought"), family: .thought)
        let live = SessionChatActivityCardBlock(id: "ac:t1", steps: [unnamed], isLive: true, style: .minimal)
        #expect(SessionChatMinimalLine(card: live).run == nil)
        #expect(SessionChatMinimalLine(card: live, footer: .desired(live.steps)).run == nil)
    }

    @Test func staleRunningStep_joinsTheSummaryOutsideALiveTurn() throws {
        let card = try run([edit("e1", "/repo/A.kt"), bash("b1", status: .running), child("c1", status: .running)])
        let line = SessionChatMinimalLine(card: card)
        #expect(english(line.run?.text) == "Edited 1 file · Ran 1 command · Used 1 agent")
        #expect(line.children.isEmpty)
    }

    // MARK: - Child sessions

    @Test func runningChild_hasItsOwnLineUntilItFinishes() throws {
        let running = try run([edit("e1", "/repo/A.kt"), child("c1", status: .running, startedAt: t0)]).withLive(true)
        let line = SessionChatMinimalLine(card: running, childActions: ["ses-child": "Searching roundTotal"])
        #expect(english(line.run?.text) == "Edited A.kt")
        #expect(line.children.map(\.id) == ["c1"])
        #expect(line.children.map { english($0.text) } == ["Explore: Searching roundTotal"])
        #expect(line.children.first?.startedAtMs == t0)
        // Without an observed action the line names the task.
        #expect(english(SessionChatMinimalLine(card: running).children.first?.text) == "Explore: Find callers")

        let finished = try run([edit("e1", "/repo/A.kt"), child("c1")]).withLive(true)
        let joined = SessionChatMinimalLine(card: finished)
        #expect(joined.children.isEmpty)
        #expect(english(joined.run?.text) == "Edited 1 file · Used 1 agent")
    }

    @Test func onlyRunningChildren_leaveNoLineOfTheirOwnRun() throws {
        let card = try run([child("c1", status: .running), child("c2", status: .running)]).withLive(true)
        let line = SessionChatMinimalLine(card: card)
        #expect(line.run == nil)
        #expect(line.children.map(\.id) == ["c1", "c2"])
    }

    // MARK: - Identity and other styles

    @Test func identity_staysWhileStepsArriveAndTheRunSettles() throws {
        let first = try run([bash("b1", status: .running)])
        let grown = try run([bash("b1"), read("r1", "/repo/A.kt", status: .running)])
        let settled = try run([bash("b1"), read("r1", "/repo/A.kt")])
        #expect([first, grown, settled].map(\.id) == ["ac:b1", "ac:b1", "ac:b1"])
        #expect(settled.withLive(true).style == .minimal)
        #expect(settled.withLive(true).withLive(false) == settled)
    }

    @Test func mergedToolOnlyMessages_keepTheStyle() {
        let bodies = [body("a1", [bash("b1")]), body("a2", [read("r1", "/repo/A.kt")])]
        let merged = SessionChatTimelineBlocks.mergeConsecutiveToolOnlyAssistantBodies(
            bodies,
            collapseConsecutiveToolCalls: false,
            activityCard: true,
            activityCardStyle: .minimal
        )
        guard merged.count == 1, case .activityCard(_, let card)? = merged[0].blocks.first else {
            Issue.record("Expected one run")
            return
        }
        #expect(card.style == .minimal)
        #expect(card.id == "ac:b1")
        #expect(summary(card) == "Ran 1 command · Read 1 file")
    }

    /// Minimal is the activity card with another style; every other output stays as it was.
    @Test func otherStyles_areUnchanged() throws {
        let parts = [bash("b1"), .text(TextPart(id: "x1", text: "Done", isStreaming: false)), read("r1", "/repo/A.kt")]
        let card = blocks(parts, style: .card)
        let minimal = blocks(parts, style: .minimal)
        #expect(card.map(\.blockID) == minimal.map(\.blockID))
        #expect(zip(card, minimal).filter { $0 != $1 }.count == 2, "only the two runs differ, by style")
        guard case .activityCard(_, let run)? = card.first else { Issue.record("Expected a card"); return }
        #expect(run.style == .card)
        guard case .toolCard = SessionChatTimelineBlocks.activityCardDisplayBlock(run) else {
            Issue.record("Activity Card still paints one settled step as a tool card")
            return
        }

        // The style alone changes nothing while the Activity Card pipeline is off.
        for stepRail in [false, true] {
            #expect(
                SessionChatTimelineBlocks.build(role: .assistant, parts: parts, stepRail: stepRail, activityCardStyle: .minimal)
                    == SessionChatTimelineBlocks.build(role: .assistant, parts: parts, stepRail: stepRail)
            )
        }
    }

    // MARK: - Helpers

    /// A real epoch in ms, so `ToolStartTime.normalizeEpochMs` keeps it.
    private let t0: Int64 = 1_760_000_000_000

    private func summary(_ card: SessionChatActivityCardBlock) -> String? {
        english(SessionChatMinimalLine(card: card).run?.text)
    }

    private func blocks(_ parts: [MessagePart], style: SessionChatActivityCardStyle) -> [SessionChatTimelineBlock] {
        guard case .ok(let blocks) = SessionChatTimelineBlocks.build(
            role: .assistant, parts: parts, activityCard: true, activityCardStyle: style
        ) else {
            Issue.record("Expected ok")
            return []
        }
        return blocks
    }

    /// The one run `parts` build in Minimal.
    private func run(_ parts: [MessagePart]) throws -> SessionChatActivityCardBlock {
        let cards = blocks(parts, style: .minimal).compactMap { block in
            if case .activityCard(_, let card) = block { card } else { nil }
        }
        #expect(cards.count == 1)
        return try #require(cards.first)
    }

    private func body(_ id: String, _ parts: [MessagePart]) -> DisplayMessageBody {
        DisplayMessageBody(
            message: Message(id: id, role: .assistant, text: "", parts: parts, model: nil, mode: nil, sentAtEpochMs: nil),
            isStreaming: false,
            blocks: blocks(parts, style: .minimal),
            renderedMarkdown: nil
        )
    }

    private func tool(
        _ id: String,
        _ name: String,
        _ input: [String: AnyCodable] = [:],
        status: ToolStatus = .completed,
        startedAt: Int64? = nil
    ) -> MessagePart {
        .tool(ToolPart(id: id, toolName: name, status: status, input: input, timeStartEpochMs: startedAt))
    }

    private func read(_ id: String, _ path: String, status: ToolStatus = .completed) -> MessagePart {
        tool(id, "read", ["filePath": .string(path)], status: status)
    }

    private func edit(_ id: String, _ path: String) -> MessagePart {
        tool(id, "edit", ["filePath": .string(path)])
    }

    private func grep(_ id: String) -> MessagePart {
        tool(id, "grep", ["pattern": .string("roundTotal")])
    }

    private func fetch(_ id: String, _ url: String) -> MessagePart {
        tool(id, "webfetch", ["url": .string(url)])
    }

    private func bash(
        _ id: String,
        status: ToolStatus = .completed,
        error: String? = nil,
        interrupted: Bool = false,
        startedAt: Int64? = nil
    ) -> MessagePart {
        .tool(ToolPart(
            id: id,
            toolName: "bash",
            status: status,
            error: error,
            input: ["command": .string("npm test")],
            timeStartEpochMs: startedAt,
            isInterrupted: interrupted
        ))
    }

    private func child(_ id: String, status: ToolStatus = .completed, startedAt: Int64? = nil) -> MessagePart {
        .tool(ToolPart(
            id: id,
            toolName: "task",
            status: status,
            input: ["subagent_type": .string("explore"), "description": .string("Find callers")],
            metadata: ["sessionId": .string("ses-child")],
            timeStartEpochMs: startedAt
        ))
    }

    private func thought(_ id: String) -> MessagePart {
        .reasoning(ReasoningPart(id: id, text: "Plan", timeStartEpochMs: 1_000, timeEndEpochMs: 2_000))
    }
}
