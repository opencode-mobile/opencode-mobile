import SwiftUI

/// A button that shows only an icon.
public struct DSIconButton: View {
    /// `danger` is a tertiary button whose glyph is in the danger colour.
    public enum Emphasis: String, CaseIterable, Sendable { case primary, secondary, tertiary, danger, accent }
    public enum Shape: String, CaseIterable, Sendable { case auto, circle, square }
    /// `match` is as high as a regular Button, to stand beside one. `large` is for the one main action of a page.
    public enum Size: String, CaseIterable, Sendable { case regular, compact, mini, match, large }
    public typealias BadgePlace = DSBadgePlace
    /// `below` also draws the accessibility label, under the button's shape.
    public enum Label: String, CaseIterable, Sendable { case hidden, below }
    private enum LabelTone: String, CaseIterable { case `default`, muted, accent }
    private enum Strength: String, CaseIterable { case full, half }

    private let glyph: DSGlyph
    private let glyphFill: DSIcon.Fill
    private let label: String
    private let emphasis: Emphasis
    private let size: Size
    private let placement: Label
    private let look: DSIconButtonLook?
    private let badge: DSBadge?
    private let badgePlace: BadgePlace
    private let shape: Shape
    /// In place of the glyph.
    private let letters: String?
    private let isLoading: Bool
    private let longPress: DSLongPress?
    private let framesWords: Bool
    private let action: () -> Void
    /// Set by a Split Button: the corners where its halves meet, and how wide it is.
    var corners: RectangleCornerRadii?
    var hasArcs = false
    var halfWidth: CGFloat?
    /// The radius of its outer corners, which its focus ring goes round.
    var halfRadius: CGFloat?
    var previewPart: DSSplitButtonHalf?
    var glyphSide: CGFloat?
    @State private var held = DSHeld()
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.dsHoldsIconSize) private var holdsSize
    /// Set by a bar, which has settings of its own for its buttons.
    var barLook: DSBarButtonLook?
    /// Set by a strip, whose buttons all have one size and the colour of what it is filled with.
    var cell: (side: CGFloat, color: Color)?
    /// Set by a bar for a dot on the glyph: how far it is from the middle. It is part of the button, or a button of glass
    /// would cover it.
    var badgeOffset: CGSize?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsBarGlyph) private var barGlyph
    @Environment(\.dsBarLead) private var barLead
    @Environment(\.dsKeepsGlyphColor) private var keepsGlyphColor
    @Environment(\.dsEndPlace) private var endPlace
    @Environment(\.dsEndsRow) private var endsRow
    @Environment(\.dsFillsCell) private var fillsCell
    @Environment(\.dsTouchReach) private var touchReach
    @Environment(\.dsOver) private var over
    @DSIconScale private var iconScale
    @DSTextScale private var lineHeight

    /// `badge` marks something new on the button. VoiceOver says its label after that of the button.
    public init(
        _ glyph: DSGlyph,
        glyphFill: DSIcon.Fill = .outline,
        accessibilityLabel: String,
        emphasis: Emphasis = .secondary,
        size: Size = .regular,
        shape: Shape = .auto,
        label placement: Label = .hidden,
        look: DSIconButtonLook? = nil,
        badge: DSBadge? = nil,
        badgePlace: BadgePlace = .top,
        isLoading: Bool = false,
        longPress: DSLongPress? = nil,
        framesWords: Bool = false,
        action: @escaping () -> Void
    ) {
        self.init(
            glyph, nil, glyphFill, accessibilityLabel, emphasis, size, shape, placement, look, badge, badgePlace, isLoading, longPress, framesWords, action
        )
    }

    /// One or two letters, or a sign such as a slash, in place of a glyph. They are never read out. `framesWords` is that of Button.
    public init(
        letters: String, accessibilityLabel: String, emphasis: Emphasis = .secondary, size: Size = .regular, shape: Shape = .auto,
        look: DSIconButtonLook? = nil, longPress: DSLongPress? = nil, framesWords: Bool = false, action: @escaping () -> Void
    ) {
        self.init(.more, letters, .outline, accessibilityLabel, emphasis, size, shape, .hidden, look, nil, .top, false, longPress, framesWords, action)
    }

    private init(
        _ glyph: DSGlyph, _ letters: String?, _ glyphFill: DSIcon.Fill, _ accessibilityLabel: String, _ emphasis: Emphasis, _ size: Size, _ shape: Shape,
        _ placement: Label, _ look: DSIconButtonLook?, _ badge: DSBadge?, _ badgePlace: BadgePlace, _ isLoading: Bool, _ longPress: DSLongPress?,
        _ framesWords: Bool, _ action: @escaping () -> Void
    ) {
        self.letters = letters
        self.shape = shape
        self.longPress = longPress
        self.framesWords = framesWords
        self.glyph = glyph
        self.glyphFill = glyphFill
        label = accessibilityLabel
        self.emphasis = emphasis
        self.size = size
        self.placement = placement
        self.look = look
        self.badge = badge
        self.badgePlace = badgePlace
        self.isLoading = isLoading
        self.action = action
    }

    public var body: some View {
        Group {
            if placement == .below { labelled } else { plain }
        }
        // Its glyph has a size for every text size already.
        .transformEnvironment(\.dsHoldsIconSize) { if size == .large, bar == nil { $0 = true } }
        .modifier(DSPreviewsHalf(part: previewPart))
        .dsLoading(isLoading)
        .modifier(DSCalled(label: saysItself ? nil : spoken))
    }

    private var spoken: String { [label, badge?.label].compactMap(\.self).joined(separator: ", ") }
    private var saysItself: Bool { framesWords && !isLoading && placement != .below }

    /// What the bar round it says. In the leading place of a Top Bar it is drawn like the bar's own buttons.
    private var bar: DSBarButtonLook? { barLook ?? barLead }
    /// Without a shape at rest.
    private var isPlain: Bool { emphasis == .tertiary || emphasis == .danger }

    /// The width of the shape at the usual text size and at the user's.
    private func side(_ style: DSComponentStyle) -> (length: CGFloat, drawn: CGFloat) {
        let (length, grows) = natural(style), drawn = grows ? length * iconScale : length
        return (length, min(drawn, endPlace?.cap ?? drawn))
    }

    /// The width at the usual text size, and whether it grows with the text.
    private func natural(_ style: DSComponentStyle) -> (length: CGFloat, grows: Bool) {
        if let side = cell?.side ?? bar?.circle { return (side, true) }
        return switch size {
        case .regular: (style.size(placement == .below ? "sizeLabelled" : "size"), true)
        case .compact: (style.size("sizeCompact"), true)
        case .mini: (style.size("sizeMini"), true)
        // The Button grows with its label, which grows more slowly than an icon.
        case .match where holdsSize: (theme.component("button").size("height"), false)
        case .match: (max(theme.component("button").size("height"), lineHeight(theme.component("button").text("text")) + theme.space.xs * 2), false)
        case .large: (max(64, style.size(placement == .below ? "sizeLabelled" : "size") * iconScale), false)
        }
    }

    private var style: DSComponentStyle { theme.component("iconButton", look: look ?? (over == .picture ? .onPicture : nil)) }
    /// In a Top Bar a look of its own takes the place of the bar's settings, all but the sizes. In any other bar the bar decides.
    private var hasOwnLook: Bool { bar?.isOnPicture == true || barGlyph != nil && theme.defines(look, of: "iconButton") }

    private var plain: some View {
        let style = style
        let (length, side) = side(style), box = settledBox(style)
        let button = DSButtonOrRoom { held.tap(press) } label: {
            face.modifier(DSSaysItself(label: saysItself ? spoken : nil)).modifier(DSCentredAgain(isOn: theme.drawsAsSystem, least: CGSize(width: halfWidth ?? side, height: side)))
                .frame(width: halfWidth ?? side, height: side)
                .overlay { if let badgeOffset { DSBadge().offset(badgeOffset).allowsHitTesting(false) } }
        }
        return Group {
            // The cells of a capsule touch, so a focus ring stays inside its own.
            if bar?.isInCapsule == true {
                button.buttonStyle(DSInsetPressableStyle(box: box, mark: mark(box, side: side)))
            } else {
                button.buttonStyle(DSPressableStyle(box: box, mark: mark(box, side: side), look: pressLook(style), framesWords: framesWords))
            }
        }
        .transformEnvironment(\.dsSkipsDimming) { if isPlainOff { $0 = true } }
        .modifier(DSHolds(longPress: isLoading ? nil : longPress, time: theme.component("button").between("hold"), held: held))
        .dsHooksFocus(radius: box.radius, activate: press)
        // At the start of a bar and at the end of a row the glyph, not its empty frame, lines up with the edge.
        .padding(.leading, barLook == nil && barLead != nil && isPlain && bar?.circle == nil ? (glyphLength - length) / 2 : 0)
        .padding(.trailing, endsRow && isPlain ? (glyphLength - length) / 2 : 0)
        .dsStands(in: endPlace, height: side, isBare: box.fill.isBare, inset: (side - glyphLength * glyphScale) / 2)
        .layoutValue(key: DSGlyphInset.self, value: (side - glyphLength * glyphScale) / 2)
    }

    private var labelled: some View {
        let style = style
        let color = switch style.option("labelTone", as: LabelTone.self) {
        case .default: theme.colors.text
        case .muted: theme.colors.textMuted
        case .accent: theme.colors.accentText
        }
        let (_, side) = side(style), box = settledBox(style)
        return DSButtonOrRoom(action: press) { DSSquareInPlace(side: side) { face } }
            .buttonStyle(DSLabelledShapeStyle(
                box: box, mark: mark(box, side: side), gap: style.space("labelGap"),
                words: DSWords(label, style.text("labelText")).foregroundStyle(color)
            ))
            // In the middle of a Grid cell, at its top.
            .frame(maxWidth: fillsCell ? .infinity : nil, maxHeight: fillsCell ? .infinity : nil, alignment: .top)
            .dsAsksForWords([(label, style.text("labelText"))])
    }

    /// `disabledLook: plain` of Button. A bar, a strip and a field draw theirs as they draw the others.
    private var isPlainOff: Bool { !isEnabled && bar == nil && cell == nil && endPlace == nil && theme.component("button").option("disabledLook") == "plain" }

    private func pressLook(_ style: DSComponentStyle) -> DSPressLook {
        guard bar == nil, cell == nil else { return DSPressLook() }
        let isFilled = emphasis == .primary || emphasis == .accent || emphasis == .danger && style.option("dangerFill") == "solid"
        return DSButtonPress(theme, isAccent: emphasis == .accent, isFilled: isFilled, changesGround: emphasis == .secondary && style.option("secondaryFill") == "surface", follower: style)
            .look(isEnabled: isEnabled, isPlain: isPlainOff)
    }

    private func press() { if !isLoading { action() } }

    private var glyphSize: DSIcon.Size {
        if let barLook = bar { return barLook.glyph == .small ? .small : .medium }
        return switch size {
        case .regular, .match: .medium
        case .compact, .mini: .small
        case .large: .large
        }
    }

    private var glyphScale: CGFloat { size == .large && bar == nil ? 1 : iconScale }
    private var isMini: Bool { size == .mini && bar == nil }
    private var glyphLength: CGFloat {
        if let barLook = bar { return barLook.glyph.length(theme) }
        if isMini { return DSIcon.miniSide }
        if let glyphSide { return glyphSide }
        if size == .regular || size == .match, let units = style.between("glyph") { return units }
        // Never smaller than that of a regular one beside it.
        return size == .large ? max(theme.size.iconLg, theme.size.iconMd * iconScale) : glyphSize.length(theme)
    }

    private func mark(_ box: DSBox, side: CGFloat) -> DSCornerMark? { badge.map { DSCornerMark(badge: $0, spot: spot(box, side: side)) } }

    /// On the edge of the button's shape, or on the corner of the glyph of a bare one. That one stays in the button's touch area,
    /// and in the cell of a capsule in the cell.
    private func spot(_ box: DSBox, side: CGFloat) -> DSBadgeSpot {
        if box.isGlass || box.fill.background != nil || box.fill.border != nil { return DSBadgeSpot(kind: .edge(radius: box.radius), place: badgePlace) }
        let grown = max(0, (theme.size.touch - side) / 2), isCell = bar?.isInCapsule == true
        return DSBadgeSpot(
            kind: .glyph(glyphLength * glyphScale), place: badgePlace,
            reach: isCell ? .zero : CGSize(width: min(grown, touchReach.width), height: min(grown, touchReach.height))
        )
    }

    private var face: some View {
        ZStack {
            if isLoading { DSSpinner().sized((bar == nil ? glyphLength : glyphSize.length(theme)) * glyphScale) } else if let letters { lettering(letters) } else { DSIcon(glyph, size: glyphSize, fill: glyphFill).sized(glyphLength) }
        }
    }

    private func lettering(_ letters: String) -> some View {
        let text = style.betweenText("letters").map { $0.style.weighing(theme.type.bodyStrong.weight) } ?? style.text("lettersText")
        return DSWords(letters, text).lineLimit(1).fixedSize().environment(\.dsLargestText, holdsSize ? text.size : .infinity).accessibilityHidden(true)
    }

    private func settledBox(_ style: DSComponentStyle) -> DSBox {
        var box = box(style)
        box.isBare = emphasis == .tertiary || emphasis == .danger && box.fill.background == nil
        box.corners = corners
        box.hasArcs = hasArcs
        box.isCircle = theme.drawsAsSystem && bar == nil && cell == nil && endPlace == nil && corners == nil && halfWidth == nil && box.radius >= theme.shape.full
        // A badge goes by what is drawn.
        return over == .picture ? box.over(.picture, in: theme) : box
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        let stroke = style.stroke("stroke")
        // A button of a Top Bar is the glass itself, so it does not stand on any.
        let inside = !hasOwnLook && bar?.isGlass == true ? theme.onGlass : theme
        let isWash = style.option("secondaryFill") == "wash"
        let plain = isPlainOff ? DSPlainButton(theme, isAccent: emphasis == .accent, isBare: emphasis == .tertiary, wash: emphasis == .secondary && isWash, stroke: stroke) : nil
        let fill = plain?.fill ?? {
        switch emphasis {
        case .accent: return theme.fill(.solid, tone: .accent, stroke: stroke)
        case .secondary where isWash: return theme.buttonWash
        case .danger where bar == nil && cell == nil && style.option("dangerFill") == "solid": return theme.fill(.solid, tone: .danger, stroke: stroke)
        case .primary: return theme.fill(.solid, tone: style.tone("primaryColor"), stroke: stroke)
        case .secondary: return secondary(style)
        // In a bar it has the bar's own colour.
        case .tertiary: return !hasOwnLook && (barLook != nil || keepsGlyphColor) ? theme.fill(.ghost) : theme.fill(.ghost).recoloured(style.color("tertiaryColor"))
        case .danger: return theme.fill(.ghost).recoloured(inside.content(.dangerText, placement == .below ? .glyphBesideItsWord : .glyph))
        }
        }()
        if !hasOwnLook, let barLook = bar, barLook.circle != nil {
            // A primary action keeps its colour, or it would no longer stand out. In a capsule the capsule has the fill.
            var circle = barLook.isInCapsule ? theme.fill(.ghost) : theme.fill(.sunken, stroke: barLook.stroke)
            if emphasis == .primary { circle = fill }
            if emphasis == .danger { circle.content = fill.content }
            return DSBox(circle, radius: theme.shape.full).glass(barLook.isGlass && !barLook.isInCapsule && emphasis != .primary, holds: .glyphs)
        }
        if let cell { return DSBox(.plain(cell.color), radius: style.radius("radius")) }
        let inked = endPlace?.worn(fill, isPrimary: emphasis == .primary && style.option("primaryColor") == "primary", in: theme) ?? fill
        let radius = switch shape {
        case .auto: halfRadius ?? style.radius("radius")
        case .circle: theme.shape.full
        case .square: style.radius("squareRadius")
        }
        var box = DSBox(inked, radius: radius, elevation: plain == nil ? style.elevation("elevation") : .none)
        box.ground = plain?.ground
        // What floats over a page that scrolls stays whole, and so does what is only a wash.
        if emphasis == .secondary, style.option("secondaryStrength", as: Strength.self) == .half, over != .page, !theme.isOnGlass { box = box.halved }
        return endPlace?.laid(box, in: theme) ?? box
    }

    private func secondary(_ style: DSComponentStyle) -> DSFillStyle {
        let word = style.fill("secondaryFill"), fill = theme.fill(word, stroke: style.stroke("stroke"))
        // These two bring a colour for what stands on them. The accent may take the place of the soft one's.
        let keepsInk = word == .inverse || word == .soft && style.option("secondaryColor") == "text"
        return theme.component("button").softened(style.lined(keepsInk ? fill : fill.withContent(style.color("secondaryColor")), as: word, "outlineColor"), as: word, "lineColor")
    }
}

