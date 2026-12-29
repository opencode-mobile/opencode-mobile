import SwiftUI

/// Starts an action.
public struct DSButton: View {
    public enum Emphasis: String, CaseIterable, Sendable { case primary, secondary, tertiary, danger }
    /// `medium` differs from `regular` in its height only. `mini` is for a line of small text; a bar draws it as `compact`.
    public enum Size: String, CaseIterable, Sendable { case regular, compact, medium, mini }
    public enum Width: String, CaseIterable, Sendable { case hug, fill }
    /// `hidden` leaves the glyph alone, and VoiceOver still reads the label: for a Button that stands with others.
    public enum Words: String, CaseIterable, Sendable { case shown, hidden }

    private let label: String
    private let emphasis: Emphasis
    private let ownSize: Size
    private let width: Width
    private let leadingIcon: DSGlyph?
    private let trailingIcon: DSGlyph?
    private let leadingDot: Color?
    private let words: Words
    private let look: DSButtonLook?
    private let isLoading: Bool
    private let action: () -> Void
    /// Set by a Button Group: the corners that meet a neighbour, and whether to take the row's height.
    var squareEdges: Edge.Set = []
    var fillsHeight = false
    /// On a message with a colour of its own, where `soft` would clash: `tonal` takes its place.
    var isOnMessage = false
    @Environment(\.dsBarGlyph) private var barGlyph
    @Environment(\.dsBarButtonHeight) private var barHeight
    @Environment(\.dsKeepsGlyphColor) private var isInBar
    @Environment(\.dsContentColor) private var contentColor
    @Environment(\.dsEndPlace) private var endPlace
    @DSIconScale private var iconScale
    @Environment(\.dsTheme) private var theme

    /// `leadingDot` is a dot in place of the leading icon, for a label with a colour of its own.
    public init(
        _ label: String,
        emphasis: Emphasis = .primary,
        size: Size = .regular,
        width: Width = .hug,
        words: Words = .shown,
        leadingIcon: DSGlyph? = nil,
        trailingIcon: DSGlyph? = nil,
        leadingDot: Color? = nil,
        look: DSButtonLook? = nil,
        isLoading: Bool = false,
        action: @escaping () -> Void
    ) {
        self.label = label
        self.emphasis = emphasis
        ownSize = size
        self.width = width
        self.leadingIcon = leadingIcon
        self.trailingIcon = trailingIcon
        self.leadingDot = leadingDot
        self.words = words
        self.look = look
        self.isLoading = isLoading
        self.action = action
    }

    /// The size it is drawn in.
    private var size: Size { ownSize == .mini && isInBar ? .compact : ownSize }

    private func height(_ style: DSComponentStyle) -> CGFloat {
        let height = switch size {
        case .regular: style.size("height")
        case .compact: barHeight ?? style.between("heightCompact") ?? style.size("heightCompact")
        case .medium: style.size("heightMedium")
        case .mini: style.size("heightMini")
        }
        return min(height, endPlace?.cap ?? height)
    }

    @Environment(\.dsOver) private var over
    @DSTextScale private var lineHeight

    /// Without an icon there is nothing else to show.
    private var hidesWords: Bool { words == .hidden && leadingIcon != nil && leadingDot == nil }

    public var body: some View {
        let style = theme.component("button", look: look ?? (over == .picture ? .onPicture : nil))
        let isMini = size == .mini
        let iconSize: DSIcon.Size = size == .regular || size == .medium ? .medium : .small
        let glyphSide = isMini ? miniGlyph(style) : nil
        let spinner = (glyphSide ?? iconSize.length(theme)) * iconScale
        let text = isMini ? style.betweenText("textMini")?.style ?? theme.type.labelSmall : style.text("text")
        let padX = isMini ? theme.space.sm : style.space("padX"), padY = isMini ? theme.space.xxs : theme.space.xs, tall = height(style)
        let box = box(style).round(oneLine: max(tall, max(lineHeight(text), spinner) + 2 * padY))
        DSButtonOrRoom { if !isLoading { action() } } label: {
            let height = tall
            let words = HStack(spacing: isMini ? theme.space.xs : theme.space.sm) {
                if let leadingDot { DSDot(color: leadingDot) } else if let leadingIcon { icon(leadingIcon, iconSize, glyphSide) }
                if !hidesWords {
                    DSWholeWords {
                        DSWords(label, text).multilineTextAlignment(.center)
                        ForEach(Array(label.dsWholeParts.enumerated()), id: \.offset) {
                            Text($1).dsTextStyle(text).hidden().accessibilityHidden(true)
                        }
                    }
                }
                // First in line for room: otherwise the row offers the words only half of it, and they break.
                if let trailingIcon { icon(trailingIcon, iconSize, glyphSide).layoutPriority(1) }
            }
            .opacity(isLoading ? 0 : 1)
            .overlay { if isLoading { DSSpinner().sized(spinner) } }
            .padding(.horizontal, padX)
            .padding(.vertical, padY)
            .frame(maxWidth: width == .fill ? .infinity : nil, minHeight: height, maxHeight: fillsHeight ? .infinity : nil)
            if endPlace != nil, let glyph = leadingIcon ?? trailingIcon {
                let side = glyphSide ?? iconSize.length(theme)
                DSDroppedLabel {
                    words
                    // A bare one keeps the word's padding after it, so that either ends where the text would.
                    icon(glyph, iconSize, glyphSide).opacity(isLoading ? 0 : 1)
                        .overlay { if isLoading { DSSpinner().sized(spinner) } }
                        .frame(minWidth: box.fill.isBare ? nil : height, minHeight: height)
                        .padding(.leading, box.fill.isBare ? max(0, (height - side) / 2) : 0)
                        .padding(.trailing, box.fill.isBare ? padX : 0)
                }
                .clipped()
            } else if let barGlyph, let glyph = leadingIcon ?? trailingIcon {
                DSDroppedLabel {
                    words
                    DSIcon(glyph).sized(barGlyph.length(theme)).opacity(isLoading ? 0 : 1)
                        .overlay { if isLoading { DSSpinner().sized(spinner) } }
                        .dsIconFrame(height)
                }
                .clipped()
            } else {
                words
            }
        }
        .buttonStyle(.dsPressable(box))
        .dsLoading(isLoading)
        .accessibilityLabel(label)
        .dsStands(in: endPlace, height: tall, isBare: box.fill.isBare, inset: padX)
        .layoutValue(key: DSHasLabel.self, value: !hidesWords)
        .layoutValue(key: DSLabelDrop.self, value: hidesWords || leadingIcon ?? trailingIcon == nil ? nil : emphasis == .primary ? .last : .first)
    }

