import SwiftUI

/// What a floating pill shows. Every layout shares the btw pill height, type and chrome.
enum OpenCodeFloatingPillLayout: Equatable {
    /// Leading icon and a label, e.g. a branch or todos pill.
    case iconLabel(icon: OpenCodeIcon, label: String)
    /// Round, icon only. `accessibilityLabel` is what VoiceOver speaks.
    case iconOnly(icon: OpenCodeIcon, accessibilityLabel: String)
    /// Live counter such as "3 subagents". Shows a spinner while live; with
    /// `waiting`, needs attention swaps it for a pulsing dot.
    case counter(label: String, waiting: Bool = false)
    /// Label with an optional leading icon and a trailing close ✕ that calls `onClose`.
    case closable(label: String, icon: OpenCodeIcon? = nil)
    /// Plain short label with no mark and no close, e.g. a "+3" overflow button.
    case label(String)
    /// A download: a ring that fills to `fraction` (0 to 1) and a label such as "Speech model 26%". A nil
    /// fraction spins a part of the ring, for work without a known end.
    case progress(label: String, fraction: Double?)
    /// Round pill that stands for a whole stack of items: the mark of the lead item's state
    /// (↑ needs attention, ! error, ✓ ready or done, a spinner while live, ⋯ when `pending`) and a
    /// small count badge when `count` is more than one.
    case summary(count: Int, pending: Bool = false)

    var label: String {
        switch self {
        case let .iconLabel(_, label), let .counter(label, _), let .closable(label, _), let .label(label), let .progress(label, _): label
        case let .iconOnly(_, accessibilityLabel): accessibilityLabel
        case let .summary(count, _): count > 1 ? "\(count) activities" : "Activity"
        }
    }

    /// Round layouts draw only their mark, whatever the width.
    var isRound: Bool {
        switch self {
        case .iconOnly, .summary: true
        default: false
        }
    }
}

/// A stack of items a compact pill stands for. The pill keeps its own layout, so folding
/// to round animates the width, but draws the `.summary` mark and count badge.
struct OpenCodeFloatingPillSummary: Equatable {
    var count: Int
    var pending: Bool = false

    var layout: OpenCodeFloatingPillLayout { .summary(count: count, pending: pending) }
}

/// Where the thing a floating pill stands for is.
enum OpenCodeFloatingPillState: CaseIterable, Equatable {
    /// Work is running.
    case live
    /// Something is ready to open.
    case ready
    /// Waiting on the user: amber text and a thin amber ring.
    case needsAttention
    /// Something failed.
    case error
    /// Finished: a check in the content color.
    case done

    /// Spoken after the label.
    var spokenName: String {
        switch self {
        case .live: String(localized: "component.floating_pill.state.live", defaultValue: "In progress")
        case .ready: String(localized: "component.floating_pill.state.ready", defaultValue: "Ready")
        case .needsAttention: String(localized: "component.floating_pill.state.needs_attention", defaultValue: "Needs attention")
        case .error: String(localized: "component.floating_pill.state.error", defaultValue: "Error")
        case .done: String(localized: "component.floating_pill.state.done", defaultValue: "Done")
        }
    }
}

/// Leading mark of a floating pill, resolved from layout and state.
enum OpenCodeFloatingPillLeading: Equatable {
    case none
    case icon(OpenCodeIcon)
    case spinner
    case pulsingDot
    /// A single character mark, e.g. "!".
    case glyph(String)
    case doneCheck
    /// Compact fallback for layouts without a mark: a small dot in the state's tone.
    case stateDot
    /// A progress ring, filled to the fraction; nil spins.
    case ring(Double?)
}

/// Semantic colour role of a floating pill's text and icon.
enum OpenCodeFloatingPillTone: Equatable {
    case base
    case strong
    case warning
    case error
}

/// Pure mapping from layout and state to what the pill draws and speaks.
enum OpenCodeFloatingPillStyle {
    static func leading(layout: OpenCodeFloatingPillLayout, state: OpenCodeFloatingPillState) -> OpenCodeFloatingPillLeading {
        if state == .done { return .doneCheck }
        switch layout {
        case let .iconLabel(icon, _), let .iconOnly(icon, _):
            return .icon(icon)
        case let .counter(_, waiting):
            switch state {
            case .live: return .spinner
            case .needsAttention: return waiting ? .pulsingDot : .spinner
            case .ready, .error, .done: return .none
            }
        case let .summary(_, pending):
            switch state {
            case .needsAttention: return .icon(.arrowUpward)
            case .error: return .glyph("!")
            case .ready: return pending ? .glyph("⋯") : .icon(.check)
            case .live: return .spinner
            case .done: return .doneCheck
            }
        case let .closable(_, icon):
            return icon.map { .icon($0) } ?? .none
        case .label:
            return .none
        case let .progress(_, fraction):
            return .ring(fraction)
        }
    }

