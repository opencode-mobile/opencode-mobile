import DesignSystemKit
import SwiftUI

/// Every catalogue component, by group.
struct ComponentsPage: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        PageScroll {
            ForEach(model.library.catalog.groups) { group in
                VStack(alignment: .leading, spacing: theme.space.sm) {
                    DSText(group.title, role: .heading).accessibilityAddTraits(.isHeader)
                    DSText(group.hint, role: .caption, tone: .muted)
                    ForEach(model.library.catalog.components.filter { $0.group == group.id }) { component in
                        ComponentRow(component: component)
                    }
                }
            }
        }
    }
}

private struct ComponentRow: View {
    let component: DSCatalogComponent
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let isBuilt = PageRegistry.pages[component.id] != nil
        DSSurface(action: { model.page = .component(component.id) }) {
            HStack(spacing: theme.space.md) {
                VStack(alignment: .leading, spacing: theme.space.xxs) {
                    DSText(component.title, role: .bodyStrong, tone: isBuilt ? .default : .muted)
                    DSText(component.summary, role: .caption, tone: .muted).multilineTextAlignment(.leading)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if !isBuilt { DSText("Planned", role: .labelSmall, tone: .subtle) }
                DSIcon(.chevronRight, size: .small, tone: .muted)
            }
            .padding(.horizontal, theme.space.lg)
            .padding(.vertical, theme.space.md)
        }
    }
}
