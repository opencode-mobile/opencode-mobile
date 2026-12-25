import DesignSystemKit
import SwiftUI

/// The sample screens of `shared/design-system/screens.md`, opened with `-dsPage screen:<id>`.
enum SampleScreen: String, CaseIterable, Identifiable {
    case signIn, home, route, stats, settings, overlays

    var id: String { rawValue }

    var title: String {
        switch self {
        case .signIn: "Sign in"
        case .home: "Routes"
        case .route: "Route detail"
        case .stats: "Stats"
        case .settings: "Settings"
        case .overlays: "Overlays"
        }
    }

    var summary: String {
        switch self {
        case .signIn: "A form with an error, a notice and two ways in."
        case .home: "The first tab: search, filters, cards and a list."
        case .route: "One walk: a picture, numbers, stops and details."
        case .stats: "Numbers, progress and an empty part."
        case .settings: "Every kind of control on one page."
        case .overlays: "The route screen with one overlay open."
        }
    }

    /// `isInPlace` keeps overlays inside the view, for screens side by side.
    @ViewBuilder func view(overlay: SampleOverlay = .bottomSheet, isInPlace: Bool = false) -> some View {
        switch self {
        case .signIn: SignInScreen()
        case .home: HomeScreen()
        case .route: RouteScreen()
        case .stats: StatsScreen()
        case .settings: SettingsScreen()
        case .overlays: OverlaysScreen(start: overlay, isInPlace: isInPlace)
        }
    }
}

struct ScreensPage: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        PageScroll {
            DSListGroup {
                ForEach(SampleScreen.allCases) { screen in
                    DSListItem(screen.title, subtitle: screen.summary, lines: .three, trailing: .chevron, action: {
                        model.page = .screen(screen.id)
                    })
                }
            }
        }
    }
}

/// A sample screen with nothing of the playground on it but a bar above, which captures leave out.
struct ScreenPage: View {
    /// A screen, or a screen and the overlay to open: `overlays:menu`.
    let id: String
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let parts = id.split(separator: ":").map(String.init)
        VStack(spacing: 0) {
            if !model.isCapturing {
                HStack(spacing: theme.space.sm) {
                    DSIconButton(.arrowLeft, accessibilityLabel: "Back to the playground", emphasis: .tertiary, size: .compact) {
                        model.page = nil
                    }
                    StyleChips()
                }
                .padding(.horizontal, theme.space.sm)
                .padding(.vertical, theme.space.xs)
                DSDivider()
            }
            if let screen = parts.first.flatMap(SampleScreen.init) {
                screen.view(overlay: parts.last.flatMap(SampleOverlay.init) ?? .bottomSheet)
                    .defaultScrollAnchor(model.startAnchor)
            } else {
                DSText("There is no screen \"\(id)\".", tone: .danger)
            }
        }
        .background { theme.colors.bg.ignoresSafeArea() }
    }
}
