import Foundation

/// Sync timing for os_log, one line per window. Identifiers and counts only: no directories,
/// titles, paths or content. Example:
/// `sync[resume-stopped]: cache +40ms, rest start +45ms, first list +310ms, lists 4/4 +620ms,
/// statuses +330ms, transcript frame cache +350ms, leases 5/5 +2900ms, confirm reads 6, requests 17 (…)`.
nonisolated final class ResumeTiming: @unchecked Sendable {
    static let shared = ResumeTiming()

    enum Window: String, Sendable {
        case coldStart = "cold-start"
        case resumeStopped = "resume-stopped"
        case resumeGrace = "resume-grace"
        case reconnect
        case sessionOpen = "session-open"
    }

    enum FrameSource: String, Sendable {
        case cache
        case rest
    }

    /// Request route classes counted per window.
    enum RouteClass: String, CaseIterable, Sendable {
        case location
        case list
        case active
        case status
        case message
        case inbox
        case other
    }

    /// A window that never settles (a lease that never comes up) is logged after this long.
    static let maxWindowMs: Int64 = 30_000
    /// A session-open window whose tail is Fresh waits at most this long for the first painted
    /// frame, so its line carries `transcript frame cache|rest`.
    static let framePaintWaitMs: Int64 = 1_000

    struct Marks: Equatable, Sendable {
        var kind: Window
        var originMs: Int64
        var cachePainted: Int64?
        var connected: Int64?
        var restStarted: Int64?
        var firstListFresh: Int64?
        var listsFresh: (count: Int, total: Int, at: Int64)?
        var statusesFresh: Int64?
        var leases: (live: Int, total: Int, at: Int64)?
        var transcriptFrame: (source: FrameSource, at: Int64)?
        var transcriptTailFresh: Int64?
        var backfillDone: Int64?
        var requests: [RouteClass: Int] = [:]
        var confirmReads = 0
        var listRefetches = 0
        var listRefetchesSkipped = 0
        var longestEventToRefetchMs: Int64 = 0
        /// Settled except for the first painted frame: closes when that mark lands.
        var closeOnFrame = false

        static func == (lhs: Marks, rhs: Marks) -> Bool {
            lhs.format(endMs: 0) == rhs.format(endMs: 0)
        }

        func format(endMs: Int64) -> String {
            var parts: [String] = []
            func delta(_ at: Int64) -> String { "+\(max(0, at - originMs))ms" }
            if let cachePainted { parts.append("cache \(delta(cachePainted))") }
            if let connected { parts.append("connected \(delta(connected))") }
            if let restStarted { parts.append("rest start \(delta(restStarted))") }
            if let firstListFresh { parts.append("first list \(delta(firstListFresh))") }
            if let listsFresh { parts.append("lists \(listsFresh.count)/\(listsFresh.total) \(delta(listsFresh.at))") }
            if let statusesFresh { parts.append("statuses \(delta(statusesFresh))") }
            if let transcriptFrame {
                parts.append("transcript frame \(transcriptFrame.source.rawValue) \(delta(transcriptFrame.at))")
            }
            if let transcriptTailFresh { parts.append("transcript tail \(delta(transcriptTailFresh))") }
            if let backfillDone { parts.append("backfill \(delta(backfillDone))") }
            if let leases { parts.append("leases \(leases.live)/\(leases.total) \(delta(leases.at))") }
            parts.append("confirm reads \(confirmReads)")
            let total = requests.values.reduce(0, +)
            let byRoute = RouteClass.allCases.compactMap { route -> String? in
                guard let count = requests[route], count > 0 else { return nil }
                return "\(route.rawValue)=\(count)"
            }
            parts.append("requests \(total)" + (byRoute.isEmpty ? "" : " (\(byRoute.joined(separator: " ")))"))
            parts.append(
                "list refetch \(listRefetches) skipped \(listRefetchesSkipped) max wait \(longestEventToRefetchMs)ms"
            )
            parts.append("done \(delta(endMs))")
            return "sync[\(kind.rawValue)]: " + parts.joined(separator: ", ")
        }
    }

    private let lock = NSLock()
    private var current: Marks?
    private var windowSeq: UInt64 = 0
    private let log: @Sendable (String) -> Void

    init(log: @escaping @Sendable (String) -> Void = { DiagnosticLog.info(.sse, $0) }) {
        self.log = log
    }

    /// Opens a window, logging the one still open.
    func begin(_ kind: Window, nowMs: Int64 = ResumeTiming.nowMs()) {
        let flushed = lock.withLock { () -> String? in
            let line = current?.format(endMs: nowMs)
            current = Marks(kind: kind, originMs: nowMs)
            windowSeq &+= 1
            return line
        }
        flushed.map(log)
    }

    /// Opens a window only when none is open. True when it opened one.
    @discardableResult
    func beginIfIdle(_ kind: Window, nowMs: Int64 = ResumeTiming.nowMs()) -> Bool {
        lock.withLock {
            guard current == nil else { return false }
            current = Marks(kind: kind, originMs: nowMs)
            windowSeq &+= 1
            return true
        }
    }

    var isOpen: Bool { lock.withLock { current != nil } }

    /// Identifies the open window (nil when none), so a caller can tell a new one began.
    var openWindowID: UInt64? { lock.withLock { current == nil ? nil : windowSeq } }

    /// The open window's kind, if any.
    var openWindowKind: Window? { lock.withLock { current?.kind } }

    func markCachePainted(nowMs: Int64 = ResumeTiming.nowMs()) {
        update { if $0.cachePainted == nil { $0.cachePainted = nowMs } }
    }

    func markConnected(nowMs: Int64 = ResumeTiming.nowMs()) {
        update { if $0.connected == nil { $0.connected = nowMs } }
    }

    func markRestStarted(nowMs: Int64 = ResumeTiming.nowMs()) {
        update { if $0.restStarted == nil { $0.restStarted = nowMs } }
    }

    func markListsFresh(fresh: Int, total: Int, nowMs: Int64 = ResumeTiming.nowMs()) {
        update {
            if fresh > 0, $0.firstListFresh == nil { $0.firstListFresh = nowMs }
            if $0.listsFresh?.count != fresh || $0.listsFresh?.total != total {
                $0.listsFresh = (fresh, total, nowMs)
            }
        }
    }

    func markStatusesFresh(nowMs: Int64 = ResumeTiming.nowMs()) {
        update { if $0.statusesFresh == nil { $0.statusesFresh = nowMs } }
    }

    func markLeases(live: Int, total: Int, nowMs: Int64 = ResumeTiming.nowMs()) {
        update {
            if $0.leases?.live != live || $0.leases?.total != total {
                $0.leases = (live, total, nowMs)
            }
        }
    }

    func markTranscriptFrame(source: FrameSource, nowMs: Int64 = ResumeTiming.nowMs()) {
        let line = lock.withLock { () -> String? in
            guard var marks = current else { return nil }
            if marks.transcriptFrame == nil { marks.transcriptFrame = (source, nowMs) }
            if marks.closeOnFrame {
                current = nil
                return marks.format(endMs: nowMs)
            }
            current = marks
            return nil
        }
        line.map(log)
    }

    /// The window is settled once its first frame is painted: closes now when it was, else
    /// when ``markTranscriptFrame(source:nowMs:)`` lands. True when it closed now.
    @discardableResult
    func finishOnceFramePainted(nowMs: Int64 = ResumeTiming.nowMs()) -> Bool {
        let line = lock.withLock { () -> String? in
            guard var marks = current else { return nil }
            if marks.transcriptFrame != nil {
                current = nil
                return marks.format(endMs: nowMs)
            }
            marks.closeOnFrame = true
            current = marks
            return nil
        }
        line.map(log)
        return line != nil
    }

    func markTranscriptTailFresh(nowMs: Int64 = ResumeTiming.nowMs()) {
        update { if $0.transcriptTailFresh == nil { $0.transcriptTailFresh = nowMs } }
    }

    func markBackfillDone(nowMs: Int64 = ResumeTiming.nowMs()) {
        update { if $0.backfillDone == nil { $0.backfillDone = nowMs } }
    }

    func countRequest(path: String) {
        let route = Self.routeClass(path: path)
        update { $0.requests[route, default: 0] += 1 }
    }

    func countConfirmRead() {
        update { $0.confirmReads += 1 }
    }

    func countListRefetch(waitMs: Int64) {
        update {
            $0.listRefetches += 1
            $0.longestEventToRefetchMs = max($0.longestEventToRefetchMs, waitMs)
        }
    }

    func countListRefetchSkipped() {
        update { $0.listRefetchesSkipped += 1 }
    }

    /// Logs and closes the window once sync settled (`settled`) or it ran too long.
    func finishIfSettled(_ settled: Bool, nowMs: Int64 = ResumeTiming.nowMs()) {
        let line = lock.withLock { () -> String? in
            guard let marks = current else { return nil }
            guard settled || nowMs - marks.originMs >= Self.maxWindowMs else { return nil }
            current = nil
            return marks.format(endMs: nowMs)
        }
        line.map(log)
    }

    static func routeClass(path: String) -> RouteClass {
        let trimmed = path.hasSuffix("/") ? String(path.dropLast()) : path
        if trimmed.hasSuffix("/location") { return .location }
        if trimmed.hasSuffix("/session/active") { return .active }
        if trimmed.hasSuffix("/session/status") { return .status }
        if trimmed.contains("/inbox") { return .inbox }
        if trimmed.contains("/message") { return .message }
        if trimmed.hasSuffix("/session") { return .list }
        return .other
    }

    private func update(_ change: (inout Marks) -> Void) {
        lock.withLock {
            guard var marks = current else { return }
            change(&marks)
            current = marks
        }
    }

    static func nowMs() -> Int64 {
        Int64(Date().timeIntervalSince1970 * 1_000)
    }
}
