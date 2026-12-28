import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// One component: its Variants, States and Settings, with tabs that jump to each and stay in view.
struct ComponentPage: View {
    let id: String
    @State private var scroller = PageScroller()
    @State private var headerHeight: CGFloat = 0
    @State private var tabsHeight: CGFloat = 0
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.toolTitle) private var titleText
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    private enum Part: String, CaseIterable { case variants, states, settings }

    var body: some View {
        if let component = model.library.catalog.component(id) {
            if let page = PageRegistry.pages[id] {
                built(component, page)
            } else {
                PageScroll {
                    header(component)
                    PlannedContract(component: component).toolMargins()
                }
            }
        } else {
            PageScroll { Text("The catalogue has no component \"\(id)\".").tool(.body, .danger).toolMargins() }
        }
    }

    private func built(_ component: DSCatalogComponent, _ page: SpecimenPage) -> some View {
        PageScroll(startsDown: id == model.lastComponent, scroller: scroller) {
            // The tabs lie over the page here, under its header, and stay when it moves on.
            header(component).padding(.bottom, tabsHeight)
                .onGeometryChange(for: CGFloat.self) { $0.frame(in: .pageContent).maxY } action: { bottom in
                    headerHeight = bottom
                    scroller.follows = max(0, bottom - tabsHeight)
                }
            section(.variants) { VariantSpecimens(component: component, page: page) }
            section(.states) { StateSpecimens(component: component, page: page) }
            section(.settings) {
                if !component.looks.isEmpty { LookSpecimens(component: component) }
                SettingsTable(id: id).toolMargins()
                ExtraSpecimens(name: "setting", blocks: page.settings)
            }
        }
        .overlay(alignment: .top) {
            tabs
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height in
                    tabsHeight = height
                    scroller.bar = height
                }
                .offset(y: headerHeight - tabsHeight - scroller.start)
                .opacity(headerHeight > 0 ? 1 : 0)
        }
        .clipped()
        .onAppear { scroller.sections = Part.allCases.map(\.rawValue) }
    }

    private func header(_ component: DSCatalogComponent) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            if let group = model.library.catalog.groups.first(where: { $0.id == component.group }) { Text(group.title).tool(.body, .faint) }
            Text(component.title).tool(titleText).accessibilityAddTraits(.isHeader)
            Text(component.summary).tool(.body, .muted).fixedSize(horizontal: false, vertical: true)
        }
        .toolMargins()
    }

    private var tabs: some View {
        let parts = ToolTabs(Part.allCases.map { ToolChoice(id: $0.rawValue, name: $0.rawValue.capitalized) }, current: scroller.section ?? Part.variants.rawValue) { part in
            withAnimation(reducesMotion ? nil : .snappy(duration: 0.25)) { scroller.scroll(to: part) }
        }
        let compare = Button { model.openCompare(on: id) } label: {
            Text("Compare").tool(.ui, .muted).fixedSize().frame(minHeight: ToolSize.touch).contentShape(Rectangle())
        }
        .buttonStyle(ToolPress(outset: 8))
        return ViewThatFits(in: .horizontal) {
            HStack(spacing: 20) {
                parts
                Spacer(minLength: 0)
                compare
            }
            // With large text they do not fit on one line of a phone.
            VStack(alignment: .leading, spacing: 0) {
                compare
                parts
            }
            // The largest leaves no room for the three words either.
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 20) {
                    parts
                    compare
                }
            }
        }
        .toolMargins()
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(ToolColor.page)
        .toolLine(.bottom)
        .turnsPageOverContent()
        .dsCoversScroll()
        .accessibilityElement(children: .contain)
        // Not after all of the page, which is where it is drawn.
        .accessibilitySortPriority(1)
    }

    private func section(_ part: Part, @ViewBuilder content: () -> some View) -> some View {
        VStack(alignment: .leading, spacing: 24) {
            Text(part.rawValue.capitalized).tool(.heading).accessibilityAddTraits(.isHeader).toolMargins()
            content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .pagePart(part.rawValue)
    }
}

/// What a component that is not built yet will take, in words.
private struct PlannedContract: View {
    let component: DSCatalogComponent

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("Planned").tool(.heading)
            ForEach(component.variants) { line($0.id, $0.values) }
            line("states", component.states)
            line("content", component.content)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder private func line(_ name: String, _ values: [String]) -> some View {
        if !values.isEmpty {
            VStack(alignment: .leading, spacing: 4) {
                Text(name).tool(.code, .faint)
                Text(values.joined(separator: ", ")).tool(.ui, .muted)
            }
        }
    }
}
