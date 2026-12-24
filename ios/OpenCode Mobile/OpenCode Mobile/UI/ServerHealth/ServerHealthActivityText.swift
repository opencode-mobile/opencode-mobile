import SwiftUI

/// App text, icons and tones for the Server Health activity feed, its event sheet and the summary card.
enum ServerHealthActivityText {
    static func title(_ entry: ServerHealthActivityEntry) -> String {
        switch entry.kind {
        case .live:
            return entry.recoveryMs == nil
                ? String(localized: "server_health.status_live", defaultValue: "Live")
                : String(localized: "server_health.event_live_again", defaultValue: "Live again")
        case .restart:
            return String(localized: "server_health.event_restart", defaultValue: "Server restarted")
        case .check:
            switch entry.category {
            case .timeout: return String(localized: "server_health.event_check_timeout", defaultValue: "Check timed out")
            case .network: return String(localized: "server_health.event_check_network", defaultValue: "Check could not connect")
            case .auth: return String(localized: "server_health.event_check_auth", defaultValue: "Check rejected")
            case .server: return String(localized: "server_health.category_server", defaultValue: "Server error")
            case .heartbeat, .other, nil: return String(localized: "server_health.event_check_other", defaultValue: "Check failed")
            }
        case .stream:
            switch entry.category {
            case .heartbeat: return String(localized: "server_health.event_stream_stalled", defaultValue: "Live updates stalled")
            case .timeout: return String(localized: "server_health.event_stream_timeout", defaultValue: "Live updates timed out")
            case .auth: return String(localized: "server_health.event_stream_rejected", defaultValue: "Live updates rejected")
            case .server where entry.result == .streamEnded:
                return String(localized: "server_health.event_stream_closed", defaultValue: "Server closed live updates")
            case .server, .other: return String(localized: "server_health.event_stream_failed", defaultValue: "Live updates failed")
            case .network, nil: return String(localized: "server_health.event_stream_dropped", defaultValue: "Live updates dropped")
            }
        }
    }

    /// The line under the title: the request and what came back, or what the line means.
    static func subtitle(_ entry: ServerHealthActivityEntry) -> String {
        switch entry.kind {
        case .live:
            guard let recovery = entry.recoveryMs else {
                return String(localized: "server_health.event_live_detail", defaultValue: "Connected to live updates")
            }
            let span = ServerHealthFormat.duration(recovery)
            return String(localized: "server_health.event_back_in", defaultValue: "Back in \(span)")
        case .restart:
            return versionChange(entry) ?? String(localized: "server_health.error_log_check", defaultValue: "Health check")
        case .check, .stream:
            guard let result = entry.result else {
                // A drop no failed attempt explains: say where the connection went.
                return entry.toState.map { ServerHealthText.status($0).resolved } ?? source(entry)
            }
            let outcome = Self.result(result)
            switch result {
            case .heartbeatStall, .streamEnded:
                return outcome
            default:
                guard let request = entry.detail?.request else { return "\(source(entry)) · \(outcome)" }
                return String(localized: "server_health.request_result", defaultValue: "\(request) · \(outcome)")
            }
        }
    }

    static func result(_ result: ServerHealthActivityResult) -> String {
        switch result {
        case let .http(status): String(localized: "server_health.result_http", defaultValue: "HTTP \(status)")
        case .noResponse: String(localized: "server_health.result_no_response", defaultValue: "no response")
        case .noConnection: String(localized: "server_health.result_no_connection", defaultValue: "could not connect")
        case .unhealthy: String(localized: "server_health.result_unhealthy", defaultValue: "server reported unhealthy")
        case .unexpectedResponse: String(localized: "server_health.result_unexpected", defaultValue: "unexpected response")
        case .heartbeatStall: String(localized: "server_health.result_heartbeat", defaultValue: "No heartbeat or data for 45 s")
        case .streamEnded: String(localized: "server_health.result_stream_ended", defaultValue: "The server ended the stream")
        }
    }

    static func source(_ entry: ServerHealthActivityEntry) -> String {
        switch entry.kind {
        case .check, .restart: String(localized: "server_health.error_log_check", defaultValue: "Health check")
        case .stream: String(localized: "server_health.error_log_stream", defaultValue: "Live connection")
        case .live: String(localized: "server_health.detail_source_state", defaultValue: "Connection state")
        }
    }

    /// "Live → Reconnecting".
    static func stateChange(_ entry: ServerHealthActivityEntry) -> String? {
        guard let from = entry.fromState, let to = entry.toState else { return nil }
        let before = ServerHealthText.status(from).resolved
        let after = ServerHealthText.status(to).resolved
        return String(localized: "server_health.state_change", defaultValue: "\(before) → \(after)")
    }

