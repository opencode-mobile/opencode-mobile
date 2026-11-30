import Foundation
import Observation

/// Where the app's language setting lives (#1162).
///
/// iOS fixes an app's language when it launches, so a choice is stored and takes
/// effect on the next launch. It is kept in the app's own `AppleLanguages` default,
/// the same value the system per-app language screen (Settings → app → Language)
/// writes, so the two always agree.
protocol AppLanguageStore: AnyObject {
    /// Localizations the app ships, such as `en`, `de`, `pt-BR`, `zh-Hans`.
    var shippedLocalizations: [String] { get }
    /// The device's preferred languages, most preferred first, ignoring the app's choice.
    var devicePreferredLanguages: [String] { get }
    /// The localization this process runs in, fixed at launch.
    var runningLocalization: String { get }
    /// The language chosen for the app, or `nil` to follow the device.
    var chosenLanguage: String? { get }
    func setChosenLanguage(_ language: String?)
}

/// Pure rules for the Language setting, shared by the Screen Model and Settings.
nonisolated enum AppLanguageRules {
    static let fallbackLocalization = "en"

    /// The device's language as the app sees it.
    struct DeviceLanguage: Equatable, Sendable {
        /// The device's most preferred language, such as `pl-PL`.
        let preferred: String
        /// The shipped localization the app uses when it follows the device.
        let resolved: String
        /// False when none of the device's languages ships, so the app falls back to English.
        let isAvailable: Bool
    }

    static func deviceLanguage(preferences: [String], shipped: [String]) -> DeviceLanguage {
        let preferred = preferences.first ?? fallbackLocalization
        let matched = Bundle.preferredLocalizations(from: shipped, forPreferences: preferences).first
        // preferredLocalizations falls back to a shipped language even when no preference
        // matches; only a language the device actually lists counts as available.
        if let matched, preferences.contains(where: { languageCode($0) == languageCode(matched) }) {
            return DeviceLanguage(preferred: preferred, resolved: matched, isAvailable: true)
        }
        return DeviceLanguage(preferred: preferred, resolved: fallbackLocalization, isAvailable: false)
    }

    /// The shipped localization a stored choice maps to, or `nil` when it ships no longer.
    /// The system screen may store a regional tag such as `de-PL`.
    static func shippedLocalization(for choice: String, shipped: [String]) -> String? {
        if shipped.contains(choice) { return choice }
        let matched = Bundle.preferredLocalizations(from: shipped, forPreferences: [choice]).first
        guard let matched, languageCode(matched) == languageCode(choice) else { return nil }
        return matched
    }

    /// A device language without its region ("pl-PL" is "pl"), keeping a script
    /// ("zh-Hant-TW" is "zh-Hant"): the setting names languages, not regions.
    static func withoutRegion(_ identifier: String) -> String {
        // Components keep only what the tag says; `Locale.language` would infer a script.
        let language = Locale.Components(identifier: identifier).languageComponents
        guard let code = language.languageCode?.identifier else { return identifier }
        guard let script = language.script?.identifier else { return code }
        return "\(code)-\(script)"
    }

    static func languageCode(_ identifier: String) -> String {
        Locale(identifier: identifier).language.languageCode?.identifier ?? identifier
    }

    /// A language's name in its own language, capitalised for that language ("Deutsch").
    static func nativeName(_ identifier: String) -> String {
        let locale = Locale(identifier: identifier)
        return capitalizingFirstLetter(locale.localizedString(forIdentifier: identifier) ?? identifier, locale: locale)
    }

    /// A language's name in another language ("German" in English).
    static func name(_ identifier: String, in displayLanguage: String) -> String {
        let locale = Locale(identifier: displayLanguage)
        return capitalizingFirstLetter(locale.localizedString(forIdentifier: identifier) ?? identifier, locale: locale)
    }

    /// Locale data names some languages in lower case ("français"). Only the first letter
    /// is raised: `capitalized` would also raise "(simplifié)".
    private static func capitalizingFirstLetter(_ name: String, locale: Locale) -> String {
        name.prefix(1).uppercased(with: locale) + name.dropFirst()
    }
}

