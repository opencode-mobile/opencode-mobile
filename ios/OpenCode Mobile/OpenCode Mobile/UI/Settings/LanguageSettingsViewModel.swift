import Foundation
import Observation

/// What the Language screen shows (#1162).
struct LanguageSettingsState: Equatable {
    struct Row: Equatable, Identifiable {
        /// Shipped localization, such as `pt-BR`.
        let id: String
        /// The name in its own language ("Deutsch"); shown verbatim.
        let title: String
        /// The name in the language the app runs in ("German"); shown verbatim.
        let subtitle: String
        /// The name in English, so a search in English finds it in any app language.
        let englishName: String
        /// The row's radio is on: a chosen language. While following the device, that option is on instead.
        let selected: Bool

        /// `foldedQuery` (already folded) is part of one of the names or the identifier.
        func matches(_ foldedQuery: String) -> Bool {
            foldedQuery.isEmpty
                || [title, subtitle, englishName, id].contains { LanguageSettingsState.fold($0).contains(foldedQuery) }
        }
    }

    /// "Use device language" is selected: no language is chosen.
    let followsDevice: Bool
    let deviceSubtitle: OpenCodeText
    /// Every shipped language, sorted by its own name so the order is the same in every app language.
    let rows: [Row]
    /// The search text as typed.
    let query: String
    /// Set when the chosen language differs from the one this launch runs in.
    let relaunchNotice: OpenCodeText?

    /// True while a search is typed: only matching languages show, without "Use device language".
    var searching: Bool { !Self.fold(query.trimmingCharacters(in: .whitespacesAndNewlines)).isEmpty }

    /// The rows to show: every language, or the ones matching `query`.
    var visibleRows: [Row] {
        let folded = Self.fold(query.trimmingCharacters(in: .whitespacesAndNewlines))
        return rows.filter { $0.matches(folded) }
    }

    /// Lowercased, without accents: "Español" and "espanol" match. Android folds the same way.
    static func fold(_ text: String) -> String {
        text.folding(options: [.caseInsensitive, .diacriticInsensitive], locale: nil)
    }
}

/// Screen Model for the Language screen. A choice is stored right away; iOS applies an
/// app's language when it launches, so the screen says to reopen the app.
@MainActor
@Observable
final class LanguageSettingsViewModel {
    private let preferences: AppLanguagePreferences
    /// The search text; kept here so a pick leaves the search as it was.
    var query = ""

    init(preferences: AppLanguagePreferences = .shared) {
        self.preferences = preferences
    }

    /// Derived from the preferences, so it follows a choice made anywhere.
    var state: LanguageSettingsState {
        Self.makeState(preferences: preferences, query: query)
    }

    /// Follows the device again: the "Use device language" option.
    func useDeviceLanguage() {
        guard preferences.chosenLocalization != nil else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.settingsLanguage,
            actionId: ProductAnalytics.Action.languageToggleDevice,
            parameters: [ProductAnalytics.Param.mode: "device"]
        )
        preferences.setChosenLanguage(nil)
    }

    /// Chooses `language`, also when the app follows the device and it is the language in use.
    func select(_ language: String) {
        guard preferences.chosenLocalization != language,
              preferences.store.shippedLocalizations.contains(language)
        else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.settingsLanguage,
            actionId: ProductAnalytics.Action.languageSelect,
            parameters: [ProductAnalytics.Param.language: language]
        )
        preferences.setChosenLanguage(language)
    }

    static func makeState(preferences: AppLanguagePreferences, query: String = "") -> LanguageSettingsState {
        let store = preferences.store
        let running = store.runningLocalization
        let effective = preferences.effectiveLanguage
        let followsDevice = preferences.chosenLocalization == nil
        // One order for every app language, so choosing a language doesn't move its row.
        let sortLocale = Locale(identifier: "en")

        let rows = store.shippedLocalizations
            .map { id in
                LanguageSettingsState.Row(
                    id: id,
                    title: AppLanguageRules.nativeName(id),
                    subtitle: AppLanguageRules.name(id, in: running),
                    englishName: AppLanguageRules.name(id, in: "en"),
                    selected: !followsDevice && id == effective
                )
            }
            .sorted {
                $0.title.compare($1.title, options: [.caseInsensitive], range: nil, locale: sortLocale)
                    == .orderedAscending
            }

        return LanguageSettingsState(
            followsDevice: followsDevice,
            deviceSubtitle: deviceSubtitle(preferences.deviceLanguage),
            rows: rows,
            query: query,
            relaunchNotice: effective == running ? nil : relaunchNotice(effective)
        )
    }

    private static func deviceSubtitle(_ device: AppLanguageRules.DeviceLanguage) -> OpenCodeText {
        if device.isAvailable {
            let name = AppLanguageRules.nativeName(device.resolved)
            return OpenCodeText(LocalizedStringResource(
                "language.use_device.subtitle",
                defaultValue: "Device: \(name)",
                comment: "Under Use device language. The argument is the device's language name in its own language, such as Deutsch."
            ))
        }
        let name = AppLanguageRules.nativeName(AppLanguageRules.withoutRegion(device.preferred))
        return OpenCodeText(LocalizedStringResource(
            "language.use_device.unavailable",
            defaultValue: "\(name) isn't available yet, so the app uses English",
            comment: "Under Use device language when the app is not translated into the device's language. The argument is that language's name in its own language."
        ))
    }

    private static func relaunchNotice(_ language: String) -> OpenCodeText {
        let name = AppLanguageRules.nativeName(language)
        return OpenCodeText(LocalizedStringResource(
            "language.relaunch_notice",
            defaultValue: "Close and reopen the app to switch to \(name).",
            comment: "iOS only. Shown after choosing a language: iOS applies an app's language when it launches. The argument is a language name in its own language."
        ))
    }
}
