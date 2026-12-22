import SwiftUI

/// Settings › Privacy & security (#1250): App Lock, Analytics & crash reports, Privacy Policy.
struct PrivacySecuritySettingsView: View {
    /// Set when shown as the trailing root of the tablet Settings split view.
    var detailControl: OpenCodeSplitPaneDetailControl? = nil
    @Environment(\.externalOpener) private var externalOpener
    @State private var analyticsConsentPreferences = AnalyticsConsentPreferences.shared
    @State private var appLockPreferences = AppLockPreferences.shared
    private let appLockAuthenticator: any AppLockAuthenticating = LocalAuthenticationAppLockAuthenticator()

    var body: some View {
        SettingsSubscreen(
            title: "settings.privacy_security.title",
            detailControl: detailControl,
            contentIdentifier: "settingsPrivacySecurityContent"
        ) {
            OpenCodeListItem(
                title: "settings.app_lock.title",
                subtitle: appLockSubtitle,
                style: .card,
                startDecorator: .icon(.lock, accessibilityLabel: "settings.app_lock.title"),
                accessory: .toggle(
                    isOn: Binding(
                        get: { appLockPreferences.enabled },
                        set: { newValue in
                            guard !newValue || appLockAuthenticator.canAuthenticate() else { return }
                            appLockPreferences.setEnabled(newValue)
                            log(ProductAnalytics.Action.settingsToggleAppLock)
                        }
                    ),
                    accessibilityLabel: "settings.app_lock.title"
                )
            )
            .padding(.horizontal, 16)

            OpenCodeListItem(
                title: "settings.analytics.title",
                subtitle: "settings.analytics.subtitle",
                style: .card,
                startDecorator: .icon(.description, accessibilityLabel: "settings.analytics.label"),
                accessory: .toggle(
                    isOn: Binding(
                        get: { analyticsConsentPreferences.productAnalyticsConsented },
                        set: { newValue in
                            // Log after applying consent: opting out is dropped by the gate
                            // rather than reported. Goes through the observability seam so
                            // Crashlytics and automatic Analytics follow the switch right away.
                            OpenCodeReleaseObservability.setProductAnalyticsConsented(newValue)
                            log(ProductAnalytics.Action.settingsToggleProductAnalytics)
                        }
                    ),
                    accessibilityLabel: "settings.analytics.label"
                )
            )
            .padding(.horizontal, 16)

            OpenCodeListItem(
                title: "settings.privacy_policy.title",
                subtitle: "settings.privacy_policy.subtitle",
                style: .card,
                startDecorator: .icon(.description, accessibilityLabel: "settings.privacy_policy.title"),
                accessory: .disclosure,
                action: {
                    log(ProductAnalytics.Action.settingsOpenPrivacyPolicy)
                    externalOpener.request(.web(PrivacyPolicy.url))
                }
            )
            .padding(.horizontal, 16)
        }
        .task {
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.settingsPrivacySecurity,
                presentation: ProductAnalytics.Presentation.route
            )
        }
    }

    private var appLockSubtitle: OpenCodeText {
        appLockAuthenticator.canAuthenticate()
            ? "settings.app_lock.subtitle_available"
            : "settings.app_lock.subtitle_unavailable"
    }

    private func log(_ actionId: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.settingsPrivacySecurity,
            actionId: actionId
        )
    }
}

#Preview {
    NavigationStack {
        PrivacySecuritySettingsView()
    }
    .openCodeTheme()
}