extension EnvironmentValues {
    /// Set by a bar that takes buttons of the screen's own: a quiet glyph keeps the colour of the bar's content.
    @Entry var dsKeepsGlyphColor = false
}

/// How far a button's glyph is from the side of its shape, for a row that lines up the glyph with its edge.
struct DSGlyphInset: LayoutValueKey {
    static let defaultValue: CGFloat = 0
}

/// A square of `side` around its content, or as wide as its place when that is narrower, as in a Grid with large text.
private struct DSSquareInPlace: Layout {
    let side: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize {
        let side = min(side, proposal.width ?? side)
        return CGSize(width: side, height: side)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for subview in subviews { subview.place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: ProposedViewSize(bounds.size)) }
    }
}

/// A shape with words under it as one button. Only the shape shows the press tint and the focus ring.
private struct DSLabelledShapeStyle<Words: View>: ButtonStyle {
    let box: DSBox
    let mark: DSCornerMark?
    let gap: CGFloat
    let words: Words

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) {
            DSLabelledShape(box: box, mark: mark, gap: gap, words: words, shape: configuration.label, isPressed: $0)
        }
    }
}

private struct DSLabelledShape<Words: View, Shape: View>: View {
    let box: DSBox
    let mark: DSCornerMark?
    let gap: CGFloat
    let words: Words
    let shape: Shape
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        VStack(spacing: gap) {
            shape
                .modifier(DSBoxModifier(box: box, isPressed: isPressed, scales: false, mark: mark))
                .dsFocusRing(radius: box.radius, isFocused: isFocused)
            words.multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
        }
        .modifier(DSPressScale(isPressed: isPressed))
        .dsDimsWhenDisabled()
        .dsTouchTarget()
        .focusEffectDisabled()
        .dsAnimates(.quick, value: isPressed)
    }
}

/// The glyph with a name of its own, framed by itself.
private struct DSSaysItself: ViewModifier {
    let label: String?

    func body(content: Content) -> some View {
        if let label { content.accessibilityElement(children: .ignore).accessibilityLabel(label).accessibilityHidden(label.isEmpty) } else { content }
    }
}
