import SwiftUI

public extension View {
    /// For what lies over a screen and is no part of it, such as the controls of a gallery that shows the screen. A press on it is not
    /// one on the screen: it works at once, and a row of Swipe Actions that is open stays open.
    ///
    /// With `isFirstStop` keyboard focus begins with it, in the `dsOverlayHost` that shows the screen, and Tab goes round it and every
    /// stop of the screen in reading order.
    @ViewBuilder func dsAboveScreen(isFirstStop: Bool = false) -> some View {
        #if os(iOS)
            background { DSAboveScreenMark(isFirstStop: isFirstStop).accessibilityHidden(true) }
        #else
            self
        #endif
    }
}

/// Which presses close an open row of Swipe Actions, and do nothing more.
enum DSOutsidePlace {
    /// `controlsEnd` is how far down the controls above the page reach, and `above` is what lies over the screen.
    static func closes(_ place: CGPoint, row: CGRect, controlsEnd: CGFloat, above: [CGRect]) -> Bool {
        !row.contains(place) && place.y >= controlsEnd && !above.contains { $0.contains(place) }
    }
}

/// Where Tab goes on a screen with a first stop over it. The system puts what lies over the screen among its stops by its place, and
/// when it starts again after the last one it goes back to what had focus before, so it would leave out the others.
enum DSTabRing {
    /// - Parameters:
    ///   - groups: The group of each control, in the order they are to be reached. The controls of a group are one stop for Tab.
    ///   - offered: Where the system would go. It may choose the control in the right group, such as the one that had focus last.
    /// - Returns: The control that gets focus.
    static func next(from index: Int, groups: [Int], offered: Int?, isForward: Bool) -> Int {
        var stops: [Int] = []
        for group in groups where !stops.contains(group) { stops.append(group) }
        guard let now = stops.firstIndex(of: groups[index]) else { return index }
        let group = stops[(now + (isForward ? 1 : stops.count - 1)) % stops.count]
        if let offered, groups[offered] == group { return offered }
        return groups.firstIndex(of: group) ?? index
    }
}

#if os(iOS)
    struct DSAboveScreenMark: UIViewRepresentable {
        let isFirstStop: Bool

        final class Mark: UIView {
            private static let all = NSHashTable<Mark>.weakObjects()
            var isFirstStop = false
            var place: CGRect { convert(bounds, to: nil) }

            static func marks(in window: UIWindow?) -> [Mark] { all.allObjects.filter { $0.window != nil && $0.window === window } }

            override func didMoveToWindow() {
                super.didMoveToWindow()
                if window == nil { Self.all.remove(self) } else { Self.all.add(self) }
            }
        }

        func makeUIView(context _: Context) -> Mark {
            let mark = Mark()
            mark.isUserInteractionEnabled = false
            return mark
        }

        func updateUIView(_ mark: Mark, context _: Context) { mark.isFirstStop = isFirstStop }
    }
#endif
