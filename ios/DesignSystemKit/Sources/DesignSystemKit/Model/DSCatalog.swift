import Foundation

/// The core layer: every component with its variants, states and style settings.
public struct DSCatalog: Decodable, Sendable {
    public struct Group: Decodable, Sendable, Identifiable {
        public let id: String
        public let title: String
        public let hint: String
    }

    public let groups: [Group]
    /// The role that stands in for one that a theme leaves out.
    let colorFallback: [String: String]
    let textFallback: [String: String]
    public private(set) var components: [DSCatalogComponent]

    public func component(_ id: String) -> DSCatalogComponent? {
        components.first { $0.id == id }
    }

    /// Puts variants and settings in the order of the file, which decoding loses.
    mutating func restoreOrder(from file: Data) {
        guard case let .object(root)? = DSOrderedJSON.parse(file),
              case let .array(entries)? = root.first(where: { $0.key == "components" })?.value else { return }
        for (index, entry) in entries.enumerated() where components.indices.contains(index) {
            components[index].restoreOrder(variants: entry.keys(of: "variants"), settings: entry.keys(of: "style"))
        }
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
    /// In the catalogue's order.
    public private(set) var variants: [Variant]
    public let states: [String]
    public let content: [String]
    /// The common names of its looks. Empty for a component without any.
    public let looks: [String]
    /// The controls that a style may give a size between two steps, each with the two ends it has to lie between.
    let between: [String: [DSBetweenEnd]]
    /// The parts whose movement a style may name.
    let moves: [String]
    /// The component's own settings, without its parent's, by key.
    public let settings: [String: DSSetting]
    /// The keys of `settings` in the catalogue's order.
    public private(set) var settingKeys: [String]

    private enum CodingKeys: String, CodingKey {
        case id, title, group, wave, summary, extends, variants, states, content, looks, style, between, moves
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
        looks = try container.decodeIfPresent([String].self, forKey: .looks) ?? []
        between = try container.decodeIfPresent([String: [DSBetweenEnd]].self, forKey: .between) ?? [:]
        moves = try container.decodeIfPresent([String].self, forKey: .moves) ?? []
        settings = try container.decodeIfPresent([String: DSSetting].self, forKey: .style) ?? [:]
        settingKeys = settings.keys.sorted()
    }

    fileprivate mutating func restoreOrder(variants names: [String], settings keys: [String]) {
        func place(_ name: String, in order: [String]) -> Int { order.firstIndex(of: name) ?? order.count }
        variants.sort { place($0.id, in: names) < place($1.id, in: names) }
        settingKeys.sort { place($0, in: keys) < place($1, in: keys) }
    }
}

/// An end of a size between two: a step of a scale, or units.
enum DSBetweenEnd: Decodable, Sendable, Equatable {
    case step(String), units(CGFloat)

    init(from decoder: any Decoder) throws {
        let container = try decoder.singleValueContainer()
        if let units = try? container.decode(CGFloat.self) { self = .units(units) } else { self = try .step(container.decode(String.self)) }
    }
}

/// One style setting: a step of a token scale (`type`) or one word of a list (`options`).
public struct DSSetting: Decodable, Sendable {
    public let type: String?
    public let options: [String]?
    public let `default`: String
    public let note: String?
    /// Other settings of the component, and the values with which this one works.
    public let needs: [String: [String]]?
}
