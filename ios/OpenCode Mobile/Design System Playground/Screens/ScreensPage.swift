import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The sample screens of `shared/design-system/screens.md`, opened with `-dsPage screen:<id>`.
enum SampleScreen: String, CaseIterable, Identifiable {
    case signIn, home, route, stats, settings, overlays
    case refLinear, refSpotify, refWise, refHex

    enum Group: String, CaseIterable {
        case samples = "Sample screens"
        case reference = "Reference screens"
    }

    var id: String { rawValue }

    var group: Group {
        switch self {
        case .signIn, .home, .route, .stats, .settings, .overlays: .samples
        case .refLinear, .refSpotify, .refWise, .refHex: .reference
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
        case .refHex: "Talk"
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
        case .refHex: "Made for Hex, light. One large sentence between two quiet bars."
        }
    }

    /// Captures show the overlay as an app opens it, over the window. `start` is that overlay; without one it is
    /// drawn inside the page, which leaves the playground's controls in reach.
    @ViewBuilder func view(start: SampleOverlay?) -> some View {
        switch self {
        case .signIn: SignInScreen()
        case .home: HomeScreen()
        case .route: RouteScreen()
        case .stats: StatsScreen()
        case .settings: SettingsScreen()
        case .overlays: if let start { RouteScreen(start: start) } else { OverlaysScreen() }
        case .refLinear: ProjectScreen()
        case .refSpotify: PlaylistScreen()
        case .refWise: CardsScreen()
        case .refHex: TalkScreen()
        }
    }
}

struct ScreensPage: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        PageScroll(savedAs: "screens") {
            ForEach(SampleScreen.Group.allCases, id: \.self) { group in
                DSListGroup(header: group.rawValue) {
                    ForEach(SampleScreen.allCases.filter { $0.group == group }) { screen in
                        DSListItem(screen.title, subtitle: screen.summary, lines: .three, trailing: .chevron, action: {
                            model.open(page: .screen(screen.id))
                        })
                    }
                }
            }
        }
    }
}

/// A sample screen under the playground's controls, which captures leave out.
struct ScreenPage: View {
    let id: String
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme
    @Environment(\.verticalSizeClass) private var height

    /// A phone on its side: the controls take one line.
    private var isLow: Bool { height == .compact }

    var body: some View {
        let screen = SampleScreen(rawValue: id)
        VStack(spacing: 0) {
            if !model.isCapturing {
                controls(screen)
                DSDivider()
            }
            if let screen {
                let view = screen.view(start: model.isCapturing ? SampleOverlay.picked(in: model) : nil)
                    // At its end with `@1`.
                    .defaultScrollAnchor(model.startScreenful == 0 ? .topLeading : .bottomLeading)
                    // What a person does on the screen lasts as long as this. A change of style does not touch it.
                    .id(model.screenIdentity)
                // The controls above stay in use while the screen has something open.
                if model.isCapturing { view } else { view.dsOverlayHost() }
            } else {
                DSText("There is no screen \"\(id)\".", tone: .danger).frame(maxHeight: .infinity)
            }
        }
        .background { theme.colors.bg.ignoresSafeArea() }
    }

    private func controls(_ screen: SampleScreen?) -> some View {
        VStack(spacing: theme.space.xs) {
            HStack(spacing: theme.space.xs) {
                DSIconButton(.arrowLeft, accessibilityLabel: "Back to the playground", emphasis: .tertiary, size: .compact) {
                    model.open(page: nil)
                }
                if isLow { StyleChips() } else { Spacer(minLength: 0) }
                ThemeControls()
                DSButton("Reset", emphasis: .tertiary, size: .compact, leadingIcon: .refresh) { model.reset() }.fixedSize()
            }
            .padding(.horizontal, theme.space.sm)
            if !isLow { StyleChips().dsScreenBleed().dsScreenInset() }
            if screen == .overlays {
                DSChips(
                    SampleOverlay.allCases.map { DSInputOption($0, label: $0.title) },
                    selection: Binding { SampleOverlay.picked(in: model) } set: { model.pick(overlay: $0?.rawValue) },
                    accessibilityLabel: "Overlay"
                )
                .dsScreenBleed().dsScreenInset()
            }
        }
        .padding(.vertical, theme.space.xs)
    }
}
