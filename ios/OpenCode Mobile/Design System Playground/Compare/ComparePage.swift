import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The same specimens in several styles: a column for each on a wide window, one of two at a time on a phone.
struct ComparePage: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dynamicTypeSize) private var textSize

    var body: some View {
        GeometryReader { area in
            let isWide = area.size.width >= ToolWindow.wide
            VStack(spacing: 0) {
                pickers(isWide: isWide).toolLine(.bottom)
                CompareColumns(isWide: isWide, room: area.size.width)
            }
            .onChange(of: isWide, initial: true) { model.compare.isWide = isWide }
        }
    }

    private func pickers(isWide: Bool) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            if textSize.isAccessibilitySize {
                // One line that scrolls, or they would leave little room for what is compared.
                ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 12) { selects(isWide: isWide) }.padding(.vertical, 6) }
                    .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
                    .padding(.vertical, -6)
            } else {
                WrapLayout(spacing: 12, lines: 8) { selects(isWide: isWide) }
            }
            if !isWide { switcher }
        }
        .padding(.vertical, 8)
        .toolMargins()
        .frame(maxWidth: .infinity, alignment: .leading)
        .tint(ToolColor.text)
    }

    @ViewBuilder private func selects(isWide: Bool) -> some View {
        if !isWide {
            CompareSelect(label: "A", name: "Style A", choices: model.styleChoices, value: model.compare.a) { model.compare.selectA($0) }
            CompareSelect(label: "B", name: "Style B", choices: model.styleChoices, value: model.compare.b) { model.compare.selectB($0) }
        }
        CompareSelect(label: "Show", name: "Compare", choices: subjects, value: model.compare.subject ?? Self.overview) {
            model.compare.subject = $0 == Self.overview ? nil : $0
        }
    }

    /// Which of the two is drawn, with the theme of that one in its pill.
    @ViewBuilder private var switcher: some View {
        let compare = model.compare
        if let shown = model.library.style(compare.shown) {
            ToolStyleTrack(
                styles: model.styleChoices.filter { $0.id == compare.a } + model.styleChoices.filter { $0.id == compare.b }, chosen: compare.shown,
                themes: shown.themeChoices, theme: model.themeID(of: shown),
                // The largest words leave no room for a theme in the pill.
                form: textSize.isAccessibilitySize ? .rows : .line, fillsWidth: true, accessibilityLabel: "Style shown",
                chooseStyle: { model.compare.showsB = $0 == compare.b }, chooseTheme: { model.choose(theme: $0, of: shown) }
            )
        }
    }

    private static let overview = "overview"

    private var subjects: [ToolChoice] {
        [ToolChoice(id: Self.overview, name: "Overview")] + model.library.catalog.components
            .filter { PageRegistry.pages[$0.id] != nil }
            .map { ToolChoice(id: $0.id, name: $0.title) }
    }
}

/// A name and a field with a line round it that opens a menu.
private struct CompareSelect: View {
    let label: String
    let name: String
    let choices: [ToolChoice]
    let value: String
    let choose: (String) -> Void

    var body: some View {
        HStack(spacing: 8) {
            Text(label).tool(.ui, .faint).accessibilityHidden(true)
            ToolMenu(name, choices: choices, chosen: value, choose: choose) {
                ToolMenuLabel(choices.first { $0.id == value }?.name ?? value)
                    .padding(.horizontal, 10)
                    .frame(minHeight: 32)
                    .overlay { RoundedRectangle(cornerRadius: ToolSize.control).strokeBorder(ToolColor.edge) }
            }
        }
        .fixedSize()
    }
}

/// Every style in a column of its own, or only the shown one on a narrow page. Both layouts are the same views, so a
/// column that is in both stays as it is.
private struct CompareColumns: View {
    let isWide: Bool
    let room: CGFloat
    @Environment(PlaygroundModel.self) private var model

    private var columns: [DSStyle] { model.library.styles.filter { isWide || $0.id == model.compare.shown } }
    private var width: CGFloat { isWide ? 300 : room }

