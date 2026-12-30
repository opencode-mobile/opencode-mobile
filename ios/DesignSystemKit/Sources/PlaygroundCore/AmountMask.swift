/// Hides the amounts of a page. What is drawn, read aloud and repeated in a notice all comes from `shown`.
public struct AmountMask: Equatable, Sendable {
    public static let dots = "••••"

    public var isOn: Bool

    public init(isOn: Bool = false) { self.isOn = isOn }

    public func shown(_ amount: String) -> String { isOn ? Self.dots : amount }
}
