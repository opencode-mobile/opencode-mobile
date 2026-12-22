import Foundation

/// How far back Recent reaches (#1217): the Recents Home style and the time-ladder's Recent
/// section share these options.
nonisolated enum RecentWindow {
    /// 4 h, 12 h, 24 h and 3 days.
    static let optionsHours = [4, 12, 24, 72]
    static let defaultHours = 24

    /// A saved `recentWindowHours` that is still an option stays; anything else (an option this
    /// app no longer offers, or nothing saved) becomes the default.
    static func migrate(savedHours: Int?) -> Int {
        guard let savedHours, optionsHours.contains(savedHours) else { return defaultHours }
        return savedHours
    }

    static func cutoffEpochMs(windowHours: Int, nowEpochMs: Int64) -> Int64 {
        nowEpochMs - Int64(migrate(savedHours: windowHours)) * 3_600_000
    }
}
