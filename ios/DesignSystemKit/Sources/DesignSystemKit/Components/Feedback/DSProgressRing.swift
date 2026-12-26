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
    @ScaledMetric private var textScale: CGFloat = 1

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
                Text(label)
                    .dsTextStyle(theme.type.caption)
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
        return ZStack {
            Circle().strokeBorder(style.trackColor, lineWidth: stroke)
            if fraction > 0 {
                Circle()
                    .trim(from: 0, to: fraction)
                    .stroke(theme.colors.accentText, style: StrokeStyle(lineWidth: stroke, lineCap: cap))
                    .rotationEffect(.degrees(-90))
                    .padding(stroke / 2)
                    .animation(reducesMotion ? nil : theme.motion.animation(.standard), value: fraction)
            }
        }
        .frame(width: diameter, height: diameter)
        .overlay { inside(fraction).padding(.horizontal, size == .small ? 0 : stroke * 2) }
    }

    @ViewBuilder private func inside(_ fraction: Double) -> some View {
        if isComplete {
            DSIcon(.check, size: checkSize, tone: .accent).scaleEffect(size == .small ? 0.75 : 1)
        } else if size != .small {
            Text(dsProgressText(fraction))
                .dsTextStyle(size == .large ? theme.type.heading : theme.type.labelSmall)
                .foregroundStyle(theme.colors.text)
                .lineLimit(1)
                .minimumScaleFactor(0.5)
        }
    }

    private var checkSize: DSIcon.Size {
        switch size {
        case .small: .small
        case .medium: .medium
        case .large: .large
        }
    }

    /// The sizes with text inside grow with the text.
    private var diameter: CGFloat {
        switch size {
        case .small: theme.size.iconLg
        case .medium: theme.size.controlLg * textScale
        case .large: theme.size.controlLg * 2 * textScale
        }
    }
}
