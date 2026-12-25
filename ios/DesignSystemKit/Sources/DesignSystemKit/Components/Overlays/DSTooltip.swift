import SwiftUI
#if os(iOS)
    import UIKit
#endif

/// A short hint about one element. This is the bubble alone; `dsTooltip(_:edge:)` puts it on an element.
public struct DSTooltip: View {
    public enum Edge: String, CaseIterable, Sendable { case above, below }

    private let text: String
    @Environment(\.dsTheme) private var theme

    public init(_ text: String) { self.text = text }

    public var body: some View {
        let style = theme.component("tooltip")
        let stroke = style.stroke("stroke")
        DSHug(maxWidth: theme.size.touch * 5) {
            Text(text)
                .dsTextStyle(style.text("text"))
                .multilineTextAlignment(.center)
                .padding(.horizontal, theme.space.sm + stroke)
                .padding(.vertical, theme.space.xs + stroke)
        }
        .dsBox(DSBox(theme.fill(style.fill("fill"), stroke: stroke), radius: style.radius("radius")))
    }
}

public extension View {
    /// Shows a Tooltip while the pointer is over this element, or for a moment after a long press on it.
    /// VoiceOver reads the text as the element's hint. `isPresented` lets a screen show it by itself.
    func dsTooltip(_ text: String, edge: DSTooltip.Edge = .above, isPresented: Binding<Bool>? = nil) -> some View {
        modifier(DSTooltipPresenter(text: text, edge: edge, external: isPresented))
    }
}

private struct DSTooltipPresenter: ViewModifier {
    let text: String
    let edge: DSTooltip.Edge
    let external: Binding<Bool>?
    @State private var isHovered = false
    @State private var isHeld = false
    @State private var anchor = CGRect.zero
    @State private var size = CGSize.zero
    @State private var window = DSWindowProbe.Reference()
    @Environment(\.dsTheme) private var theme

    /// Time to read a short hint once the finger is up. Not a matter of style.
    private static let readingTime = Duration.seconds(2)

    func body(content: Content) -> some View {
        let isShown = isHovered || isHeld || external?.wrappedValue == true
        content
            .accessibilityHint(text)
            .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { anchor = $0 }
            .background { DSWindowProbe(reference: window) }
            .onHover { isHovered = $0 }
            // Takes the press from a button, so holding it to read the hint does not start its action.
            .highPriorityGesture(LongPressGesture().onEnded { _ in isHeld = true })
            .task(id: isHeld) {
                guard isHeld, (try? await Task.sleep(for: Self.readingTime)) != nil else { return }
                isHeld = false
            }
            .overlay {
                if isShown {
                    DSTooltip(text)
                        .fixedSize()
                        .onGeometryChange(for: CGSize.self) { $0.size } action: { size = $0 }
                        .offset(offset)
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                        .transition(.opacity)
                }
            }
            .zIndex(isShown ? 1 : 0)
            .animation(theme.motion.animation(.quick), value: isShown)
    }

    /// From the middle of the element, where an overlay starts.
    private var offset: CGSize {
        let placement = DSAnchoredPlacement(
            edge: edge == .above ? .top : .bottom,
            alignment: .center,
            gap: theme.space.xs,
            margin: theme.space.xs,
            isRightToLeft: false
        )
        let area = window.area ?? anchor.insetBy(dx: -.greatestFiniteMagnitude / 4, dy: -.greatestFiniteMagnitude / 4)
        let origin = placement.origin(of: size, anchor: anchor, in: area)
        return CGSize(width: origin.x + size.width / 2 - anchor.midX, height: origin.y + size.height / 2 - anchor.midY)
    }
}

/// Finds the window an element is in, so a tooltip can stay inside it.
private struct DSWindowProbe {
    @MainActor final class Reference {
        #if os(iOS)
            weak var view: UIView?
            /// The window without its safe areas.
            var area: CGRect? { view?.window.map { $0.bounds.inset(by: $0.safeAreaInsets) } }
        #else
            var area: CGRect? { nil }
        #endif
    }

    let reference: Reference
}

#if os(iOS)
    extension DSWindowProbe: UIViewRepresentable {
        func makeUIView(context _: Context) -> UIView {
            let view = UIView()
            view.isUserInteractionEnabled = false
            reference.view = view
            return view
        }

        func updateUIView(_ view: UIView, context _: Context) { reference.view = view }
    }
#else
    extension DSWindowProbe: View {
        var body: some View { Color.clear }
    }
#endif
