import SwiftUI
#if canImport(UIKit)
    import UIKit
#endif

/// Follows a finger that moves sideways. A swipe up or down is left to the page, so it still scrolls
/// when the swipe starts on a slider.
struct DSSidewaysDrag: ViewModifier {
    @Binding var isDragging: Bool
    /// Gets the finger's distance from the left edge of the view.
    let onMove: (CGFloat) -> Void
    @Environment(\.isEnabled) private var isEnabled

    func body(content: Content) -> some View { follower(content).dsTakesSideDrags() }

    @ViewBuilder private func follower(_ content: Content) -> some View {
        #if os(iOS)
            if #available(iOS 18, *) {
                content.gesture(DSSidewaysPan(isEnabled: isEnabled, isDragging: $isDragging, onMove: onMove))
            } else {
                content.modifier(DSPlainDrag(isDragging: $isDragging, onMove: onMove))
            }
        #else
            content.modifier(DSPlainDrag(isDragging: $isDragging, onMove: onMove))
        #endif
    }
}

private struct DSPlainDrag: ViewModifier {
    @Binding var isDragging: Bool
    let onMove: (CGFloat) -> Void
    /// Goes back to false when the system cancels the drag, which `onEnded` does not report.
    @GestureState private var isActive = false

    func body(content: Content) -> some View {
        content
            .gesture(
                DragGesture()
                    .updating($isActive) { drag, state, _ in state = state || isSideways(drag) }
                    .onChanged { if isActive || isSideways($0) { onMove($0.location.x) } }
            )
            .onChange(of: isActive) { isDragging = isActive }
    }

    private func isSideways(_ drag: DragGesture.Value) -> Bool { abs(drag.translation.width) >= abs(drag.translation.height) }
}

#if os(iOS)
    /// From iOS 18 a SwiftUI drag keeps the scroll view around it from scrolling, whichever way the finger
    /// goes. A recognizer that refuses to begin does not.
    @available(iOS 18, *)
    private struct DSSidewaysPan: UIGestureRecognizerRepresentable {
        let isEnabled: Bool
        @Binding var isDragging: Bool
        let onMove: (CGFloat) -> Void

        func makeCoordinator(converter _: CoordinateSpaceConverter) -> Coordinator { Coordinator() }

        func makeUIGestureRecognizer(context: Context) -> UIPanGestureRecognizer {
            let recognizer = UIPanGestureRecognizer()
            recognizer.maximumNumberOfTouches = 1
            recognizer.delegate = context.coordinator
            return recognizer
        }

        func updateUIGestureRecognizer(_ recognizer: UIPanGestureRecognizer, context _: Context) {
            recognizer.isEnabled = isEnabled
        }

        func handleUIGestureRecognizerAction(_ recognizer: UIPanGestureRecognizer, context: Context) {
            switch recognizer.state {
            case .began, .changed:
                isDragging = true
                onMove(context.converter.localLocation.x)
            default: isDragging = false
            }
        }

        final class Coordinator: NSObject, UIGestureRecognizerDelegate {
            func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
                guard let pan = recognizer as? UIPanGestureRecognizer else { return true }
                let velocity = pan.velocity(in: pan.view)
                return abs(velocity.x) > abs(velocity.y)
            }
        }
    }
#endif
