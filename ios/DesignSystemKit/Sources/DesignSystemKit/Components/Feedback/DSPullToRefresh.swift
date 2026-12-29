import SwiftUI
#if canImport(UIKit)
    import UIKit
#endif

/// Reloads what is in it when a person pulls it down from the top of the page. It goes round the whole content of a page
/// that scrolls, such as a Screen Scaffold's.
///
/// A "Refresh" button before the content does the same without the gesture. It shows only while it has keyboard focus.
public struct DSPullToRefresh<Content: View>: View {
    private enum Placement: String, CaseIterable { case push, over }
    private enum Indicator: String, CaseIterable { case spinner, arrow }

    private let refreshLabel: String
    private let refreshingLabel: String
    private let action: @MainActor () async -> Void
    private let content: Content
    @State private var pull: CGFloat = 0
    @State private var isRefreshing = false
    @State private var isButtonFocused = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Environment(\.accessibilityVoiceOverEnabled) private var hasVoiceOver

    /// The indicator stays until `action` returns. `refreshingLabel` is announced when the work starts; the caller says what
    /// came of it.
    public init(refreshLabel: String, refreshingLabel: String, action: @escaping @MainActor () async -> Void, @ViewBuilder content: () -> Content) {
        self.refreshLabel = refreshLabel
        self.refreshingLabel = refreshingLabel
        self.action = action
        self.content = content()
    }

    public var body: some View {
        let style = theme.component("pullToRefresh")
        let isOver = style.option("placement", as: Placement.self) == .over
        VStack(alignment: .leading, spacing: 0) {
            // Before the content for the keyboard and for VoiceOver, and drawn over it.
            Color.clear.frame(height: 0).overlay(alignment: .top) { ZStack(alignment: .top) { button } }.zIndex(1)
            Color.clear
                .frame(height: isOver ? 0 : share * theme.size.row)
                .overlay { if !isOver { mark(style, isOver: false) } }
                .clipped()
            content.environment(\.dsPreviewState, nil)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .overlay(alignment: .top) {
            if isOver {
                mark(style, isOver: true).offset(y: min(1, share) * theme.size.row - theme.size.controlMd).allowsHitTesting(false)
            }
        }
        .background { DSPullReader(isOn: !isRefreshing, onPull: pulled, onRelease: released).accessibilityHidden(true) }
        .sensoryFeedback(.impact(weight: .light), trigger: isArmed) { !$0 && $1 }
        .accessibilityElement(children: .contain)
        .accessibilityAction(named: refreshLabel) { start() }
    }

    // MARK: State

    /// Of the way to where letting go starts the work.
    private var share: CGFloat { shownPull / DSPull.arm }

    private var shownPull: CGFloat {
        switch previewState {
        case .pulling: DSPull.arm * 0.6
        case .armed, .refreshing: DSPull.arm
        default: isRefreshing ? DSPull.arm : pull
        }
    }

    private var isArmed: Bool { previewState == .armed || !isWorking && pull >= DSPull.arm }
    private var isWorking: Bool { isRefreshing || previewState == .refreshing }

    private func pulled(_ distance: CGFloat) { pull = DSPull.length(after: distance) }

    private func released(_ isDone: Bool) {
        if isDone, isArmed { start() } else { animate { pull = 0 } }
    }

    private func animate(_ change: () -> Void) { withAnimation(reducesMotion ? nil : theme.motion.animation(.standard), change) }

    private func start() {
        guard !isRefreshing else { return }
        animate {
            pull = 0
            isRefreshing = true
        }
        AccessibilityNotification.Announcement(refreshingLabel).post()
        Task {
            await action()
            animate { isRefreshing = false }
        }
    }

    // MARK: Parts

    private func mark(_ style: DSComponentStyle, isOver: Bool) -> some View {
        let isAccent = style.option("color") == "accent"
        let hasArrow = style.option("indicator", as: Indicator.self) == .arrow, isIdle = shownPull == 0
        return ZStack {
            if hasArrow {
                DSIcon(.chevronDown)
                    .rotationEffect(.degrees(isArmed ? 180 : 0))
                    .dsAnimates(.standard, value: isArmed)
                    .opacity(isWorking ? 0 : 1)
            }
            if !hasArrow || isWorking, !isIdle {
                DSSpinner(accessibilityLabel: isWorking ? refreshingLabel : nil)
                    .transformEnvironment(\.dsHoldsStill) { $0 = $0 || !isWorking }
                    .scaleEffect(isWorking ? 1 : 0.4 + 0.6 * min(1, share))
            }
        }
        .environment(\.dsContentColor, isAccent ? theme.colors.accentText : theme.colors.textMuted)
        .dsIconFrame(theme.size.controlMd)
        .modifier(DSPullDisc(elevation: isOver ? style.elevation("elevation") : nil))
        .opacity(min(1, share))
        // The spinner is an element while it has a label. Saying "not hidden" here would make one of the bare frame too.
    }

    /// Not drawn, and there for VoiceOver and the keyboard. The keyboard's order is by place, so for it this is a line across
    /// the top of the content, under which the button shows while it has focus.
    @ViewBuilder private var button: some View {
        if hasVoiceOver {
            drawnButton(state: nil).opacity(0.001)
        } else {
            drawnButton(state: .focused)
                // A secondary button may have no fill, and it stands over the content.
                .background(theme.colors.bg, in: .rect(cornerRadius: theme.component("button").radius("radius")))
                .opacity(isButtonFocused ? 1 : 0)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
            Button(action: start) { Color.clear.frame(height: 2) }
                .buttonStyle(.plain)
                .accessibilityLabel(refreshLabel)
                .dsKeyboardFocus { isButtonFocused = $0 }
                .allowsHitTesting(false)
                // It is wider than the first line below, so it comes before what is on it.
                .padding(.horizontal, -theme.space.sm)
        }
    }

    private func drawnButton(state: DSPreviewState?) -> some View {
        DSButton(refreshLabel, emphasis: .secondary, size: .compact, action: start).fixedSize().dsPreviewState(state)
    }
}

/// How a pull goes: harder the further it is, and never past `longest`.
enum DSPull {
    /// Letting go from here on starts the work.
    static let arm: CGFloat = 72
    static let longest: CGFloat = 120
    /// The finger moves this far before it is a pull.
    static let slip: CGFloat = 4

