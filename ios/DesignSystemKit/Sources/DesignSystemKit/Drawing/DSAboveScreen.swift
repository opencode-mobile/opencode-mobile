import SwiftUI

public extension View {
    /// For what lies over a screen and is no part of it, such as the controls of a gallery that shows the screen. A press on it is not
    /// one on the screen: it works at once, and a row of Swipe Actions that is open stays open.
    ///
    /// With `isFirstStop` keyboard focus begins with it, in the `dsOverlayHost` that shows the screen.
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
