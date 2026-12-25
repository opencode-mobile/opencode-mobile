import DesignSystemKit
import Foundation

/// The Components list: built components by group, and the planned ones apart.
public struct ComponentSearch {
    public struct Section: Identifiable {
        public let group: DSCatalog.Group
        public let components: [DSCatalogComponent]
        public var id: String { group.id }
    }

    /// The groups with a match, in the catalogue's order.
    public let sections: [Section]
    /// Empty while something is typed: the search looks at built components only.
    public let planned: [DSCatalogComponent]

    public init(_ query: String, in catalog: DSCatalog, isBuilt: (String) -> Bool) {
        let query = query.trimmingCharacters(in: .whitespacesAndNewlines)
        let built = catalog.components.filter { isBuilt($0.id) && (query.isEmpty || $0.title.localizedCaseInsensitiveContains(query)) }
        sections = catalog.groups.compactMap { group in
            let components = built.filter { $0.group == group.id }
            return components.isEmpty ? nil : Section(group: group, components: components)
        }
        planned = query.isEmpty ? catalog.components.filter { !isBuilt($0.id) } : []
    }

    public var isEmpty: Bool { sections.isEmpty && planned.isEmpty }
}
