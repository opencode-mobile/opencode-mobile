import SwiftUI

/// A short label that names a category or state.
public struct DSTag: View {
    public enum Tone: String, CaseIterable, Sendable { case neutral, accent, success, warning, danger, info }
    /// `small` is for a word beside a title.
    public enum Size: String, CaseIterable, Sendable { case medium, small }

    let label: String
    private let tone: Tone
    private let leadingIcon: DSGlyph?
    private let size: Size
    private let maxLines: Int?
    private let isIconOnly: Bool
    private let isReadAsText: Bool
    private let look: DSTagLook?
    @Environment(\.dsTheme) private var theme

    /// `maxLines` cuts a longer label with an ellipsis. Without it the label wraps. With `isReadAsText` a screen reader frames the words and
    /// not the mark round them.
    public init(_ label: String, tone: Tone = .neutral, size: Size = .medium, leadingIcon: DSGlyph? = nil, maxLines: Int? = nil, isReadAsText: Bool = false, look: DSTagLook? = nil) {
        self.isReadAsText = isReadAsText
        self.size = size
        self.maxLines = maxLines
        self.label = label
        self.tone = tone
        self.leadingIcon = leadingIcon
        isIconOnly = false
        self.look = look
    }

    /// Only an icon, in a mark as high as a tag with text. VoiceOver reads the label.
    public init(icon: DSGlyph, tone: Tone = .neutral, size: Size = .medium, look: DSTagLook? = nil, accessibilityLabel: String) {
        self.size = size
        maxLines = nil
        isReadAsText = false
        label = accessibilityLabel
        self.tone = tone
        leadingIcon = icon
        isIconOnly = true
        self.look = look
    }

    public var body: some View {
        let style = theme.component("tag", look: look)
        let isBare = style.option("fill") == "ghost"
        let isSmall = size == .small
        let text = style.text(isSmall ? "textSmall" : "text", weight: isSmall ? "weightSmall" : "weight")
        let padX = isSmall ? style.between("padXSmall") ?? theme.space.xs : style.between("padX") ?? theme.space.sm
        let padY = isSmall ? style.between("padYSmall") ?? 0 : style.between("padY") ?? theme.space.xxs
        Group {
            if leadingIcon != nil || !theme.drawsAsSystem {
                TagFrame(isSquare: isIconOnly) {
                    HStack(spacing: theme.space.xs) {
                        if let leadingIcon { LineHighGlyph(glyph: leadingIcon, text: text) }
                        if !isIconOnly { DSWords(label, text).lineLimit(maxLines) }
                    }
                    .padding(.horizontal, isIconOnly || isBare ? 0 : padX)
                    .padding(.vertical, isBare ? 0 : padY)
                }
            } else {
                // Alone the words keep their own place between two pixels, which a stack rounds.
                DSWords(label, text).lineLimit(maxLines).padding(.horizontal, isBare ? 0 : padX).padding(.vertical, isBare ? 0 : padY)
            }
        }
        .dsBox(DSBox(fill(style), radius: style.radius("radius")).filledExactly)
        .modifier(DSTagElement(label: isReadAsText ? nil : label))
    }

    /// `neutral` and `ghost` leave the word in the colour of its tone.
    private func fill(_ style: DSComponentStyle) -> DSFillStyle {
        let tone = DSTone(rawValue: tone.rawValue) ?? .neutral, stroke = style.stroke("stroke")
        var fill: DSFillStyle = switch style.option("fill") {
        case "tint": style.tinted(tone, stroke: stroke)
        case "neutral": theme.fill(.sunken, stroke: stroke).withContent(theme.content(tone.textRole, .word))
        case "ghost": .plain(theme.content(tone.textRole, .word))
        default: theme.fill(style.fill("fill"), tone: tone, stroke: stroke)
        }
        if tone == .neutral, style.option("fill") != "solid" {
            let role = DSColorRole(rawValue: style.option(size == .small ? "neutralColorSmall" : "neutralColor")) ?? .text
            if role != .text { fill.content = theme.content(role, .word) }
        }
        return fill
    }
}

private struct DSTagElement: ViewModifier {
    /// Nil leaves the words to be read by themselves.
    let label: String?

    func body(content: Content) -> some View {
        if let label { content.accessibilityElement(children: .ignore).accessibilityAddTraits(.isStaticText).accessibilityLabel(label) } else { content }
    }
}

/// A glyph as high as a line of the surrounding text, so a tag is equally high with and without it.
private struct LineHighGlyph: View {
    let glyph: DSGlyph
    let text: DSTextStyle

    var body: some View {
        SquareOfLineHeight {
            Text(verbatim: "0").dsTextStyle(text).hidden()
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
