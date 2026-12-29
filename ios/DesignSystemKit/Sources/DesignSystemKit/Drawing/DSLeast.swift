import SwiftUI

// How narrow something can get. A Grid asks its items for that by offering them no width, and has a column less when one needs more than
// a cell. So a layout that otherwise takes the width it is given answers here with what its parts need, stacked as they are when narrow.

extension ProposedViewSize {
    var asksForLeast: Bool { width.map { $0 <= 0 } ?? false }

    /// The width that is offered. Nil without one, and when the question is another.
    var room: CGFloat? { width.flatMap { $0.isFinite && $0 > 0 ? $0 : nil } }
}

extension LayoutSubview {
    var leastWidth: CGFloat { sizeThatFits(ProposedViewSize(width: 0, height: nil)).width }
}

extension Sequence<LayoutSubview> {
    /// Of all of them under each other.
    var leastWidth: CGFloat { map(\.leastWidth).max() ?? 0 }
}

extension View {
    /// As `frame(minWidth:)`, which hides that what is in it needs more than that.
    func dsLeastFrame(width: CGFloat, alignment: Alignment = .center) -> some View {
        ZStack(alignment: alignment) {
            Color.clear.frame(width: width, height: 0).accessibilityHidden(true)
            self
        }
    }
}
