import PlaygroundCore
import SwiftUI

/// A value a person changes on a specimen. On a component's page the view keeps it, like `@State`. In Compare it is
/// in the store that A and B share, which outlives the view.
@propertyWrapper
struct SpecimenValue<Value>: DynamicProperty {
    @State private var own: Value
    @Environment(\.specimenStore) private var store
    @Environment(\.specimenPart) private var part
    @Environment(\.compareSide) private var side
    private let place: String

    /// The place in the code and the part of the page tell the values apart. Two of the same view in one part need
    /// `specimenPart(_:)`.
    init(wrappedValue: Value, file: String = #fileID, line: UInt = #line) {
        _own = State(initialValue: wrappedValue)
        place = "\(file):\(line)"
    }

    var wrappedValue: Value {
        get { store?.value(at: "\(part) \(place)", initial: own) ?? own }
        nonmutating set {
            if let store { store.set(newValue, at: "\(part) \(place)", by: side) } else { own = newValue }
        }
    }

    var projectedValue: Binding<Value> { Binding { wrappedValue } set: { wrappedValue = $0 } }
}

extension EnvironmentValues {
    /// Nil outside Compare.
    @Entry var specimenStore: SpecimenStore?
    @Entry var specimenPart = ""
    /// Which of the two sides of Compare this is. Nil elsewhere.
    @Entry var compareSide: Int?
}

extension View {
    /// Names one of several equal specimens in the same part of a page.
    func specimenPart(_ name: String) -> some View { transformEnvironment(\.specimenPart) { $0 += " \(name)" } }
}
