import SwiftUI

/// The chosen items of a row that scrolls sideways that a person has scrolled away from. It draws nothing.
@MainActor final class DSChosenAway { var ids: Set<AnyHashable> = [] }

/// "What is chosen stays in view" in the spec: an item that was in view still is after the row or the item changes its width. On every
/// item of the row.
struct DSStaysInView: ViewModifier {
    /// Where the item and the part of the row that shows are to each other.
    struct Place: Equatable {
        let item: CGSize
        /// Counted from the item's left side.
        let shown: CGRect

        func hasSizes(of other: Place) -> Bool { abs(item.width - other.item.width) < 0.1 && abs(shown.width - other.shown.width) < 0.1 }
        /// A pixel more or less is no scrolling.
        var isInView: Bool { shown.minX < 1 && shown.maxX > item.width - 1 }
    }

    let id: AnyHashable
    let isChosen: Bool
    let away: DSChosenAway
    /// False in a row that shows its chosen item when it appears.
    var mayStartAway = false
    /// Scrolls to the first chosen item that is not away.
    let show: () -> Void
    @State private var last: Place?

    func body(content: Content) -> some View {
        content.onGeometryChange(for: Place?.self) { [isChosen] item in
            guard isChosen, let shown = item.bounds(of: .scrollView(axis: .horizontal)) else { return nil }
            return Place(item: item.size, shown: shown)
        } action: { place in
            let before = last
            last = place
            guard let place else { return _ = away.ids.remove(id) }
            guard let before else {
                if mayStartAway, !place.isInView { away.ids.insert(id) }
                return
            }
            if !place.hasSizes(of: before) {
                if !place.isInView, !away.ids.contains(id) { show() }
            } else if place.isInView {
                away.ids.remove(id)
            } else {
                away.ids.insert(id)
            }
        }
    }
}
