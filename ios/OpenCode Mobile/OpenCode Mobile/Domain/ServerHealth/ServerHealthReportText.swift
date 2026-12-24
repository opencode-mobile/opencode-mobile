import Foundation

/// The text behind Copy on Server Health: one activity line, or the selected range. Plain
/// English in a fixed layout, the same on Android, so a pasted report reads the same from
/// either app. Pure: no clock, no store.
nonisolated enum ServerHealthReportText {
    /// Copied text hides the server address, the way the diagnostic log export does.
    static let masksServerAddress = true
    static let maskedAddress = "[REDACTED-HOST]"

    struct Context: Sendable {
        let appVersion: String
        /// Host and port as the screen shows them.
        let address: String?
        /// "API v1" or "API v2".
        let protocolLabel: String?
        let serverVersion: String?
        let timeZone: TimeZone
        let masksAddress: Bool
        /// Removes addresses and profile names from error text. Used only while masking. Nil while
        /// the profile's values are not known: error text is then left out, never copied unmasked.
        let redact: (@Sendable (String) -> String)?

        init(
            appVersion: String,
            address: String?,
            protocolLabel: String?,
            serverVersion: String?,
            timeZone: TimeZone = .current,
            masksAddress: Bool = ServerHealthReportText.masksServerAddress,
            redact: (@Sendable (String) -> String)?
        ) {
            self.appVersion = appVersion
            self.address = address
            self.protocolLabel = protocolLabel
            self.serverVersion = serverVersion
            self.timeZone = timeZone
            self.masksAddress = masksAddress
            self.redact = redact
        }
    }

    /// What the report says about the connection right now.
    struct Live: Equatable, Sendable {
        let status: ServerHealthConnectionState
        let sinceMs: Int64?
        /// Nil when the profile is not the active one.
        let liveTargets: Int?
        let requiredTargets: Int?
    }

    static func event(_ entry: ServerHealthActivityEntry, context: Context) -> String {
        [
            "OpenCode Mobile \(context.appVersion) · server health event",
            serverLine(context),
            line(entry, context: context)
        ].joined(separator: "\n")
    }

    static func range(report: ServerHealthReport, live: Live, context: Context) -> String {
        var lines = [
            "OpenCode Mobile \(context.appVersion) · server health report",
            serverLine(context),
            "Range: last \(rangeLabel(report.range)), to \(dateTime(report.nowMs, context.timeZone)) \(offset(report.nowMs, context.timeZone))",
            stateLine(live, context: context),
            countsLine(report),
            "Latency median \(milliseconds(report.p50LatencyMs)) · p95 \(milliseconds(report.p95LatencyMs))",
            "Failures: " + (report.failuresByCategory.isEmpty
                ? "none"
                : report.failuresByCategory.map { "\($0.category.rawValue) \($0.count)" }.joined(separator: ", ")),
            "Restarts: \(report.restarts.count)",
            ""
        ]
        let capped = report.activityTotal > report.activity.count
        lines.append("Events, newest first" + (capped ? " (latest \(report.activity.count) of \(report.activityTotal))" : ""))
        if report.activity.isEmpty {
            lines.append("(none)")
        }
        lines += report.activity.map { line($0, context: context) }
        return lines.joined(separator: "\n")
    }

    /// "2026-03-02 09:38:57  stream  network    GET /api/event  no connection  …  state live → reconnecting"
    static func line(_ entry: ServerHealthActivityEntry, context: Context) -> String {
        var parts = [
            dateTime(entry.firstAtMs, context.timeZone),
            (kindLabel(entry.kind).padding(toLength: 7, withPad: " ", startingAt: 0)
                + " " + (entry.category?.rawValue ?? "-").padding(toLength: 9, withPad: " ", startingAt: 0)
                + " " + body(entry)).trimmingCharacters(in: .whitespaces)
        ]
        if let error = entry.detail?.error {
            parts.append(errorText(error, context: context))
        }
        if entry.count > 1 {
            parts.append("x\(entry.count) (to \(dateTime(entry.lastAtMs, context.timeZone)))")
        }
        if let from = entry.fromState, let to = entry.toState {
            parts.append("state \(stateLabel(from)) → \(stateLabel(to))")
        }
        return parts.joined(separator: "  ")
    }

    static func resultLabel(_ result: ServerHealthActivityResult) -> String {
        switch result {
        case let .http(status): "HTTP \(status)"
        case .noResponse: "no response"
        case .noConnection: "no connection"
        case .unhealthy: "server reported unhealthy"
        case .unexpectedResponse: "unexpected response"
        case .heartbeatStall: "no heartbeat or data for 45 s"
        case .streamEnded: "stream ended by the server"
        }
    }

    static func stateLabel(_ state: ServerHealthConnectionState) -> String {
        switch state {
        case .live: "live"
        case .connecting: "connecting"
        case .reconnecting: "reconnecting"
        case .offline: "offline"
        case .authFailed: "auth failed"
        case .stopped: "not measuring"
        }
    }

    /// "2026-03-02 09:38:57" in `timeZone`.
    static func dateTime(_ atMs: Int64, _ timeZone: TimeZone) -> String {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = timeZone
        let date = Date(timeIntervalSince1970: TimeInterval(atMs) / 1000)
        let parts = calendar.dateComponents([.year, .month, .day, .hour, .minute, .second], from: date)
        return String(
            format: "%04d-%02d-%02d %02d:%02d:%02d",
            parts.year ?? 0, parts.month ?? 0, parts.day ?? 0, parts.hour ?? 0, parts.minute ?? 0, parts.second ?? 0
        )
    }

    /// "+01:00", "-03:30".
    static func offset(_ atMs: Int64, _ timeZone: TimeZone) -> String {
        let seconds = timeZone.secondsFromGMT(for: Date(timeIntervalSince1970: TimeInterval(atMs) / 1000))
        let minutes = abs(seconds) / 60
        return String(format: "%@%02d:%02d", seconds < 0 ? "-" : "+", minutes / 60, minutes % 60)
    }

    private static let fixedLocale = Locale(identifier: "en_US_POSIX")

    /// Stands in for error text while the values to hide in it are not known.
    static let withheldError = "[error text withheld]"
    /// Ends error text that lost its cut-off last word.
    static let cutMark = ServerHealthFailureDetail.cutMark

    /// Error text as a report may carry it. Stored text is cut at a fixed length, so its last word
    /// can be part of an address that no longer matches what is hidden: that word goes first.
    static func errorText(_ stored: String, context: Context) -> String {
        guard context.masksAddress else { return stored }
        guard let redact = context.redact else { return withheldError }
        // Text stored by earlier versions was cut without the mark.
        let isCut = stored.hasSuffix(cutMark) || stored.utf16.count >= ServerHealthFailureDetail.maxErrorLength - 1
        guard isCut else { return redact(stored) }
        guard let lastSpace = stored.lastIndex(of: " ") else { return cutMark }
        let whole = String(stored[..<lastSpace])
        return whole.isEmpty ? cutMark : "\(redact(whole)) \(cutMark)"
    }

    private static func serverLine(_ context: Context) -> String {
        let address = context.masksAddress ? maskedAddress : (context.address ?? "unknown address")
        return "Server: " + ([address, context.protocolLabel, context.serverVersion.map { "opencode \($0)" }] as [String?])
            .compactMap { $0 }
            .joined(separator: " · ")
    }

    private static func stateLine(_ live: Live, context: Context) -> String {
        var text = "State: \(stateLabel(live.status))"
        if let since = live.sinceMs {
            text += " since \(dateTime(since, context.timeZone))"
        }
        if let liveTargets = live.liveTargets, let required = live.requiredTargets, required > 0 {
            text += " · \(liveTargets) of \(required) event streams live"
        }
        return text
    }

    private static func countsLine(_ report: ServerHealthReport) -> String {
        let uptime = report.uptimePercent.map { ServerHealthFormat.percent($0, locale: fixedLocale) } ?? "—"
        return "Uptime \(uptime) of \(ServerHealthFormat.duration(report.observedMs, locale: fixedLocale)) measured"
            + " · \(report.drops) reconnects · \(report.failedChecks) of \(report.checks) checks failed"
    }

    private static func body(_ entry: ServerHealthActivityEntry) -> String {
        switch entry.kind {
        case .live:
            guard let recovery = entry.recoveryMs else { return "live" }
            return "live again, back in \(ServerHealthFormat.duration(recovery, locale: fixedLocale))"
        case .restart:
            if let version = entry.version, version == entry.previousVersion { return "opencode \(version)" }
            return "opencode \(entry.previousVersion ?? "?") → \(entry.version ?? "?")"
        case .check, .stream:
            guard let result = entry.result else { return "live updates dropped" }
            let request = entry.detail?.request ?? (entry.kind == .check ? "health check" : "live updates")
            return "\(request)  \(resultLabel(result))"
        }
    }

    private static func kindLabel(_ kind: ServerHealthActivityKind) -> String {
        switch kind {
        case .live: "state"
        case .check: "check"
        case .stream: "stream"
        case .restart: "restart"
        }
    }

    private static func rangeLabel(_ range: ServerHealthRange) -> String {
        switch range {
        case .hour: "1 h"
        case .day: "24 h"
        case .week: "7 d"
        }
    }

    private static func milliseconds(_ value: Int?) -> String {
        value.map(ServerHealthFormat.milliseconds) ?? "—"
    }
}
