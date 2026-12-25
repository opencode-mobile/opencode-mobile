/// The two styles a narrow Compare page switches between, and what it compares.
public struct CompareChoice: Equatable, Sendable {
    public private(set) var a: String
    public private(set) var b: String
    public var showsB = false
    /// A component id, or nil for the overview.
    public var subject: String?

    /// A is the current style, B the next in the list.
    public init(current: String, styles: [String]) {
        a = current
        let place = styles.firstIndex(of: current) ?? 0
        b = styles.isEmpty ? current : styles[(place + 1) % styles.count]
    }

    public var shown: String { showsB ? b : a }

    /// Choosing the style the other one has swaps the two.
    public mutating func selectA(_ style: String) {
        if style == b { b = a }
        a = style
    }

    public mutating func selectB(_ style: String) {
        if style == a { a = b }
        b = style
    }
}
