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
    /// Set by a component that has settings of its own for the bar on it. Nil keeps the style's.
    var own = Own()
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    struct Own {
        var thickness: CGFloat?
        var radius: CGFloat?
        var tone: DSTone?
    }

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
        let radius = own.radius ?? style.radius("radius")
        let fraction = dsProgressFraction(value, isComplete: isComplete)
        let isMoving = kind == .indeterminate && !isComplete
        let isInk = tone == .accent && own.tone == nil && style.option("color") == "text"
        let color = isInk ? theme.colors.text : theme.solid(fillTone(style))
        GeometryReader { area in
            let bar = ProgressFill(color: color, radius: radius, line: stroke, hasStartLine: isMoving, hasEndLine: isMoving || fraction < 1)
            if isMoving {
                TravellingBar(
                    width: area.size.width, bar: bar, isStill: reducesMotion, isNarrow: style.option("segment") == "narrow", isEven: style.option("travel") == "even"
                )
            } else if fraction > 0 {
                bar.frame(width: area.size.width * fraction)
                    .animation(reducesMotion ? nil : style.animation("fill", or: theme.motion.animation(seconds: style.between("fill").map { $0 / 1000 } ?? theme.motion.seconds(.standard))), value: fraction)
            }
        }
        .frame(height: max(0, (own.thickness ?? style.track("track")) - stroke * 2))
        .padding(stroke)
        .dsBox(DSBox(style.trackFill(stroke), radius: radius, clipsContent: true).filledExactly)
        .accessibilityElement()
        .accessibilityLabel(label)
        .accessibilityValue(isMoving ? "" : dsProgressText(fraction))
        .accessibilityAddTraits(isComplete ? [] : .updatesFrequently)
    }

    private func fillTone(_ style: DSComponentStyle) -> DSTone {
        switch tone {
        case .accent: own.tone ?? style.tone("color")
        case .success: .success
        case .warning: .warning
        case .danger: .danger
        }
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
struct ProgressFill: View {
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
            .clipShape(dsShape(radius).like(theme))
    }

    private var edge: some View { theme.colors.border.frame(width: line) }
}

/// Crosses the track from start to end, again and again. With reduced motion it rests in the middle.
struct TravellingBar: View {
    let width: CGFloat
    let bar: ProgressFill
    let isStill: Bool
    /// 30% of the track, or 24 units where that is more, and not 40%.
    var isNarrow = false
    /// At one pace, a round in 1.4 seconds.
    var isEven = false
    /// For a test: one moment of the round, from 0 to 1.
    var moment: Double?
    @Environment(\.dsTheme) private var theme

    var length: CGFloat { isNarrow ? max(24, width * 0.3) : width * 0.4 }

    var body: some View {
        if isStill {
            placed(at: (width - length) / 2)
        } else if let moment {
            moving(moment)
        } else {
            DSPhase(period: isEven ? 1.4 : theme.motion.seconds(.slow) * 5) { moving($0) }
        }
    }

    private func moving(_ phase: Double) -> some View {
        placed(at: -length + (width + length) * (isEven ? phase : UnitCurve.easeInOut.value(at: phase)))
    }

    private func placed(at start: CGFloat) -> some View {
        // An offset counts towards the end in both directions.
        bar.frame(width: length).offset(x: start)
    }
}
