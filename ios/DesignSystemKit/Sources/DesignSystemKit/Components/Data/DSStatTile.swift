import SwiftUI

/// One number with its label and an optional change. It takes its parent's width, and in a Grid the
/// height of its row. The value breaks between its words and never inside a number.
public struct DSStatTile: View {
    public enum Trend: String, CaseIterable, Sendable { case none, up, down }

    private let value: String
    private let label: String
    private let trend: Trend
    private let delta: String?
    private let deltaLabel: String?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsFillsCell) private var fillsCell
    @DSIconScale private var iconScale

    /// `delta` shows only with a trend. The direction is only drawn, so pass what VoiceOver reads for it
    /// in `deltaAccessibilityLabel`, such as "Up 12%".
    public init(value: String, label: String, trend: Trend = .none, delta: String? = nil, deltaAccessibilityLabel: String? = nil) {
        self.value = value
        self.label = label
        self.trend = trend
        self.delta = delta
        deltaLabel = deltaAccessibilityLabel
    }

    public var body: some View {
        let style = theme.component("statTile")
        var box = DSBox(
            theme.grounds.fill(.surface, stroke: style.stroke("stroke")),
            radius: style.radius("radius"),
            elevation: style.elevation("elevation")
        )
        let _ = box.hasLineOnEdge = theme.component("card").option("strokePlace") == "edge"
        VStack(alignment: .leading, spacing: theme.space.xs) {
            Text(label)
                .dsTextStyle(style.text("labelText"))
                .foregroundStyle(theme.colors.textMuted)
            ValueLine(gap: theme.space.sm, lineGap: theme.space.xs) { numbers(style) }
        }
        .padding(style.space("pad"))
        .frame(maxWidth: .infinity, maxHeight: fillsCell ? .infinity : nil, alignment: .topLeading)
        .dsBox(box)
        .dsHoldsWords([(value, style.text("valueText")), (label, style.text("labelText"))], padding: style.space("pad"))
        .accessibilityElement(children: .ignore)
        .accessibilityAddTraits(.isStaticText)
        .accessibilityLabel(label)
        .accessibilityValue([value, trend == .none ? nil : deltaLabel ?? delta].compactMap(\.self).joined(separator: ", "))
    }

    @ViewBuilder private func numbers(_ style: DSComponentStyle) -> some View {
        Text(value).dsTitleInk(style.text("valueText")).dsTextStyle(style.text("valueText"))
        if let delta, trend != .none {
            let role: DSColorRole = trend == .up ? .success : .dangerText
            let drop = theme.size.iconSm * iconScale / 2
            HStack(spacing: 0) {
                DSIcon(trend == .up ? .chevronUp : .chevronDown, size: .small)
                Text(delta).dsTextStyle(theme.type.labelSmall)
            }
            .foregroundStyle(theme.content(role, .word))
            .environment(\.dsContentColor, theme.content(role, .glyph))
            // The arrow stands on the value's baseline, which puts the small text at the height of the digits.
            .alignmentGuide(.firstTextBaseline) { $0[VerticalAlignment.center] + drop }
        }
    }
}

/// The value with the change after it on the same baseline, or below it where the line is too narrow.
private struct ValueLine: Layout {
    let gap: CGFloat
    let lineGap: CGFloat

    /// A parent may round the width it hands back down to a pixel. That must not wrap the line.
    private static let tolerance: CGFloat = 1

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let frames = frames(subviews, width: proposal.width)
        return CGSize(width: frames.map(\.maxX).max() ?? 0, height: frames.map(\.maxY).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for (subview, frame) in zip(subviews, frames(subviews, width: bounds.width)) {
            subview.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
        }
    }

    private func frames(_ subviews: Subviews, width: CGFloat?) -> [CGRect] {
        let available = (width ?? .infinity) + Self.tolerance
        let ideal = subviews.map { $0.dimensions(in: .unspecified) }
        let isOneLine = ideal.map(\.width).reduce(0, +) + gap * CGFloat(max(0, ideal.count - 1)) <= available
        let baseline = ideal.map { $0[.firstTextBaseline] }.max() ?? 0
        var frames: [CGRect] = []
        for (subview, size) in zip(subviews, ideal) {
            if isOneLine {
                let origin = CGPoint(x: frames.last.map { $0.maxX + gap } ?? 0, y: baseline - size[.firstTextBaseline])
                frames.append(CGRect(origin: origin, size: CGSize(width: size.width, height: size.height)))
            } else {
                let fitted = size.width <= available
                    ? CGSize(width: size.width, height: size.height)
                    : subview.sizeThatFits(ProposedViewSize(width: width, height: nil))
                frames.append(CGRect(origin: CGPoint(x: 0, y: frames.last.map { $0.maxY + lineGap } ?? 0), size: fitted))
            }
        }
        return frames
    }
}
