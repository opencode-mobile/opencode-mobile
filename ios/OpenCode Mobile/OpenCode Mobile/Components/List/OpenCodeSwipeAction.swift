import SwiftUI

/// Swiping a list row left runs one trailing action, such as Remove from Recents (#1217).
/// The action's label shows behind the row over a neutral fill while it slides; past
/// ``threshold`` it arms (the icon grows and a haptic marks it), and releasing there (or
/// flinging left) slides the row out and runs the action. Otherwise the row
/// springs back. VoiceOver and keyboard users get the same action as a named accessibility
/// action. A vertical scroll is never taken over: the drag only counts once it is clearly
/// horizontal.
///
/// A non-nil `blockedReason` says why this row cannot take the action now (an active session
/// stays in Recents). The row then gives under the drag with growing resistance, up to
/// ``blockedTravel``, over a neutral fill with a lock and the reason. It never arms, never runs
/// the action, offers no accessibility action, and springs back on release.
struct OpenCodeSwipeAction: ViewModifier {
    let title: OpenCodeText
    let icon: OpenCodeIcon
    var blockedReason: OpenCodeText?
    let action: (() -> Void)?

    /// Travel at which the action arms; releasing beyond it runs the action.
    static let threshold: CGFloat = 96
    /// A fling whose projected travel reaches this far also runs the action.
    private static let flingDistance: CGFloat = threshold * 2
    /// Most a blocked row moves: wide enough for the lock and a short status, well short of
    /// ``threshold``, so it never looks about to arm. Matches Android.
    static let blockedTravel: CGFloat = 80
    /// Share of ``blockedTravel`` at which a blocked swipe ticks once. Matches Android.
    private static let blockedTick: CGFloat = 0.9

    /// Row offset; negative while it slides left.
    @State private var offset: CGFloat = 0
    /// Drag translation at the moment the swipe took over, so the row moves from where the
    /// finger is instead of jumping by the gesture's activation distance.
    @State private var trackingStart: CGFloat?
    @State private var rowWidth: CGFloat = 0
    /// A blocked swipe ticked once this drag.
    @State private var blockedTicked = false
    /// Tracks whether the system still delivers the drag, to spring back after a cancel.
    @GestureState private var dragActive = false
    @Environment(\.openCodeTextScale) private var textScale

    private var isBlocked: Bool { blockedReason != nil }
    private var armed: Bool { !isBlocked && -offset >= Self.threshold }

    /// Travel for a finger `drag` past the start of a blocked swipe: close to the drag at
    /// first, then slower and slower, never reaching `cap`. Matches Android.
    nonisolated static func blockedSwipeTravel(drag: CGFloat, cap: CGFloat = blockedTravel) -> CGFloat {
        guard drag > 0, cap > 0 else { return 0 }
        return cap * (1 - exp(-drag / cap))
    }

    /// Side padding of the blocked reveal's content.
    private static let blockedPadding: CGFloat = 6
    /// Smallest type scale for a blocked reason, so it stays readable in the narrow strip.
    private static let blockedReasonMinScale: CGFloat = 0.75

    /// Type scale that fits a blocked reason's widest word (`widestWord` points) into `available`
    /// points: 1 when it fits, never below 0.75 (the word is cut then). Matches Android.
    nonisolated static func blockedReasonScale(widestWord: CGFloat, available: CGFloat) -> CGFloat {
        guard widestWord > available, widestWord > 0 else { return 1 }
        return max(available / widestWord, blockedReasonMinScale)
    }

