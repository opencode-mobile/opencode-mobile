import SwiftUI

public enum DSGridColumns: String, CaseIterable, Sendable { case two, three, adaptive }

/// Equal columns; `adaptive` fits as many as the width allows. `two` and `three` have a column less where a word or a number
/// in an item needs a wider one, as with large text on a narrow phone. It lays out all its items at once, so it
/// is for a screenful, not for an endless list.
public struct DSGrid<Items: View>: View {
    public typealias Columns = DSGridColumns

    private let columns: Columns
    private let minColumns: Int
    private let maxColumns: Int
    private let minItemWidth: CGFloat?
    private let items: Items
    @Environment(\.dsTheme) private var theme

    /// The others are for `adaptive`: the narrowest item, in units, and how few and how many columns there may be. `minColumns` holds
    /// also where an item is then narrower.
    public init(columns: Columns = .two, minItemWidth: CGFloat? = nil, minColumns: Int = 1, maxColumns: Int = .max, @ViewBuilder items: () -> Items) {
        self.columns = columns
        self.minItemWidth = minItemWidth
        self.minColumns = max(1, minColumns)
        self.maxColumns = max(1, maxColumns)
        self.items = items()
    }

    public var body: some View {
        let style = theme.component("grid")
        DSGridLayout(
            columns: columns, gap: style.between("gap") ?? style.space("gap"), narrowest: minItemWidth ?? theme.size.row * 2.5,
            minColumns: minColumns, maxColumns: maxColumns
        ) { items }
            .environment(\.dsFillsCell, true)
    }
}

public extension View {
    /// Tiles inside are as tall as the place they are given, as they are in a Grid. For a row of tiles the app lays out itself.
    func dsFillsHeight() -> some View { environment(\.dsFillsCell, true) }
}

extension EnvironmentValues {
    /// Set by a Grid: a tile takes the height of its row.
    @Entry var dsFillsCell = false
}

struct DSGridLayout: Layout {
    let columns: DSGridColumns
    let gap: CGFloat
    /// The narrowest adaptive column.
    let narrowest: CGFloat
    /// The bounds of `adaptive`.
    var minColumns = 1
    var maxColumns = Int.max

    /// The number of columns for each width that was asked for.
    typealias Cache = [CGFloat: Int]

    func makeCache(subviews _: Subviews) -> Cache { [:] }
    func updateCache(_ cache: inout Cache, subviews _: Subviews) { cache = [:] }

    /// Without the columns that go for a wide word.
    func count(width: CGFloat) -> Int {
        switch columns {
        case .two: 2
        case .three: 3
        case .adaptive: max(minColumns, min(maxColumns, Int(max(0, width + gap) / (narrowest + gap))))
        }
    }

    private func count(_ subviews: Subviews, width: CGFloat, _ cache: inout Cache) -> Int {
        let most = count(width: width)
        guard columns != .adaptive, width > 0 else { return most }
        if let known = cache[width] { return known }
        let fitting = (2 ... most).reversed().first { count in
            let cell = cell(width: width, count: count)
            // As wide as it gets there, to a pixel, and the least it says it needs.
            return subviews.allSatisfy { $0.sizeThatFits(ProposedViewSize(width: cell, height: nil)).width <= cell + 1 && $0.leastWidth <= cell + 0.01 }
        }
        cache[width] = fitting ?? 1
        return fitting ?? 1
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout Cache) -> CGSize {
        // In a Grid itself, it can go down to one column.
        let width = proposal.asksForLeast ? subviews.leastWidth : proposal.room ?? naturalWidth(subviews)
        let heights = heights(subviews, width: width, count: count(subviews, width: width, &cache))
        return CGSize(width: width, height: heights.reduce(0, +) + gap * CGFloat(max(0, heights.count - 1)))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache: inout Cache) {
        let count = count(subviews, width: bounds.width, &cache)
        let cell = cell(width: bounds.width, count: count)
        var y = bounds.minY
        for (row, height) in heights(subviews, width: bounds.width, count: count).enumerated() {
            for column in 0 ..< count where row * count + column < subviews.count {
                subviews[row * count + column].place(
                    at: CGPoint(x: bounds.minX + CGFloat(column) * (cell + gap), y: y),
                    proposal: ProposedViewSize(width: cell, height: height)
                )
            }
            y += height + gap
        }
    }

    private func cell(width: CGFloat, count: Int) -> CGFloat { max(0, (width - gap * CGFloat(count - 1)) / CGFloat(count)) }

    private func naturalWidth(_ subviews: Subviews) -> CGFloat {
        let count = CGFloat(columns == .adaptive ? max(minColumns, min(maxColumns, subviews.count)) : count(width: 0))
        return (subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0) * count + gap * max(0, count - 1)
    }

    private func heights(_ subviews: Subviews, width: CGFloat, count: Int) -> [CGFloat] {
        let proposal = ProposedViewSize(width: cell(width: width, count: count), height: nil)
        return stride(from: 0, to: subviews.count, by: count).map { start in
            subviews[start ..< min(start + count, subviews.count)].map { $0.sizeThatFits(proposal).height }.max() ?? 0
        }
    }
}
