import DesignSystemKit
import SwiftUI

/// Every catalogue component, by group.
struct ComponentsPage: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        PageScroll {
            ForEach(model.library.catalog.groups) { group in
                DSListGroup(header: group.title, footer: group.hint) {
                    ForEach(model.library.catalog.components.filter { $0.group == group.id }) { row($0) }
                }
            }
        }
    }

    @ViewBuilder private func row(_ component: DSCatalogComponent) -> some View {
        let open = { model.page = .component(component.id) }
        if PageRegistry.pages[component.id] != nil {
            DSListItem(component.title, subtitle: component.summary, lines: .three, trailing: .chevron, action: open)
        } else {
            DSListItem(component.title, subtitle: component.summary, lines: .three, trailing: .value, action: open, trailingContent: {
                Text("Planned")
            })
        }
    }
}