    /// Count badge on a round summary pill: only when it stands for more than one item.
    static func badgeCount(layout: OpenCodeFloatingPillLayout) -> Int? {
        guard case let .summary(count, _) = layout, count > 1 else { return nil }
        return count
    }

    /// Mark a compact pill draws in its round body: the summary mark when it stands for a stack,
    /// else the regular mark, or a state dot when there is none.
    static func compactLeading(
        layout: OpenCodeFloatingPillLayout,
        state: OpenCodeFloatingPillState,
        summary: OpenCodeFloatingPillSummary? = nil
    ) -> OpenCodeFloatingPillLeading {
        if let summary { return leading(layout: summary.layout, state: state) }
        let mark = leading(layout: layout, state: state)
        return mark == .none ? .stateDot : mark
    }

    /// Whether the pill shows its ✕: closable layouts with a close action, and never when compact.
    static func showsClose(layout: OpenCodeFloatingPillLayout, compact: Bool, hasCloseAction: Bool) -> Bool {
        guard case .closable = layout else { return false }
        return hasCloseAction && !compact
    }

    /// Live and waiting counters tell assistive tech their text changes often. Other pills stay quiet.
    static func announcesUpdates(layout: OpenCodeFloatingPillLayout, state: OpenCodeFloatingPillState) -> Bool {
        switch layout {
        case .counter, .progress: return state == .live || state == .needsAttention
        default: return false
        }
    }

    static func tone(_ state: OpenCodeFloatingPillState) -> OpenCodeFloatingPillTone {
        switch state {
        case .live: .base
        case .ready, .done: .strong
        case .needsAttention: .warning
        case .error: .error
        }
    }

    static func hasRing(_ state: OpenCodeFloatingPillState) -> Bool {
        state == .needsAttention
    }

    /// What the pill speaks: the caller's override, or "label, state".
    static func accessibilityLabel(
        layout: OpenCodeFloatingPillLayout,
        state: OpenCodeFloatingPillState,
        override: String? = nil
    ) -> String {
        if let override { return override }
        let label = layout.label
        let spokenState = state.spokenName
        return String(localized: "component.floating_pill.accessibility_label", defaultValue: "\(label), \(spokenState)")
    }

    static func closeAccessibilityLabel(layout: OpenCodeFloatingPillLayout, override: String? = nil) -> String {
        let label = override ?? layout.label
        return String(localized: "component.floating_pill.dismiss", defaultValue: "Dismiss \(label)")
    }
}

/// Shared floating pill for Session Chat: one look, five layouts, five states.
/// Without `action` the pill is a status, not a button. `compact` shrinks it to its
/// round mark (icon, spinner, dot or check) and hides the text and ✕, still speaking
/// the full label. With `summary`, compact draws that stack's mark and count badge instead.
/// `accessibilityLabel` replaces the default "label, state" speech; `closeSubject` names what
/// the ✕ dismisses when that speech also says what a tap does.
struct OpenCodeFloatingPill: View {
    let layout: OpenCodeFloatingPillLayout
    let state: OpenCodeFloatingPillState
    let compact: Bool
    let summary: OpenCodeFloatingPillSummary?
    let accessibilityLabelOverride: String?
    let closeSubject: String?
    let action: (() -> Void)?
    let onClose: (() -> Void)?
    let backing: OpenCodeFloatingPillBacking

    init(
        layout: OpenCodeFloatingPillLayout,
        state: OpenCodeFloatingPillState,
        compact: Bool = false,
        summary: OpenCodeFloatingPillSummary? = nil,
        accessibilityLabel: String? = nil,
        closeSubject: String? = nil,
        action: (() -> Void)? = nil,
        onClose: (() -> Void)? = nil,
        backing: OpenCodeFloatingPillBacking = .glass
    ) {
        self.backing = backing
        self.layout = layout
        self.state = state
        self.compact = compact
        self.summary = summary
        self.accessibilityLabelOverride = accessibilityLabel
        self.closeSubject = closeSubject
        self.action = action
        self.onClose = onClose
    }

