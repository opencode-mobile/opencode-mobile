import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite struct ServerHealthReportTextTests {
    /// 2026-03-02 09:41:00 UTC.
    private let now: Int64 = 1_772_444_460_000
    private let second: Int64 = 1_000

    private func context(masks: Bool = true, timeZone: TimeZone = TimeZone(identifier: "UTC")!) -> ServerHealthReportText.Context {
        ServerHealthReportText.Context(
            appVersion: "1.6.1",
            address: "studio.example.com:4096",
            protocolLabel: "API v2",
            serverVersion: "2.2.5",
            timeZone: timeZone,
            masksAddress: masks,
            redact: { $0.replacingOccurrences(of: "studio.example.com:4096", with: "[REDACTED-HOST]") }
        )
    }

    @Test func aFailedCheckRunIsOneLine() {
        let entry = ServerHealthActivityEntry(
            kind: .check,
            firstAtMs: now - 120 * second,
            lastAtMs: now - 60 * second,
            count: 3,
            category: .timeout,
            detail: ServerHealthFailureDetail(request: "GET /api/info", error: "NSURLErrorDomain:-1001: The request timed out.")
        )
        #expect(
            ServerHealthReportText.line(entry, context: context())
                == "2026-03-02 09:39:00  check   timeout   GET /api/info  no response  NSURLErrorDomain:-1001: The request timed out."
                + "  x3 (to 2026-03-02 09:40:00)"
        )
    }

    @Test func linesForEveryKind() {
        let stream = ServerHealthActivityEntry(
            kind: .stream, firstAtMs: now, category: .auth,
            detail: ServerHealthFailureDetail(request: "GET /api/event", httpStatus: 401),
            fromState: .live, toState: .authFailed
        )
        #expect(
            ServerHealthReportText.line(stream, context: context())
                == "2026-03-02 09:41:00  stream  auth      GET /api/event  HTTP 401  state live → auth failed"
        )
        let drop = ServerHealthActivityEntry(kind: .stream, firstAtMs: now, fromState: .live, toState: .offline)
        #expect(
            ServerHealthReportText.line(drop, context: context())
                == "2026-03-02 09:41:00  stream  -         live updates dropped  state live → offline"
        )
        let live = ServerHealthActivityEntry(kind: .live, firstAtMs: now, fromState: .reconnecting, toState: .live, recoveryMs: 37_000)
        #expect(
            ServerHealthReportText.line(live, context: context())
                == "2026-03-02 09:41:00  state   -         live again, back in 37 s  state reconnecting → live"
        )
        let restart = ServerHealthActivityEntry(kind: .restart, firstAtMs: now, version: "2.2.5", previousVersion: "2.2.4")
        #expect(
            ServerHealthReportText.line(restart, context: context())
                == "2026-03-02 09:41:00  restart -         opencode 2.2.4 → 2.2.5"
        )
        let old = ServerHealthActivityEntry(kind: .check, firstAtMs: now, category: .network)
        #expect(
            ServerHealthReportText.line(old, context: context())
                == "2026-03-02 09:41:00  check   network   health check  no connection"
        )
    }

    @Test(arguments: [
        ("2.2.5", "2.2.5", "2.2.5"),
        (nil, "2.2.5", "? → 2.2.5"),
        ("2.2.4", nil, "2.2.4 → ?"),
        (nil, nil, "? → ?")
    ] as [(String?, String?, String)])
    func aRestartLineShowsAnArrowOnlyWhenTheVersionMayHaveChanged(previous: String?, version: String?, expected: String) {
        let restart = ServerHealthActivityEntry(kind: .restart, firstAtMs: now, version: version, previousVersion: previous)
        #expect(
            ServerHealthReportText.line(restart, context: context())
                == "2026-03-02 09:41:00  restart -         opencode \(expected)"
        )
    }

    @Test func theAddressIsMaskedInTheServerLineAndInErrorText() {
        let entry = ServerHealthActivityEntry(
            kind: .stream, firstAtMs: now, category: .network,
            detail: ServerHealthFailureDetail(request: "GET /api/event", error: "Failed to connect to studio.example.com:4096")
        )
        let masked = ServerHealthReportText.event(entry, context: context())
        #expect(masked == """
        OpenCode Mobile 1.6.1 · server health event
        Server: [REDACTED-HOST] · API v2 · opencode 2.2.5
        2026-03-02 09:41:00  stream  network   GET /api/event  no connection  Failed to connect to [REDACTED-HOST]
        """)
        let open = ServerHealthReportText.event(entry, context: context(masks: false))
        #expect(open.contains("Server: studio.example.com:4096 · API v2"))
        #expect(open.contains("Failed to connect to studio.example.com:4096"))
    }

    @Test func errorTextIsLeftOutWhileTheValuesToHideAreUnknown() {
        let entry = ServerHealthActivityEntry(
            kind: .check, firstAtMs: now, category: .network,
            detail: ServerHealthFailureDetail(request: "GET /api/info", error: "A server with the hostname studio.example.com could not be found.")
        )
        func unknown(masks: Bool) -> ServerHealthReportText.Context {
            ServerHealthReportText.Context(
                appVersion: "1.6.1", address: nil, protocolLabel: nil, serverVersion: nil,
                timeZone: TimeZone(identifier: "UTC")!, masksAddress: masks, redact: nil
            )
        }
        #expect(
            ServerHealthReportText.line(entry, context: unknown(masks: true))
                == "2026-03-02 09:41:00  check   network   GET /api/info  no connection  [error text withheld]"
        )
        // Not masking is the only way to get the text as stored.
        #expect(ServerHealthReportText.line(entry, context: unknown(masks: false)).contains("studio.example.com"))
    }

    @Test func aHostCutByTheLengthLimitDoesNotSurviveInPart() throws {
        let long = "Failed to connect: " + String(repeating: "retry ", count: 45) + "studio.example.com:4096"
        let stored = try #require(ServerHealthFailureDetail(error: long).error)
        #expect(stored.utf16.count == ServerHealthFailureDetail.maxErrorLength)
        #expect(stored.hasSuffix(" studio.exa…"))

        let copied = ServerHealthReportText.errorText(stored, context: context())
        #expect(!copied.contains("studio"))
        #expect(copied.hasSuffix("retry …"))
        // Text under the limit is whole and keeps its last word.
        #expect(ServerHealthReportText.errorText("lost studio.example.com:4096", context: context()) == "lost [REDACTED-HOST]")
        #expect(ServerHealthReportText.errorText(String(repeating: "x", count: 300), context: context()) == "…")
    }

    /// Same texts and lengths as on Android.
    @Test func aCutNeverSplitsAnEmojiAndStaysUnderTheLimit() throws {
        let family = "\u{1F468}\u{200D}\u{1F469}\u{200D}\u{1F467}"
        func letters(_ count: Int) -> String { String(repeating: "a", count: count) }
        func stored(_ text: String) -> String? { ServerHealthFailureDetail(error: text).error }
        #expect(stored(letters(298) + "\u{1F600}" + "b") == letters(298) + "…")
        #expect(stored(letters(293) + family + "b") == letters(293) + "…")
        #expect(stored(letters(291) + family + "bb") == letters(291) + family + "…")
        // Exactly at the limit is whole.
        #expect(stored(letters(292) + family) == letters(292) + family)
        // A cut before an emoji still loses its last word in a copied report.
        let cut = try #require(stored("lost studio " + String(repeating: "x", count: 281) + family + "b"))
        #expect(cut.utf16.count == 294)
        #expect(ServerHealthReportText.errorText(cut, context: context()) == "lost studio …")
    }

    @Test func aRangeReportListsTheNumbersThenTheEvents() {
        let hourStart = now - ServerHealthRange.hour.durationMs
        let pings: [ServerHealthPing] = [
            .success(profileID: "p1", atMs: hourStart + 60 * second, latencyMs: 40, pid: 1, version: "2.2.5"),
            .success(profileID: "p1", atMs: hourStart + 90 * second, latencyMs: 60, pid: 1, version: "2.2.5"),
            .failed(profileID: "p1", atMs: now - 60 * second, failure: .server, detail: ServerHealthFailureDetail(request: "GET /api/info", httpStatus: 503))
        ]
        let events: [ServerHealthEvent] = [
            .state(.live, profileID: "p1", atMs: hourStart),
            .failure(.heartbeat, detail: ServerHealthFailureDetail(request: "GET /api/event"), profileID: "p1", atMs: now - 30 * 60 * second),
            .state(.reconnecting, profileID: "p1", atMs: now - 30 * 60 * second),
            .state(.live, profileID: "p1", atMs: now - 30 * 60 * second + 37 * second)
        ]
        let report = ServerHealthReportBuilder.build(pings: pings, events: events, nowMs: now, range: .hour)
        let text = ServerHealthReportText.range(
            report: report,
            live: ServerHealthReportText.Live(status: .live, sinceMs: now - 30 * 60 * second + 37 * second, liveTargets: 1, requiredTargets: 1),
            context: context(timeZone: TimeZone(secondsFromGMT: -12_600)!)
        )
        #expect(text == """
        OpenCode Mobile 1.6.1 · server health report
        Server: [REDACTED-HOST] · API v2 · opencode 2.2.5
        Range: last 1 h, to 2026-03-02 06:11:00 -03:30
        State: live since 2026-03-02 05:41:37 · 1 of 1 event streams live
        Uptime 99.0% of 1 h 0 m measured · 1 reconnects · 1 of 3 checks failed
        Latency median 40 ms · p95 60 ms
        Failures: heartbeat 1, server 1
        Restarts: 0

        Events, newest first
        2026-03-02 06:10:00  check   server    GET /api/info  HTTP 503
        2026-03-02 05:41:37  state   -         live again, back in 37 s  state reconnecting → live
        2026-03-02 05:41:00  stream  heartbeat GET /api/event  no heartbeat or data for 45 s  state live → reconnecting
        2026-03-02 05:11:00  state   -         live  state not measuring → live
        """)
    }

    @Test func anEmptyRangeSaysSoAndACappedOneSaysHowMany() {
        let empty = ServerHealthReportBuilder.build(pings: [], events: [], nowMs: now, range: .day)
        let text = ServerHealthReportText.range(
            report: empty,
            live: ServerHealthReportText.Live(status: .stopped, sinceMs: nil, liveTargets: nil, requiredTargets: nil),
            context: context()
        )
        #expect(text.contains("State: not measuring\n"))
        #expect(text.contains("Uptime — of 0.0 s measured"))
        #expect(text.hasSuffix("Failures: none\nRestarts: 0\n\nEvents, newest first\n(none)"))

        let pings = (0 ..< 120).map { index in
            ServerHealthPing.failed(profileID: "p1", atMs: now - Int64(index) * 120 * second, failure: .timeout)
        }
        let capped = ServerHealthReportBuilder.build(pings: pings, events: [], nowMs: now, range: .day)
        let cappedText = ServerHealthReportText.range(
            report: capped,
            live: ServerHealthReportText.Live(status: .stopped, sinceMs: nil, liveTargets: nil, requiredTargets: nil),
            context: context()
        )
        #expect(cappedText.contains("Events, newest first (latest 100 of 120)\n"))
    }
}
