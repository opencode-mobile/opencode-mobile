import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The built components by group, with a search, and the planned ones closed at the end.
struct ComponentsPage: View {
    @State private var scroller = PageScroller()
    @State private var size = CGSize.zero
    @Environment(PlaygroundModel.self) private var model

    private var columns: Int { size.width >= 1000 ? 3 : size.width >= ToolWindow.wide ? 2 : 1 }

    var body: some View {
        @Bindable var model = model
        let found = ComponentSearch(model.search, in: model.library.catalog) { PageRegistry.pages[$0] != nil }
        VStack(spacing: 0) {
            ToolSearchField(text: $model.search, prompt: "Search components")
                .toolMargins()
                .padding(.vertical, 12)
                // Where the list goes under it.
                .overlay(alignment: .bottom) { ToolLine().opacity(scroller.start > 0 ? 1 : 0) }
            list(found)
        }
        .onAppear { scroller.follows = 1 }
    }

    private func list(_ found: ComponentSearch) -> some View {
        PageScroll(savedAs: "components", spacing: 24, scroller: scroller) {
            ForEach(found.sections) { section in
                VStack(alignment: .leading, spacing: 4) {
                    Text(section.group.title).tool(.label, .faint).accessibilityAddTraits(.isHeader)
                    rows(section.components)
                }
                .toolMargins()
                .pagePart(section.id)
            }
            if found.isEmpty {
                Text("No components match").tool(.body, .muted).frame(maxWidth: .infinity).padding(.vertical, 24)
            }
            if !found.planned.isEmpty { planned(found.planned).toolMargins().pagePart("planned") }
        }
        .onGeometryChange(for: CGSize.self) { $0.size } action: { size = $0 }
        // Turning the pages goes on in the list, which the way back shows from its first moment.
        .onChange(of: model.lastComponent) { showLast() }
        .onAppear(perform: showLast)
    }

    private func showLast() {
        guard let last = model.lastComponent else { return }
        scroller.reveal(Self.part(last), in: size.height)
    }

    private static func part(_ component: String) -> String { "component \(component)" }

    private func planned(_ components: [DSCatalogComponent]) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Button { model.isPlannedOpen.toggle() } label: {
                HStack(spacing: 8) {
                    Text("Planned").tool(.strong).frame(maxWidth: .infinity, alignment: .leading)
                    Text(components.count.formatted()).tool(.ui, .muted)
                    ToolGlyph(model.isPlannedOpen ? .chevronUp : .chevronDown, side: ToolSize.chevron).foregroundStyle(ToolColor.muted)
                }
                .frame(minHeight: ToolSize.touch)
                .contentShape(Rectangle())
            }
            .buttonStyle(ToolPress(outset: 8))
            .accessibilityValue(model.isPlannedOpen ? "Open" : "Closed")
            if model.isPlannedOpen { rows(components) }
        }
    }

    /// Names in columns, as many as there is room for, read along each line.
    private func rows(_ components: [DSCatalogComponent]) -> some View {
        VStack(spacing: 0) {
            ForEach(Array(stride(from: 0, to: components.count, by: columns)), id: \.self) { start in
                HStack(spacing: 32) {
                    ForEach(0 ..< columns, id: \.self) { column in
                        if start + column < components.count { row(components[start + column]) } else { Color.clear.frame(height: 1) }
                    }
                }
            }
        }
    }

    private func row(_ component: DSCatalogComponent) -> some View {
        let isLast = component.id == model.lastComponent
        return Button { model.open(page: .component(component.id)) } label: {
            Text(component.title)
                .tool(isLast ? .strong : .ui)
                .frame(maxWidth: .infinity, minHeight: ToolSize.touch, alignment: .leading)
                .contentShape(Rectangle())
        }
        .buttonStyle(ToolPress(outset: 8))
        // The one that was open last.
        .background { if isLast { RoundedRectangle(cornerRadius: ToolSize.control).fill(ToolColor.fill).padding(.horizontal, -8) } }
        .toolLine(.bottom)
        .pagePart(Self.part(component.id))
    }
}
