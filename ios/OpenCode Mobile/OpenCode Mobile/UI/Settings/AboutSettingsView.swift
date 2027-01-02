import SwiftUI
import UIKit

/// Settings › About (#1250): the version, the source link, Support us and Developer Tools.
struct AboutSettingsView: View {
    var version: String = AppVersion.current().version
    var build: String = AppVersion.current().build
    /// Set when shown as the trailing root of the tablet Settings split view.
    var detailControl: OpenCodeSplitPaneDetailControl? = nil
    @Environment(\.externalOpener) private var externalOpener
    @State private var showDeveloperTools = false
    @State private var showSupportUs = false

    /// One row for both numbers: "1.2.3 (45)". Tapping the row copies it.
    static func versionLabel(version: String, build: String) -> String {
        "\(version) (\(build))"
    }

    var body: some View {
        let versionLabel = Self.versionLabel(version: version, build: build)
        SettingsSubscreen(
            title: "settings.about.title",
            detailControl: detailControl,
            contentIdentifier: "settingsAboutContent"
        ) {
            OpenCodeListItem(
                title: "settings.version",
                subtitle: .verbatim(versionLabel),
                style: .card,
                startDecorator: .icon(.description, accessibilityLabel: "settings.version"),
                action: { UIPasteboard.general.string = versionLabel }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settings.version")

            OpenCodeListItem(
                title: "settings.source_code.title",
                subtitle: "settings.source_code.subtitle",
                style: .card,
                startDecorator: .icon(.code, accessibilityLabel: "settings.source_code.title"),
                accessory: .disclosure,
                action: { externalOpener.request(.web(SourceCode.url)) }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsSourceCode")

            OpenCodeListItem(
                title: "settings.support_us.title",
                subtitle: "settings.support_us.subtitle",
                style: .card,
                startDecorator: .icon(.heart, accessibilityLabel: "settings.support_us.title"),
                accessory: .disclosure,
                action: {
                    log(ProductAnalytics.Action.settingsOpenSupportUs)
                    showSupportUs = true
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settings.supportUs")

            SettingsDeveloperToolsRow(selected: false, action: { showDeveloperTools = true })
        }
        // Pushed inside About's own stack, also in the split's detail pane.
        .navigationDestination(isPresented: $showDeveloperTools) {
            DeveloperToolsView()
        }
        .navigationDestination(isPresented: $showSupportUs) {
            SupportUsView()
        }
        .task {
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.settingsAbout,
                presentation: ProductAnalytics.Presentation.route
            )
        }
    }

    private func log(_ actionId: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.settingsAbout,
            actionId: actionId
        )
    }
}

/// The Developer Tools row: in About, and pinned atop the Settings root when Developer Tools ›
/// Show at top of Settings is on. Developer Tools rows are developer-only and stay English.
struct SettingsDeveloperToolsRow: View {
    let selected: Bool
    let action: () -> Void

    var body: some View {
        OpenCodeListItem(
            title: .verbatim("Developer Tools"),
            subtitle: .verbatim("Gallery, playground, and flags"),
            selected: selected,
            style: .card,
            startDecorator: .icon(.terminal, accessibilityLabel: .verbatim("Developer Tools")),
            accessory: .disclosure,
            action: action
        )
        .padding(.horizontal, 16)
        .accessibilityIdentifier("settings.developerTools")
    }
}

#Preview {
    NavigationStack {
        AboutSettingsView(version: "1.2.3", build: "45")
    }
    .openCodeTheme()
}
