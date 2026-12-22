import SwiftUI
import UIKit

/// Settings › About (#1250): the version, links about the project, and Developer Tools.
struct AboutSettingsView: View {
    var version: String = AppVersion.current().version
    var build: String = AppVersion.current().build
    /// Set when shown as the trailing root of the tablet Settings split view.
    var detailControl: OpenCodeSplitPaneDetailControl? = nil
    @Environment(\.externalOpener) private var externalOpener
    @State private var showDeveloperTools = false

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
                title: "settings.rate_app.title",
                subtitle: "settings.rate_app.subtitle",
                style: .card,
                startDecorator: .icon(.rateReview, accessibilityLabel: "settings.rate_app.title"),
                accessory: .disclosure,
                action: {
                    log(ProductAnalytics.Action.settingsRateApp)
                    externalOpener.request(.web(SupportLinks.appStoreReview))
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settings.rateApp")

            OpenCodeListItem(
                title: "settings.star_on_github.title",
                subtitle: .verbatim(SourceCode.repository),
                style: .card,
                startDecorator: .icon(.star, accessibilityLabel: "settings.star_on_github.title"),
                accessory: .disclosure,
                action: {
                    log(ProductAnalytics.Action.settingsStarOnGitHub)
                    externalOpener.request(.web(SupportLinks.gitHub))
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settings.starOnGitHub")

            OpenCodeListItem(
                title: "settings.follow_on_x.title",
                subtitle: .verbatim(SupportLinks.xHandle),
                style: .card,
                startDecorator: .icon(.atSign, accessibilityLabel: "settings.follow_on_x.title"),
                accessory: .disclosure,
                action: {
                    log(ProductAnalytics.Action.settingsFollowOnX)
                    externalOpener.request(.web(SupportLinks.xProfile))
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settings.followOnX")

            SettingsDeveloperToolsRow(selected: false, action: { showDeveloperTools = true })
        }
        // Pushed inside About's own stack, also in the split's detail pane.
        .navigationDestination(isPresented: $showDeveloperTools) {
            DeveloperToolsView()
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