    var body: some View {
        HStack(spacing: 0) {
            if let action {
                Button(action: action) { content }
                    .buttonStyle(OpenCodeFloatingPillPressStyle())
                    .accessibilityLabel(accessibilityLabel)
                    .accessibilityAddTraits(updateTraits)
                    .openCodeKeyboardFocusable(.capsule, activate: action)
            } else {
                content
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(accessibilityLabel)
                    .accessibilityAddTraits(updateTraits)
            }
            if case .closable = layout, let onClose {
                // Stays in the tree while compact so the ✕ folds away with the label.
                let shown = OpenCodeFloatingPillStyle.showsClose(layout: layout, compact: compact, hasCloseAction: true)
                OpenCodeWidthRevealLayout(progress: shown ? 1 : 0) { closeButton(onClose) }
                    .opacity(shown ? 1 : 0)
                    // Clip sideways only, so the 44 pt hit area keeps its height.
                    .mask { Rectangle().padding(.vertical, -Self.closeTouchTarget) }
                    .allowsHitTesting(shown)
                    .accessibilityHidden(!shown)
                    .animation(reduceMotion ? nil : Self.widthAnimation, value: compact)
            }
        }
        .openCodeFloatingPillChrome(enabled: true, backing: backing)
        .overlay {
            if OpenCodeFloatingPillStyle.hasRing(state) {
                Capsule()
                    .strokeBorder(OpenCodeColors.warning, lineWidth: Self.ringWidth)
                    .allowsHitTesting(false)
            }
        }
        // After the chrome and the attention ring, so the badge sits on top of both instead of
        // being cut by the ring's stroke or the glass.
        .overlay(alignment: .topTrailing) { countBadge }
    }

    private func closeButton(_ onClose: @escaping () -> Void) -> some View {
        Button(action: onClose) {
            OpenCodeIconImage(icon: .close, size: Self.iconSize)
                .foregroundStyle(OpenCodeColors.iconBase)
                .frame(width: Self.closeTouchTarget, height: Self.closeTouchTarget)
                .contentShape(Rectangle())
        }
        .buttonStyle(OpenCodeFloatingPillPressStyle())
        // 44 pt hit area that lays out as the 36 pt visual square.
        .padding(-(Self.closeTouchTarget - Self.minHeight) / 2)
        .padding(.leading, -Self.paddingHorizontal / 2)
        .accessibilityLabel(
            OpenCodeFloatingPillStyle.closeAccessibilityLabel(layout: layout, override: closeSubject ?? accessibilityLabelOverride)
        )
        .openCodeKeyboardFocusable(.circle, activate: onClose)
    }

    @ViewBuilder
    private var content: some View {
        if layout.isRound {
            leadingMark
                .foregroundStyle(contentColor)
                .frame(width: Self.minHeight, height: Self.minHeight)
                .contentShape(Circle())
        } else {
            // One structure for full and compact so a change of `compact` animates the
            // width: the label folds to zero and the padding closes up around the mark.
            HStack(spacing: 0) {
                leadingMark
                    .frame(width: hasMark ? Self.iconSize : 0, height: Self.iconSize)
                OpenCodeWidthRevealLayout(
                    progress: compact ? 0 : 1,
                    gap: hasFullMark ? Self.iconSpacing : 0,
                    gapEdge: .leading
                ) {
                    Text(layout.label)
                        .font(OpenCodeTypography.button)
                        .lineLimit(1)
                        .fixedSize()
                }
                .opacity(compact ? 0 : 1)
                .clipped()
            }
            .foregroundStyle(contentColor)
            .padding(.horizontal, compact ? Self.compactPaddingHorizontal : Self.paddingHorizontal)
            .padding(.vertical, Self.paddingVertical)
            .frame(minHeight: Self.minHeight)
            .contentShape(Capsule())
            .animation(reduceMotion ? nil : Self.widthAnimation, value: compact)
        }
    }

    /// Whether the pill draws a mark in its current width.
    private var hasMark: Bool {
        compact || hasFullMark
    }

    private var hasFullMark: Bool {
        OpenCodeFloatingPillStyle.leading(layout: layout, state: state) != .none
    }

