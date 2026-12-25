import DesignSystemKit
import SwiftUI

/// The sample screens of `shared/design-system/screens.md`, opened with `-dsPage screen:<id>`.
enum SampleScreen: String, CaseIterable, Identifiable {
    case signIn, home, route, stats, settings, overlays
    case refLinear, refSpotify, refWise

    enum Group: String, CaseIterable {
        case samples = "Sample screens"
        case reference = "Reference screens"
    }

    var id: String { rawValue }

    var group: Group {
        switch self {
        case .signIn, .home, .route, .stats, .settings, .overlays: .samples
        case .refLinear, .refSpotify, .refWise: .reference
        }
    }

    var title: String {
        switch self {
        case .signIn: "Sign in"
        case .home: "Routes"
        case .route: "Route detail"
        case .stats: "Stats"
        case .settings: "Settings"
        case .overlays: "Overlays"
        case .refLinear: "Project page"
        case .refSpotify: "Playlist"
        case .refWise: "Cards"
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
        case .refLinear: "Made for Linear, dark. Dense plain rows under pill tabs."
        case .refSpotify: "Made for Spotify, dark. A cover, round actions, chips and tracks."
        case .refWise: "Made for Wise, light. One card, three actions and a floating bar."
        }
    }

    /// `isInPlace` draws the overlay inside the view and not over the window, so what is around it stays in reach.
    @ViewBuilder func view(overlay: SampleOverlay = .bottomSheet, isInPlace: Bool = false) -> some View {
        switch self {
        case .signIn: SignInScreen()
        case .home: HomeScreen()
        case .route: RouteScreen()
        case .stats: StatsScreen()
        case .settings: SettingsScreen()
        case .overlays: if isInPlace { OverlaysScreen(overlay: overlay) } else { RouteScreen(start: overlay) }
        case .refLinear: ProjectScreen()
        case .refSpotify: PlaylistScreen()
        case .refWise: CardsScreen()
        }
    }
}

struct ScreensPage: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        PageScroll {
            ForEach(SampleScreen.Group.allCases, id: \.self) { group in
                DSListGroup(header: group.rawValue) {
                    ForEach(SampleScreen.allCases.filter { $0.group == group }) { screen in
                        DSListItem(screen.title, subtitle: screen.summary, lines: .three, trailing: .chevron, action: {
                            model.page = .screen(screen.id)
                        })
                    }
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
        let screen = parts.first.flatMap(SampleScreen.init)
        let overlay = parts.last.flatMap(SampleOverlay.init) ?? .bottomSheet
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
                if screen == .overlays {
                    DSChips(
                        SampleOverlay.allCases.map { DSInputOption($0, label: $0.title) },
                        selection: Binding { overlay } set: { if let next = $0 { model.page = .screen("overlays:\(next)") } },
                        accessibilityLabel: "Overlay"
                    )
                    .padding(.horizontal, theme.space.sm)
                    .padding(.bottom, theme.space.xs)
                }
                DSDivider()
            }
            if let screen {
                screen.view(overlay: overlay, isInPlace: !model.isCapturing)
                    .defaultScrollAnchor(model.startAnchor)
            } else {
                DSText("There is no screen \"\(id)\".", tone: .danger)
            }
        }
        .background { theme.colors.bg.ignoresSafeArea() }
    }
}
