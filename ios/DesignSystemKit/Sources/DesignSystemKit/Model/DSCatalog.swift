/// The core layer: every component with its variants, states and style settings.
public struct DSCatalog: Decodable, Sendable {
    public struct Group: Decodable, Sendable, Identifiable {
        public let id: String
        public let title: String
        public let hint: String
    }

    public let groups: [Group]
    public let components: [DSCatalogComponent]

    public func component(_ id: String) -> DSCatalogComponent? {
        components.first { $0.id == id }
    }

    /// The component, then its `extends` parents, nearest first.
    func lineage(_ id: String) -> [DSCatalogComponent] {
        var result: [DSCatalogComponent] = []
        var next: String? = id
        while let id = next, let entry = component(id), !result.contains(where: { $0.id == id }) {
            result.append(entry)
            next = entry.extends
        }
        return result
    }
}

public struct DSCatalogComponent: Decodable, Sendable, Identifiable {
    /// A named list, such as the values of one variant.
    public struct Variant: Sendable, Identifiable {
        public let id: String
        public let values: [String]
    }

    public let id: String
    public let title: String
    public let group: String
    public let wave: Int
    public let summary: String
    public let extends: String?
    /// Sorted by name: JSON objects have no order.
    public let variants: [Variant]
    public let states: [String]
    public let content: [String]
    /// The component's own settings, without its parent's, by key.
    public let settings: [String: DSSetting]

    private enum CodingKeys: String, CodingKey {
        case id, title, group, wave, summary, extends, variants, states, content, style
    }

    public init(from decoder: any Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        id = try container.decode(String.self, forKey: .id)
        title = try container.decode(String.self, forKey: .title)
        group = try container.decode(String.self, forKey: .group)
        wave = try container.decode(Int.self, forKey: .wave)
        summary = try container.decode(String.self, forKey: .summary)
        extends = try container.decodeIfPresent(String.self, forKey: .extends)
        variants = (try container.decodeIfPresent([String: [String]].self, forKey: .variants) ?? [:])
            .map { Variant(id: $0.key, values: $0.value) }
            .sorted { $0.id < $1.id }
        states = try container.decodeIfPresent([String].self, forKey: .states) ?? []
        content = try container.decodeIfPresent([String].self, forKey: .content) ?? []
        settings = try container.decodeIfPresent([String: DSSetting].self, forKey: .style) ?? [:]
    }
}

/// One style setting: a step of a token scale (`type`) or one word of a list (`options`).
public struct DSSetting: Decodable, Sendable {
    public let type: String?
    public let options: [String]?
    public let `default`: String
    public let note: String?
}