    func body(content: Content) -> some View {
        if let action {
            content
                // Opaque while it slides so the label behind it never shows through the row.
                .background(OpenCodeColors.backgroundBase)
                .offset(x: offset)
                .background {
                    Group {
                        if let blockedReason {
                            blockedLabel(blockedReason)
                                .opacity(min(1, -offset / (Self.blockedTravel * 0.6)))
                        } else {
                            label.opacity(min(1, -offset / 48))
                        }
                    }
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
                .accessibilityActions {
                    if !isBlocked {
                        Button(action: action) { Text(openCode: title) }
                    }
                }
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
                    blockedTicked = false
                    if isBlocked { OpenCodeHaptics.prepareSelection() } else { OpenCodeHaptics.prepareContextAction() }
                }
                guard let trackingStart else { return }
                let travel = min(0, value.translation.width - trackingStart)
                if isBlocked {
                    offset = -Self.blockedSwipeTravel(drag: -travel)
                    if !blockedTicked, -offset >= Self.blockedTravel * Self.blockedTick {
                        blockedTicked = true
                        OpenCodeHaptics.selectionChanged()
                    }
                } else {
                    offset = travel
                }
            }
            .onEnded { value in
                guard let start = trackingStart else { return }
                trackingStart = nil
                guard !isBlocked else {
                    springBack()
                    return
                }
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

    /// Slides the row off the leading edge, then runs the action. The list removes the row while
    /// it is still off screen, so it never flashes back in place as the rows below close up.
    /// Undo brings it back as a new row, at rest. If the list keeps it instead, it slides back
    /// once the list has had time to remove it.
    private func slideOut(then action: @escaping () -> Void) {
        let width = max(rowWidth, 320)
        withAnimation(.easeOut(duration: 0.2)) {
            offset = -width
        } completion: {
            action()
            Task { @MainActor in
                try? await Task.sleep(for: Self.keptRowReturnDelay)
                springBack()
            }
        }
    }

    /// Longer than the list's removal animation, so a removed row is gone before this runs.
    private static let keptRowReturnDelay: Duration = .milliseconds(400)

    private var label: some View {
        HStack(spacing: 8) {
            OpenCodeIconImage(icon: icon, size: 18)
                .scaleEffect(armed ? 1.15 : 1)
            Text(openCode: title)
                .openCodeFont(.caption)
                .fontWeight(.semibold)
                .lineLimit(1)
        }
        .foregroundStyle(OpenCodeColors.textStrong)
        .padding(.horizontal, 20)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .trailing)
        .background(OpenCodeColors.surfaceRaisedBase)
        // The icon springs to its armed size instead of snapping.
        .animation(.spring(duration: 0.25, bounce: 0.2), value: armed)
    }

    /// A long single word ("Выполняется") would break mid-word in the narrow strip: the scale
    /// that keeps the reason's longest word on one line.
    private func blockedReasonFit(_ reason: OpenCodeText) -> CGFloat {
        let font = OpenCodeTypography.Style.caption.uiFont(scale: textScale)
        let widest = reason.resolved
            .split(separator: " ")
            .map { (String($0) as NSString).size(withAttributes: [.font: font]).width }
            .max() ?? 0
        // A little slack: SwiftUI wraps a word that only just fits the measured width.
        let available = Self.blockedTravel - Self.blockedPadding * 2 - 2
        return Self.blockedReasonScale(widestWord: ceil(widest), available: available)
    }

    /// The neutral reveal of a blocked swipe: a lock over the short reason, in the strip the
    /// row uncovers.
    private func blockedLabel(_ reason: OpenCodeText) -> some View {
        VStack(spacing: 2) {
            OpenCodeIconImage(icon: .lock, size: 16)
            Text(openCode: reason)
                .font(OpenCodeTypography.Style.caption.font(scale: textScale * blockedReasonFit(reason)))
                .multilineTextAlignment(.center)
                .lineLimit(2)
        }
        .foregroundStyle(OpenCodeColors.textWeak)
        .padding(.horizontal, Self.blockedPadding)
        .frame(width: Self.blockedTravel)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .trailing)
        .background(OpenCodeColors.surfaceRaisedBase)
    }
}

extension View {
    /// Swipe left to run `action`; nil leaves the row as it is. A `blockedReason` keeps the
    /// action from running and shows why instead.
    func openCodeSwipeAction(
        _ title: OpenCodeText,
        icon: OpenCodeIcon,
        blockedReason: OpenCodeText? = nil,
        action: (() -> Void)?
    ) -> some View {
        modifier(OpenCodeSwipeAction(title: title, icon: icon, blockedReason: blockedReason, action: action))
    }
}
