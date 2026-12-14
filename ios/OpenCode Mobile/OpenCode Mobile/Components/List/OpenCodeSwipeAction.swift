import SwiftUI

/// Swiping a list row left runs one trailing action, such as Hide from Recents (#1217).
/// The action's label shows behind the row over a neutral fill while it slides; past
/// ``threshold`` it arms (the icon grows and a haptic marks it), and releasing there (or
/// flinging left) slides the row out and runs the action. Otherwise the row
/// springs back. VoiceOver and keyboard users get the same action as a named accessibility
/// action. A vertical scroll is never taken over: the drag only counts once it is clearly
/// horizontal.
///
/// With a `shortAction` (Mark as read on an unread Recent row) the swipe has two stages. Past
/// ``threshold`` it shows and arms the short action; past half the row's width it shows and arms
/// the main action instead. Releasing runs only the action on display, and only once armed:
/// pulling back under the threshold cancels, and a fling never picks an action the reveal did not
/// show. The short action springs the row back in place. VoiceOver gets both actions. On a narrow
/// row the short action arms sooner than ``threshold``, so it keeps room before half the row.
/// Matches Android.
///
/// `onSwipeCancelled` runs once for each drag that ends without an action: released short of the
/// threshold (or pulled back under it), or cancelled by the system (a cancelled drag never runs an
/// action, wherever the row was).
///
/// A non-nil `blockedReason` says why this row cannot take the action now (an active session
/// stays in Recents). The row then gives under the drag with growing resistance, up to
/// ``blockedTravel``, over a neutral fill with a lock and the reason. It never arms, never runs
/// the action, offers no accessibility action, and springs back on release.
struct OpenCodeSwipeAction: ViewModifier {
    let title: OpenCodeText
    let icon: OpenCodeIcon
    var blockedReason: OpenCodeText?
    var shortAction: OpenCodeSwipeShortAction?
    var onSwipeCancelled: (() -> Void)?
    let action: (() -> Void)?

    /// Travel at which the action arms; releasing beyond it runs the action.
    nonisolated static let threshold: CGFloat = 96
    /// A fling whose projected travel reaches this far also runs the action.
    private static let flingDistance: CGFloat = threshold * 2
    /// Most a blocked row moves: wide enough for the lock and a short status, well short of
    /// ``threshold``, so it never looks about to arm. Matches Android.
    static let blockedTravel: CGFloat = 80
    /// Share of ``blockedTravel`` at which a blocked swipe ticks once. Matches Android.
    private static let blockedTick: CGFloat = 0.9
    /// Room a short action keeps between its threshold and the point where the swipe switches to
    /// the main action: on a row too narrow for ``threshold`` plus this before half its width, the
    /// short action arms sooner instead. Matches Android.
    nonisolated static let shortActionMinSpan: CGFloat = 48
    /// Share of the row's width past which a swipe with a short action switches to the main
    /// action. Matches Android.
    nonisolated static let fullShare: CGFloat = 0.5

    /// What a swipe shows and would run on release. Matches Android.
    nonisolated enum Stage: Equatable {
        /// Short of the threshold: releasing cancels.
        case idle
        /// The short action is armed.
        case short
        /// The main action is armed.
        case main
    }

    /// The stage at `offset` (negative while it slides left). Without a short action (`fullAt`
    /// nil) the main action arms at `threshold`; with one, `fullAt` is where it takes over.
    nonisolated static func stage(offset: CGFloat, threshold: CGFloat = threshold, fullAt: CGFloat?) -> Stage {
        guard threshold > 0, -offset >= threshold else { return .idle }
        guard let fullAt, -offset < fullAt else { return .main }
        return .short
    }

    /// Where a swipe with a short action switches to the main action: half the row's width.
    nonisolated static func fullAt(rowWidth: CGFloat) -> CGFloat {
        rowWidth * fullShare
    }

    /// Where a swipe with a short action arms it: at `threshold`, or sooner on a narrow row so the
    /// short action keeps `minSpan` before `fullAt`, but never before half of `fullAt`. Always short
    /// of `fullAt`; 0 (never arms) before the row is measured. Matches Android.
    nonisolated static func shortThreshold(fullAt: CGFloat, threshold: CGFloat = threshold, minSpan: CGFloat = shortActionMinSpan) -> CGFloat {
        max(0, min(threshold, max(fullAt - minSpan, fullAt * 0.5)))
    }

