import SwiftUI

/// Swiping a list row left runs one trailing action, such as Remove from Recents (#1217).
/// The action's label shows behind the row while it slides; released past ``threshold`` the
/// action runs, otherwise the row springs back. VoiceOver and keyboard users get the same action
/// as a named accessibility action. A vertical scroll is never taken over: the drag only counts
/// once it is clearly horizontal.
struct OpenCodeSwipeAction: ViewModifier {
    let title: OpenCodeText
    let icon: OpenCodeIcon
    let action: (() -> Void)?

    /// Release beyond this many points runs the action.
    static let threshold: CGFloat = 96

    @State private var offset: CGFloat = 0
    @State private var tracking = false

    func body(content: Content) -> some View {
        if let action {
            content
                .offset(x: offset)
                .background {
                    label(armed: -offset >= Self.threshold)
                        .opacity(min(1, -offset / 40))
                        .accessibilityHidden(true)
                }
                .clipped()
                .simultaneousGesture(
                    DragGesture(minimumDistance: 24, coordinateSpace: .local)
                        .onChanged { value in
                            let horizontal = abs(value.translation.width) > abs(value.translation.height) * 1.5
                            guard tracking || horizontal else { return }
                            tracking = true
                            let next = min(0, value.translation.width)
                            if (-offset < Self.threshold) != (-next < Self.threshold) {
                                OpenCodeHaptics.selectionChanged()
                            }
                            offset = next
                        }
                        .onEnded { _ in
                            let fires = tracking && -offset >= Self.threshold
                            tracking = false
                            withAnimation(.easeOut(duration: 0.2)) { offset = 0 }
                            if fires { action() }
                        }
                )
                .accessibilityAction(named: Text(openCode: title)) { action() }
        } else {
            content
        }
    }

    private func label(armed: Bool) -> some View {
        HStack(spacing: 8) {
            OpenCodeIconImage(icon: icon, size: 18)
            Text(openCode: title)
                .openCodeFont(.caption)
                .fontWeight(.semibold)
                .lineLimit(1)
        }
        .foregroundStyle(armed ? OpenCodeColors.iconInvertBase : OpenCodeColors.textStrong)
        .padding(.horizontal, 16)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .trailing)
        .background(armed ? OpenCodeColors.warning : OpenCodeColors.surfaceRaisedBase)
    }
}

extension View {
    /// Swipe left to run `action`; nil leaves the row as it is.
    func openCodeSwipeAction(_ title: OpenCodeText, icon: OpenCodeIcon, action: (() -> Void)?) -> some View {
        modifier(OpenCodeSwipeAction(title: title, icon: icon, action: action))
    }
}
