import SwiftUI

/// A count, a dot or a glyph that marks something new. A dot and a glyph are hidden from VoiceOver without a label.
public struct DSBadge: View {
    public enum Kind: String, CaseIterable, Sendable { case dot, count, glyph }
    public enum Tone: String, CaseIterable, Sendable { case danger, accent, neutral, info }

    /// Higher counts show as "99+".
    static let highestCount = 99

    private let kind: Kind
    private let tone: Tone
    private let count: Int
    private let glyph: DSGlyph
    let label: String?
    @Environment(\.dsTheme) private var theme
    @Environment(\.locale) private var locale

    public init(kind: Kind = .dot, tone: Tone = .danger, count: Int = 0, glyph: DSGlyph = .check, accessibilityLabel: String? = nil) {
        self.kind = kind
        self.tone = tone
        self.count = count
        self.glyph = glyph
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("badge")
        let stroke = style.stroke("stroke")
        content(style, stroke: stroke)
            .dsBox(DSBox(theme.fill(.solid, tone: fillTone, stroke: stroke), radius: kind == .glyph ? theme.shape.full : style.radius("radius")))
            .transformPreference(DSHoldsWords.self) { $0 = false }
            .accessibilityElement(children: .ignore)
            .accessibilityAddTraits(.isStaticText)
            .accessibilityLabel(label ?? (kind == .count ? Self.text(count, locale: locale) : ""))
            .accessibilityHidden(kind != .count && label == nil)
    }

    static func text(_ count: Int, locale: Locale) -> String {
        let shown = min(count, highestCount).formatted(.number.locale(locale))
        return count > highestCount ? "\(shown)+" : shown
    }

    @ViewBuilder private func content(_ style: DSComponentStyle, stroke: CGFloat) -> some View {
        switch kind {
        case .dot:
            // The border goes around the dot, so the dot keeps its size.
            let side = theme.space.sm + stroke * 2
            Color.clear.frame(width: side, height: side)
        case .glyph:
            // It does not grow with the text.
            let side = theme.size.iconSm + theme.space.xxs * 2
            DSGlyphView(glyph: glyph, size: DSIcon.miniSide).frame(width: side, height: side)
        case .count:
            AtLeastSquare {
                Text(Self.text(count, locale: locale))
                    .monospacedDigit()
                    .dsTextStyle(style.text("text"))
                    .lineLimit(1)
                    .fixedSize()
                    .padding(.horizontal, theme.space.xs)
                    .padding(.vertical, theme.space.xxs)
            }
        }
    }

    private var fillTone: DSTone {
        switch tone {
        case .danger: .danger
        case .accent: .accent
        case .neutral: .neutral
        case .info: .info
        }
    }
}

/// Centres its view in a box that is never narrower than it is high.
private struct AtLeastSquare: Layout {
    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let size = subviews[0].sizeThatFits(.unspecified)
        return CGSize(width: max(size.width, size.height), height: size.height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: .unspecified)
    }
}
