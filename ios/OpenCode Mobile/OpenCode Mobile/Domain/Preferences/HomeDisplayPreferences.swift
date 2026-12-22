import Foundation
import Observation

/// How Home draws a session row (#803). Wire values are stored.
nonisolated enum HomeSessionRowStyle: String, CaseIterable, Sendable {
    /// Two lines: title and time, then project / worktree and the status.
    case compact
    /// Project and worktree on their own lines under the title (#798).
    case classic

    static let defaultStyle: HomeSessionRowStyle = .compact

    var wireValue: String { rawValue }

    static func fromWire(_ value: String?) -> HomeSessionRowStyle? {
        value.flatMap(HomeSessionRowStyle.init(rawValue:))
    }

    var title: String {
        switch self {
        case .compact: "Compact"
        case .classic: "Classic"
        }
    }

    var subtitle: String {
        switch self {
        case .compact: "Two lines: title and time, then project / worktree"
        case .classic: "Project and worktree on their own lines"
        }
    }
}

/// Which Home the app shows (#1217). Wire values are stored.
nonisolated enum HomeStyle: String, CaseIterable, Sendable {
    /// Every session in a time ladder: Recent, then days and weeks.
    case timeLadder = "time_ladder"
    /// Only recent sessions and the ones waiting on the user; All sessions is one tap away.
    case recents

    static let defaultStyle: HomeStyle = .timeLadder

    var wireValue: String { rawValue }

    static func fromWire(_ value: String?) -> HomeStyle? {
        value.flatMap(HomeStyle.init(rawValue:))
    }
}

@Observable
final class HomeDisplayPreferences {
    static let shared = HomeDisplayPreferences()

    private enum StorageKeys {
        static let showSessionListOnHome = "showSessionListOnHome"
        static let hideUserDirectoryPrefix = "hideUserDirectoryPrefix"
        static let recentWindowHours = "recentWindowHours"
        static let lastHomeHiddenAtEpochMs = "lastHomeHiddenAtEpochMs"
        static let sessionListProjectPickerEnabled = "sessionListProjectPickerEnabled"
        static let showsWorktrees = "showsWorktrees"
        static let sessionRowStyle = "sessionRowStyle"
        static let homeStyle = "homeStyle"
        static let recentsPromo = "recentsPromo"
    }

    private let defaults: UserDefaults