    @ViewBuilder
    private var countBadge: some View {
        let badgeLayout = compact ? summary?.layout ?? layout : layout
        if let count = OpenCodeFloatingPillStyle.badgeCount(layout: badgeLayout) {
            Text("\(count)")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textOnBrandBase)
                .padding(.horizontal, Self.badgePaddingHorizontal)
                .frame(minWidth: Self.badgeSize, minHeight: Self.badgeSize)
                // Filled in the accent so it reads over any timeline content; the thin
                // raised-surface ring separates it from the pill body in light and dark.
                .background(OpenCodeColors.interactive, in: Capsule())
                .overlay(Capsule().strokeBorder(OpenCodeColors.surfaceRaisedBase, lineWidth: 1.5))
                .offset(x: 4, y: -4)
                .transition(.opacity.combined(with: .scale(scale: 0.5)))
                .accessibilityHidden(true)
        }
    }

    private var updateTraits: AccessibilityTraits {
        OpenCodeFloatingPillStyle.announcesUpdates(layout: layout, state: state) ? .updatesFrequently : []
    }

    @ViewBuilder
    private var leadingMark: some View {
        let mark = compact && !layout.isRound
            ? OpenCodeFloatingPillStyle.compactLeading(layout: layout, state: state, summary: summary)
            : OpenCodeFloatingPillStyle.leading(layout: layout, state: state)
        switch mark {
        case .none:
            EmptyView()
        case let .icon(icon):
            OpenCodeIconImage(icon: icon, size: Self.iconSize)
        case .spinner:
            OpenCodeBinaryIndicator(color: contentColor)
        case .pulsingDot:
            OpenCodeFloatingPillPulsingDot(color: contentColor)
        case let .glyph(text):
            Text(text)
                .font(OpenCodeTypography.button)
                .frame(width: Self.iconSize, height: Self.iconSize)
        case .doneCheck:
            OpenCodeIconImage(icon: .check, size: Self.iconSize)
        case .stateDot:
            Circle()
                .fill(contentColor)
                .frame(width: Self.dotSize, height: Self.dotSize)
                .frame(width: Self.iconSize, height: Self.iconSize)
        case let .ring(fraction):
            OpenCodeProgressRing(fraction: fraction, tone: ringTone)
                .frame(width: Self.iconSize, height: Self.iconSize)
        }
    }

    private var ringTone: OpenCodeProgressRingTone {
        switch OpenCodeFloatingPillStyle.tone(state) {
        case .base: .base
        case .strong: .strong
        case .warning: .warning
        case .error: .error
        }
    }

    private var contentColor: Color {
        switch OpenCodeFloatingPillStyle.tone(state) {
        case .base: OpenCodeColors.textBase
        case .strong: OpenCodeColors.textStrong
        case .warning: OpenCodeColors.warning
        case .error: OpenCodeColors.error
        }
    }

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var accessibilityLabel: String {
        OpenCodeFloatingPillStyle.accessibilityLabel(layout: layout, state: state, override: accessibilityLabelOverride)
    }

    static let minHeight: CGFloat = 36

    /// A full pill's width around a measured label, for fitting a row of pills.
    static func fullWidth(textWidth: CGFloat, hasMark: Bool, hasClose: Bool) -> CGFloat {
        var width = textWidth + paddingHorizontal * 2
        if hasMark { width += iconSize + iconSpacing }
        if hasClose { width += minHeight - paddingHorizontal / 2 }
        return width
    }

    private static let paddingHorizontal: CGFloat = 14
    /// Closes the round body to `minHeight` around a 16 pt mark.
    private static let compactPaddingHorizontal: CGFloat = 10
    private static let badgeSize: CGFloat = 16
    private static let badgePaddingHorizontal: CGFloat = 4
    private static let paddingVertical: CGFloat = 8
    private static let iconSize: CGFloat = 16
    private static let iconSpacing: CGFloat = 6
    private static let ringWidth: CGFloat = 1
    fileprivate static let dotSize: CGFloat = 8
    private static let closeTouchTarget: CGFloat = 44
}

/// Amber dot that pulses while an item waits for the user; still under Reduce Motion.
struct OpenCodeFloatingPillPulsingDot: View {
    let color: Color
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var dim = false

    var body: some View {
        Circle()
            .fill(color)
            .frame(width: OpenCodeFloatingPill.dotSize, height: OpenCodeFloatingPill.dotSize)
            .opacity(reduceMotion ? 1 : (dim ? 0.35 : 1))
            .frame(width: 16, height: 16)
            .task(id: reduceMotion) {
                // Re-runs when Reduce Motion flips while the pill stays on screen.
                var reset = Transaction()
                reset.disablesAnimations = true
                withTransaction(reset) { dim = false }
                guard !reduceMotion else { return }
                withAnimation(.easeInOut(duration: 0.8).repeatForever(autoreverses: true)) {
                    dim = true
                }
            }
    }
}

#if DEBUG
#Preview("States") {
    VStack(alignment: .leading, spacing: 12) {
        ForEach(OpenCodeFloatingPillState.allCases, id: \.self) { state in
            HStack(spacing: 8) {
                OpenCodeFloatingPill(layout: .iconLabel(icon: .callSplit, label: "+128 −14"), state: state, action: {})
                OpenCodeFloatingPill(layout: .iconOnly(icon: .arrowDownward, accessibilityLabel: "Scroll to end"), state: state, action: {})
                OpenCodeFloatingPill(layout: .counter(label: "3 subagents", waiting: true), state: state)
            }
        }
    }
    .padding()
    .openCodeTheme()
}
#endif
