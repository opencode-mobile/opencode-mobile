import SwiftUI

/// A count or a dot that marks something new. A dot is hidden from VoiceOver unless it has a label.
public struct DSBadge: View {
    public enum Kind: String, CaseIterable, Sendable { case dot, count }
    public enum Tone: String, CaseIterable, Sendable { case danger, accent, neutral, info }

    /// Higher counts show as "99+".
    static let highestCount = 99

    private let kind: Kind
    private let tone: Tone
    private let count: Int
    private let label: String?
    @Environment(\.dsTheme) private var theme
    @Environment(\.locale) private var locale

    public init(kind: Kind = .dot, tone: Tone = .danger, count: Int = 0, accessibilityLabel: String? = nil) {
        self.kind = kind
        self.tone = tone
        self.count = count
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("badge")
        let stroke = style.stroke("stroke")
        content(style, stroke: stroke)
            .dsBox(DSBox(theme.fill(.solid, tone: fillTone, stroke: stroke), radius: style.radius("radius")))
            .transformPreference(DSHoldsWords.self) { $0 = false }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(label ?? Self.text(count, locale: locale))
            .accessibilityHidden(kind == .dot && label == nil)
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
