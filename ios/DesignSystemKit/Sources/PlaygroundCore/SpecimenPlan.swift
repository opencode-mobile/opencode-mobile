import DesignSystemKit

/// What one specimen draws its component with: a value for every variant and a state.
public struct SpecimenProps: Equatable, Sendable {
    public var variants: [String: String]
    public var state: String

    public init(variants: [String: String], state: String) {
        self.variants = variants
        self.state = state
    }

    public subscript(axis: String) -> String { variants[axis] ?? "" }

    /// The value of a variant as the library's enum: `props.variant("size")`.
    public func variant<Value: RawRepresentable & CaseIterable>(_ axis: String) -> Value where Value.RawValue == String {
        if let value = Value(rawValue: self[axis]) { return value }
        assertionFailure("Playground: \(Value.self) has no \"\(self[axis])\", which the catalogue lists for \(axis)")
        return Value.allCases.first!
    }
}

/// The specimens every playground shows for a component, made from its catalogue entry: one block per variant
/// axis, then one specimen per state. What a caption does not name is the default.
public struct SpecimenPlan {
    public struct Item: Equatable, Sendable {
        public let caption: String
        public let props: SpecimenProps
    }

    public struct Block: Equatable, Sendable {
        /// The axis as the catalogue writes it. Nil for a component without variants.
        public let title: String?
        public let items: [Item]
    }

    public let variants: [Block]
    public let states: [Item]

    /// `usualState` is what a component shows when its first state would show nothing, such as a picture that loads.
    public init(_ component: DSCatalogComponent, usualState: String? = nil) {
        let usual = SpecimenProps(
            variants: component.variants.reduce(into: [:]) { $0[$1.id] = $1.values.first },
            state: usualState ?? component.states.first ?? ""
        )
        if component.variants.isEmpty {
            variants = [Block(title: nil, items: [Item(caption: "default", props: usual)])]
        } else {
            variants = component.variants.map { axis in
                Block(title: axis.id, items: axis.values.map { value in
                    var props = usual
                    props.variants[axis.id] = value
                    return Item(caption: value, props: props)
                })
            }
        }
        states = component.states.map { state in
            var props = usual
            props.state = state
            return Item(caption: state, props: props)
        }
    }
}
