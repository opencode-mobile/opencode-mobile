import SwiftUI

/// A short label that names a category or state.
public struct DSTag: View {
    public enum Tone: String, CaseIterable, Sendable { case neutral, accent, success, warning, danger, info }

    private let label: String
    private let tone: Tone
    private let leadingIcon: DSGlyph?
    private let isIconOnly: Bool
    private let look: DSTagLook?
    @Environment(\.dsTheme) private var theme

    public init(_ label: String, tone: Tone = .neutral, leadingIcon: DSGlyph? = nil, look: DSTagLook? = nil) {
        self.label = label
        self.tone = tone
        self.leadingIcon = leadingIcon
        isIconOnly = false
        self.look = look
    }

    /// Only an icon, in a mark as high as a tag with text. VoiceOver reads the label.
    public init(icon: DSGlyph, tone: Tone = .neutral, look: DSTagLook? = nil, accessibilityLabel: String) {
        label = accessibilityLabel
        self.tone = tone
        leadingIcon = icon
        isIconOnly = true
        self.look = look
    }

    public var body: some View {
        let style = theme.component("tag", look: look)
        let fill = theme.fill(style.fill("fill"), tone: DSTone(rawValue: tone.rawValue) ?? .neutral, stroke: style.stroke("stroke"))
        TagFrame(isSquare: isIconOnly) {
            HStack(spacing: theme.space.xs) {
                if let leadingIcon { LineHighGlyph(glyph: leadingIcon) }
                if !isIconOnly { Text(label) }
            }
            .dsTextStyle(style.text("text"))
            .padding(.horizontal, isIconOnly ? 0 : theme.space.sm)
            .padding(.vertical, theme.space.xxs)
        }
        .dsBox(DSBox(fill, radius: style.radius("radius")))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(label)
    }
}

/// A glyph as high as a line of the surrounding text, so a tag is equally high with and without it.
private struct LineHighGlyph: View {
    let glyph: DSGlyph

    var body: some View {
        SquareOfLineHeight {
            Text(verbatim: "0").hidden()
            GeometryReader { DSGlyphView(glyph: glyph, size: $0.size.height) }
        }
        .accessibilityHidden(true)
    }
}

/// As large as its content, or a square of its height.
private struct TagFrame: Layout {
    let isSquare: Bool

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let size = subviews[0].sizeThatFits(proposal)
        return isSquare ? CGSize(width: size.height, height: size.height) : size
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: proposal)
    }
}

/// Measures its first view and gives the second a square of that height.
private struct SquareOfLineHeight: Layout {
    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let height = subviews[0].sizeThatFits(.unspecified).height
        return CGSize(width: height, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: bounds.origin, proposal: .unspecified)
        subviews[1].place(at: bounds.origin, proposal: ProposedViewSize(bounds.size))
    }
}