    /// The glyph of a `mini` one keeps its size to the words.
    private func miniGlyph(_ style: DSComponentStyle) -> CGFloat { (DSIcon.miniSide * (style.betweenText("textMini")?.growth ?? 1)).rounded() }

    /// The glyph beside the label. On glass it stays red where the words of a destructive button without a fill are `text`.
    @ViewBuilder private func icon(_ glyph: DSGlyph, _ size: DSIcon.Size, _ side: CGFloat?) -> some View {
        if emphasis == .danger, theme.isOnGlass, theme.component("button", look: look).fill("dangerFill") == .outline {
            DSIcon(glyph, size: size).sized(side).environment(\.dsContentColor, theme.content(.dangerText, .glyphBesideItsWord))
        } else {
            DSIcon(glyph, size: size).sized(side)
        }
    }

    private func secondaryFill(_ style: DSComponentStyle) -> DSFill {
        let fill = style.fill("secondaryFill")
        return isOnMessage && fill == .soft ? .tonal : fill
    }

    /// The words and glyphs in the colour of a setting. On a message, on an inverse ground and on glass the surroundings decide.
    private func inked(_ fill: DSFillStyle, _ style: DSComponentStyle, _ key: String, counts: Bool = true) -> DSFillStyle {
        guard counts, style.option(key) != "text", !isOnMessage, !theme.isOnGlass, contentColor != theme.colors.textInverse else { return fill }
        return fill.withContent(style.color(key))
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        let stroke = style.stroke("stroke")
        let fill = switch emphasis {
        case .primary: theme.fill(style.fill("primaryFill"), tone: style.tone("primaryColor"), stroke: stroke)
        case .secondary:
            style.lined(
                inked(theme.fill(secondaryFill(style), stroke: stroke), style, "secondaryColor", counts: secondaryFill(style) != .soft),
                as: secondaryFill(style), "outlineColor"
            )
        case .tertiary: inked(theme.fill(style.fill("tertiaryFill")), style, "tertiaryColor")
        case .danger: theme.fill(style.fill("dangerFill"), tone: .danger, stroke: stroke)
        }
        let isPrimary = emphasis == .primary && style.fill("primaryFill") == .solid && style.option("primaryColor") == "primary"
        var box = DSBox(endPlace?.worn(fill, isPrimary: isPrimary, in: theme) ?? fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))
        box.squareEdges = squareEdges
        box.isBare = emphasis == .tertiary
        return endPlace?.laid(box, in: theme) ?? box
    }
}

/// A mark in a colour of the content, such as a label's. The words beside it say the same.
struct DSDot: View {
    let color: Color
    @DSIconScale private var scale

    var body: some View { Circle().fill(color).frame(width: 10 * scale, height: 10 * scale).accessibilityHidden(true) }
}

/// Which Buttons of a Top Bar give up their label for the others: the primary one last.
enum DSLabelDropOrder: Int { case first, last }

struct DSLabelDrop: LayoutValueKey {
    static let defaultValue: DSLabelDropOrder? = nil
}

/// Tells a row that this is a Button with a label, which other content makes room for.
struct DSHasLabel: LayoutValueKey {
    static let defaultValue = false
}

/// A text, then each of its words. Its least width is that of the longest word, so a container that asks for it with
/// a width of zero can keep the words whole.
struct DSWholeWords: Layout {
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        guard proposal.width == 0 else { return subviews[0].sizeThatFits(proposal) }
        let width = subviews.dropFirst().map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
        return subviews[0].sizeThatFits(ProposedViewSize(width: width, height: proposal.height))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        // Not held to the height it asked for: a pixel lost to rounding would cut the words with an ellipsis.
        subviews[0].place(at: bounds.origin, proposal: ProposedViewSize(width: bounds.width, height: nil))
        for word in subviews.dropFirst() { word.place(at: bounds.origin, proposal: .unspecified) }
    }
}

/// A Button's words, and the glyph that stands for them when it is offered less room than they need.
private struct DSDroppedLabel: Layout {
    /// Where the one that does not show goes. It is clipped there.
    private static let away: CGFloat = 10000

    private func showsWords(_ words: LayoutSubview, in width: CGFloat?) -> Bool {
        width.map { $0 >= words.sizeThatFits(.unspecified).width - 0.5 } ?? true
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        showsWords(subviews[0], in: proposal.width) ? subviews[0].sizeThatFits(proposal) : subviews[1].sizeThatFits(.unspecified)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let shown = showsWords(subviews[0], in: bounds.width) ? 0 : 1
        for index in subviews.indices {
            let x = bounds.midX + (index == shown ? 0 : Self.away)
            let room = index == 0 && shown == 0 ? ProposedViewSize(bounds.size) : .unspecified
            subviews[index].place(at: CGPoint(x: x, y: bounds.midY), anchor: .center, proposal: room)
        }
    }
}
