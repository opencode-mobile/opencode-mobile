import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The same specimens in several styles: a column for each on a wide window, one of two at a time on a phone.
struct ComparePage: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    /// From here on there is room for columns.
    private static let wide: CGFloat = 700

    var body: some View {
        GeometryReader { area in
            let isWide = area.size.width >= Self.wide
            VStack(spacing: 0) {
                pickers(isWide: isWide)
                DSDivider()
                if isWide { CompareColumns() } else { single }
            }
        }
    }

    /// A and B are one page seen in two styles, so what is done in one shows in the other.
    private var single: some View {
        let style = model.library.style(model.compare.shown) ?? model.style
        return PageScroll(margin: \.lg) { ComparedSpecimens(subject: model.compare.subject) }
            .id(model.compare.subject ?? "overview")
            .modifier(CompareBackground())
            .modifier(ComparedStyle(style: style))
    }

    private func pickers(isWide: Bool) -> some View {
        @Bindable var model = model
        return VStack(alignment: .leading, spacing: theme.space.sm) {
            WrapLayout(spacing: theme.space.sm) {
                select("Compare", subjects, model.compare.subject ?? Self.overview) {
                    model.compare.subject = $0 == Self.overview ? nil : $0
                }
                if !isWide {
                    select("Style A", styles, model.compare.a) { model.compare.selectA($0) }
                    select("Style B", styles, model.compare.b) { model.compare.selectB($0) }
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

    private func select(_ label: String, _ options: [DSInputOption<String>], _ value: String, choose: @escaping (String) -> Void) -> some View {
        DSSelect(
            options, selection: Binding { value } set: { if let id = $0 { choose(id) } }, placeholder: label, shape: .chip, accessibilityLabel: label
        )
    }

    private static let overview = "overview"

    private var subjects: [DSInputOption<String>] {
        [DSInputOption(Self.overview, label: "Overview")] + model.library.catalog.components
            .filter { PageRegistry.pages[$0.id] != nil }
            .map { DSInputOption($0.id, label: $0.title) }
    }

    private var styles: [DSInputOption<String>] { model.library.styles.map { DSInputOption($0.id, label: $0.name) } }

    private func name(_ id: String) -> String { model.library.style(id)?.name ?? id }
}

/// Every style in a column of its own. The names stay at the top while the columns scroll.
private struct CompareColumns: View {
    @Environment(PlaygroundModel.self) private var model
    @State private var height: CGFloat = 0

    private static let width: CGFloat = 300

    var body: some View {
        ScrollView(.horizontal) {
            VStack(alignment: .leading, spacing: 0) {
                HStack(spacing: 0) {
                    ForEach(model.library.styles) { style in
                        CompareName().frame(width: Self.width).modifier(CompareBackground()).modifier(ComparedStyle(style: style))
                    }
                }
                ScrollView {
                    HStack(alignment: .top, spacing: 0) {
                        ForEach(model.library.styles) { style in
                            CompareColumn(subject: model.compare.subject)
                                .frame(width: Self.width)
                                .frame(minHeight: height, maxHeight: .infinity, alignment: .top)
                                .modifier(CompareBackground())
                                .modifier(ComparedStyle(style: style))
                        }
                    }
                }
                .id(model.compare.subject ?? "overview")
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
            }
        }
    }
}

private struct CompareName: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            DSText(theme.style.name, role: .heading)
            DSText(theme.colorTheme.name, role: .caption, tone: .muted)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(theme.space.lg)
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
