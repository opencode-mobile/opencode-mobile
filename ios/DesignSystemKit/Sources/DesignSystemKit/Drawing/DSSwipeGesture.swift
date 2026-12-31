import SwiftUI

/// Follows a finger that moves sideways, in the reading direction. One that moves up or down is left to the page.
struct DSSwipeGesture: ViewModifier {
    /// Only for a finger that comes down this close to the leading edge. Nil for all of the view.
    var edge: CGFloat?
    /// How far the finger goes sideways before anything follows it, and then from there. Nil is the platform's own way, which counts.
    var start: CGFloat?
    /// How many times further sideways than up or down it has to go.
    var slope: CGFloat = 1
    let onMove: (_ distance: CGFloat) -> Void
    /// Gets the distance, the average speed in units a second, and how much further a scroll view would go by itself.
    let onEnd: (_ distance: CGFloat, _ speed: CGFloat, _ further: CGFloat) -> Void
    let onCancel: () -> Void
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.isEnabled) private var isEnabled

    func body(content: Content) -> some View {
        #if os(iOS)
            content.background {
                DSSwipeProbe(edge: edge, start: start, slope: slope, sign: layoutDirection == .rightToLeft ? -1 : 1, isOn: isEnabled, onMove: onMove, onEnd: onEnd, onCancel: onCancel)
                    .accessibilityHidden(true)
            }
        #else
            content
        #endif
    }
}

#if os(iOS)
    /// Puts a pan on the scroll view around, as the scroll view's own is. Beside a SwiftUI gesture the row's button takes
    /// the finger as often as not; one on the view around takes it from the button.
    private struct DSSwipeProbe: UIViewRepresentable {
        let edge: CGFloat?
        let start: CGFloat?
        let slope: CGFloat
        let sign: CGFloat
        let isOn: Bool
        let onMove: (CGFloat) -> Void
        let onEnd: (CGFloat, CGFloat, CGFloat) -> Void
        let onCancel: () -> Void

        func makeUIView(context _: Context) -> Probe { Probe() }

        func updateUIView(_ probe: Probe, context _: Context) {
            probe.parent = self
            probe.pan.isEnabled = isOn
            (probe.pan.least, probe.pan.slope) = (start, slope)
        }

        final class Probe: UIView, UIGestureRecognizerDelegate, DSSideDrags.Taker {
            var parent: DSSwipeProbe?
            let pan = Pan()

            override func didMoveToWindow() {
                super.didMoveToWindow()
                DSSideDrags.follow(self)
                isUserInteractionEnabled = false
                pan.view?.removeGestureRecognizer(pan)
                guard window != nil else { return }
                pan.maximumNumberOfTouches = 1
                pan.delegate = self
                pan.removeTarget(self, action: nil)
                pan.addTarget(self, action: #selector(panned))
                let around = sequence(first: superview, next: { $0?.superview }).first { $0 is UIScrollView } as? UIView
                let page = sequence(first: self as UIResponder, next: \.next).first { $0 is UIViewController } as? UIViewController
                (around ?? page?.view)?.addGestureRecognizer(pan)
            }

            override func willMove(toWindow window: UIWindow?) {
                super.willMove(toWindow: window)
                if window == nil { pan.view?.removeGestureRecognizer(pan) }
            }

            @objc private func panned() {
                guard let parent else { return }
                let distance = pan.distance * parent.sign
                switch pan.state {
                case .began, .changed: parent.onMove(distance)
                case .ended: parent.onEnd(distance, pan.averageSpeed, pan.further * parent.sign)
                default: parent.onCancel()
                }
            }

            func gestureRecognizer(_: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
                takesSideDrag(at: touch.location(in: self))
            }

            func takesSideDrag(at place: CGPoint) -> Bool {
                guard bounds.contains(place), let parent, parent.isOn else { return false }
                return parent.edge.map { (parent.sign < 0 ? bounds.maxX - place.x : place.x - bounds.minX) <= $0 } ?? true
            }

            override func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
                guard recognizer === pan else { return super.gestureRecognizerShouldBegin(recognizer) }
                // Its own translation leaves out what the finger did before, and may still be nothing.
                return abs(pan.moved.width) > abs(pan.moved.height) * pan.slope
            }

            // The page scrolls as soon as the finger has gone up or down.
            func gestureRecognizer(_: UIGestureRecognizer, shouldBeRequiredToFailBy other: UIGestureRecognizer) -> Bool {
                guard let scroll = other.view as? UIScrollView, other === scroll.panGestureRecognizer else { return false }
                // The one around, or one inside.
                return scroll === pan.view || bounds.contains(other.location(in: self))
            }
        }

        /// Knows when and where the finger came down, which is before the pan begins.
        final class Pan: UIPanGestureRecognizer {
            private var start: (place: CGPoint, time: TimeInterval)?
            private var last: TimeInterval = 0
            /// How far it goes sideways before it may begin.
            var least: CGFloat?
            var slope: CGFloat = 1
            /// Where it was when `least` let it through.
            private var passed: CGFloat = 0

            var moved: CGSize {
                guard let start else { return .zero }
                let place = location(in: view?.window)
                return CGSize(width: place.x - start.place.x, height: place.y - start.place.y)
            }

            var distance: CGFloat { moved.width - passed }

            var further: CGFloat {
                let rate = UIScrollView.DecelerationRate.normal.rawValue
                return velocity(in: view?.window).x / 1000 * rate / (1 - rate)
            }

            var averageSpeed: CGFloat { start.map { abs(distance) / max(0.001, last - $0.time) } ?? 0 }

            override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent) {
                if start == nil, let touch = touches.first { start = (touch.location(in: view?.window), touch.timestamp) }
                super.touchesBegan(touches, with: event)
            }

            override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent) {
                last = event.timestamp
                if state == .possible, let least, let start, let place = touches.first?.location(in: view?.window) {
                    let across = place.x - start.place.x
                    // One that goes up or down is let through at once, so that the page need not wait.
                    if abs(across) < least, abs(across) > abs(place.y - start.place.y) * slope { return }
                    passed = across
                }
                super.touchesMoved(touches, with: event)
            }

            override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent) {
                last = event.timestamp
                super.touchesEnded(touches, with: event)
            }

            override func reset() {
                super.reset()
                start = nil
                passed = 0
            }
        }
    }
#endif
