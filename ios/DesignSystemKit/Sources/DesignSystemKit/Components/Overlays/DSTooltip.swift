import SwiftUI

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
        .dsBox(DSBox(theme.grounds.fill(style.fill("fill"), stroke: stroke), radius: style.radius("radius")))
    }
}

public extension View {
    /// Shows a Tooltip while the pointer is over this element, or for a moment after a long press on it.
    /// VoiceOver reads the text as the element's hint. `isPresented` lets a screen show it by itself. The
    /// bubble is drawn over everything in the nearest Screen Scaffold or `dsTheme`.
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
    @Namespace private var id
    @Environment(\.dsTheme) private var theme

    /// Time to read a short hint once the finger is up. Not a matter of style.
    private static let readingTime = Duration.seconds(2)

    func body(content: Content) -> some View {
        let isShown = isHovered || isHeld || external?.wrappedValue == true
        content
            .accessibilityHint(text)
            .onHover { isHovered = $0 }
            // Takes the press from a button, so holding it to read the hint does not start its action.
            .highPriorityGesture(LongPressGesture().onEnded { _ in isHeld = true })
            .task(id: isHeld) {
                guard isHeld, (try? await Task.sleep(for: Self.readingTime)) != nil else { return }
                isHeld = false
            }
            // Added to what is inside: this element may hold others with a hint.
            .transformAnchorPreference(key: DSTooltipRequests.self, value: .bounds) { requests, bounds in
                if isShown { requests.append(DSTooltipRequest(id: id, text: text, edge: edge, bounds: bounds, theme: theme.offGlass)) }
            }
    }
}

/// A tooltip an element wants shown, in the theme of that element.
private struct DSTooltipRequest: Identifiable {
    let id: Namespace.ID
    let text: String
    let edge: DSTooltip.Edge
    let bounds: Anchor<CGRect>
    let theme: DSTheme
}

private struct DSTooltipRequests: PreferenceKey {
    static var defaultValue: [DSTooltipRequest] { [] }
    static func reduce(value: inout [DSTooltipRequest], nextValue: () -> [DSTooltipRequest]) { value += nextValue() }
}

extension View {
    /// Draws the tooltips of everything inside over this view, so nothing that comes later covers them.
    func dsTooltipHost() -> some View {
        overlayPreferenceValue(DSTooltipRequests.self) { DSTooltipLayer(requests: $0) }
            // Drawn here, so not again further out.
            .transformPreference(DSTooltipRequests.self) { $0 = [] }
    }
}

private struct DSTooltipLayer: View {
    let requests: [DSTooltipRequest]
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection

    var body: some View {
        GeometryReader { area in
            ForEach(requests) { request in
                DSAnchoredLayout(
                    placement: DSAnchoredPlacement(
                        edge: request.edge == .above ? .top : .bottom,
                        alignment: .center,
                        gap: theme.space.xs,
                        margin: theme.space.xs,
                        isRightToLeft: layoutDirection == .rightToLeft
                    ),
                    anchor: area[request.bounds]
                ) {
                    DSTooltip(request.text)
                }
                .environment(\.dsTheme, request.theme)
                .transition(.opacity)
            }
        }
        .animation(theme.motion.animation(.quick), value: requests.map(\.id))
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}
