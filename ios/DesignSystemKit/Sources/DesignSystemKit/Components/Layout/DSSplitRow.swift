import SwiftUI

/// The room between the items of one group of a Split Row. `none` is for tertiary Icon Buttons, whose own size
/// already holds their glyphs apart.
public enum DSSplitRowGap: String, CaseIterable, Sendable { case regular, tight, none }
public enum DSSplitRowAlign: String, CaseIterable, Sendable { case center, top }
/// The ends of a Split Row where the glyph of an Icon Button, and not its shape, stands on the row's edge.
public enum DSSplitRowGlyphEdge: String, CaseIterable, Sendable { case none, start, end, both }

/// A line with one group at its start and one at its end. The end group goes below when both do not fit whole.
public struct DSSplitRow<Start: View, End: View>: View {
    public typealias Align = DSSplitRowAlign
    public typealias Gap = DSSplitRowGap
    public typealias GlyphEdge = DSSplitRowGlyphEdge

    private let align: Align
    private let startGap: Gap
    private let endGap: Gap
    private let glyphEdge: GlyphEdge
    private let start: Start
    private let end: End
    @Environment(\.dsTheme) private var theme

    public init(
        align: Align = .center,
        startGap: Gap = .regular,
        endGap: Gap = .regular,
        glyphEdge: GlyphEdge = .none,
        @ViewBuilder start: () -> Start,
        @ViewBuilder end: () -> End
    ) {
        self.align = align
        self.startGap = startGap
        self.endGap = endGap
        self.glyphEdge = glyphEdge
        self.start = start()
        self.end = end()
    }

    public var body: some View {
        let style = theme.component("splitRow")
        DSSplitRowLayout(
            align: align, startGap: width(of: startGap, style), endGap: width(of: endGap, style),
            between: style.space("between"), lineGap: style.space("lineGap"), glyphEdge: glyphEdge
        ) {
            // A taller item in the end group would otherwise be read first.
            Group { start }.dsTouchGap(horizontal: width(of: startGap, style)).accessibilitySortPriority(1)
            Group { end }.dsTouchGap(horizontal: width(of: endGap, style)).layoutValue(key: DSSplitRowIsEnd.self, value: true)
        }
        .accessibilityElement(children: .contain)
    }

    private func width(of gap: Gap, _ style: DSComponentStyle) -> CGFloat {
        switch gap {
        case .regular: style.space("gap")
        case .tight: style.space("gapTight")
        case .none: 0
        }
    }
}

private struct DSSplitRowIsEnd: LayoutValueKey {
    static let defaultValue = false
}

private struct DSSplitRowLayout: Layout {
    let align: DSSplitRowAlign
    let startGap, endGap, between, lineGap: CGFloat
    let glyphEdge: DSSplitRowGlyphEdge

    private struct Group {
        var items: [LayoutSubview]
        /// What each item takes of its line. One that hangs over the row's edge takes less than its size.
        var sizes: [CGSize]
        var gap: CGFloat
        /// How far the first item hangs over the row's start.
        var hang: CGFloat = 0

        var width: CGFloat { sizes.map(\.width).reduce(0, +) + gap * CGFloat(max(0, sizes.count - 1)) }
    }

    private func groups(_ subviews: Subviews) -> (start: Group, end: Group) {
        func group(_ isEnd: Bool, gap: CGFloat) -> Group {
            let items = subviews.filter { $0[DSSplitRowIsEnd.self] == isEnd }
            return Group(items: items, sizes: items.map { $0.sizeThatFits(.unspecified) }, gap: gap)
        }
        var start = group(false, gap: startGap), end = group(true, gap: endGap)
        if glyphEdge == .start || glyphEdge == .both, let first = start.items.first {
            start.hang = first[DSGlyphInset.self]
            start.sizes[0].width -= start.hang
        }
        if glyphEdge == .end || glyphEdge == .both, let last = end.items.last { end.sizes[end.sizes.count - 1].width -= last[DSGlyphInset.self] }
        return (start, end)
    }

    private func fits(_ start: Group, _ end: Group, in width: CGFloat) -> Bool {
        start.width + end.width + (start.items.isEmpty || end.items.isEmpty ? 0 : between) <= width + 0.01
    }

    /// Only an item wider than the row has to wrap inside itself.
    private func lines(_ group: inout Group, width: CGFloat) -> [DSFlow.Line] {
        for index in group.items.indices where group.sizes[index].width > width + 0.01 {
            group.sizes[index] = group.items[index].sizeThatFits(ProposedViewSize(width: width, height: nil))
        }
        return DSFlow.lines(group.sizes, width: width, gap: group.gap)
    }

    private func height(_ lines: [DSFlow.Line]) -> CGFloat {
        lines.map(\.size.height).reduce(0, +) + lineGap * CGFloat(max(0, lines.count - 1))
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        var (start, end) = groups(subviews)
        let natural = start.width + between + end.width
        let width = proposal.asksForLeast ? subviews.leastWidth : proposal.room ?? natural
        if fits(start, end, in: width) { return CGSize(width: width, height: (start.sizes + end.sizes).map(\.height).max() ?? 0) }
        let heights = [lines(&start, width: width), lines(&end, width: width)].filter { !$0.isEmpty }.map(height)
        return CGSize(width: width, height: heights.reduce(0, +) + lineGap * CGFloat(max(0, heights.count - 1)))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var (start, end) = groups(subviews)
        if fits(start, end, in: bounds.width) {
            place(start, start.items.indices, x: bounds.minX, y: bounds.minY, height: bounds.height)
            place(end, end.items.indices, x: bounds.maxX - end.width, y: bounds.minY, height: bounds.height)
            return
        }
        var y = bounds.minY
        for line in lines(&start, width: bounds.width) {
            place(start, line.items, x: bounds.minX, y: y, height: line.size.height)
            y += line.size.height + lineGap
        }
        for line in lines(&end, width: bounds.width) {
            place(end, line.items, x: bounds.maxX - line.size.width, y: y, height: line.size.height)
            y += line.size.height + lineGap
        }
    }

    private func place(_ group: Group, _ range: Range<Int>, x: CGFloat, y: CGFloat, height: CGFloat) {
        var x = x
        for index in range {
            let isHanging = index == 0 && group.hang > 0, size = group.sizes[index], item = group.items[index]
            // An item that hangs over an edge keeps the size it wants.
            let isWhole = item.sizeThatFits(.unspecified).width <= size.width + 0.01 || item[DSGlyphInset.self] > 0
            item.place(
                at: CGPoint(x: isHanging ? x - group.hang : x, y: align == .top ? y : y + (height - size.height) / 2),
                proposal: isWhole ? .unspecified : ProposedViewSize(size)
            )
            x += size.width + group.gap
        }
    }
}
