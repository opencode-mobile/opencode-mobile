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
        let selected: Bool
    }

    let followsDevice: Bool
    let deviceSubtitle: OpenCodeText
    let rows: [Row]
    /// Set when the chosen language differs from the one this launch runs in.
    let relaunchNotice: OpenCodeText?
}

/// Screen Model for the Language screen. A choice is stored right away; iOS applies an
/// app's language when it launches, so the screen says to reopen the app.
@MainActor
@Observable
final class LanguageSettingsViewModel {
    private let preferences: AppLanguagePreferences

    init(preferences: AppLanguagePreferences = .shared) {
        self.preferences = preferences
    }

    /// Derived from the preferences, so it follows a choice made anywhere.
    var state: LanguageSettingsState {
        Self.makeState(preferences: preferences)
    }

    func setFollowsDevice(_ followsDevice: Bool) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.settingsLanguage,
            actionId: ProductAnalytics.Action.languageToggleDevice,
            parameters: [ProductAnalytics.Param.mode: followsDevice ? "device" : "app"]
        )
        // Turning it off pins the language in use now, so nothing changes yet.
        preferences.setChosenLanguage(followsDevice ? nil : preferences.effectiveLanguage)
    }

    func select(_ language: String) {
        guard preferences.chosenLocalization != nil else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.settingsLanguage,
            actionId: ProductAnalytics.Action.languageSelect,
            parameters: [ProductAnalytics.Param.language: language]
        )
        preferences.setChosenLanguage(language)
    }

    static func makeState(preferences: AppLanguagePreferences) -> LanguageSettingsState {
        let store = preferences.store
        let running = store.runningLocalization
        let effective = preferences.effectiveLanguage
        let displayLocale = Locale(identifier: running)

        let rows = store.shippedLocalizations
            .map { id in
                LanguageSettingsState.Row(
                    id: id,
                    title: AppLanguageRules.nativeName(id),
                    subtitle: AppLanguageRules.name(id, in: running),
                    selected: id == effective
                )
            }
            .sorted {
                $0.subtitle.compare($1.subtitle, options: [.caseInsensitive], range: nil, locale: displayLocale)
                    == .orderedAscending
            }

        return LanguageSettingsState(
            followsDevice: preferences.chosenLocalization == nil,
            deviceSubtitle: deviceSubtitle(preferences.deviceLanguage),
            rows: rows,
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
