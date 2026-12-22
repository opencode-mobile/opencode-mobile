import SwiftUI

/// Text for a server's notification level and status (#1171), used by the Notifications screen
/// and the Edit server row (#1273).
enum PushNotificationsText {
    static func title(for level: PushNotificationLevel) -> OpenCodeText {
        switch level {
        case .off: "push.settings.level.off"
        case .needsMe: "push.settings.level.needs_me"
        case .everything: "push.settings.level.everything"
        }
    }

    static func subtitle(for level: PushNotificationLevel) -> OpenCodeText {
        switch level {
        case .off: "push.settings.level.off.subtitle"
        case .needsMe: "push.settings.level.needs_me.subtitle"
        case .everything: "push.settings.level.everything.subtitle"
        }
    }

    static func notice(for state: PushNotificationsSettingsState) -> OpenCodeText? {
        switch state.status {
        case .none: nil
        case .unavailableInBuild: "push.settings.status.unavailable"
        case .requiresV2: "push.settings.status.requires_v2"
        case .serverUpdateNeeded: "push.settings.status.update_server"
        case .permissionDenied: "push.settings.status.permission_denied"
        case .failed: "push.settings.status.retry_later"
        }
    }

    static func pill(_ pill: NotificationsServerPill) -> OpenCodeListItemStatus {
        switch pill {
        case .on: OpenCodeListItemStatus(text: "push.settings.pill.on", tone: .success)
        case .off: OpenCodeListItemStatus(text: "push.settings.level.off", tone: .info)
        case .blocked: OpenCodeListItemStatus(text: "push.settings.pill.blocked", tone: .error)
        case .saving: OpenCodeListItemStatus(text: "push.settings.saving", tone: .interactive)
        case .updateNeeded: OpenCodeListItemStatus(text: "push.settings.pill.update_needed", tone: .warning)
        case .notSupported: OpenCodeListItemStatus(text: "push.settings.pill.not_supported", tone: .info)
        }
    }

    /// Under a server's name: its opencode version, and Active on the active server. The host
    /// stands in for a version the server didn't report.
    static func versionLine(version: String?, hostLabel: String, isActive: Bool) -> OpenCodeText {
        let base: String
        if let version {
            base = OpenCodeText(LocalizedStringResource(
                "push.settings.version",
                defaultValue: "opencode \(version)"
            )).resolved
        } else {
            base = hostLabel
        }
        guard isActive else { return .verbatim(base) }
        return joined(base, OpenCodeText("servers.status_active").resolved)
    }

    /// "first · second", such as a summary and its update count.
    static func joined(_ first: String, _ second: String) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource("push.settings.summary.joined", defaultValue: "\(first) · \(second)"))
    }

    /// The Edit server row's subtitle: this server's state.
    static func editRowSubtitle(row: NotificationsServerRow?, isAvailable: Bool, permissionDenied: Bool) -> OpenCodeText {
        guard isAvailable else { return "push.settings.status.unavailable" }
        guard let row else { return title(for: .off) }
        switch row.section {
        case .requiresV2: return "push.settings.row.requires_v2"
        case .updateNeeded: return "push.settings.row.update"
        case .ready: break
        }
        if permissionDenied, row.level != .off { return "push.settings.summary.system_off" }
        return title(for: row.level)
    }

    static func updateInstructions(name: String, version: String?) -> OpenCodeText {
        if let version {
            return OpenCodeText(LocalizedStringResource(
                "push.settings.update.instructions",
                defaultValue: "\(name) runs opencode \(version). Notifications need 2.4.5 or newer. Run this on that machine, then restart opencode serve:"
            ))
        }
        return OpenCodeText(LocalizedStringResource(
            "push.settings.update.instructions_unknown",
            defaultValue: "\(name) runs an opencode older than 2.4.5. Run this on that machine, then restart opencode serve:"
        ))
    }

    static func message(_ message: NotificationsSettingsMessage) -> OpenCodeText {
        switch message {
        case .copied:
            return "push.settings.copied"
        case let .stillOld(name, version?):
            return OpenCodeText(LocalizedStringResource(
                "push.settings.still_outdated",
                defaultValue: "\(name) still runs opencode \(version)"
            ))
        case let .stillOld(name, nil):
            return OpenCodeText(LocalizedStringResource(
                "push.settings.still_outdated_unknown",
                defaultValue: "\(name) still runs an opencode older than 2.4.5"
            ))
        }
    }
}
