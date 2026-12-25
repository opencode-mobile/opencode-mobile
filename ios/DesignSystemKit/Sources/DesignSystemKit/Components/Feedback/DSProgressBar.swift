import SwiftUI

/// How far a task has got, as a bar.
public struct DSProgressBar: View {
    public enum Kind: String, CaseIterable, Sendable { case determinate, indeterminate }
    public enum Tone: String, CaseIterable, Sendable { case accent, success, warning, danger }

    private let value: Double
    private let kind: Kind
    private let tone: Tone
    private let isComplete: Bool
    private let label: String
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    /// `value` runs from 0 to 1. A complete task shows a full bar whatever its value or kind.
    public init(
        value: Double = 0,
        kind: Kind = .determinate,
        tone: Tone = .accent,
        isComplete: Bool = false,
        accessibilityLabel: String
    ) {
        self.value = value
        self.kind = kind
        self.tone = tone
        self.isComplete = isComplete
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("progressBar")
        let stroke = style.stroke("stroke")
        let radius = style.radius("radius")
        let fraction = dsProgressFraction(value, isComplete: isComplete)
        let isMoving = kind == .indeterminate && !isComplete
        let color = theme.solid(fillTone(style))
        GeometryReader { area in
            let bar = ProgressFill(color: color, radius: radius, line: stroke, hasStartLine: isMoving, hasEndLine: isMoving || fraction < 1)
            if isMoving {
                TravellingBar(width: area.size.width, bar: bar, isStill: reducesMotion)
            } else if fraction > 0 {
                bar.frame(width: area.size.width * fraction)
                    .animation(reducesMotion ? nil : theme.motion.animation(.standard), value: fraction)
            }
        }
        .frame(height: max(0, style.track("track") - stroke * 2))
        .padding(stroke)
        .dsBox(DSBox(trackFill(stroke), radius: radius, clipsContent: true))
        .accessibilityElement()
        .accessibilityLabel(label)
        .accessibilityValue(isMoving ? "" : dsProgressText(fraction))
        .accessibilityAddTraits(isComplete ? [] : .updatesFrequently)
    }

    private func fillTone(_ style: DSComponentStyle) -> DSTone {
        switch tone {
        case .accent: style.tone("color")
        case .success: .success
        case .warning: .warning
        case .danger: .danger
        }
    }

    /// `border`, except inside a line of that colour, where the track would vanish into its own outline.
    private func trackFill(_ stroke: CGFloat) -> DSFillStyle {
        var fill = theme.fill(.sunken, stroke: stroke)
        if stroke == 0 { fill.background = theme.colors.border }
        return fill
    }
}

/// A task's progress between 0 and 1. A complete one is always full.
func dsProgressFraction(_ value: Double, isComplete: Bool) -> Double {
    if isComplete { return 1 }
    return value.isNaN ? 0 : min(1, max(0, value))
}

func dsProgressText(_ fraction: Double) -> String {
    fraction.formatted(.percent.precision(.fractionLength(0)))
}

/// The filled part. In styles that outline the track, a line also closes its open ends.
private struct ProgressFill: View {
    let color: Color
    let radius: CGFloat
    let line: CGFloat
    let hasStartLine: Bool
    let hasEndLine: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        color
            .overlay(alignment: .leading) { if hasStartLine { edge } }
            .overlay(alignment: .trailing) { if hasEndLine { edge } }
            .clipShape(dsShape(radius))
    }

    private var edge: some View { theme.colors.border.frame(width: line) }
}

/// Crosses the track from start to end, again and again. With reduced motion it rests in the middle.
private struct TravellingBar: View {
    let width: CGFloat
    let bar: ProgressFill
    let isStill: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var direction

    private static let share = 0.4

    var body: some View {
        if isStill {
            placed(at: (1 - Self.share) / 2)
        } else {
            DSPhase(period: theme.motion.seconds(.slow) * 5) { phase in
                placed(at: -Self.share + (1 + Self.share) * UnitCurve.easeInOut.value(at: phase))
            }
        }
    }

    private func placed(at start: Double) -> some View {
        bar.frame(width: width * Self.share)
            .offset(x: width * start * (direction == .rightToLeft ? -1 : 1))
    }
}
