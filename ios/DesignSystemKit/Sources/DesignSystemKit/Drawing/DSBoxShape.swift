import SwiftUI

/// A rounded box, with square corners along the edges where it joins a neighbour.
public struct DSBoxShape: InsettableShape {
    let radius: CGFloat
    var squareEdges: Edge.Set = []
    /// Takes the place of `radius` where the corners differ.
    var corners: RectangleCornerRadii?
    /// The system's own corners on a pill too, whose ends are no true arcs. A square one stays a circle, unless `isCapsule`.
    var isSystem = false
    /// `corners` that are arcs, for two parts that meet.
    var hasArcs = false
    var isCapsule = false
    private var inset: CGFloat = 0

    init(radius: CGFloat, squareEdges: Edge.Set = [], corners: RectangleCornerRadii? = nil, hasArcs: Bool = false) {
        self.radius = radius
        self.squareEdges = squareEdges
        self.corners = corners
        self.hasArcs = hasArcs
    }

    /// As the style of `theme` draws its corners.
    func like(_ theme: DSTheme, isCapsule: Bool = false) -> DSBoxShape {
        var copy = self
        (copy.isSystem, copy.isCapsule) = (theme.style.hasSystemCorners, isCapsule)
        return copy
    }

    public func inset(by amount: CGFloat) -> DSBoxShape {
        var copy = self
        copy.inset += amount
        return copy
    }

    /// SwiftUI's own box is not mirrored, which would move the softened pixels of its edges, so one with the system's corners is not either.
    public var layoutDirectionBehavior: LayoutDirectionBehavior { isSystem && corners == nil && squareEdges.isEmpty ? .fixed : .mirrors }

    /// Leading is the left side here; SwiftUI mirrors shapes in right-to-left layouts.
    public func path(in rect: CGRect) -> Path {
        if let corners {
            return UnevenRoundedRectangle(cornerRadii: corners, style: hasArcs ? .circular : .continuous).inset(by: inset).path(in: rect)
        }
        let round = max(0, min(radius, rect.width / 2, rect.height / 2))
        let isCircle = rect.width == rect.height && round >= rect.width / 2 && !isCapsule
        // Between two pixels the sides of a square are rounded apart by one. SwiftUI's own circle stays one.
        if isSystem, !isCapsule, squareEdges.isEmpty, rect.width != rect.height, abs(rect.width - rect.height) < 0.5, round >= min(rect.width, rect.height) / 2 {
            return Circle().inset(by: inset).path(in: rect)
        }
        let style = isSystem && !isCircle ? .continuous : dsCornerStyle(round, in: rect.size)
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

/// `pixels: system`: content is centred in two frames, as in an app's own button. A glyph or a line that falls between two pixels then goes the same way.
struct DSCentredAgain: ViewModifier {
    let isOn: Bool
    var least: CGSize?

    func body(content: Content) -> some View {
        if !isOn { content } else if let least { content.frame(minWidth: least.width, minHeight: least.height) } else { content.frame(width: nil, height: nil) }
    }
}
