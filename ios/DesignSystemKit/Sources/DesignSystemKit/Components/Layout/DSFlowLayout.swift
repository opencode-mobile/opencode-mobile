import SwiftUI

/// The room between two items: a step of the style, or units for a layout of the app's that lies between two steps.
public enum DSFlowGap: Equatable, Sendable {
    case step(DSSpaceStep)
    case units(CGFloat)

    func length(_ theme: DSTheme) -> CGFloat {
        switch self {
        case let .step(step): theme.space[step]
        case let .units(units): units
        }
    }
}

/// Lays items out in a row and wraps to the next line.
public struct DSFlowLayout<Items: View>: View {
    private let gap: DSFlowGap?
    private let lineGap: DSFlowGap?
    private let items: Items
    @Environment(\.dsTheme) private var theme

    /// `gap` takes the place of the style's. `lineGap` is the room between lines, the same as `gap` when left out.
    public init(gap: DSFlowGap? = nil, lineGap: DSFlowGap? = nil, @ViewBuilder items: () -> Items) {
        self.gap = gap
        self.lineGap = lineGap
        self.items = items()
    }

    public var body: some View {
        DSFlow(gap: gap?.length(theme) ?? theme.component("flowLayout").space("gap"), lineGap: lineGap?.length(theme)) { items }
    }
}

/// The layout behind `DSFlowLayout`, for components with a gap of their own.
struct DSFlow: Layout {
    let gap: CGFloat
    /// Nil is `gap`.
    var lineGap: CGFloat?
    var alignsToEnd = false

    struct Line: Equatable {
        var items: Range<Int>
        var size: CGSize
    }

    static func lines(_ sizes: [CGSize], width: CGFloat, gap: CGFloat) -> [Line] {
        // A hugging parent hands back the exact width, which may be off by a rounding error.
        let room = width + 0.01
        return sizes.indices.reduce(into: []) { lines, index in
            let size = sizes[index]
            if let last = lines.last, last.size.width + gap + size.width <= room {
                lines[lines.count - 1] = Line(
                    items: last.items.lowerBound ..< index + 1,
                    size: CGSize(width: last.size.width + gap + size.width, height: max(last.size.height, size.height))
                )
            } else {
                lines.append(Line(items: index ..< index + 1, size: size))
            }
        }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        let lines = Self.lines(sizes(subviews, width: width), width: width, gap: gap)
        return CGSize(
            width: lines.map(\.size.width).max() ?? 0,
            height: lines.map(\.size.height).reduce(0, +) + (lineGap ?? gap) * CGFloat(max(0, lines.count - 1))
        )
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let sizes = sizes(subviews, width: bounds.width)
        var y: CGFloat = 0
        for line in Self.lines(sizes, width: bounds.width, gap: gap) {
            // From the edge of the layout, or a sum of roundings moves a text that lies between two pixels.
            var x = alignsToEnd ? bounds.width - line.size.width : 0
            for index in line.items {
                let point = CGPoint(x: bounds.minX + x, y: bounds.minY + y + (line.size.height - sizes[index].height) / 2)
                subviews[index].place(at: point, proposal: ProposedViewSize(sizes[index]))
                x += sizes[index].width + gap
            }
            y += line.size.height + (lineGap ?? gap)
        }
    }

    /// Natural sizes. Only an item wider than the line has to wrap inside itself.
    private func sizes(_ subviews: Subviews, width: CGFloat) -> [CGSize] {
        subviews.map { subview in
            let natural = subview.sizeThatFits(.unspecified)
            return natural.width <= width + 0.01 ? natural : subview.sizeThatFits(ProposedViewSize(width: width, height: nil))
        }
    }
}
