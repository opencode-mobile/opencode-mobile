import Foundation
import Testing
@testable import OpenCode_Mobile

/// A failure that repeats is one row (#1389).
@MainActor
struct SessionChatFailureRunsTests {
    /// A limit reported inside a stream that had already answered 200: no status in the caption.
    private let limit = SessionFailure(
        type: "provider.chatgpt-limit", message: "ChatGPT usage limit reached.", status: 200, providerBody: nil
    )
    private let overloaded = SessionFailure(
        type: "provider.overloaded", message: "The server is overloaded.", status: 503, providerBody: nil
    )

    @Test func runsThatFailTheSameWayBecomeTheFirstRunsRow() throws {
        let rows = merged([failed("a1", limit, at: 1_000), failed("a2", limit, at: 2_000), failed("a3", limit, at: 3_000)])

        #expect(rows.map(\.id) == ["a1"])
        let line = try failureLine(#require(rows.first))
        #expect(line.blockID == "a1:failure")
        #expect(line.text == "ChatGPT usage limit reached.")
        #expect(line.info.isUsageLimit)
        #expect(line.info.repeatInfo == SessionChatFailureRepeat(count: 3, firstAtEpochMs: 1_000, lastAtEpochMs: 3_000))
    }

    @Test func aSingleFailureHasNoRepeat() throws {
        let rows = merged([failed("a1", limit, at: 1_000)])

        #expect(try failureLine(#require(rows.first)).info.repeatInfo == nil)
    }

    @Test func instructionNoticesBetweenFailedRunsAreDropped() throws {
        let rows = merged([
            failed("a1", limit, at: 1_000),
            instructions("n1"),
            failed("a2", limit, at: 2_000),
            instructions("n2"),
            failed("a3", overloaded, at: 3_000),
        ])

        #expect(rows.map(\.id) == ["a1", "a3"])
        #expect(try failureLine(#require(rows.first)).info.repeatInfo?.count == 2)
        #expect(try failureLine(#require(rows.last)).info.repeatInfo == nil)
    }

    @Test func aNoticeAfterTheLastFailedRunStays() {
        let rows = merged([failed("a1", limit, at: 1_000), failed("a2", limit, at: 2_000), instructions("n1"), user("u1")])

        #expect(rows.map(\.id) == ["a1", "n1", "u1"])
    }

    @Test func theSameFailureAfterADifferentOneStartsANewRow() throws {
        let rows = merged([failed("a1", limit, at: 1_000), failed("a2", overloaded, at: 2_000), failed("a3", limit, at: 3_000)])

        #expect(rows.map(\.id) == ["a1", "a2", "a3"])
        for row in rows {
            #expect(try failureLine(row).info.repeatInfo == nil)
        }
    }

    @Test func aPromptOrAnotherKindOfNoticeEndsTheRun() {
        let afterPrompt = merged([failed("a1", limit, at: 1_000), user("u1"), failed("a2", limit, at: 2_000)])
        let afterModelSwitch = merged([failed("a1", limit, at: 1_000), modelSwitch("n1"), failed("a2", limit, at: 2_000)])

        #expect(afterPrompt.map(\.id) == ["a1", "u1", "a2"])
        #expect(afterModelSwitch.map(\.id) == ["a1", "n1", "a2"])
    }

    @Test func aReplyThatFailedStartsTheRunAndKeepsItsOwnBlocks() throws {
        let reply = DisplayMessageBody(
            message: Message(
                id: "a1", role: .assistant, text: "Half an answer", model: nil, mode: nil,
                sentAtEpochMs: nil, completedAtEpochMs: 1_000, failure: limit
            ),
            isStreaming: false,
            blocks: [.text(blockID: "a1:text", text: "Half an answer", renderedMarkdown: nil)],
            renderedMarkdown: nil
        )
        let rows = merged([reply, failed("a2", limit, at: 2_000)])

        #expect(rows.first?.blocks.map(\.blockID) == ["a1:text", "a1:failure"])
        #expect(try failureLine(#require(rows.first)).info.repeatInfo?.count == 2)
    }

    @Test func aRunWithOnlyALiveThoughtBesideItsFailureStillFolds() throws {
        // A live thought paints nothing in the timeline, so the run shows only its failure.
        let thinking = DisplayMessageBody(
            message: Message(
                id: "a2", role: .assistant, text: "", model: nil, mode: nil,
                sentAtEpochMs: nil, completedAtEpochMs: 2_000, failure: limit
            ),
            isStreaming: false,
            blocks: [.reasoning(blockID: "a2:thought", text: "Checking", isStreaming: true, durationMs: nil)],
            renderedMarkdown: nil
        )
        let rows = merged([failed("a1", limit, at: 1_000), thinking])

        #expect(rows.map(\.id) == ["a1"])
        #expect(try failureLine(#require(rows.first)).info.repeatInfo?.count == 2)
    }

    @Test func theRowCarriesWhatTheNewestRunReported() throws {
        let olderWithBody = SessionFailure(type: limit.type, message: limit.message, status: 200, providerBody: "old body")
        let newer = SessionFailure(
            type: limit.type, message: limit.message, status: 200, providerBody: "new body",
            retryAfterMs: 60_000, recordedAtEpochMs: 2_000
        )
        let rows = merged([failed("a1", olderWithBody, at: 1_000), failed("a2", newer, at: 2_000)])
        let line = try failureLine(#require(rows.first))

        #expect(line.providerBody == "new body")
        #expect(line.retryAtEpochMs == 62_000)
    }

    @Test func theRepeatLineNamesTheCountAndTheSpan() throws {
        let utc = try #require(TimeZone(identifier: "UTC"))
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = utc
        let locale = Locale(identifier: "en_GB")
        let halfPastThree: Int64 = (15 * 60 + 30) * 60_000
        let spread = SessionChatFailureRepeat(count: 5, firstAtEpochMs: halfPastThree, lastAtEpochMs: halfPastThree + 10 * 60_000)
        let sameMinute = SessionChatFailureRepeat(count: 2, firstAtEpochMs: halfPastThree, lastAtEpochMs: halfPastThree + 20_000)
        let untimed = SessionChatFailureRepeat(count: 3, firstAtEpochMs: nil, lastAtEpochMs: nil)

        #expect(spread.label(calendar: calendar, locale: locale) == "5 times · 15:30 – 15:40")
        #expect(sameMinute.label(calendar: calendar, locale: locale) == "2 times")
        #expect(untimed.label(calendar: calendar, locale: locale) == "3 times")
    }

    // MARK: Fixtures

    private struct Line {
        let blockID: String
        let text: String
        let providerBody: String?
        let retryAtEpochMs: Int64?
        let info: SessionChatFailureInfo
    }

    private func failureLine(_ body: DisplayMessageBody) throws -> Line {
        let lines = body.blocks.compactMap { block -> Line? in
            guard case let .failureLine(id, text, providerBody, _, _, _, _, retryAt, info) = block else { return nil }
            return Line(blockID: id, text: text.resolved, providerBody: providerBody, retryAtEpochMs: retryAt, info: info)
        }
        #expect(lines.count == 1)
        return try #require(lines.first)
    }

    private func merged(_ bodies: [DisplayMessageBody]) -> [DisplayMessageBody] {
        SessionChatTimelineBlocks.mergeConsecutiveToolOnlyAssistantBodies(bodies, collapseConsecutiveToolCalls: false)
    }

    private func failed(_ id: String, _ failure: SessionFailure, at: Int64) -> DisplayMessageBody {
        DisplayMessageBody(
            message: Message(
                id: id, role: .assistant, text: "", model: nil, mode: nil,
                sentAtEpochMs: nil, completedAtEpochMs: at, failure: failure
            ),
            isStreaming: false,
            blocks: [],
            renderedMarkdown: nil
        )
    }

    private func user(_ id: String) -> DisplayMessageBody {
        DisplayMessageBody(
            message: Message(id: id, role: .user, text: "continue", model: nil, mode: nil, sentAtEpochMs: nil),
            isStreaming: false,
            blocks: [.text(blockID: "\(id):text", text: "continue", renderedMarkdown: nil)],
            renderedMarkdown: nil
        )
    }

    private func instructions(_ id: String) -> DisplayMessageBody {
        notice(id, .instructionsUpdated(sources: ["AGENTS.md"]))
    }

    private func modelSwitch(_ id: String) -> DisplayMessageBody {
        notice(id, .modelChanged(model: TimelineNoticeModel(providerID: "acme", modelID: "acme-coder-2", variant: nil), previous: nil))
    }

    private func notice(_ id: String, _ kind: TimelineNoticeKind) -> DisplayMessageBody {
        let notice = TimelineNotice(id: id, kind: kind)
        return DisplayMessageBody(
            message: Message(
                id: id, role: .notice, text: "", parts: [.notice(notice)], model: nil, mode: nil, sentAtEpochMs: nil
            ),
            isStreaming: false,
            blocks: [.notice(blockID: id, notice: notice)],
            renderedMarkdown: nil
        )
    }
}
