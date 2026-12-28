import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// One of the styles on the Compare page.
struct ComparedSide: Identifiable {
    /// Of the views it is drawn with.
    let id: Int
    /// 0 for the first one on the page.
    let place: Int
    let theme: DSTheme
}

extension EnvironmentValues {
    /// The sides of the Compare page, from the start. Empty elsewhere.
    @Entry var compared: [ComparedSide] = []
}

/// The same views once for each side, next to each other. They wrap together, so a specimen starts at the same height in both.
struct ComparedRows<Content: View>: View {
    /// Whether every view has a line of its own.
    var isColumn = false
    @ViewBuilder let content: Content
    @Environment(\.compared) private var sides

    var body: some View {
        PairLayout(sides: sides.count, isColumn: isColumn) {
            ForEach(sides) { side in
                Group { content }
                    .modifier(DrawnOnSide(side: side, count: sides.count))
                    .layoutValue(key: SideKey.self, value: side.place)
            }
        }
    }
}

private struct DrawnOnSide: ViewModifier {
    let side: ComparedSide
    let count: Int
    @Environment(\.specimenStore) private var store
    @Environment(PageScroller.self) private var scroller: PageScroller?

    func body(content: Content) -> some View {
        content
            .inStyle()
            .environment(\.dsTheme, side.theme)
            .environment(\.compareSide, side.id)
            .dsOverlayPane(side.place, of: count)
            // The place on the page is that of the first side.
            .environment(side.place == 0 ? scroller : nil)
            // What was done on the other side is here at once.
            .transaction { change in
                if let hand = store?.hand, hand != side.id {
                    change.animation = nil
                    change.disablesAnimations = true
                }
            }
    }
}

private nonisolated struct SideKey: LayoutValueKey {
    static let defaultValue = 0
}

/// Lays the views of each side out as `WrapLayout` does, with the same views on a line and lines that start together.
private struct PairLayout: Layout {
    let sides: Int
    let isColumn: Bool

    private static let margin: CGFloat = 16, spacing: CGFloat = 32, lines: CGFloat = 24

    private struct Line {
        var indices: [Int] = []
        /// Of each side.
        var widths, heights: [CGFloat]
    }

    private struct Plan {
        var lines: [Line] = []
        var views: [[LayoutSubview]]
        var sizes: [[CGSize]]
        var height: CGFloat { lines.map { $0.heights.max() ?? 0 }.reduce(0, +) + PairLayout.lines * CGFloat(max(0, lines.count - 1)) }
    }

    private func plan(_ subviews: Subviews, width: CGFloat) -> Plan {
        let room = width / CGFloat(max(1, sides)) - 2 * Self.margin
        let views = (0 ..< sides).map { side in subviews.filter { $0[SideKey.self] == side } }
        let sizes = views.map { $0.map { $0.sizeThatFits(ProposedViewSize(width: room, height: nil)) } }
        var plan = Plan(views: views, sizes: sizes)
        for index in 0 ..< (sizes.map(\.count).min() ?? 0) {
            let own = sizes.map { $0[index] }
            if let last = plan.lines.last, !isColumn, zip(last.widths, own).allSatisfy({ $0 + Self.spacing + $1.width <= room }) {
                plan.lines[plan.lines.count - 1] = Line(
                    indices: last.indices + [index], widths: zip(last.widths, own).map { $0 + Self.spacing + $1.width }, heights: zip(last.heights, own).map { max($0, $1.height) }
                )
            } else {
                plan.lines.append(Line(indices: [index], widths: own.map(\.width), heights: own.map(\.height)))
            }
        }
        return plan
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions().width
        return CGSize(width: width, height: plan(subviews, width: width).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width)
        // The width they were measured with: a row that gets exactly its own may break a word.
        let room = bounds.width / CGFloat(max(1, sides)) - 2 * Self.margin
        var y = bounds.minY
        for line in plan.lines {
            for side in 0 ..< sides {
                var x = bounds.minX + bounds.width / CGFloat(sides) * CGFloat(side) + Self.margin
                for index in line.indices {
                    let size = plan.sizes[side][index]
                    plan.views[side][index].place(at: CGPoint(x: x, y: y + line.heights[side] - size.height), proposal: ProposedViewSize(width: room, height: size.height))
                    x += size.width + Self.spacing
                }
            }
            y += (line.heights.max() ?? 0) + Self.lines
        }
    }
}
