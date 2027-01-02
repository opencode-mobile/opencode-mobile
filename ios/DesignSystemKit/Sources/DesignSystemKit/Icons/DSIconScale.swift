import SwiftUI

/// How much icons, and the boxes that hold one, grow with the user's text size. Growth stops at twice the
/// size, or a bar would have room for nothing but its icons.
@propertyWrapper
struct DSIconScale: DynamicProperty {
    @DSScaledMetric(relativeTo: .body) private var scale: CGFloat = 1

    @Environment(\.dsHoldsIconSize) private var isHeld

    @Environment(\.dsIconGrowth) private var growth

    static let largest: CGFloat = 2

    var wrappedValue: CGFloat { isHeld ? 1 : min(Self.largest, max(1, growth ?? scale)) }
}

extension EnvironmentValues {
    /// Icons stay at their usual size, where they would take the room of a label.
    @Entry var dsHoldsIconSize = false
    /// How much icons grow where the room is for something else, in place of what the text size says.
    @Entry var dsIconGrowth: CGFloat?
}

public extension View {
    /// Icons inside, and the boxes that hold one, stay at their usual size while the text beside them grows.
    func dsKeepsIconSize(_ keeps: Bool = true) -> some View { environment(\.dsHoldsIconSize, keeps) }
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
