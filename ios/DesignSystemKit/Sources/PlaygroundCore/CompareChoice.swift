/// The two styles Compare shows, and what it shows of them.
///
/// A and B are one page seen in two styles: what is done on the specimens is there once, however wide the page is and
/// whatever styles are chosen.
@MainActor
public struct CompareChoice {
    public enum Side: Int, CaseIterable, Sendable { case a, b }

    public private(set) var a: String
    public private(set) var b: String
    /// Which of the two a narrow page shows.
    public var shown = Side.a {
        didSet { if shown != oldValue, !isWide { isTurned.toggle() } }
    }

    /// Whether the page shows both.
    public var isWide = false

    /// A component id, or nil for the overview.
    public var subject: String? {
        didSet { if subject != oldValue { startAgain() } }
    }

    /// What was done on the specimens.
    public private(set) var store = SpecimenStore()

    private let styles: [String]
    private var isTurned = false

    /// A is the current style, B the next in the list.
    public init(current: String, styles: [String]) {
        self.styles = styles
        a = current
        b = current
        step(.b, by: 1)
    }

    public func style(of side: Side) -> String { side == .a ? a : b }

    /// The sides on the page, from the start.
    public var sides: [Side] { isWide ? Side.allCases : [shown] }

    /// The identity of the views a side is drawn with. A narrow page draws A and B with the same ones, so what a component
    /// keeps to itself, such as the place of the cursor, stays too.
    public func views(of side: Side) -> Int { isTurned ? 1 - side.rawValue : side.rawValue }

    /// Choosing the style the other one has swaps the two.
    public mutating func choose(_ style: String, for side: Side) {
        switch side {
        case .a:
            if style == b { b = a }
            a = style
        case .b:
            if style == a { a = b }
            b = style
        }
    }

    /// Goes through the styles in their order, round the end, and passes over the one the other side has.
    public mutating func step(_ side: Side, by step: Int) {
        let other = style(of: side == .a ? .b : .a), left = styles.filter { $0 != other || $0 == style(of: side) }
        guard let place = left.firstIndex(of: style(of: side)) else { return }
        let next = left[(place + step % left.count + left.count) % left.count]
        if side == .a { a = next } else { b = next }
    }

    /// Every specimen is in its first state again.
    public mutating func startAgain() { store = SpecimenStore() }
}
