import SwiftUI

/// Starts an action.
public struct DSButton: View {
    public enum Emphasis: String, CaseIterable, Sendable { case primary, secondary, tertiary, danger, accent }
    public enum Shape: String, CaseIterable, Sendable { case auto, pill }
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
    private let shape: Shape
    private let maxLines: Int?
    private let minScale: CGFloat
    private let isLoading: Bool
    private let longPress: DSLongPress?
    private let framesWords: Bool
    private let action: () -> Void
    /// Set by a Split Button: the corners where its halves meet.
    var corners: RectangleCornerRadii?
    var hasArcs = false
    var previewPart: DSSplitButtonHalf?
    @State private var held = DSHeld()
    @Environment(\.isEnabled) private var isEnabled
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

    /// `leadingDot` is a dot in place of the leading icon, for a label with a colour of its own. With `maxLines` the label shrinks down to
    /// `minScale` before it is cut. `longPress` is what holding the button does. With `framesWords` it answers, and a screen reader
    /// frames it, only where its words are: for an app whose quiet buttons have always done so.
    public init(
        _ label: String,
        emphasis: Emphasis = .primary,
        size: Size = .regular,
        width: Width = .hug,
        shape: Shape = .auto,
        words: Words = .shown,
        leadingIcon: DSGlyph? = nil,
        trailingIcon: DSGlyph? = nil,
        leadingDot: Color? = nil,
        maxLines: Int? = nil,
        minScale: CGFloat = 1,
        look: DSButtonLook? = nil,
        isLoading: Bool = false,
        longPress: DSLongPress? = nil,
        framesWords: Bool = false,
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
        self.shape = shape
        self.maxLines = maxLines
        self.minScale = minScale
        self.longPress = longPress
        self.framesWords = framesWords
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
        let padX = isMini ? theme.space.sm : (shape == .pill ? style.between("pillPadX") : nil) ?? style.between("padX") ?? style.space("padX")
        let padY = isMini ? theme.space.xxs : (barHeight == nil ? style.between("padY") : nil) ?? theme.space.xs, tall = height(style)
        let box = box(style).round(oneLine: max(tall, max(lineHeight(text), spinner) + 2 * padY))
        let press = DSButtonPress(theme, isAccent: emphasis == .accent, isFilled: DSButtonGround(theme: theme, style: style, contentColor: contentColor).isFilled(emphasis), changesGround: emphasis == .secondary && style.option("secondaryFill") == "surface")
        DSButtonOrRoom { held.tap(tap) } label: {
            let height = tall
            let isBare = theme.drawsAsSystem && width == .fill && maxLines == 1 && leadingDot == nil && leadingIcon == nil && trailingIcon == nil && !isLoading
            let content = HStack(spacing: isMini ? theme.space.xs : theme.space.sm) {
                if let leadingDot { DSDot(color: leadingDot) } else if let leadingIcon { icon(leadingIcon, iconSize, glyphSide) }
                if !hidesWords {
                    DSWholeWords {
                        DSWords(label, text).multilineTextAlignment(style.labelAlignment).lineLimit(maxLines).minimumScaleFactor(minScale)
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
            // A stack and a layer round one line move it by a pixel where it is centred between two.
            let words = Group {
                if isBare { DSWords(label, text).multilineTextAlignment(style.labelAlignment).lineLimit(maxLines).minimumScaleFactor(minScale) } else { content }
            }
            .padding(.horizontal, padX)
            .padding(.vertical, padY)
            .frame(minWidth: shape == .pill ? style.between("pillWidth") : nil, maxWidth: width == .fill ? .infinity : nil, minHeight: height, maxHeight: fillsHeight ? .infinity : nil)
            .modifier(DSCentredAgain(isOn: theme.drawsAsSystem))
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
        .buttonStyle(DSPressableStyle(box: box, look: press.look(isEnabled: isEnabled, isPlain: isPlain(style)), framesWords: framesWords))
        .transformEnvironment(\.dsSkipsDimming) { if isPlain(style) { $0 = true } }
        .modifier(DSHolds(longPress: isLoading ? nil : longPress, time: style.between("hold"), held: held))
        .dsHooksFocus(radius: box.radius, activate: tap)
        .dsLoading(isLoading)
        .modifier(DSCalled(label: framesWords && !isLoading ? nil : label))
        .modifier(DSPreviewsHalf(part: previewPart))
        .dsStands(in: endPlace, height: tall, isBare: box.fill.isBare, inset: padX)
        .layoutValue(key: DSHasLabel.self, value: !hidesWords)
        .layoutValue(key: DSLabelDrop.self, value: hidesWords || leadingIcon ?? trailingIcon == nil ? nil : emphasis == .primary ? .last : .first)
    }

    private func tap() { if !isLoading { action() } }

    /// `disabledLook: plain`: it is as strong as ever, in colours that step back.
    private func isPlain(_ style: DSComponentStyle) -> Bool { !isEnabled && style.option("disabledLook") == "plain" }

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

    private func box(_ style: DSComponentStyle) -> DSBox {
        let stroke = style.stroke("stroke"), isWash = style.option("secondaryFill") == "wash"
        let plain = isPlain(style) ? DSPlainButton(theme, isAccent: emphasis == .accent, isBare: emphasis == .tertiary, wash: emphasis == .secondary && isWash, stroke: stroke) : nil
        let fill = plain?.fill ?? DSButtonGround(theme: theme, style: style, contentColor: contentColor, isOnMessage: isOnMessage).fill(emphasis)
        let isPrimary = emphasis == .primary && style.fill("primaryFill") == .solid && style.option("primaryColor") == "primary"
        var box = DSBox(endPlace?.worn(fill, isPrimary: isPrimary, in: theme) ?? fill, radius: shape == .pill ? theme.shape.full : style.radius("radius"), elevation: plain == nil ? style.elevation("elevation") : .none)
        box.ground = plain?.ground
        box.corners = corners
        box.hasArcs = hasArcs
        box.squareEdges = squareEdges
        box.isBare = emphasis == .tertiary
        return endPlace?.laid(box, in: theme) ?? box
    }
}

/// What a Button is filled with, and a Split Button of one shape as well.
@MainActor struct DSButtonGround {
    let theme: DSTheme
    let style: DSComponentStyle
    /// Of what it stands on.
    let contentColor: Color?
    var isOnMessage = false

    func fill(_ emphasis: DSButton.Emphasis) -> DSFillStyle {
        let stroke = style.stroke("stroke")
        switch emphasis {
        case .primary: return theme.fill(style.fill("primaryFill"), tone: style.tone("primaryColor"), stroke: stroke)
        case .accent: return theme.fill(.solid, tone: .accent, stroke: stroke)
        case .secondary:
            if style.option("secondaryFill") == "wash" { return inked(theme.buttonWash, "secondaryColor") }
            let own = style.fill("secondaryFill"), word = isOnMessage && own == .soft ? .tonal : own
            return style.softened(style.lined(inked(theme.fill(word, stroke: stroke), "secondaryColor", counts: word != .soft), as: word, "outlineColor"), as: word, "lineColor")
        case .tertiary: return inked(theme.fill(style.fill("tertiaryFill")), "tertiaryColor")
        case .danger: return theme.fill(style.fill("dangerFill"), tone: .danger, stroke: stroke)
        }
    }

    func isFilled(_ emphasis: DSButton.Emphasis) -> Bool {
        switch emphasis {
        case .primary: style.fill("primaryFill") == .solid
        case .danger: style.fill("dangerFill") == .solid
        case .accent: true
        case .secondary, .tertiary: false
        }
    }

    /// The words and glyphs in the colour of a setting. On a message, on an inverse ground and on glass the surroundings decide.
    private func inked(_ fill: DSFillStyle, _ key: String, counts: Bool = true) -> DSFillStyle {
        guard counts, style.option(key) != "text", !isOnMessage, !theme.isOnGlass, contentColor != theme.colors.textInverse else { return fill }
        return fill.withContent(style.color(key))
    }
}

/// How a Button, an Icon Button and a Split Button are pressed. The settings are those of Button.
@MainActor struct DSButtonPress {
    private let theme: DSTheme
    private let isAccent, isFilled, changesGround: Bool
    /// A component that follows Button and may move in a way of its own.
    private let follower: DSComponentStyle?

    init(_ theme: DSTheme, isAccent: Bool, isFilled: Bool, changesGround: Bool, follower: DSComponentStyle? = nil) {
        self.follower = follower
        self.theme = theme
        self.isAccent = isAccent
        self.isFilled = isFilled
        self.changesGround = changesGround
    }

    func look(isEnabled: Bool, isPlain: Bool) -> DSPressLook {
        let style = theme.component("button")
        var look = DSPressLook(move: move("press", style))
        if style.option("press") == "fade", !theme.isOnGlass, !theme.pressIsOnlyTint {
            if isFilled {
                (look.hasTint, look.strength, look.scale) = (false, style.between("pressFade") ?? 0.92, style.between("pressScale") ?? 0.98)
            } else if changesGround {
                (look.ground, look.line) = (theme.colors[.surfacePressed], theme.colors.border)
            }
        }
        if isAccent, let off = style.between("accentOff"), style.option("disabledLook") == "plain" {
            look.rest = isPlain ? off : 1
            look.settle = move("enable", style)
        }
        return look
    }

    private func move(_ part: String, _ button: DSComponentStyle) -> Animation? {
        let usual = button.animation(part, or: nil)
        return follower?.animation(part, or: usual) ?? usual
    }
}

/// `disabledLook: plain` of Button, which Icon Button and Split Button follow.
@MainActor struct DSPlainButton {
    let fill: DSFillStyle
    /// Lies under a fill that is see-through.
    let ground: Color?

    init(_ theme: DSTheme, isAccent: Bool, isBare: Bool, wash: Bool, stroke: CGFloat) {
        let colors = theme.colors
        if isBare {
            fill = theme.fill(.ghost).withContent(colors[.textSubtle])
            ground = nil
        } else if isAccent {
            let button = theme.component("button"), isOver = button.option("disabledLine") == "over", tint = colors.accent.opacity(0.1)
            if button.option("disabledMix") == "oklab" {
                let mixed = colors.surface.dsMixed(with: colors.accent, by: 0.1)
                fill = DSFillStyle(background: mixed, content: colors[.textSubtle], border: isOver ? mixed.dsMixed(with: colors.accent, by: 0.1) : nil, borderWidth: isOver ? stroke : 0)
            } else {
                fill = DSFillStyle(background: tint, content: colors[.textSubtle], border: isOver ? tint : nil, borderWidth: isOver ? stroke : 0)
            }
            ground = colors.surface
        } else if wash {
            let whole = theme.buttonWash
            fill = DSFillStyle(background: whole.background?.opacity(0.5), content: colors.textMuted, border: nil, borderWidth: 0)
            ground = nil
        } else {
            fill = DSFillStyle(background: colors.surface, content: colors.textMuted, border: stroke > 0 ? colors[.borderSoft] : nil, borderWidth: stroke)
            ground = nil
        }
    }
}

extension DSTheme {
    /// `secondaryFill: wash`.
    var buttonWash: DSFillStyle { DSFillStyle(background: colors.text.opacity(component("button").between("wash") ?? 0.08), content: colors.text, border: nil, borderWidth: 0) }
}

extension DSComponentStyle {
    /// Of the lines of a label that takes more than one.
    var labelAlignment: TextAlignment { option("labelAlign") == "start" ? .leading : .center }

    /// `lineColor: borderSoft`, the line of a `surface`.
    func softened(_ fill: DSFillStyle, as word: DSFill, _ key: String) -> DSFillStyle {
        guard word == .surface, fill.border != nil, option(key) == "borderSoft" else { return fill }
        var fill = fill
        fill.border = role(.borderSoft)
        return fill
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
