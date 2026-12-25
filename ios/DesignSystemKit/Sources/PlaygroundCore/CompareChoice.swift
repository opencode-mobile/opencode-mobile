/// The two styles a narrow Compare page switches between, and what it compares.
///
/// Every style has its own copy of the specimens in the columns of a wide page. A narrow page has one copy, seen
/// in the style it shows. What was done on a copy moves with it when the page changes from one layout to the other.
public struct CompareChoice: Equatable, Sendable {
    public private(set) var a: String
    public private(set) var b: String
    public var showsB = false {
        didSet { shownChanged(from: oldValue ? b : a) }
    }

    /// Whether the page shows columns.
    public var isWide = false
    /// A component id, or nil for the overview.
    public var subject: String?
    private var copies: [String: Int]

    /// A is the current style, B the next in the list.
    public init(current: String, styles: [String]) {
        a = current
        let place = styles.firstIndex(of: current) ?? 0
        b = styles.isEmpty ? current : styles[(place + 1) % styles.count]
        copies = Dictionary(uniqueKeysWithValues: styles.enumerated().map { ($1, $0) })
    }

    public var shown: String { showsB ? b : a }

    /// The copy of the specimens that `style` shows.
    public func copy(of style: String) -> Int { copies[style] ?? 0 }

    /// Choosing the style the other one has swaps the two.
    public mutating func selectA(_ style: String) {
        let old = shown
        if style == b { b = a }
        a = style
        shownChanged(from: old)
    }

    public mutating func selectB(_ style: String) {
        let old = shown
        if style == a { a = b }
        b = style
        shownChanged(from: old)
    }

    /// On a narrow page the one copy goes on to the style that is shown now.
    private mutating func shownChanged(from old: String) {
        guard !isWide, old != shown else { return }
        let copy = copies[old]
        copies[old] = copies[shown]
        copies[shown] = copy
    }
}