    var body: some View {
        ScrollView(.horizontal) {
            VStack(alignment: .leading, spacing: 0) {
                // The names stay at the top while the columns scroll.
                if isWide {
                    HStack(spacing: 0) {
                        ForEach(columns) { CompareName(style: $0).frame(width: width) }
                    }
                    .toolLine(.bottom, .edge)
                }
                CompareScroll(columns: columns, width: width).id(model.compare.subject ?? "overview")
            }
        }
        .scrollDisabled(!isWide)
        .background {
            if !isWide, let style = columns.first { Color.clear.modifier(CompareBackground()).modifier(ComparedStyle(style: style)) }
        }
    }
}

/// The columns scroll up and down together.
private struct CompareScroll: View {
    let columns: [DSStyle]
    let width: CGFloat
    @State private var scroller = PageScroller()
    @State private var height: CGFloat = 0
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        ScrollView {
            HStack(alignment: .top, spacing: 0) {
                // By views and not by style: a narrow page draws A and B with the same ones.
                ForEach(columns.map { (style: $0, views: model.compare.views(of: $0.id)) }, id: \.views) { style, _ in
                    CompareColumn(subject: model.compare.subject)
                        .frame(width: width)
                        .frame(minHeight: height, maxHeight: .infinity, alignment: .top)
                        .inStyle()
                        .modifier(CompareBackground())
                        .overlay(alignment: .trailing) { if columns.count > 1 { Rectangle().fill(ToolColor.edge).frame(width: 1) } }
                        .modifier(ComparedStyle(style: style))
                        .environment(\.specimenStore, model.compare.store(of: style.id))
                        // The place on the page is that of the shown style.
                        .environment(style.id == model.compare.shown ? scroller : nil)
                }
            }
        }
        .modifier(KeepsPlace(scroller: scroller, style: model.compare.shown))
        // The scroll view around does not move on a narrow page. This one does.
        .environment(\.isScrollEnabled, true)
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
    }
}

/// The style over its column, and its themes to choose from, which does not make it the current style.
private struct CompareName: View {
    let style: DSStyle
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dynamicTypeSize) private var textSize

    var body: some View {
        // The theme goes under the name where a column is too narrow for both.
        let layout = textSize.isAccessibilitySize ? AnyLayout(VStackLayout(alignment: .leading, spacing: 0)) : AnyLayout(HStackLayout(spacing: 8))
        layout {
            Text(style.name).tool(.strong).frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
            if style.themes.count > 1 {
                ToolMenu("\(style.name) theme", choices: style.themeChoices, chosen: model.themeID(of: style), reach: (0, 0), choose: { model.choose(theme: $0, of: style) }) {
                    ToolMenuLabel(style.themes.first { $0.id == model.themeID(of: style) }?.name ?? "", color: .muted)
                        .frame(minHeight: ToolSize.touch)
                }
            }
        }
        .padding(.horizontal, 16)
        .frame(minHeight: ToolSize.touch)
        .overlay(alignment: .trailing) { Rectangle().fill(ToolColor.edge).frame(width: 1) }
        .tint(ToolColor.text)
    }
}

private struct CompareColumn: View {
    let subject: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 24) { ComparedSpecimens(subject: subject) }
            // As tall as on a page. Offered the column's height, a flexible specimen would shift the others.
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
            .coordinateSpace(.pageContent)
            .padding(.horizontal, 16)
            .padding(.vertical, 24)
    }
}

/// Every style shows the theme it was last shown in. The mode is the same for all.
private struct ComparedStyle: ViewModifier {
    let style: DSStyle
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        content.dsTheme(style: style, themeID: model.themeID(of: style), dark: theme.isDark)
    }
}

private struct CompareBackground: ViewModifier {
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View { content.background { theme.colors.bg.ignoresSafeArea() } }
}

private struct ComparedSpecimens: View {
    let subject: String?
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        if let subject, let component = model.library.catalog.component(subject), let page = PageRegistry.pages[subject] {
            Text("Variants").tool(.heading).accessibilityAddTraits(.isHeader)
            VariantSpecimens(component: component, page: page)
            Text("States").tool(.heading).accessibilityAddTraits(.isHeader)
            StateSpecimens(component: component, page: page)
        } else {
            CompareOverview()
        }
    }
}
