import SwiftUI

/// How much icons, and the boxes that hold one, grow with the user's text size. Growth stops at twice the
/// size, or a bar would have room for nothing but its icons.
@propertyWrapper
struct DSIconScale: DynamicProperty {
    @ScaledMetric(relativeTo: .body) private var scale: CGFloat = 1

    @Environment(\.dsHoldsIconSize) private var isHeld

    static let largest: CGFloat = 2

    var wrappedValue: CGFloat { isHeld ? 1 : min(Self.largest, max(1, scale)) }
}

extension EnvironmentValues {
    /// Icons stay at their usual size, where they would take the room of a label.
    @Entry var dsHoldsIconSize = false
}

extension View {
    /// A square of `side` that grows as the icon inside it does.
    func dsIconFrame(_ side: CGFloat) -> some View { modifier(DSIconFrame(side: side)) }
}

private struct DSIconFrame: ViewModifier {
    let side: CGFloat
    @DSIconScale private var scale

    func body(content: Content) -> some View { content.frame(width: side * scale, height: side * scale) }
}