    static func length(after distance: CGFloat) -> CGFloat { distance <= slip ? 0 : longest * (1 - exp(-distance / longest)) }
}

/// The raised disc under the indicator of `over`.
private struct DSPullDisc: ViewModifier {
    let elevation: DSElevation?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var color

    func body(content: Content) -> some View {
        if let elevation {
            content.environment(\.dsContentColor, color)
                .background { DSDisc(elevation: elevation) }
        } else {
            content
        }
    }
}

private struct DSDisc: View {
    let elevation: DSElevation
    @Environment(\.dsTheme) private var theme

    var body: some View { Color.clear.dsBox(DSBox(theme.fill(.raised), radius: theme.shape.full, elevation: elevation)) }
}

/// Follows the finger on the scroll view around, from its top. The content moves by itself, so the scroll view must not
/// bounce there.
private struct DSPullReader: View {
    let isOn: Bool
    let onPull: (CGFloat) -> Void
    /// Whether the finger let go, and was not interrupted.
    let onRelease: (Bool) -> Void

    var body: some View {
        #if os(iOS)
            DSPullProbe(isOn: isOn, onPull: onPull, onRelease: onRelease)
        #endif
    }
}

#if os(iOS)
    private struct DSPullProbe: UIViewRepresentable {
        let isOn: Bool
        let onPull: (CGFloat) -> Void
        let onRelease: (Bool) -> Void

        func makeUIView(context _: Context) -> Probe { Probe() }
        func updateUIView(_ probe: Probe, context _: Context) { probe.parent = self }

        final class Probe: UIView {
            var parent: DSPullProbe?
            private weak var scroller: UIScrollView?
            /// Whether this touch began at the top.
            private var isAtTop = false
            private var isPulling = false

            override func didMoveToWindow() {
                super.didMoveToWindow()
                isUserInteractionEnabled = false
                scroller?.panGestureRecognizer.removeTarget(self, action: nil)
                scroller = sequence(first: superview, next: { $0?.superview }).first { $0 is UIScrollView } as? UIScrollView
                scroller?.panGestureRecognizer.addTarget(self, action: #selector(panned))
            }

            @objc private func panned(_ pan: UIPanGestureRecognizer) {
                guard let scroller, let parent else { return }
                let top = -scroller.adjustedContentInset.top
                switch pan.state {
                case .began:
                    isAtTop = parent.isOn && scroller.contentOffset.y <= top + 1
                    changed(pan, scroller, top, parent)
                case .changed: changed(pan, scroller, top, parent)
                case .ended: end(true, scroller, parent)
                case .cancelled, .failed: end(false, scroller, parent)
                default: break
                }
            }

            private func changed(_ pan: UIPanGestureRecognizer, _ scroller: UIScrollView, _ top: CGFloat, _ parent: DSPullProbe) {
                guard isAtTop else { return }
                let distance = pan.translation(in: scroller.window).y
                let pulls = distance > DSPull.slip && scroller.contentOffset.y <= top + 1
                if pulls {
                    isPulling = true
                    scroller.bounces = false
                    if scroller.contentOffset.y != top { scroller.contentOffset.y = top }
                }
                if isPulling { parent.onPull(pulls ? distance : 0) }
            }

            private func end(_ isDone: Bool, _ scroller: UIScrollView, _ parent: DSPullProbe) {
                scroller.bounces = true
                if isPulling { parent.onRelease(isDone) }
                isPulling = false
                isAtTop = false
            }
        }
    }
#endif