    /// "2.2.4 → 2.2.5", or "2.2.5" when the restart kept the version; nil when neither version is known.
    static func versionChange(_ entry: ServerHealthActivityEntry) -> String? {
        guard entry.kind == .restart, entry.version != nil || entry.previousVersion != nil else { return nil }
        if let version = entry.version, version == entry.previousVersion { return version }
        let before = entry.previousVersion ?? ServerHealthText.placeholder
        let after = entry.version ?? ServerHealthText.placeholder
        return String(localized: "server_health.state_change", defaultValue: "\(before) → \(after)")
    }

    /// "×3" for a run; nil for a single line.
    static func countTag(_ entry: ServerHealthActivityEntry) -> String? {
        guard entry.count > 1 else { return nil }
        let count = entry.count
        return String(localized: "server_health.run_count", defaultValue: "×\(count)")
    }

    static func icon(_ entry: ServerHealthActivityEntry) -> OpenCodeIcon {
        switch entry.kind {
        case .live: return .check
        case .restart: return .restart
        case .check, .stream:
            switch entry.category {
            case .timeout, .heartbeat: return .clock
            case .auth: return .lock
            case .server, .other: return .cloud
            case .network, nil: return .plug
            }
        }
    }

    static func tone(_ entry: ServerHealthActivityEntry) -> OpenCodeListItemStatusTone {
        switch entry.kind {
        case .live: return .success
        case .restart: return .interactive
        case .check, .stream:
            switch entry.category {
            case .auth, .server: return .error
            case .other: return .info
            case .network, .timeout, .heartbeat, nil: return .warning
            }
        }
    }

    static func filterTitle(_ filter: ServerHealthActivityFilter, count: Int) -> String {
        let name = switch filter {
        case .all: String(localized: "server_health.filter_all", defaultValue: "All")
        case .errors: String(localized: "server_health.errors", defaultValue: "Errors")
        case .connection: String(localized: "server_health.connection", defaultValue: "Connection")
        case .restarts: String(localized: "server_health.filter_restarts", defaultValue: "Restarts")
        }
        return String(localized: "server_health.filter_count", defaultValue: "\(name) · \(count)")
    }

    /// "since 9:38 AM"; nil when the record does not say when the status began.
    static func since(_ summary: ServerHealthSummary, now: Date = .now) -> String? {
        guard let sinceMs = summary.sinceMs else { return nil }
        let time = ServerHealthFormat.errorLogTime(date(sinceMs), now: now)
        return String(localized: "server_health.since", defaultValue: "since \(time)")
    }

    /// One or two sentences on how the connection stands.
    static func summary(_ state: ServerHealthUiState, now: Date = .now) -> String {
        switch state.status {
        case .live:
            guard let report = state.report, report.drops > 0 || report.failedChecks > 0 else {
                return String(
                    localized: "server_health.summary_live_clear",
                    defaultValue: "Connected. No drops or failed checks in this range."
                )
            }
            let drops = report.drops
            let reconnects = String(localized: "server_health.reconnects_summary", defaultValue: "\(drops) reconnects")
            let failed = report.failedChecks
            let checks = report.checks
            let failedChecks = String(
                localized: "server_health.error_rate_detail",
                defaultValue: "\(failed) of \(checks) checks failed"
            )
            return String(localized: "server_health.summary_live_range", defaultValue: "Connected. \(reconnects) · \(failedChecks)")
        case .connecting:
            return String(localized: "server_health.summary_connecting", defaultValue: "Connecting to live updates.")
        case .stopped:
            return String(
                localized: "server_health.empty_message",
                defaultValue: "Health is measured while the app is open and connected to this server."
            )
        case .reconnecting, .offline, .authFailed:
            var sentences: [String] = []
            if let cause = state.summary.cause {
                let title = title(cause)
                let detail = subtitle(cause)
                sentences.append(String(localized: "server_health.summary_cause", defaultValue: "\(title): \(detail)"))
            } else {
                sentences.append(troubleFallback(state.status))
            }
            if state.summary.failedChecksSince > 0, let sinceMs = state.summary.sinceMs {
                let time = ServerHealthFormat.errorLogTime(date(sinceMs), now: now)
                let count = state.summary.failedChecksSince
                sentences.append(String(
                    localized: "server_health.summary_failed_checks",
                    defaultValue: "Failed health checks since \(time): \(count)"
                ))
            }
            return sentences.joined(separator: "\n")
        }
    }

    private static func troubleFallback(_ status: ServerHealthConnectionState) -> String {
        switch status {
        case .offline:
            String(localized: "server_health.summary_offline", defaultValue: "The app cannot reach this server.")
        case .authFailed:
            String(localized: "server_health.summary_auth_failed", defaultValue: "The server rejected the username or password.")
        default:
            String(localized: "server_health.summary_reconnecting", defaultValue: "Live updates dropped. The app is reconnecting.")
        }
    }

    static func date(_ atMs: Int64) -> Date {
        Date(timeIntervalSince1970: TimeInterval(atMs) / 1000)
    }
}
