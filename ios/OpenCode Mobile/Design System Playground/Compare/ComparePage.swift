import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The same specimens in several styles: a column for each on a wide window, one of two at a time on a phone.
struct ComparePage: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme
    @Environment(\.verticalSizeClass) private var height

    /// From here on there is room for columns.
    private static let wide: CGFloat = 700

    var body: some View {
        GeometryReader { area in
            let isWide = area.size.width >= Self.wide
            VStack(spacing: 0) {
                // On a phone on its side the line at the top has the one Select of the wide layout.
                if !(isWide && height == .compact) {
                    pickers(isWide: isWide)
                    DSDivider()
                }
                CompareColumns(isWide: isWide, isLow: height == .compact, room: area.size.width)
            }
            .onChange(of: isWide, initial: true) { model.compare.isWide = isWide }
        }
    }

    private func pickers(isWide: Bool) -> some View {
        @Bindable var model = model
        return VStack(alignment: .leading, spacing: theme.space.sm) {
            WrapLayout(spacing: theme.space.sm) {
                CompareSubject()
                if !isWide {
                    style("A", model.compare.a) { model.compare.selectA($0) }
                    style("B", model.compare.b) { model.compare.selectB($0) }
                }
            }
            if !isWide {
                DSSegmentedControl(
                    [DSInputOption(false, label: name(model.compare.a)), DSInputOption(true, label: name(model.compare.b))],
                    selection: $model.compare.showsB, width: .fill, accessibilityLabel: "Style shown"
                )
            }
        }
        .padding(.vertical, theme.space.sm)
        .dsScreenInset()
    }

    private func style(_ letter: String, _ value: String, choose: @escaping (String) -> Void) -> some View {
        HStack(spacing: theme.space.xs) {
            DSText(letter, role: .label, tone: .muted).accessibilityHidden(true)
            CompareSelect(label: "Style \(letter)", options: model.library.styles.map { DSInputOption($0.id, label: $0.name) }, value: value, choose: choose)
        }
    }

    private func name(_ id: String) -> String { model.library.style(id)?.name ?? id }
}

/// Picks what is compared: the overview or one component.
struct CompareSubject: View {
    @Environment(PlaygroundModel.self) private var model

    private static let overview = "overview"

    var body: some View {
        CompareSelect(label: "Compare", options: subjects, value: model.compare.subject ?? Self.overview) {
            model.compare.subject = $0 == Self.overview ? nil : $0
        }
        .fixedSize()
    }

    private var subjects: [DSInputOption<String>] {
        [DSInputOption(Self.overview, label: "Overview")] + model.library.catalog.components
            .filter { PageRegistry.pages[$0.id] != nil }
            .map { DSInputOption($0.id, label: $0.title) }
    }
}

private struct CompareSelect: View {
    let label: String
    let options: [DSInputOption<String>]
    let value: String
    let choose: (String) -> Void

    var body: some View {
        DSSelect(
            options, selection: Binding { value } set: { if let id = $0 { choose(id) } }, placeholder: label, shape: .chip, accessibilityLabel: label
        )
    }
}

/// Every style in a column of its own, or only the shown one on a narrow page. Both layouts are the same views, so a
/// column that is in both stays as it is.
private struct CompareColumns: View {
    let isWide: Bool
    let isLow: Bool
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
                        ForEach(columns) { style in
                            CompareName(isLow: isLow).frame(width: width).modifier(CompareBackground()).modifier(ComparedStyle(style: style))
                        }
                    }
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
                        .modifier(CompareBackground())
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

private struct CompareName: View {
    /// The window has little height, so the theme goes beside the style.
    let isLow: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let layout = isLow
            ? AnyLayout(HStackLayout(alignment: .firstTextBaseline, spacing: theme.space.sm))
            : AnyLayout(VStackLayout(alignment: .leading, spacing: 0))
        layout {
            DSText(theme.style.name, role: .heading)
            DSText(theme.colorTheme.name, role: .caption, tone: .muted)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, theme.space.lg)
        .padding(.vertical, isLow ? theme.space.xs : theme.space.lg)
        .overlay(alignment: .bottom) { DSDivider() }
    }
}

private struct CompareColumn: View {
    let subject: String?
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.xl) { ComparedSpecimens(subject: subject) }
            // As tall as on a page. Offered the column's height, a flexible specimen would shift the others.
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
            .coordinateSpace(.pageContent)
            .padding(theme.space.lg)
    }
}

/// The current style shows its current theme, every other its first. The mode is the same for all.
private struct ComparedStyle: ViewModifier {
    let style: DSStyle
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        content.dsTheme(style: style, themeID: style.id == model.style.id ? model.themeID : nil, dark: theme.isDark)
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
            DSText("Variants", role: .heading).accessibilityAddTraits(.isHeader)
            VariantSpecimens(component: component, page: page)
            DSText("States", role: .heading).accessibilityAddTraits(.isHeader)
            StateSpecimens(component: component, page: page)
        } else {
            CompareOverview()
        }
    }
}
