import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The top bar, the style controls, the current page and the area bar, all from the library.
struct RootView: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        if case let .screen(id) = model.page { ScreenPage(id: id).id(id) } else { browser }
    }

    private var browser: some View {
        DSScreenScaffold(scrolls: false) {
            VStack(spacing: 0) {
                StyleChips().dsScreenBleed().padding(.vertical, theme.space.sm)
                DSDivider()
                page.frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .dsScreenBleed()
        } topBar: {
            DSTopBar(
                // A component page has its own title, and the room goes to the controls.
                model.page == nil ? model.area.title : nil, leading: model.page == nil ? .none : .back, leadingLabel: "Back",
                onLeading: { model.open(page: nil) },
                actionsContent: { ThemeControls() }
            )
        } bottomBar: {
            DSTabBar(
                PlaygroundModel.Area.allCases.map { DSTabBarItem(id: $0, glyph: $0.glyph, label: $0.title) },
                selection: Binding { model.area } set: { model.open($0) }
            )
        }
    }

    @ViewBuilder private var page: some View {
        switch (model.area, model.page) {
        case let (_, .component(id)): ComponentPage(id: id).id(id)
        case (.foundations, _): FoundationsPage()
        case (.components, _): ComponentsPage()
        case (.screens, _): ScreensPage()
        case (.compare, _): ComparePage()
        }
    }
}

private extension PlaygroundModel.Area {
    var title: String {
        switch self {
        case .foundations: "Foundations"
        case .components: "Components"
        case .screens: "Screens"
        case .compare: "Compare"
        }
    }

    var glyph: DSGlyph {
        switch self {
        case .foundations: .palette
        case .components: .grid
        case .screens: .home
        case .compare: .sliders
        }
    }
}