/// `AppLanguageStore` over the app's `AppleLanguages` default.
final class UserDefaultsAppLanguageStore: AppLanguageStore {
    private static let key = "AppleLanguages"
    /// The device's languages from the last launch that followed the device.
    private static let deviceLanguagesKey = "language.device_languages"

    private let defaults: UserDefaults
    private let bundle: Bundle
    /// The preferences application id the choice lives under: this app, or a test suite.
    private let applicationID: CFString
    /// The device's languages, or `nil` when this launch runs with a choice and none were
    /// saved before.
    private let launchDeviceLanguages: [String]?

    init(
        defaults: UserDefaults = .standard,
        bundle: Bundle = .main,
        applicationID: CFString = kCFPreferencesCurrentApplication,
        launchPreferredLanguages: [String] = Locale.preferredLanguages
    ) {
        self.defaults = defaults
        self.bundle = bundle
        self.applicationID = applicationID
        // An app can't read the device's languages while it has its own: iOS then reports
        // only the app's choice. Save them on launches that follow the device instead.
        if Self.storedChoice(applicationID: applicationID) == nil {
            defaults.set(launchPreferredLanguages, forKey: Self.deviceLanguagesKey)
            launchDeviceLanguages = launchPreferredLanguages
        } else {
            launchDeviceLanguages = defaults.stringArray(forKey: Self.deviceLanguagesKey)
        }
    }

    var shippedLocalizations: [String] {
        bundle.localizations.filter { $0 != "Base" }
    }

    var devicePreferredLanguages: [String] {
        launchDeviceLanguages ?? Locale.preferredLanguages
    }

    var runningLocalization: String {
        bundle.preferredLocalizations.first ?? AppLanguageRules.fallbackLocalization
    }

    var chosenLanguage: String? {
        Self.storedChoice(applicationID: applicationID)
    }

    func setChosenLanguage(_ language: String?) {
        if let language {
            defaults.set([language], forKey: Self.key)
        } else {
            defaults.removeObject(forKey: Self.key)
        }
    }

    /// Only the app's own value. `UserDefaults.array(forKey:)` and
    /// `CFPreferencesCopyAppValue` fall through to the device's languages.
    private static func storedChoice(applicationID: CFString) -> String? {
        let value = CFPreferencesCopyValue(
            key as CFString,
            applicationID,
            kCFPreferencesCurrentUser,
            kCFPreferencesAnyHost
        )
        return (value as? [String])?.first
    }
}

/// The app's language choice, observable so Settings updates its Language row as the
/// choice changes (the Language screen can sit beside it in the tablet split).
@MainActor
@Observable
final class AppLanguagePreferences {
    static let shared = AppLanguagePreferences(store: UserDefaultsAppLanguageStore())

    @ObservationIgnored let store: any AppLanguageStore
    /// The stored choice as the store returns it; `nil` follows the device.
    private(set) var chosenLanguage: String?

    init(store: any AppLanguageStore) {
        self.store = store
        chosenLanguage = store.chosenLanguage
    }

    func setChosenLanguage(_ language: String?) {
        store.setChosenLanguage(language)
        // Kept as written: the defaults domain may not show the write until it syncs.
        chosenLanguage = language
    }

    /// The chosen language as a shipped localization, or `nil` while following the device.
    var chosenLocalization: String? {
        chosenLanguage.flatMap {
            AppLanguageRules.shippedLocalization(for: $0, shipped: store.shippedLocalizations)
        }
    }

    var deviceLanguage: AppLanguageRules.DeviceLanguage {
        AppLanguageRules.deviceLanguage(
            preferences: store.devicePreferredLanguages,
            shipped: store.shippedLocalizations
        )
    }

    /// The language the app uses from its next launch.
    var effectiveLanguage: String {
        chosenLocalization ?? deviceLanguage.resolved
    }

    /// Subtitle for the Language row in Settings.
    var summary: OpenCodeText {
        let name = AppLanguageRules.nativeName(effectiveLanguage)
        guard chosenLocalization == nil else { return .verbatim(name) }
        return OpenCodeText(LocalizedStringResource(
            "language.device_summary",
            defaultValue: "Device language · \(name)",
            comment: "Settings Language row subtitle while the app follows the device. The argument is a language name in its own language, such as Deutsch."
        ))
    }
}
