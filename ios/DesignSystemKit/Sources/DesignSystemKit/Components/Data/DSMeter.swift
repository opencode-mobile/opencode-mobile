import SwiftUI

/// How much of a fixed amount is used.
public struct DSMeter: View {
    public enum Kind: String, CaseIterable, Sendable { case bar, segments }
    /// `row` puts label, bar and value on one line, each cut to it.
    public enum Layout: String, CaseIterable, Sendable { case stacked, row }
    public enum Tone: String, CaseIterable, Sendable { case accent, success, warning, danger, info }
    private enum Split: String, CaseIterable { case label, shares }

    private let label: String
    private let value: Double
    private let kind: Kind
    private let layout: Layout
    private let tone: Tone
    private let segments: Int
    private let valueText: String?
    @Environment(\.dsTheme) private var theme
    @Environment(\.locale) private var locale

    /// - Parameters:
    ///   - value: From 0 to 1.
    ///   - segments: How many dashes the `segments` kind has. The value lights the nearest whole number of them.
    ///   - valueText: Shown in place of the percentage. Empty shows nothing there, and VoiceOver still reads the percentage.
    public init(_ label: String, value: Double, kind: Kind = .bar, layout: Layout = .stacked, tone: Tone = .accent, segments: Int = 8, valueText: String? = nil) {
        self.label = label
        self.value = Self.clamped(value)
        self.kind = kind
        self.layout = layout
        self.tone = tone
        self.segments = max(1, segments)
        self.valueText = valueText
    }

    public var body: some View {
        let style = theme.component("meter")
        Group {
            switch layout {
            case .stacked: stacked(style)
            case .row: row(style)
            }
        }
        .animation(theme.motion.animation(.standard), value: value)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(label)
        .accessibilityValue(valueText.flatMap { $0.isEmpty ? nil : $0 } ?? percent)
    }

    private func stacked(_ style: DSComponentStyle) -> some View {
        VStack(alignment: .leading, spacing: theme.space.sm) {
            HStack(alignment: .firstTextBaseline, spacing: theme.space.md) {
                DSText(label, role: .label).frame(maxWidth: .infinity, alignment: .leading)
                DSWords(valueText ?? percent, theme.type.caption)
                    .monospacedDigit()
                    .foregroundStyle(theme.colors.textMuted)
            }
            bar(style)
        }
    }

    @ViewBuilder private func row(_ style: DSComponentStyle) -> some View {
        let gap = style.between("gap") ?? theme.space.md
        let name = Text(verbatim: label).dsTextStyle(style.text("rowText")).foregroundStyle(theme.colors.text).lineLimit(1)
        let amount = Text(verbatim: valueText ?? percent).monospacedDigit().dsTextStyle(theme.type.caption).foregroundStyle(theme.colors.textMuted).lineLimit(1)
        switch style.option("rowSplit", as: Split.self) {
        case .label:
            HStack(spacing: gap) {
                name.frame(width: style.between("labelWidth") ?? theme.size.row * 2, alignment: .leading)
                bar(style)
                amount.frame(minWidth: theme.size.iconLg, alignment: .trailing)
            }
        case .shares:
            MeterShares(parts: [42, 46, 12], gap: gap) {
                name.frame(maxWidth: .infinity, alignment: .leading)
                bar(style)
                amount.frame(maxWidth: .infinity, alignment: .trailing)
            }
        }
    }

    @ViewBuilder private func bar(_ style: DSComponentStyle) -> some View {
        let color = theme.solid(fillTone(style))
        switch kind {
        case .bar:
            MeterTrack(style: style, fraction: value, color: color)
        case .segments:
            HStack(spacing: theme.space.xs) {
                ForEach(0 ..< segments, id: \.self) { index in
                    MeterTrack(style: style, fraction: index < Self.litSegments(value, of: segments) ? 1 : 0, color: color)
                }
            }
        }
    }

    static func litSegments(_ value: Double, of count: Int) -> Int {
        Int((clamped(value) * Double(count)).rounded())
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
        case .info: .info
        }
    }
}

/// Parts that share a line by fixed shares, whatever they hold, in the middle of its height.
private struct MeterShares: Layout {
    let parts: [CGFloat]
    let gap: CGFloat

    private func widths(_ width: CGFloat) -> [CGFloat] {
        let room = max(0, width - gap * CGFloat(parts.count - 1)), all = parts.reduce(0, +)
        return parts.map { room * $0 / all }
    }

    private func sizes(_ subviews: Subviews, _ width: CGFloat) -> [CGSize] {
        zip(subviews, widths(width)).map { CGSize(width: $1, height: $0.sizeThatFits(ProposedViewSize(width: $1, height: nil)).height) }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions(by: CGSize(width: 240, height: 0)).width
        return CGSize(width: width, height: sizes(subviews, width).map(\.height).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var x = bounds.minX
        for (view, size) in zip(subviews, sizes(subviews, bounds.width)) {
            view.place(at: CGPoint(x: x, y: bounds.midY), anchor: .leading, proposal: ProposedViewSize(size))
            x += size.width + gap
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
            .frame(height: style.between("track") ?? style.track("track"))
            .overlay(alignment: .leading) {
                GeometryReader { area in
                    // Measured inside the border, which is drawn over the fill.
                    let width = fraction > 0 ? max(style.between("least") ?? 0, stroke + max(0, area.size.width - stroke * 2) * fraction) : 0
                    dsShape(radius).like(theme)
                        .fill(color)
                        .overlay(alignment: .trailing) {
                            if fraction < 1 { Rectangle().fill(theme.colors.border).frame(width: min(stroke, width)) }
                        }
                        .frame(width: width)
                }
            }
            // The filled part has the track's own ends. Only a line round the track needs them cut, and a cut smooths them once more.
            .dsBox(DSBox(style.trackFill(stroke), radius: radius, clipsContent: stroke > 0 || !theme.drawsAsSystem))
    }
}
