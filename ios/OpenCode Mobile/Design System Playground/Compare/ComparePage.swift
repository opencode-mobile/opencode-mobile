import DesignSystemKit
import SwiftUI

/// The same specimens in every style side by side, each column in its own nested theme. It starts at
/// the current style's column.
struct ComparePage: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    /// Wide enough for a full-width control, narrow enough to see the next style.
    private static let columnWidth: CGFloat = 300

    var body: some View {
        VStack(spacing: 0) {
            subjects
            DSDivider()
            GeometryReader { area in
                ScrollViewReader { scroll in
                    ScrollView([.vertical, .horizontal], showsIndicators: false) {
                        HStack(alignment: .top, spacing: 0) {
                            ForEach(model.library.styles) { column($0, minHeight: area.size.height).id($0.id) }
                        }
                    }
                    .onAppear { scroll.scrollTo(model.style.id, anchor: .topLeading) }
                }
            }
        }
    }

    private func column(_ style: DSStyle, minHeight: CGFloat) -> some View {
        CompareColumn(comparedID: model.comparedID)
            .frame(width: Self.columnWidth)
            .frame(minHeight: minHeight, maxHeight: .infinity, alignment: .top)
            .modifier(ColumnBackground())
            .dsTheme(style: style, themeID: style.id == model.style.id ? model.themeID : nil, dark: theme.isDark)
    }

    private var subjects: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: theme.space.sm) {
                Chip("Overview", isSelected: model.comparedID == nil) { model.comparedID = nil }
                ForEach(model.library.catalog.components.filter { PageRegistry.pages[$0.id] != nil }) { component in
                    Chip(component.title, isSelected: model.comparedID == component.id) { model.comparedID = component.id }
                }
            }
            .padding(.horizontal, theme.space.screen)
            .padding(.vertical, theme.space.sm)
        }
    }
}

private struct ColumnBackground: ViewModifier {
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View { content.background(theme.colors.bg) }
}

private struct CompareColumn: View {
    let comparedID: String?
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.lg) {
            DSText("\(theme.style.name), \(theme.colorTheme.name)", role: .overline, tone: .muted)
            if let comparedID {
                PageRegistry.pages[comparedID]?.content()
            } else {
                ForEach(PageRegistry.overview.indices, id: \.self) { PageRegistry.overview[$0].content() }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(theme.space.lg)
    }
}
