import DesignSystemKit
import SwiftUI

/// The top bar, the style controls, the current page and the area bar.
struct RootView: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(spacing: 0) {
            TopBar()
            StyleBar()
            DSDivider()
            page.frame(maxWidth: .infinity, maxHeight: .infinity)
            DSDivider()
            AreaBar()
        }
        .background { theme.colors.bg.ignoresSafeArea() }
    }

    @ViewBuilder private var page: some View {
        switch (model.area, model.page) {
        case let (_, .component(id)): ComponentPage(id: id).id(id)
        case let (_, .screen(id)): ScreenPage(id: id).id(id)
        case (.foundations, _): FoundationsPage()
        case (.components, _): ComponentsPage()
        case (.screens, _): ScreensPage()
        case (.compare, _): ComparePage()
        }
    }
}

private struct TopBar: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        HStack(spacing: theme.space.sm) {
            if model.page != nil {
                DSIconButton(.arrowLeft, accessibilityLabel: "Back", emphasis: .tertiary) { model.page = nil }
            }
            DSText(title, role: .title)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
                .frame(maxWidth: .infinity, alignment: .leading)
                .accessibilityAddTraits(.isHeader)
        }
        .frame(minHeight: theme.size.touch)
        .padding(.horizontal, theme.space.screen)
    }

    private var title: String {
        switch model.page {
        case let .component(id): model.library.catalog.component(id)?.title ?? id
        case let .screen(id): ScreenRegistry.screens.first { $0.id == id }?.title ?? id
        case nil: model.area.title
        }
    }
}

/// Style chips, then menus for the style's colour theme and for light and dark.
private struct StyleBar: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        @Bindable var model = model
        HStack(spacing: theme.space.sm) {
            ScrollViewReader { scroll in
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: theme.space.sm) {
                        ForEach(model.library.styles) { style in
                            Chip(style.name, isSelected: style.id == model.style.id) { model.select(style) }.id(style.id)
                        }
                    }
                    .padding(.leading, theme.space.screen)
                    .padding(.vertical, theme.space.sm)
                }
                .onAppear { scroll.scrollTo(model.style.id) }
            }
            ChromeMenu(glyph: .palette, label: "Colour theme") {
                Picker("Colour theme", selection: $model.themeID) {
                    ForEach(model.style.themes) { Text($0.name).tag($0.id) }
                }
            }
            ChromeMenu(glyph: model.mode.glyph, label: "Light or dark") {
                Picker("Light or dark", selection: $model.mode) {
                    ForEach(PlaygroundModel.Mode.allCases, id: \.self) { Text($0.rawValue.capitalized).tag($0) }
                }
            }
        }
        .padding(.trailing, theme.space.screen)
    }
}

private struct AreaBar: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        HStack(spacing: 0) {
            ForEach(PlaygroundModel.Area.allCases, id: \.self) { area in
                let isSelected = area == model.area
                Button { model.open(area) } label: {
                    VStack(spacing: theme.space.xxs) {
                        DSIcon(area.glyph, tone: isSelected ? .default : .muted)
                        DSText(area.title, role: .labelSmall, tone: isSelected ? .default : .muted)
                            .lineLimit(1)
                            .minimumScaleFactor(0.7)
                    }
                    .frame(maxWidth: .infinity, minHeight: theme.size.row)
                }
                .buttonStyle(.dsPressable(DSBox(theme.fill(isSelected ? .sunken : .ghost), radius: theme.shape.sm)))
                .accessibilityAddTraits(isSelected ? .isSelected : [])
            }
        }
        .padding(.horizontal, theme.space.sm)
        .padding(.top, theme.space.xs)
        // Four labels share the width, so they stop growing before they truncate.
        .dynamicTypeSize(...DynamicTypeSize.xLarge)
        .background { theme.colors.surface.ignoresSafeArea() }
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
