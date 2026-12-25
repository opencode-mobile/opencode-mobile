import SwiftUI

/// How much of a fixed amount is used.
public struct DSMeter: View {
    public enum Kind: String, CaseIterable, Sendable { case bar, segments }
    public enum Tone: String, CaseIterable, Sendable { case accent, success, warning, danger }

    static let segmentCount = 8

    private let label: String
    private let value: Double
    private let kind: Kind
    private let tone: Tone
    @Environment(\.dsTheme) private var theme
    @Environment(\.locale) private var locale

    /// `value` runs from 0 to 1.
    public init(_ label: String, value: Double, kind: Kind = .bar, tone: Tone = .accent) {
        self.label = label
        self.value = Self.clamped(value)
        self.kind = kind
        self.tone = tone
    }

    public var body: some View {
        let style = theme.component("meter")
        let color = theme.solid(fillTone(style))
        VStack(alignment: .leading, spacing: theme.space.sm) {
            HStack(alignment: .firstTextBaseline, spacing: theme.space.md) {
                DSText(label, role: .label).frame(maxWidth: .infinity, alignment: .leading)
                Text(percent)
                    .monospacedDigit()
                    .dsTextStyle(theme.type.caption)
                    .foregroundStyle(theme.colors.textMuted)
            }
            switch kind {
            case .bar:
                MeterTrack(style: style, fraction: value, color: color)
            case .segments:
                HStack(spacing: theme.space.xs) {
                    ForEach(0 ..< Self.segmentCount, id: \.self) { index in
                        MeterTrack(style: style, fraction: index < Self.litSegments(value) ? 1 : 0, color: color)
                    }
                }
            }
        }
        .animation(theme.motion.animation(.standard), value: value)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(label)
        .accessibilityValue(percent)
    }

    static func litSegments(_ value: Double) -> Int {
        Int((clamped(value) * Double(segmentCount)).rounded())
    }

    static func clamped(_ value: Double) -> Double {
        value.isFinite ? min(1, max(0, value)) : 0
    }

    private var percent: String {
        value.formatted(.percent.precision(.fractionLength(0)).locale(locale))
    }

    private func fillTone(_ style: DSComponentStyle) -> DSTone {
        switch tone {
        case .accent: style.tone("color")
        case .success: .success
        case .warning: .warning
        case .danger: .danger
        }
    }
}

/// One track with its filled part.
private struct MeterTrack: View {
    let style: DSComponentStyle
    let fraction: Double
    let color: Color
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let stroke = style.stroke("stroke")
        let radius = style.radius("radius")
        Color.clear
            .frame(height: style.track("track"))
            .overlay(alignment: .leading) {
                GeometryReader { area in
                    // Measured inside the border, which is drawn over the fill.
                    let width = fraction > 0 ? stroke + max(0, area.size.width - stroke * 2) * fraction : 0
                    dsShape(radius)
                        .fill(color)
                        .overlay(alignment: .trailing) {
                            if fraction < 1 { Rectangle().fill(theme.colors.border).frame(width: min(stroke, width)) }
                        }
                        .frame(width: width)
                }
            }
            .dsBox(DSBox(trackFill(stroke), radius: radius, clipsContent: true))
    }

    private func trackFill(_ stroke: CGFloat) -> DSFillStyle {
        var fill = theme.fill(.sunken, stroke: stroke)
        // Without a border, the sunken colour is too close to the background to show what is left.
        if stroke == 0 { fill.background = theme.colors.border }
        return fill
    }
}
