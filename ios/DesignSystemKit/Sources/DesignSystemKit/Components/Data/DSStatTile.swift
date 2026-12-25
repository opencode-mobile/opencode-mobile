import SwiftUI

/// One number with its label and an optional change. It fills the width it gets, for use in a grid.
public struct DSStatTile: View {
    public enum Trend: String, CaseIterable, Sendable { case none, up, down }

    private let value: String
    private let label: String
    private let trend: Trend
    private let delta: String?
    @Environment(\.dsTheme) private var theme

    /// `delta` shows only with a trend.
    public init(value: String, label: String, trend: Trend = .none, delta: String? = nil) {
        self.value = value
        self.label = label
        self.trend = trend
        self.delta = delta
    }

    public var body: some View {
        let style = theme.component("statTile")
        let box = DSBox(
            theme.fill(.surface, stroke: style.stroke("stroke")),
            radius: style.radius("radius"),
            elevation: style.elevation("elevation")
        )
        VStack(alignment: .leading, spacing: theme.space.xs) {
            Text(label)
                .dsTextStyle(style.text("labelText"))
                .foregroundStyle(theme.colors.textMuted)
            ViewThatFits(in: .horizontal) {
                HStack(alignment: .firstTextBaseline, spacing: theme.space.sm) { numbers(style) }
                VStack(alignment: .leading, spacing: theme.space.xs) { numbers(style) }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(style.space("pad"))
        .dsBox(box)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(label)
        .accessibilityValue([value, spokenDelta].compactMap(\.self).joined(separator: ", "))
    }

    @ViewBuilder private func numbers(_ style: DSComponentStyle) -> some View {
        Text(value).monospacedDigit().dsTextStyle(style.text("valueText"))
        if let delta, trend != .none {
            let color = trend == .up ? theme.colors.success : theme.colors.danger
            HStack(spacing: 0) {
                DSGlyphView(glyph: trend == .up ? .chevronUp : .chevronDown, size: theme.size.iconSm)
                Text(delta).monospacedDigit().dsTextStyle(theme.type.labelSmall)
            }
            .foregroundStyle(color)
        }
    }

    private var spokenDelta: String? {
        guard let delta, trend != .none else { return nil }
        return trend == .up ? "Up \(delta)" : "Down \(delta)"
    }
}
