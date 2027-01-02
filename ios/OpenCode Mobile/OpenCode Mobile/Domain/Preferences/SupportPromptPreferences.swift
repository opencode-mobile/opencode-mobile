import Foundation

/// Stores where this install is with the one-time Support us popup (#1430).
@MainActor
final class SupportPromptPreferences {
    static let shared = SupportPromptPreferences()

    private enum StorageKeys {
        static let lastVersion = "supportPrompt.lastVersion"
        static let updatedAtMs = "supportPrompt.updatedAtMs"
        static let done = "supportPrompt.done"
    }

    private(set) var record: SupportPromptRecord
    /// When another one-time sheet showed over Home in this process.
    private var otherSheetAtMs: Int64?
    private let defaults: UserDefaults
    private let installedVersion: String

    init(defaults: UserDefaults = .standard, installedVersion: String = AppVersion.current().version) {
        self.defaults = defaults
        self.installedVersion = installedVersion
        record = SupportPromptRecord(
            lastVersion: defaults.string(forKey: StorageKeys.lastVersion),
            updatedAtMs: (defaults.object(forKey: StorageKeys.updatedAtMs) as? NSNumber)?.int64Value,
            done: defaults.bool(forKey: StorageKeys.done)
        )
    }

    /// Once per launch, and after Clear All Data, with the app root's existing-install signal.
    func resolve(existingInstall: Bool, nowMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) {
        store(SupportPromptPolicy.atLaunch(
            record,
            installedVersion: installedVersion,
            existingInstall: existingInstall,
            nowMs: nowMs
        ))
    }

    /// What's new or the Recents promo is on Home in this process: the popup keeps its distance.
    func noteOtherSheet(nowMs: Int64) {
        if otherSheetAtMs == nil { otherSheetAtMs = nowMs }
    }

    func shouldShow(listLoaded: Bool, nowMs: Int64) -> Bool {
        SupportPromptPolicy.shouldShow(record, otherSheetAtMs: otherSheetAtMs, listLoaded: listLoaded, nowMs: nowMs)
    }

    /// The popup is on screen, or Support us was opened: never offer it again.
    func finish() {
        guard !record.done else { return }
        var next = record
        next.done = true
        store(next)
    }

    func clear() {
        for key in [StorageKeys.lastVersion, StorageKeys.updatedAtMs, StorageKeys.done] {
            defaults.removeObject(forKey: key)
        }
        record = SupportPromptRecord()
        otherSheetAtMs = nil
    }

    private func store(_ next: SupportPromptRecord) {
        record = next
        defaults.set(next.lastVersion, forKey: StorageKeys.lastVersion)
        defaults.set(next.updatedAtMs, forKey: StorageKeys.updatedAtMs)
        defaults.set(next.done, forKey: StorageKeys.done)
    }
}
