import SwiftUI

public enum DSGridColumns: String, CaseIterable, Sendable { case two, three, adaptive }

/// Equal columns; `adaptive` fits as many as the width allows. It lays out all its items at once, so it
/// is for a screenful, not for an endless list.
public struct DSGrid<Items: View>: View {
    public typealias Columns = DSGridColumns

    private let columns: Columns
    private let items: Items
    @Environment(\.dsTheme) private var theme

    public init(columns: Columns = .two, @ViewBuilder items: () -> Items) {
        self.columns = columns
        self.items = items()
    }

    public var body: some View {
        DSGridLayout(columns: columns, gap: theme.component("grid").space("gap"), narrowest: theme.size.row * 2.5) { items }
            .environment(\.dsFillsCell, true)
    }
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

    func count(width: CGFloat) -> Int {
        switch columns {
        case .two: 2
        case .three: 3
        case .adaptive: max(1, Int((width + gap) / (narrowest + gap)))
        }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? naturalWidth(subviews)
        let heights = heights(subviews, width: width)
        return CGSize(width: width, height: heights.reduce(0, +) + gap * CGFloat(max(0, heights.count - 1)))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let count = count(width: bounds.width)
        let cell = cell(width: bounds.width)
        var y = bounds.minY
        for (row, height) in heights(subviews, width: bounds.width).enumerated() {
            for column in 0 ..< count where row * count + column < subviews.count {
                subviews[row * count + column].place(
                    at: CGPoint(x: bounds.minX + CGFloat(column) * (cell + gap), y: y),
                    proposal: ProposedViewSize(width: cell, height: height)
                )
            }
            y += height + gap
        }
    }

    private func cell(width: CGFloat) -> CGFloat {
        let count = CGFloat(count(width: width))
        return max(0, (width - gap * (count - 1)) / count)
    }

    private func naturalWidth(_ subviews: Subviews) -> CGFloat {
        let count = CGFloat(columns == .adaptive ? subviews.count : count(width: 0))
        return (subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0) * count + gap * max(0, count - 1)
    }

    private func heights(_ subviews: Subviews, width: CGFloat) -> [CGFloat] {
        let count = count(width: width)
        let proposal = ProposedViewSize(width: cell(width: width), height: nil)
        return stride(from: 0, to: subviews.count, by: count).map { start in
            subviews[start ..< min(start + count, subviews.count)].map { $0.sizeThatFits(proposal).height }.max() ?? 0
        }
    }
}
