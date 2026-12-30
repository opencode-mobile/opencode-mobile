import SwiftUI

/// How far a task has got, as a ring. The small size has no room for text, so VoiceOver alone reads its label.
/// A label that is just the percentage is not shown twice.
public struct DSProgressRing: View {
    public enum Size: String, CaseIterable, Sendable { case small, medium, large }
    private enum Cap: String, CaseIterable { case round, butt }

    private let value: Double
    private let label: String
    private let size: Size
    private let isComplete: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    /// `value` runs from 0 to 1. A complete task shows a full ring with a check mark.
    public init(value: Double, label: String, size: Size = .medium, isComplete: Bool = false) {
        self.value = value
        self.label = label
        self.size = size
        self.isComplete = isComplete
    }

    public var body: some View {
        let fraction = dsProgressFraction(value, isComplete: isComplete)
        VStack(spacing: theme.space.sm) {
            dial(fraction)
            if size != .small, label != dsProgressText(fraction) {
                DSWords(label, theme.type.caption)
                    .foregroundStyle(theme.colors.textMuted)
                    .multilineTextAlignment(.center)
            }
        }
        .accessibilityElement()
        .accessibilityLabel(label)
        .accessibilityValue(dsProgressText(fraction))
        .accessibilityAddTraits(isComplete ? [] : .updatesFrequently)
    }

    private func dial(_ fraction: Double) -> some View {
        let style = theme.component("progressRing")
        let stroke = style.stroke("stroke")
        let cap: CGLineCap = style.option("cap", as: Cap.self) == .round ? .round : .butt
        // As wide as what is inside, when large text needs more than the size has.
        return DSDialLayout(side: diameter, inset: size == .small ? 0 : stroke + theme.space.xs) {
            Circle().strokeBorder(style.trackColor, lineWidth: stroke)
            if fraction > 0 {
                Circle()
                    .trim(from: 0, to: fraction)
                    .stroke(theme.marks.accentText, style: StrokeStyle(lineWidth: stroke, lineCap: cap))
                    .rotationEffect(.degrees(-90))
                    // From the top, as a clock goes, or right-to-left would turn the angle round.
                    .environment(\.layoutDirection, .leftToRight)
                    .padding(stroke / 2)
                    .animation(reducesMotion ? nil : theme.motion.animation(.standard), value: fraction)
            }
            inside(fraction).layoutValue(key: DSDialLayout.IsInside.self, value: true)
        }
    }

    @ViewBuilder private func inside(_ fraction: Double) -> some View {
        if isComplete {
            DSIcon(.check, size: checkSize, tone: .accent).scaleEffect(size == .small ? 0.75 : 1)
        } else if size != .small {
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

    private var diameter: CGFloat {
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
