import SwiftUI

/// A rounded box, with square corners along the edges where it joins a neighbour.
public struct DSBoxShape: InsettableShape {
    let radius: CGFloat
    var squareEdges: Edge.Set = []
    private var inset: CGFloat = 0

    init(radius: CGFloat, squareEdges: Edge.Set = []) {
        self.radius = radius
        self.squareEdges = squareEdges
    }

    public func inset(by amount: CGFloat) -> DSBoxShape {
        var copy = self
        copy.inset += amount
        return copy
    }

    /// Leading is the left side here; SwiftUI mirrors shapes in right-to-left layouts.
    public func path(in rect: CGRect) -> Path {
        let round = max(0, min(radius, rect.width / 2, rect.height / 2))
        let style = dsCornerStyle(round, in: rect.size)
        guard !squareEdges.isEmpty else {
            return RoundedRectangle(cornerRadius: round, style: style).inset(by: inset).path(in: rect)
        }
        func corner(_ edges: Edge.Set) -> CGFloat { squareEdges.isDisjoint(with: edges) ? round : 0 }
        return UnevenRoundedRectangle(
            topLeadingRadius: corner([.top, .leading]),
            bottomLeadingRadius: corner([.bottom, .leading]),
            bottomTrailingRadius: corner([.bottom, .trailing]),
            topTrailingRadius: corner([.top, .trailing]),
            style: style
        )
        .inset(by: inset)
        .path(in: rect)
    }
}

/// Continuous corners where they fit. They run further along the edge than the radius, so on a pill they
/// would flatten its round ends; those are true arcs.
func dsCornerStyle(_ radius: CGFloat, in size: CGSize) -> RoundedCornerStyle {
    let reach: CGFloat = 1.528665
    return radius * reach > min(size.width, size.height) / 2 ? .circular : .continuous
}
