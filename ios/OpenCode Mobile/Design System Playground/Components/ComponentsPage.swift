import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The built components by group, with a search, and the planned ones closed at the end.
struct ComponentsPage: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        @Bindable var model = model
        let found = ComponentSearch(model.search, in: model.library.catalog) { PageRegistry.pages[$0] != nil }
        PageScroll(savedAs: "components") {
            DSSearchField(text: $model.search, placeholder: "Search components", clearLabel: "Clear")
            ForEach(found.sections) { section in
                DSListGroup(header: section.group.title) {
                    ForEach(section.components) { row($0) }
                }
                .pagePart(section.id)
            }
            if found.isEmpty {
                DSText("No components match", tone: .muted).frame(maxWidth: .infinity).padding(.vertical, theme.space.xl)
            }
            if !found.planned.isEmpty {
                planned(found.planned).pagePart("planned")
            }
        }
    }

    private func planned(_ components: [DSCatalogComponent]) -> some View {
        DSListGroup {
            DSListItem("Planned", trailing: .value, action: { model.isPlannedOpen.toggle() }, trailingContent: {
                HStack(spacing: theme.space.xs) {
                    Text(components.count.formatted())
                    DSIcon(model.isPlannedOpen ? .chevronUp : .chevronDown, size: .small)
                }
            })
            .accessibilityValue(model.isPlannedOpen ? "Open" : "Closed")
            if model.isPlannedOpen { ForEach(components) { row($0) } }
        }
    }

    private func row(_ component: DSCatalogComponent) -> some View {
        DSListItem(component.title, subtitle: component.summary, lines: .three, trailing: .chevron, action: {
            model.open(page: .component(component.id))
        })
    }
}