    /// Row offset; negative while it slides left.
    @State private var offset: CGFloat = 0
    /// Drag translation at the moment the swipe took over, so the row moves from where the
    /// finger is instead of jumping by the gesture's activation distance.
    @State private var trackingStart: CGFloat?
    @State private var rowWidth: CGFloat = 0
    /// The action an ended swipe ran, shown until the row is back in place: running it can change
    /// the row (Mark as read drops the short action), which must not change the reveal. Matches
    /// Android.
    @State private var heldReveal: (title: OpenCodeText, icon: OpenCodeIcon)?
    /// A blocked swipe ticked once this drag.
    @State private var blockedTicked = false
    /// Tracks whether the system still delivers the drag, to spring back after a cancel.
    @GestureState private var dragActive = false
    @Environment(\.openCodeTextScale) private var textScale

    private var isBlocked: Bool { blockedReason != nil }
    private var fullAt: CGFloat? { shortAction == nil ? nil : Self.fullAt(rowWidth: rowWidth) }
    /// Where the swipe arms: sooner on a narrow row with a short action.
    private var armAt: CGFloat { fullAt.map { Self.shortThreshold(fullAt: $0) } ?? Self.threshold }
    private var stage: Stage { isBlocked ? .idle : Self.stage(offset: offset, threshold: armAt, fullAt: fullAt) }
    private var armed: Bool { stage != .idle }
    /// Until the swipe reaches the main stage, a row with a short action names the short action.
    private var showsShort: Bool { shortAction != nil && stage != .main }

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
                .onChange(of: stage) { previous, next in
                    guard trackingStart != nil else { return }
                    if Self.depth(next) > Self.depth(previous) { OpenCodeHaptics.contextAction() } else { OpenCodeHaptics.selectionChanged() }
                }
                .onChange(of: dragActive) { _, active in
                    // A drag the system cancelled (no onEnded) must not leave the row open.
                    guard !active, trackingStart != nil else { return }
                    trackingStart = nil
                    springBack()
                    if !isBlocked { onSwipeCancelled?() }
                }
                .accessibilityActions {
                    if !isBlocked {
                        if let shortAction {
                            Button(action: shortAction.action) { Text(openCode: shortAction.title) }
                        }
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
                    heldReveal = nil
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
                if let shortAction {
                    // Only the action on display runs: no fling shortcut past the short stage.
                    switch stage {
                    case .short:
                        heldReveal = (shortAction.title, shortAction.icon)
                        springBack()
                        shortAction.action()
                    case .main: slideOut(then: action)
                    case .idle:
                        springBack()
                        onSwipeCancelled?()
                    }
                    return
                }
                let projected = value.predictedEndTranslation.width - start
                if armed || -projected >= Self.flingDistance {
                    slideOut(then: action)
                } else {
                    springBack()
                    onSwipeCancelled?()
                }
            }
    }

    private static func depth(_ stage: Stage) -> Int {
        switch stage {
        case .idle: 0
        case .short: 1
        case .main: 2
        }
    }

    private func springBack() {
        withAnimation(.spring(duration: 0.35, bounce: 0.15)) {
            offset = 0
        } completion: {
            // A new drag started since keeps the row; only a row back at rest drops the reveal.
            if trackingStart == nil { heldReveal = nil }
        }
    }

    /// Slides the row off the leading edge, then runs the action. The list removes the row while
    /// it is still off screen, so it never flashes back in place as the rows below close up.
    /// Undo brings it back as a new row, at rest. If the list keeps it instead, it slides back
    /// once the list has had time to remove it.
    private func slideOut(then action: @escaping () -> Void) {
        heldReveal = (title, icon)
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
            OpenCodeIconImage(icon: heldReveal?.icon ?? (showsShort ? shortAction?.icon ?? icon : icon), size: 18)
                .scaleEffect(armed ? 1.15 : 1)
            Text(openCode: heldReveal?.title ?? (showsShort ? shortAction?.title ?? title : title))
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

/// A second, shorter action on a swipe row, such as Mark as read on an unread Recent row: a short
/// swipe shows and arms it; carrying on past half the row switches to the row's main action.
struct OpenCodeSwipeShortAction {
    let title: OpenCodeText
    let icon: OpenCodeIcon
    let action: () -> Void
}

extension View {
    /// Swipe left to run `action`; nil leaves the row as it is. A `blockedReason` keeps the
    /// action from running and shows why instead. A `shortAction` runs on a shorter swipe.
    /// `onSwipeCancelled` runs when a drag ends without an action.
    func openCodeSwipeAction(
        _ title: OpenCodeText,
        icon: OpenCodeIcon,
        blockedReason: OpenCodeText? = nil,
        shortAction: OpenCodeSwipeShortAction? = nil,
        onSwipeCancelled: (() -> Void)? = nil,
        action: (() -> Void)?
    ) -> some View {
        modifier(
            OpenCodeSwipeAction(
                title: title,
                icon: icon,
                blockedReason: blockedReason,
                shortAction: shortAction,
                onSwipeCancelled: onSwipeCancelled,
                action: action
            )
        )
    }
}
