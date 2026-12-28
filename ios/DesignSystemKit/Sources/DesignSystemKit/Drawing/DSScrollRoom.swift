import SwiftUI

extension EnvironmentValues {
    /// How tall what the content here scrolls in may be, such as the body of a sheet between its bar and its actions. It
    /// does not depend on the content. Nil on a page, where the window counts.
    @Entry var dsScrollRoom: CGFloat?
}

extension View {
    /// Tells the height of the window, and again when it changes.
    @ViewBuilder func dsReadsWindowHeight(_ action: @escaping (CGFloat) -> Void) -> some View {
        #if os(iOS)
            background { DSWindowHeight(action: action).accessibilityHidden(true) }
        #else
            self
        #endif
    }
}

#if os(iOS)
    private struct DSWindowHeight: UIViewRepresentable {
        let action: (CGFloat) -> Void

        func makeUIView(context _: Context) -> Reader { Reader() }
        func updateUIView(_ view: Reader, context _: Context) { view.action = action }
        static func dismantleUIView(_ view: Reader, coordinator _: ()) { view.gauge.removeFromSuperview() }

        final class Reader: UIView {
            var action: (CGFloat) -> Void = { _ in }
            fileprivate let gauge = Gauge()

            override func didMoveToWindow() {
                super.didMoveToWindow()
                isUserInteractionEnabled = false
                gauge.removeFromSuperview()
                guard let window else { return }
                gauge.action = { [weak self] in self?.action($0) }
                gauge.frame = CGRect(x: 0, y: 0, width: 0, height: window.bounds.height)
                window.insertSubview(gauge, at: 0)
            }
        }

        /// As tall as the window. A window tells nobody else that it changed: this view keeps its place when only the lower
        /// edge of the window moves.
        fileprivate final class Gauge: UIView {
            var action: (CGFloat) -> Void = { _ in }
            private var last: CGFloat = 0

            init() {
                super.init(frame: .zero)
                autoresizingMask = .flexibleHeight
                isUserInteractionEnabled = false
                isAccessibilityElement = false
            }

            @available(*, unavailable) required init?(coder _: NSCoder) { nil }

            override func layoutSubviews() {
                super.layoutSubviews()
                let height = bounds.height
                guard height > 0, height != last else { return }
                last = height
                // Not while the views are being laid out.
                Task { [weak self] in self?.action(height) }
            }
        }
    }
#endif
