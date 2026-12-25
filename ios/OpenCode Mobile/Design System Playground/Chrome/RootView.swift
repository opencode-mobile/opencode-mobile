import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The top bar, the style controls, the current page and the area bar, all from the library.
struct RootView: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme
    @Environment(\.verticalSizeClass) private var height

    /// A phone on its side: everything above the page takes one line.
    private var isLow: Bool { height == .compact }

    var body: some View {
        if case let .screen(id) = model.page { ScreenPage(id: id).id(id) } else { browser }
    }

    private var browser: some View {
        DSScreenScaffold(scrolls: false) {
            VStack(spacing: 0) {
                if !isLow {
                    StyleChips().dsScreenBleed().padding(.vertical, theme.space.sm)
                    DSDivider()
                }
                page.frame(maxWidth: .infinity, maxHeight: .infinity)
            }
            .dsScreenBleed()
        } topBar: {
            if isLow { line } else { bar }
        } bottomBar: {
            DSTabBar(
                PlaygroundModel.Area.allCases.map { DSTabBarItem(id: $0, glyph: $0.glyph, label: $0.title) },
                selection: Binding { model.area } set: { model.open($0) }
            )
        }
    }

    private var bar: some View {
        DSTopBar(
            // A component page has its own title, and the room goes to the controls.
            model.page == nil ? model.area.title : nil, leading: model.page == nil ? .none : .back, leadingLabel: "Back",
            onLeading: { model.open(page: nil) },
            actionsContent: { ThemeControls() }
        )
    }

    private var line: some View {
        HStack(spacing: theme.space.sm) {
            if model.page != nil {
                DSIconButton(.arrowLeft, accessibilityLabel: "Back", emphasis: .tertiary, size: .compact) { model.open(page: nil) }
            } else if model.area == .compare, model.compare.isWide {
                CompareSubject()
            } else {
                DSText(model.area.title, role: .heading).fixedSize().accessibilityAddTraits(.isHeader)
            }
            StyleChips()
            ThemeControls()
        }
        .padding(.vertical, theme.space.xs)
        .dsScreenInset()
        .overlay(alignment: .bottom) { DSDivider() }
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
