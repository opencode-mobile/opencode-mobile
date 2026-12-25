import SwiftUI

/// `dsShape` with square corners along some edges, for boxes that join a neighbour there.
struct DSBoxShape: InsettableShape {
    let radius: CGFloat
    var squareEdges: Edge.Set = []
    private var inset: CGFloat = 0

    init(radius: CGFloat, squareEdges: Edge.Set = []) {
        self.radius = radius
        self.squareEdges = squareEdges
    }

    func inset(by amount: CGFloat) -> DSBoxShape {
        var copy = self
        copy.inset += amount
        return copy
    }

    /// Leading is the left side here; SwiftUI mirrors shapes in right-to-left layouts.
    func path(in rect: CGRect) -> Path {
        guard !squareEdges.isEmpty else { return dsShape(radius).inset(by: inset).path(in: rect) }
        let round = min(radius, rect.width / 2, rect.height / 2)
        func corner(_ edges: Edge.Set) -> CGFloat { squareEdges.isDisjoint(with: edges) ? max(0, round) : 0 }
        return UnevenRoundedRectangle(
            topLeadingRadius: corner([.top, .leading]),
            bottomLeadingRadius: corner([.bottom, .leading]),
            bottomTrailingRadius: corner([.bottom, .trailing]),
            topTrailingRadius: corner([.top, .trailing]),
            style: .continuous
        )
        .inset(by: inset)
        .path(in: rect)
    }
}