    /// When true, replace remote `/Users/…` or `/home/…` with `~` in path labels.
    private(set) var hideUserDirectoryPrefix: Bool
    private(set) var recentWindowHours: Int
    /// Home shows each project's worktrees and branches, and holding New session can pick one.
    /// Off changes presentation only: sessions of every worktree stay under their project.
    private(set) var showsWorktrees: Bool
    private(set) var sessionRowStyle: HomeSessionRowStyle
    private(set) var homeStyle: HomeStyle
    /// The one-time Recents promo (#1238); nil until `resolveRecentsPromo` runs at launch.
    private(set) var recentsPromo: RecentsPromoState?
    /// The promo was pending when this launch resolved it, so it may show in this process.
    private(set) var recentsPromoPendingAtLaunch = false

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        if defaults.object(forKey: StorageKeys.hideUserDirectoryPrefix) == nil {
            hideUserDirectoryPrefix = true
        } else {
            hideUserDirectoryPrefix = defaults.bool(forKey: StorageKeys.hideUserDirectoryPrefix)
        }
        if defaults.object(forKey: StorageKeys.showsWorktrees) == nil {
            showsWorktrees = true
        } else {
            showsWorktrees = defaults.bool(forKey: StorageKeys.showsWorktrees)
        }
        sessionRowStyle = HomeSessionRowStyle.fromWire(defaults.string(forKey: StorageKeys.sessionRowStyle))
            ?? HomeSessionRowStyle.defaultStyle
        homeStyle = HomeStyle.fromWire(defaults.string(forKey: StorageKeys.homeStyle)) ?? HomeStyle.defaultStyle
        recentsPromo = RecentsPromoState.fromWire(defaults.string(forKey: StorageKeys.recentsPromo))
        if defaults.object(forKey: StorageKeys.recentWindowHours) == nil {
            recentWindowHours = RecentWindow.defaultHours
        } else {
            let saved = defaults.integer(forKey: StorageKeys.recentWindowHours)
            recentWindowHours = RecentWindow.migrate(savedHours: saved)
            // An option this app no longer offers is replaced once, so it is not read again.
            if recentWindowHours != saved {
                defaults.set(recentWindowHours, forKey: StorageKeys.recentWindowHours)
            }
        }
    }

    /// Any Home style choice, from Settings or the promo, also ends the Recents promo.
    func setHomeStyle(_ value: HomeStyle) {
        homeStyle = value
        defaults.set(value.wireValue, forKey: StorageKeys.homeStyle)
        finishRecentsPromo()
    }

    /// Once per launch, and after Clear All Data. `existingInstall` is the app root's signal:
    /// past App onboarding or with a saved server.
    func resolveRecentsPromo(existingInstall: Bool) {
        let state = RecentsPromoPolicy.resolve(
            stored: recentsPromo,
            existingInstall: existingInstall,
            homeStyleChosen: defaults.object(forKey: StorageKeys.homeStyle) != nil
        )
        storeRecentsPromo(state)
        recentsPromoPendingAtLaunch = state == .pending
    }

    /// Home showed a loaded list.
    func noteHomeLoadedForRecentsPromo() {
        guard let recentsPromo else { return }
        let next = RecentsPromoPolicy.afterHomeLoaded(recentsPromo)
        if next != recentsPromo { storeRecentsPromo(next) }
    }

    /// The sheet is on screen, or a Home style was chosen: never offer it again.
    func finishRecentsPromo() {
        guard recentsPromo != .done else { return }
        storeRecentsPromo(.done)
    }

    private func storeRecentsPromo(_ state: RecentsPromoState) {
        recentsPromo = state
        defaults.set(state.wireValue, forKey: StorageKeys.recentsPromo)
    }

    func setHideUserDirectoryPrefix(_ value: Bool) {
        hideUserDirectoryPrefix = value
        defaults.set(value, forKey: StorageKeys.hideUserDirectoryPrefix)
    }

    func setShowsWorktrees(_ value: Bool) {
        showsWorktrees = value
        defaults.set(value, forKey: StorageKeys.showsWorktrees)
    }

    func setSessionRowStyle(_ value: HomeSessionRowStyle) {
        sessionRowStyle = value
        defaults.set(value.wireValue, forKey: StorageKeys.sessionRowStyle)
    }

    func lastHomeHiddenAtEpochMs() -> Int64? {
        guard defaults.object(forKey: StorageKeys.lastHomeHiddenAtEpochMs) != nil else {
            return nil
        }
        return defaults.object(forKey: StorageKeys.lastHomeHiddenAtEpochMs) as? Int64
            ?? Int64(defaults.integer(forKey: StorageKeys.lastHomeHiddenAtEpochMs))
    }

    func setLastHomeHiddenAtEpochMs(_ value: Int64?) {
        if let value {
            defaults.set(value, forKey: StorageKeys.lastHomeHiddenAtEpochMs)
        } else {
            defaults.removeObject(forKey: StorageKeys.lastHomeHiddenAtEpochMs)
        }
    }

    func setRecentWindowHours(_ value: Int) {
        let sanitized = HomeSessionLadder.sanitizeWindowHours(value)
        recentWindowHours = sanitized
        defaults.set(sanitized, forKey: StorageKeys.recentWindowHours)
    }

    func clear() {
        defaults.removeObject(forKey: StorageKeys.showSessionListOnHome)
        defaults.removeObject(forKey: StorageKeys.hideUserDirectoryPrefix)
        defaults.removeObject(forKey: StorageKeys.recentWindowHours)
        defaults.removeObject(forKey: StorageKeys.lastHomeHiddenAtEpochMs)
        defaults.removeObject(forKey: StorageKeys.sessionListProjectPickerEnabled)
        defaults.removeObject(forKey: StorageKeys.showsWorktrees)
        defaults.removeObject(forKey: StorageKeys.sessionRowStyle)
        defaults.removeObject(forKey: StorageKeys.homeStyle)
        defaults.removeObject(forKey: StorageKeys.recentsPromo)
        recentsPromo = nil
        recentsPromoPendingAtLaunch = false
        hideUserDirectoryPrefix = true
        showsWorktrees = true
        sessionRowStyle = HomeSessionRowStyle.defaultStyle
        homeStyle = HomeStyle.defaultStyle
        recentWindowHours = RecentWindow.defaultHours
    }
}
