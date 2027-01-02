import SwiftUI

/// How far a task has got, as a ring. The small size has no room for text, so VoiceOver alone reads its label.
/// A label that is just the percentage is not shown twice.
public struct DSProgressRing: View {
    /// `indeterminate` is an arc that turns, for a wait of unknown length in a place where a ring will show one.
    public enum Kind: String, CaseIterable, Sendable { case determinate, indeterminate }
    public enum Size: String, CaseIterable, Sendable { case small, medium, large }
    public enum Tone: String, CaseIterable, Sendable { case accent, text, muted, success, warning, danger }
    /// Where the ring begins to fill.
    public enum Start: String, CaseIterable, Sendable { case top, bottom }
    private enum Cap: String, CaseIterable { case round, butt }

    private let value: Double
    private let label: String
    private let size: Size
    private let isComplete: Bool
    private let kind: Kind
    private let tone: Tone
    private let diameter: CGFloat?
    private let start: Start
    private let isDecorative: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    /// How much of the circle turns, and how long a round takes.
    private static let turning = (share: 0.28, seconds: 1.1)

    /// `value` runs from 0 to 1. A complete task shows a full ring with a check mark. `diameter`, in units, takes the place of `size` and
    /// has no room for text either; `.infinity` is a ring as large as its place. `isDecorative` is for a ring beside words that say the same: it shows none, and VoiceOver skips it.
    public init(
        value: Double = 0, label: String = "", kind: Kind = .determinate, size: Size = .medium, diameter: CGFloat? = nil, tone: Tone = .accent,
        start: Start = .top, isComplete: Bool = false, isDecorative: Bool = false
    ) {
        self.kind = kind
        self.tone = tone
        self.diameter = diameter
        self.start = start
        self.isDecorative = isDecorative
        self.value = value
        self.label = label
        self.size = size
        self.isComplete = isComplete
    }

    public var body: some View {
        let fraction = dsProgressFraction(value, isComplete: isComplete)
        VStack(spacing: theme.space.sm) {
            dial(fraction)
            if hasWords, label != dsProgressText(fraction) {
                DSWords(label, theme.type.caption)
                    .foregroundStyle(theme.colors.textMuted)
                    .multilineTextAlignment(.center)
            }
        }
        .accessibilityElement()
        .accessibilityLabel(label)
        .accessibilityValue(isTurning ? "" : dsProgressText(fraction))
        .accessibilityAddTraits(isComplete ? [] : .updatesFrequently)
        .accessibilityHidden(isDecorative)
    }

    private var hasWords: Bool { size != .small && diameter == nil && !isDecorative }
    private var isTurning: Bool { kind == .indeterminate && !isComplete }

    private func dial(_ fraction: Double) -> some View {
        let style = theme.component("progressRing")
        let stroke = style.stroke("stroke")
        let inset = style.between("inset") ?? 0
        let ring = StrokeStyle(lineWidth: stroke, lineCap: style.option("cap", as: Cap.self) == .round ? .round : .butt)
        // As wide as what is inside, when large text needs more than the size has.
        let layout = diameter == .infinity ? AnyLayout(ZStackLayout()) : AnyLayout(DSDialLayout(side: diameter ?? side, inset: hasWords ? stroke + inset + theme.space.xs : 0))
        return layout {
            track(style.option("trackColor") == "tint" ? color.opacity(0.25) : style.trackColor, stroke, inset)
            Group {
                if !isTurning {
                    if fraction > 0 { arc(fraction, ring).animation(reducesMotion ? nil : style.animation("fill", or: theme.motion.animation(.standard)), value: fraction) }
                } else if reducesMotion {
                    arc(Self.turning.share, ring)
                } else {
                    DSPhase(period: Self.turning.seconds) { arc(Self.turning.share, ring).rotationEffect(.degrees(360 * $0)) }
                }
            }
            // As a clock goes, or right-to-left would turn the angle round.
            .environment(\.layoutDirection, .leftToRight)
            .padding(stroke / 2 + inset)
            inside(fraction).layoutValue(key: DSDialLayout.IsInside.self, value: true)
        }
    }

    @ViewBuilder private func track(_ color: Color, _ stroke: CGFloat, _ inset: CGFloat) -> some View {
        if theme.drawsAsSystem {
            // The same room round it as round the arc, or the system rounds the two apart between two pixels.
            Circle().stroke(color, lineWidth: stroke).padding(stroke / 2 + inset)
        } else {
            Circle().strokeBorder(color, lineWidth: stroke).padding(inset)
        }
    }

    private func arc(_ end: Double, _ ring: StrokeStyle) -> some View {
        Circle().trim(from: 0, to: end).stroke(color, style: ring).rotationEffect(.degrees(start == .top ? -90 : 90))
    }

    private var color: Color {
        switch tone {
        case .accent: theme.marks.accentText
        case .text: theme.colors.text
        case .muted: theme.colors.textMuted
        case .success: theme.marks.success
        case .warning: theme.marks.warning
        case .danger: theme.marks.danger
        }
    }

    @ViewBuilder private func inside(_ fraction: Double) -> some View {
        if isComplete {
            DSIcon(.check, size: checkSize, tone: .accent).sized(diameter.flatMap { $0.isFinite ? $0 / 2 : nil }).scaleEffect(size == .small && diameter == nil ? 0.75 : 1)
        } else if hasWords, !isTurning {
            Text(dsProgressText(fraction))
                .dsTextStyle(size == .large ? theme.type.heading : theme.type.labelSmall)
                .foregroundStyle(theme.colors.text)
                .lineLimit(1)
                .fixedSize()
        }
    }

    private var checkSize: DSIcon.Size {
        switch size {
        case .small: .small
        case .medium: .medium
        case .large: .large
        }
    }

    private var side: CGFloat {
        switch size {
        case .small: theme.size.iconLg
        case .medium: theme.size.controlLg
        case .large: theme.size.controlLg * 2
        }
    }
}

/// A square with something in its middle and `inset` round that, at least `side` wide. The other parts fill it.
private struct DSDialLayout: Layout {
    struct IsInside: LayoutValueKey { static let defaultValue = false }

    let side, inset: CGFloat

    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let inside = subviews.filter { $0[IsInside.self] }.map { $0.sizeThatFits(.unspecified) }
        let length = inside.map { max($0.width, $0.height) + 2 * inset }.reduce(side, max)
        return CGSize(width: length, height: length)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for view in subviews {
            view.place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: view[IsInside.self] ? .unspecified : ProposedViewSize(bounds.size))
        }
    }
}
