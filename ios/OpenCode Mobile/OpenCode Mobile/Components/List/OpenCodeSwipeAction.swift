import SwiftUI

/// Swiping a list row left runs one trailing action, such as Remove from Recents (#1217).
/// The action's label shows behind the row while it slides; past ``threshold`` it arms, and
/// releasing there (or flinging left) slides the row out and runs the action. Otherwise the row
/// springs back. VoiceOver and keyboard users get the same action as a named accessibility
/// action. A vertical scroll is never taken over: the drag only counts once it is clearly
/// horizontal.
struct OpenCodeSwipeAction: ViewModifier {
    let title: OpenCodeText
    let icon: OpenCodeIcon
    let action: (() -> Void)?

    /// Travel at which the action arms; releasing beyond it runs the action.
    static let threshold: CGFloat = 96
    /// A fling whose projected travel reaches this far also runs the action.
    private static let flingDistance: CGFloat = threshold * 2

    /// Row offset; negative while it slides left.
    @State private var offset: CGFloat = 0
    /// Drag translation at the moment the swipe took over, so the row moves from where the
    /// finger is instead of jumping by the gesture's activation distance.
    @State private var trackingStart: CGFloat?
    @State private var rowWidth: CGFloat = 0
    /// Tracks whether the system still delivers the drag, to spring back after a cancel.
    @GestureState private var dragActive = false

    private var armed: Bool { -offset >= Self.threshold }

    func body(content: Content) -> some View {
        if let action {
            content
                // Opaque while it slides so the label behind it never shows through the row.
                .background(OpenCodeColors.backgroundBase)
                .offset(x: offset)
                .background {
                    label
                        .opacity(min(1, -offset / 48))
                        .accessibilityHidden(true)
                }
                .clipped()
                .onGeometryChange(for: CGFloat.self, of: { $0.size.width }) { rowWidth = $0 }
                .simultaneousGesture(dragGesture(action: action))
                .onChange(of: armed) { _, isArmed in
                    guard trackingStart != nil else { return }
                    if isArmed { OpenCodeHaptics.contextAction() } else { OpenCodeHaptics.selectionChanged() }
                }
                .onChange(of: dragActive) { _, active in
                    // A drag the system cancelled (no onEnded) must not leave the row open.
                    guard !active, trackingStart != nil else { return }
                    trackingStart = nil
                    springBack()
                }
                .accessibilityAction(named: Text(openCode: title)) { action() }
        } else {
            content
        }
    }

    private func dragGesture(action: @escaping () -> Void) -> some Gesture {
        DragGesture(minimumDistance: 24, coordinateSpace: .local)
            .updating($dragActive) { _, active, _ in active = true }
            .onChanged { value in
                if trackingStart == nil {
                    let horizontal = abs(value.translation.width) > abs(value.translation.height) * 1.5
                    guard horizontal, value.translation.width < 0 else { return }
                    trackingStart = value.translation.width
                    OpenCodeHaptics.prepareContextAction()
                }
                guard let trackingStart else { return }
                offset = min(0, value.translation.width - trackingStart)
            }
            .onEnded { value in
                guard let start = trackingStart else { return }
                trackingStart = nil
                let projected = value.predictedEndTranslation.width - start
                if armed || -projected >= Self.flingDistance {
                    slideOut(then: action)
                } else {
                    springBack()
                }
            }
    }

    private func springBack() {
        withAnimation(.spring(duration: 0.35, bounce: 0.15)) { offset = 0 }
    }

    /// Slides the row off the leading edge, then runs the action. The list removes the row; if
    /// it keeps it (or Undo brings it back) it reappears at rest.
    private func slideOut(then action: @escaping () -> Void) {
        let width = max(rowWidth, 320)
        withAnimation(.easeOut(duration: 0.2)) {
            offset = -width
        } completion: {
            action()
            var reset = Transaction()
            reset.disablesAnimations = true
            withTransaction(reset) { offset = 0 }
        }
    }

    private var label: some View {
        HStack(spacing: 8) {
            OpenCodeIconImage(icon: icon, size: 18)
                .scaleEffect(armed ? 1.15 : 1)
            Text(openCode: title)
                .openCodeFont(.caption)
                .fontWeight(.semibold)
                .lineLimit(1)
        }
        .foregroundStyle(armed ? OpenCodeColors.iconInvertBase : OpenCodeColors.textStrong)
        .padding(.horizontal, 20)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .trailing)
        .background {
            ZStack {
                OpenCodeColors.surfaceRaisedBase
                OpenCodeColors.warning.opacity(armed ? 1 : 0)
            }
        }
        // Arming cross-fades the fill and text instead of snapping to the warning colour.
        .animation(.spring(duration: 0.25, bounce: 0.2), value: armed)
    }
}

extension View {
    /// Swipe left to run `action`; nil leaves the row as it is.
    func openCodeSwipeAction(_ title: OpenCodeText, icon: OpenCodeIcon, action: (() -> Void)?) -> some View {
        modifier(OpenCodeSwipeAction(title: title, icon: icon, action: action))
    }
}
