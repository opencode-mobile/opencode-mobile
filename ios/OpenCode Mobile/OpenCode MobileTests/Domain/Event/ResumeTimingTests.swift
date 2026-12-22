import Foundation
import Testing
@testable import OpenCode_Mobile

struct ResumeTimingTests {
    @Test func logsOneLinePerWindowWithMarksAndCounts() {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        timing.begin(.resumeStopped, nowMs: 1_000)
        timing.markCachePainted(nowMs: 1_040)
        timing.markRestStarted(nowMs: 1_045)
        timing.markListsFresh(fresh: 1, total: 2, nowMs: 1_310)
        timing.markListsFresh(fresh: 2, total: 2, nowMs: 1_620)
        timing.markStatusesFresh(nowMs: 1_330)
        timing.markTranscriptFrame(source: .cache, nowMs: 1_350)
        timing.markLeases(live: 3, total: 3, nowMs: 3_900)
        timing.countConfirmRead()
        timing.countRequest(path: "/api/session")
        timing.countRequest(path: "/api/session/active")
        timing.countRequest(path: "/api/session/ses_1/message")
        timing.finishIfSettled(false, nowMs: 3_950)
        #expect(lines.value.isEmpty)
        timing.finishIfSettled(true, nowMs: 4_000)
        timing.finishIfSettled(true, nowMs: 4_100)
        #expect(lines.value == [
            "sync[resume-stopped]: cache +40ms, rest start +45ms, first list +310ms, lists 2/2 +620ms, "
                + "statuses +330ms, transcript frame cache +350ms, leases 3/3 +2900ms, confirm reads 1, "
                + "requests 3 (list=1 active=1 message=1), list refetch 0 skipped 0 max wait 0ms, done +3000ms",
        ])
    }

    @Test func aNewWindowLogsTheOpenOneAndAStuckWindowLogsAfterItsCap() {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        timing.begin(.coldStart, nowMs: 0)
        timing.begin(.resumeGrace, nowMs: 500)
        #expect(lines.value.count == 1)
        #expect(lines.value[0].hasPrefix("sync[cold-start]:"))
        timing.beginIfIdle(.reconnect, nowMs: 600)
        timing.finishIfSettled(false, nowMs: 500 + ResumeTiming.maxWindowMs)
        #expect(lines.value.count == 2)
        #expect(lines.value[1].hasPrefix("sync[resume-grace]:"))
    }

    /// #1263 E2E: a settled session-open window waits for its first painted frame, so the line
    /// carries `transcript frame`.
    @Test func aWindowWaitingForItsFirstFrameClosesWhenItIsPainted() {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        timing.begin(.sessionOpen, nowMs: 0)
        timing.markTranscriptTailFresh(nowMs: 65)
        #expect(!timing.finishOnceFramePainted(nowMs: 65))
        #expect(lines.value.isEmpty)
        timing.markTranscriptFrame(source: .rest, nowMs: 90)
        #expect(lines.value.count == 1)
        #expect(lines.value[0].contains("transcript frame rest +90ms"))
        #expect(lines.value[0].contains("done +90ms"))

        timing.begin(.sessionOpen, nowMs: 1_000)
        timing.markTranscriptFrame(source: .cache, nowMs: 1_010)
        #expect(timing.finishOnceFramePainted(nowMs: 1_050))
        #expect(lines.value.last?.contains("transcript frame cache +10ms") == true)
    }

    @Test func routeClassesNameNoPathDetails() {
        #expect(ResumeTiming.routeClass(path: "/api/location") == .location)
        #expect(ResumeTiming.routeClass(path: "/session") == .list)
        #expect(ResumeTiming.routeClass(path: "/session/status") == .status)
        #expect(ResumeTiming.routeClass(path: "/api/session/active") == .active)
        #expect(ResumeTiming.routeClass(path: "/session/ses_1/message") == .message)
        #expect(ResumeTiming.routeClass(path: "/api/session/ses_1/inbox") == .inbox)
        #expect(ResumeTiming.routeClass(path: "/global/health") == .other)
    }
}

struct MessageFrameIdentityTests {
    @Test func tailIdentityMatchesOnIdTimestampAndPartCount() {
        let left = [
            Message(id: "m1", role: .user, text: "A", parts: [.text(TextPart(text: "A", isStreaming: false))], model: nil, mode: nil, sentAtEpochMs: 1, completedAtEpochMs: 2),
        ]
        let right = [
            Message(id: "m1", role: .user, text: "Different", parts: [.text(TextPart(text: "Different", isStreaming: false))], model: nil, mode: nil, sentAtEpochMs: 1, completedAtEpochMs: 2),
        ]
        #expect(MessageTailIdentity.of(left) == MessageTailIdentity.of(right))
        let extraPart = [
            Message(
                id: "m1",
                role: .user,
                text: "A",
                parts: [
                    .text(TextPart(text: "A", isStreaming: false)),
                    .text(TextPart(text: "B", isStreaming: false)),
                ],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1,
                completedAtEpochMs: 2
            ),
        ]
        #expect(MessageTailIdentity.of(left) != MessageTailIdentity.of(extraPart))
    }

    @Test func frameIdentityChangesWithEngineRevision() {
        let messages = [
            Message(id: "m1", role: .user, text: "A", model: nil, mode: nil, sentAtEpochMs: 1),
        ]
        let first = MessageFrameIdentity.of(messages: messages, engineRevision: 1)
        let second = MessageFrameIdentity.of(messages: messages, engineRevision: 2)
        #expect(first != second)
        #expect(first == MessageFrameIdentity.of(messages: messages, engineRevision: 1))
        #expect(first.sameVisibleFrame(as: second))
    }

    @Test func assistantWithRunningToolPart_isNotSettled() {
        let message = Message(
            id: "a1",
            role: .assistant,
            text: "",
            parts: [.tool(ToolPart(toolName: "bash", status: .running))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 1000,
            completedAtEpochMs: 2000
        )
        #expect(!message.isSettled)
    }

    @Test func userMessageWithNilTimes_isSettled() {
        let message = Message(
            id: "m1",
            role: .user,
            text: "Hello",
            parts: [.text(TextPart(text: "Hello", isStreaming: false))],
            model: nil,
            mode: nil,
            sentAtEpochMs: nil
        )
        #expect(message.isSettled)
    }

    @Test func completedAssistantWithFinishedParts_isSettled() {
        let message = Message(
            id: "a1",
            role: .assistant,
            text: "done",
            parts: [.text(TextPart(text: "done", isStreaming: false))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 1000,
            completedAtEpochMs: 2000
        )
        #expect(message.isSettled)
    }
}
