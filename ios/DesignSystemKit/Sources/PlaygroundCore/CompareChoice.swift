/// The two styles a narrow Compare page switches between, and what it compares.
///
/// Every style has its own specimens in the columns of a wide page. A narrow page opens with those of the style it
/// shows and works on a copy, which A and B share. Back in columns, the style shown last gets that copy if anything
/// was done on it. All the others are as they were left.
@MainActor
public struct CompareChoice {
    public private(set) var a: String
    public private(set) var b: String
    public var showsB = false {
        didSet { shownChanged(from: oldValue ? b : a) }
    }

    /// Whether the page shows columns.
    public var isWide = false {
        didSet { if isWide != oldValue { layoutChanged() } }
    }

    /// A component id, or nil for the overview.
    public var subject: String? {
        didSet { if subject != oldValue { startAgain() } }
    }

    private var places: [String: Int]
    private var columns: [String: SpecimenStore] = [:]
    private var narrow = SpecimenStore()

    /// A is the current style, B the next in the list.
    public init(current: String, styles: [String]) {
        a = current
        let place = styles.firstIndex(of: current) ?? 0
        b = styles.isEmpty ? current : styles[(place + 1) % styles.count]
        places = Dictionary(uniqueKeysWithValues: styles.enumerated().map { ($1, $0) })
        startAgain()
    }

    public var shown: String { showsB ? b : a }

    /// What was done on the specimens that `style` shows.
    public func store(of style: String) -> SpecimenStore { isWide ? columns[style] ?? narrow : narrow }

    /// The identity of the views `style` is drawn with. A narrow page draws A and B with the same ones, so what a
    /// component keeps to itself, such as the place of the cursor, stays too.
    public func views(of style: String) -> Int { places[style] ?? 0 }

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

    /// Every specimen is in its first state again.
    public mutating func startAgain() {
        columns = places.mapValues { _ in SpecimenStore() }
        narrow = SpecimenStore()
    }

    private mutating func layoutChanged() {
        if isWide {
            if narrow.isEdited { columns[shown] = narrow }
        } else {
            narrow = columns[shown]?.copy() ?? SpecimenStore()
        }
    }

    /// On a narrow page the views go on to the style that is shown now.
    private mutating func shownChanged(from old: String) {
        guard !isWide, old != shown else { return }
        let views = places[old]
        places[old] = places[shown]
        places[shown] = views
    }
}
