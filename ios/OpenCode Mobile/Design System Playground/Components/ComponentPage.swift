import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// One component: its Variants, States and Settings, with chips that jump to each and stay in view.
struct ComponentPage: View {
    let id: String
    @State private var scroller = PageScroller()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme
    @Environment(\.dynamicTypeSize) private var typeSize

    private enum Part: String, CaseIterable { case variants, states, settings }

    var body: some View {
        if let component = model.library.catalog.component(id) {
            if let page = PageRegistry.pages[id] {
                VStack(spacing: 0) {
                    header(component.title)
                    DSDivider()
                    PageScroll(scroller: scroller) {
                        DSText(component.summary, tone: .muted)
                        section(.variants) { VariantSpecimens(component: component, page: page) }
                        section(.states) { StateSpecimens(component: component, page: page) }
                        section(.settings) {
                            SettingsTable(id: id)
                            ExtraSpecimens(name: "setting", blocks: page.settings)
                        }
                    }
                }
            } else {
                PageScroll {
                    DSText(component.title, role: .title).accessibilityAddTraits(.isHeader)
                    DSText(component.summary, tone: .muted)
                    PlannedContract(component: component)
                }
            }
        } else {
            PageScroll { DSText("The catalogue has no component \"\(id)\".", tone: .danger) }
        }
    }

    private func header(_ title: String) -> some View {
        VStack(alignment: .leading, spacing: theme.space.sm) {
            let name = DSText(title, role: .title).accessibilityAddTraits(.isHeader)
            let compare = DSButton("Compare", emphasis: .secondary, size: .compact) { model.openCompare(on: id) }.fixedSize()
            if typeSize.isAccessibilitySize {
                // A title beside the button would break inside its words.
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: theme.space.sm) {
                        name.fixedSize().frame(maxWidth: .infinity, alignment: .leading)
                        compare
                    }
                    VStack(alignment: .leading, spacing: theme.space.sm) {
                        name.fixedSize(horizontal: false, vertical: true)
                        compare
                    }
                }
            } else {
                HStack(spacing: theme.space.sm) {
                    name.frame(maxWidth: .infinity, alignment: .leading)
                    compare
                }
            }
            DSChips(Part.allCases.map { DSInputOption($0, label: $0.rawValue.capitalized) }, accessibilityLabel: "Go to") { part in
                withAnimation(theme.motion.animation(.standard)) { scroller.scroll(to: part.rawValue) }
            }
        }
        .dsScreenInset()
        .padding(.vertical, theme.space.sm)
    }

    private func section(_ part: Part, @ViewBuilder content: () -> some View) -> some View {
        VStack(alignment: .leading, spacing: theme.space.lg) {
            DSText(part.rawValue.capitalized, role: .heading).accessibilityAddTraits(.isHeader)
            content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .pagePart(part.rawValue)
    }
}

/// What a component that is not built yet will take, in words.
private struct PlannedContract: View {
    let component: DSCatalogComponent
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSSurface(level: .sunken) {
            VStack(alignment: .leading, spacing: theme.space.md) {
                DSText("Planned", role: .heading)
                ForEach(component.variants) { line($0.id, $0.values) }
                line("states", component.states)
                line("content", component.content)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(theme.space.lg)
        }
    }

    @ViewBuilder private func line(_ name: String, _ values: [String]) -> some View {
        if !values.isEmpty {
            VStack(alignment: .leading, spacing: theme.space.xxs) {
                DSText(name, role: .label)
                DSText(values.joined(separator: ", "), role: .caption, tone: .muted)
            }
        }
    }
}
