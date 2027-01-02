import Foundation

/// What this install has stored about the one-time Support us popup (#1430).
nonisolated struct SupportPromptRecord: Equatable, Sendable {
    /// The app version of the last launch; nil before the first launch that recorded one.
    var lastVersion: String?
    /// When the first launch of an update happened; nil until this install is updated.
    var updatedAtMs: Int64?
    /// The popup was shown, or the person opened Support us themselves.
    var done = false
}

/// Pure rules for the Support us popup. No I/O.
nonisolated enum SupportPromptPolicy {
    /// At least this long after an update, and after another one-time sheet on Home.
    static let delayMs: Int64 = 24 * 60 * 60 * 1000

    /// The record a launch starts from. The first launch of an update starts the wait; later
    /// updates do not restart it. An existing install without a stored version was updated to
    /// the first version with the popup.
    static func atLaunch(
        _ record: SupportPromptRecord,
        installedVersion: String,
        existingInstall: Bool,
        nowMs: Int64
    ) -> SupportPromptRecord {
        var next = record
        if let updatedAtMs = record.updatedAtMs {
            // A clock set back since then must not stretch the wait.
            next.updatedAtMs = min(updatedAtMs, nowMs)
        } else if existingInstall, record.lastVersion != installedVersion {
            next.updatedAtMs = nowMs
        }
        next.lastVersion = installedVersion
        return next
    }

    /// Whether to show the popup over an idle Home now. `otherSheetAtMs` is when What's new or
    /// the Recents promo showed in this process.
    static func shouldShow(
        _ record: SupportPromptRecord,
        otherSheetAtMs: Int64?,
        listLoaded: Bool,
        nowMs: Int64
    ) -> Bool {
        guard !record.done, listLoaded, let updatedAtMs = record.updatedAtMs else { return false }
        return nowMs - updatedAtMs >= delayMs
            && otherSheetAtMs.map { nowMs - $0 >= delayMs } ?? true
    }
}
