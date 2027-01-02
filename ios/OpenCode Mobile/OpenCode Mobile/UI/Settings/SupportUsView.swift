import SwiftUI

/// Settings › About › Support us (#1430): the store page, the GitHub repository and the
/// developer's X profile. Opening it ends the one-time popup, which only leads here.
struct SupportUsView: View {
    @Environment(\.externalOpener) private var externalOpener

    var body: some View {
        SettingsSubscreen(
            title: "settings.support_us.title",
            detailControl: nil,
            contentIdentifier: "settingsSupportUsContent"
        ) {
            VStack(spacing: 16) {
                AppMark(size: 72)
                Text("support_us.body")
                    .font(OpenCodeTypography.body)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 40)
            .padding(.vertical, 24)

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
        }
        .task {
            SupportPromptPreferences.shared.finish()
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.settingsSupportUs,
                presentation: ProductAnalytics.Presentation.route
            )
        }
    }

    private func log(_ actionId: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.settingsSupportUs,
            actionId: actionId
        )
    }
}

/// The app icon as a rounded tile. Decorative.
struct AppMark: View {
    let size: CGFloat

    var body: some View {
        Image(.appMark)
            .resizable()
            .frame(width: size, height: size)
            // Close to the corner both launchers give the icon.
            .clipShape(RoundedRectangle(cornerRadius: size * 0.23, style: .continuous))
            .accessibilityHidden(true)
    }
}

#Preview {
    NavigationStack {
        SupportUsView()
    }
    .openCodeTheme()
}
