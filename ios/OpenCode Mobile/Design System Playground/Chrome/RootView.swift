import DesignSystemKit
import SwiftUI

/// The top bar, the style controls, the current page and the area bar, all from the library.
struct RootView: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        if case let .screen(id) = model.page { ScreenPage(id: id).id(id) } else { browser }
    }

    private var browser: some View {
        @Bindable var model = model
        return DSScreenScaffold(scrolls: false) {
            VStack(spacing: 0) {
                StyleChips().dsScreenBleed().padding(.vertical, theme.space.sm)
                DSDivider()
                page.frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .dsScreenBleed()
        } topBar: {
            DSTopBar(
                title, leading: model.page == nil ? .none : .back, leadingLabel: "Back", onLeading: { model.page = nil },
                actionsContent: { ThemeMenus() }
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

    private var title: String {
        if case let .component(id) = model.page { model.library.catalog.component(id)?.title ?? id } else { model.area.title }
    }
}

/// Menus for the style's colour theme and for light and dark.
private struct ThemeMenus: View {
    @Environment(PlaygroundModel.self) private var model
    @State private var showsThemes = false
    @State private var showsModes = false

    var body: some View {
        DSIconButton(.palette, accessibilityLabel: "Colour theme", emphasis: .tertiary, size: .compact) { showsThemes = true }
            .dsMenu(isPresented: $showsThemes, sections: [model.style.themes.map { theme in
                .checked(theme.name, isOn: theme.id == model.themeID) { model.themeID = theme.id }
            }], dismissLabel: "Close")
        DSIconButton(model.mode.glyph, accessibilityLabel: "Light or dark", emphasis: .tertiary, size: .compact) { showsModes = true }
            .dsMenu(isPresented: $showsModes, sections: [PlaygroundModel.Mode.allCases.map { mode in
                .checked(mode.rawValue.capitalized, isOn: mode == model.mode) { model.mode = mode }
            }], dismissLabel: "Close")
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

private extension PlaygroundModel.Mode {
    var glyph: DSGlyph {
        switch self {
        case .system: .settings
        case .light: .sun
        case .dark: .moon
        }
    }
}
