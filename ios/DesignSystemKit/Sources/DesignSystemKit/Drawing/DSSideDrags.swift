import SwiftUI

public extension View {
    /// Says that this follows a finger sideways while `isOn`, so that a pager around leaves the drag to it. The components
    /// say it themselves. What scrolls sideways needs no such word: a pager finds the scroll view.
    @ViewBuilder func dsTakesSideDrags(_ isOn: Bool = true) -> some View {
        #if os(iOS)
            background { DSSideDragMark(isOn: isOn).accessibilityHidden(true) }
        #else
            self
        #endif
    }
}

#if os(iOS)
    /// Where the components on screen follow a finger sideways now, for something around them that does so too.
    @MainActor public enum DSSideDrags {
        /// A view of UIKit's at the place of such a component.
        protocol Taker: UIView {
            /// `place` is in the view.
            func takesSideDrag(at place: CGPoint) -> Bool
        }

        private static let takers = NSHashTable<UIView>.weakObjects()

        static func follow(_ taker: any Taker) { if taker.window == nil { takers.remove(taker) } else { takers.add(taker) } }

        /// Whether a sideways drag that starts at `place` in `view` belongs to a component in it.
        public static func areTaken(at place: CGPoint, in view: UIView) -> Bool {
            takers.allObjects.contains { taker in
                taker.isDescendant(of: view) && (taker as? any Taker)?.takesSideDrag(at: taker.convert(place, from: view)) ?? false
            }
        }
    }

    private struct DSSideDragMark: UIViewRepresentable {
        final class Mark: UIView, DSSideDrags.Taker {
            var isOn = false

            override func didMoveToWindow() {
                super.didMoveToWindow()
                DSSideDrags.follow(self)
            }

            func takesSideDrag(at place: CGPoint) -> Bool { isOn && bounds.contains(place) }
        }

        let isOn: Bool
        @Environment(\.isEnabled) private var isEnabled

        func makeUIView(context _: Context) -> Mark {
            let mark = Mark()
            mark.isUserInteractionEnabled = false
            return mark
        }

        func updateUIView(_ mark: Mark, context _: Context) { mark.isOn = isOn && isEnabled }
    }
#endif
