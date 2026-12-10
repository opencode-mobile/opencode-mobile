import SwiftUI

/// Chips in up to `rows` rows (two by default) that scroll sideways together, such as the project
/// filter on All sessions (#1217). They take one row while it fits the width, and more only when it
/// does not. The chips keep their order: the first run fills the first row, the next run the
/// second, split so the rows are about equally wide. On appear and whenever `selectedID` changes,
/// the chip carrying that `.id(_:)` scrolls into view.
struct OpenCodeChipRows<SelectionID: Hashable, Content: View>: View {
    let rows: Int
    let selectedID: SelectionID?
    let content: Content

    /// The scroll view's width; nil until it is laid out.
    @State private var width: CGFloat?

    init(rows: Int = 2, selectedID: SelectionID?, @ViewBuilder content: () -> Content) {
        self.rows = rows
        self.selectedID = selectedID
        self.content = content()
    }

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView(.horizontal, showsIndicators: false) {
                OpenCodeChipRowsLayout(
                    rows: rows,
                    spacing: 8,
                    rowSpacing: 8,
                    availableWidth: width.map { $0 - 32 }
                ) {
                    content
                }
                .padding(.horizontal, 16)
            }
            .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
            .onGeometryChange(for: CGFloat.self, of: { $0.size.width }) { width = $0 }
            .onAppear { reveal(proxy, animated: false) }
            .onChange(of: selectedID) { _, _ in reveal(proxy, animated: true) }
        }
    }

    private func reveal(_ proxy: ScrollViewProxy, animated: Bool) {
        guard let selectedID else { return }
        if animated {
            withAnimation(.easeInOut(duration: 0.25)) { proxy.scrollTo(selectedID, anchor: .center) }
        } else {
            proxy.scrollTo(selectedID, anchor: .center)
        }
    }
}

/// Places subviews at their ideal size in up to `rows` rows, in order, with rows of about equal
/// width: the fewest rows whose widest fits `availableWidth`. As wide as its widest row; it never
/// wraps to the proposed width, so put it in a horizontal scroll view.
struct OpenCodeChipRowsLayout: Layout {
    var rows: Int = 2
    var spacing: CGFloat = 8
    var rowSpacing: CGFloat = 8
    /// Width the rows should fit; nil uses `rows` rows.
    var availableWidth: CGFloat?

    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        arrange(subviews).size
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for (index, frame) in arrange(subviews).frames.enumerated() {
            subviews[index].place(
                at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY),
                anchor: .topLeading,
                proposal: ProposedViewSize(frame.size)
            )
        }
    }

    private func arrange(_ subviews: Subviews) -> (frames: [CGRect], size: CGSize) {
        let sizes = subviews.map { $0.sizeThatFits(.unspecified) }
        let runs = OpenCodeChipRowsSplit.fitting(
            widths: sizes.map(\.width),
            maxRows: rows,
            spacing: spacing,
            available: availableWidth
        )
        var frames = [CGRect](repeating: .zero, count: sizes.count)
        var y: CGFloat = 0
        var width: CGFloat = 0
        for (rowIndex, run) in runs.enumerated() {
            if rowIndex > 0 { y += rowSpacing }
            let height = run.map { sizes[$0].height }.max() ?? 0
            var x: CGFloat = 0
            for index in run {
                if index != run.lowerBound { x += spacing }
                frames[index] = CGRect(x: x, y: y, width: sizes[index].width, height: sizes[index].height)
                x += sizes[index].width
            }
            width = max(width, x)
            y += height
        }
        return (frames, CGSize(width: width, height: y))
    }
}

/// Splits items, in order, into rows of about equal width.
enum OpenCodeChipRowsSplit {
    /// `rows(widths:rows:spacing:)` for the fewest rows, up to `maxRows`, whose widest row fits
    /// `available`; `maxRows` rows when none fits or `available` is nil.
    static func fitting(widths: [CGFloat], maxRows: Int, spacing: CGFloat, available: CGFloat?) -> [Range<Int>] {
        if let available {
            for count in stride(from: 1, to: max(maxRows, 1), by: 1) {
                let split = rows(widths: widths, rows: count, spacing: spacing)
                let fits = split.allSatisfy { range in
                    range.map { widths[$0] }.reduce(0, +) + spacing * CGFloat(range.count - 1) <= available
                }
                if fits { return split }
            }
        }
        return rows(widths: widths, rows: maxRows, spacing: spacing)
    }

    /// Index ranges of each row, in order. Uses as many rows as there are items, up to `rows`;
    /// among the splits into that many non-empty rows it picks the one whose widest row (items
    /// plus `spacing` between them) is narrowest, preferring a longer first row on ties.
    static func rows(widths: [CGFloat], rows: Int, spacing: CGFloat) -> [Range<Int>] {
        let count = widths.count
        let rowCount = min(max(rows, 1), count)
        guard rowCount > 1 else { return count == 0 ? [] : [0 ..< count] }

        var prefix = [CGFloat](repeating: 0, count: count + 1)
        for index in 0 ..< count { prefix[index + 1] = prefix[index] + widths[index] }
        func rowWidth(_ range: Range<Int>) -> CGFloat {
            prefix[range.upperBound] - prefix[range.lowerBound] + spacing * CGFloat(range.count - 1)
        }

        // best[r][end]: narrowest widest-row for items 0..<end in r rows; cut[r][end]: last row's start.
        var best = [[CGFloat]](repeating: [CGFloat](repeating: .infinity, count: count + 1), count: rowCount + 1)
        var cut = [[Int]](repeating: [Int](repeating: 0, count: count + 1), count: rowCount + 1)
        for end in 1 ... count { best[1][end] = rowWidth(0 ..< end) }
        if rowCount >= 2 {
            for row in 2 ... rowCount {
                for end in row ... count {
                    // Later starts first: a tie keeps the longer earlier rows.
                    for start in stride(from: end - 1, through: row - 1, by: -1) {
                        let widest = max(best[row - 1][start], rowWidth(start ..< end))
                        if widest < best[row][end] {
                            best[row][end] = widest
                            cut[row][end] = start
                        }
                    }
                }
            }
        }
        var ranges: [Range<Int>] = []
        var end = count
        for row in stride(from: rowCount, through: 2, by: -1) {
            let start = cut[row][end]
            ranges.append(start ..< end)
            end = start
        }
        ranges.append(0 ..< end)
        return ranges.reversed()
    }
}

#Preview("Chip Rows") {
    let names = ["All", "opencode-mobile", "api-client", "playground", "docs-site", "design-tokens", "cli", "website", "billing", "auth-service"]
    OpenCodeChipRows(selectedID: "billing") {
        ForEach(names, id: \.self) { name in
            OpenCodeMenuChip(variant: .choice, title: .verbatim(name), selected: name == "billing", action: {})
                .id(name)
        }
    }
    .openCodeTheme()
}
