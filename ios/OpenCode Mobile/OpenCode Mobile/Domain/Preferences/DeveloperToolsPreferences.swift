import Foundation
import Observation

/// Device-local Developer Tools choices. "Show at top of Settings" pins the Developer Tools
/// row as the first row of the Settings root (#1250). Off until turned on.
@Observable
final class DeveloperToolsPreferences {
    static let shared = DeveloperToolsPreferences()

    private enum StorageKeys {
        static let pinInSettings = "pinDeveloperToolsInSettings"
    }

    private let defaults: UserDefaults
    private(set) var pinInSettings: Bool

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        pinInSettings = defaults.bool(forKey: StorageKeys.pinInSettings)
    }

    func setPinInSettings(_ value: Bool) {
        guard pinInSettings != value else { return }
        pinInSettings = value
        defaults.set(value, forKey: StorageKeys.pinInSettings)
    }

    func clear() {
        defaults.removeObject(forKey: StorageKeys.pinInSettings)
        pinInSettings = false
    }
}
