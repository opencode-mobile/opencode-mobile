import SwiftUI

/// A button that shows only an icon.
public struct DSIconButton: View {
    /// `danger` is a tertiary button whose glyph is in the danger colour.
    public enum Emphasis: String, CaseIterable, Sendable { case primary, secondary, tertiary, danger }
    public enum Size: String, CaseIterable, Sendable { case regular, compact }
    /// `below` also draws the accessibility label, under the button's shape.
    public enum Label: String, CaseIterable, Sendable { case hidden, below }
    private enum LabelTone: String, CaseIterable { case `default`, muted, accent }

    private let glyph: DSGlyph
    private let glyphFill: DSIcon.Fill
    private let label: String
    private let emphasis: Emphasis
    private let size: Size
    private let placement: Label
    private let look: DSIconButtonLook?
    private let isLoading: Bool
    private let action: () -> Void
    /// Set by a bar, which has settings of its own for its buttons.
    var barLook: DSBarButtonLook?
    /// Set by a strip, whose buttons all have one size and the colour of what it is filled with.
    var cell: (side: CGFloat, color: Color)?
    /// Set by a bar for a dot on the glyph: how far it is from the middle. It is part of the button, or a button of glass
    /// would cover it.
    var badgeOffset: CGSize?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsBarGlyph) private var barGlyph
    @Environment(\.dsKeepsGlyphColor) private var keepsGlyphColor
    @Environment(\.dsEndsRow) private var endsRow
    @Environment(\.dsFillsCell) private var fillsCell
    @DSIconScale private var iconScale

    public init(
        _ glyph: DSGlyph,
        glyphFill: DSIcon.Fill = .outline,
        accessibilityLabel: String,
        emphasis: Emphasis = .secondary,
        size: Size = .regular,
        label placement: Label = .hidden,
        look: DSIconButtonLook? = nil,
        isLoading: Bool = false,
        action: @escaping () -> Void
    ) {
        self.glyph = glyph
        self.glyphFill = glyphFill
        label = accessibilityLabel
        self.emphasis = emphasis
        self.size = size
        self.placement = placement
        self.look = look
        self.isLoading = isLoading
        self.action = action
    }

    public var body: some View {
        Group {
            if placement == .below { labelled } else { plain }
        }
        .dsLoading(isLoading)
        .accessibilityLabel(label)
    }

    private var style: DSComponentStyle { theme.component("iconButton", look: look) }
    /// In a Top Bar a look of its own takes the place of the bar's settings, all but the sizes. In any other bar the bar decides.
    private var hasOwnLook: Bool { barGlyph != nil && theme.defines(look, of: "iconButton") }

    private var plain: some View {
        let style = style
        let side = cell?.side ?? barLook?.circle ?? style.size(size == .regular ? "size" : "sizeCompact")
        let button = Button(action: press) {
            face.dsIconFrame(side).overlay { if let badgeOffset { DSBadge().offset(badgeOffset).allowsHitTesting(false) } }
        }
        return Group {
            // The cells of a capsule touch, so a focus ring stays inside its own.
            if barLook?.isInCapsule == true {
                button.buttonStyle(DSInsetPressableStyle(box: box(style)))
            } else {
                button.buttonStyle(.dsPressable(box(style)))
            }
        }
        // At the end of a row the glyph, not its empty frame, lines up with the row's edge.
        .padding(.trailing, endsRow && (emphasis == .tertiary || emphasis == .danger) ? (glyphSize.length(theme) - side) / 2 : 0)
        .layoutValue(key: DSGlyphInset.self, value: (side - glyphSize.length(theme)) / 2 * iconScale)
    }

    private var labelled: some View {
        let style = style
        let color = switch style.option("labelTone", as: LabelTone.self) {
        case .default: theme.colors.text
        case .muted: theme.colors.textMuted
        case .accent: theme.colors.accentText
        }
        let side = style.size(size == .regular ? "sizeLabelled" : "sizeCompact") * iconScale
        return Button(action: press) { DSSquareInPlace(side: side) { face } }
            .buttonStyle(DSLabelledShapeStyle(
                box: box(style), gap: style.space("labelGap"),
                words: Text(label).dsTextStyle(style.text("labelText")).foregroundStyle(color)
            ))
            // In the middle of a Grid cell, at its top.
            .frame(maxWidth: fillsCell ? .infinity : nil, maxHeight: fillsCell ? .infinity : nil, alignment: .top)
    }

    private func press() { if !isLoading { action() } }

    private var glyphSize: DSIcon.Size { barLook?.glyph ?? (size == .regular ? .medium : .small) }

    private var face: some View {
        ZStack {
            if isLoading { DSSpinner(size: glyphSize == .small ? .small : .medium) } else { DSIcon(glyph, size: glyphSize, fill: glyphFill) }
        }
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        let stroke = style.stroke("stroke")
        // A button of a Top Bar is the glass itself, so it does not stand on any.
        let inside = !hasOwnLook && barLook?.isGlass == true ? theme.onGlass : theme
        let fill = switch emphasis {
        case .primary: theme.fill(.solid, tone: style.tone("primaryColor"), stroke: stroke)
        case .secondary: theme.fill(style.fill("secondaryFill"), stroke: stroke).withContent(style.color("secondaryColor"))
        // In a bar it has the bar's own colour.
        case .tertiary: !hasOwnLook && (barLook != nil || keepsGlyphColor) ? theme.fill(.ghost) : theme.fill(.ghost).recoloured(style.color("tertiaryColor"))
        case .danger: theme.fill(.ghost).recoloured(inside.content(.dangerText, placement == .below ? .glyphBesideItsWord : .glyph))
        }
        if !hasOwnLook, let barLook, barLook.circle != nil {
            // A primary action keeps its colour, or it would no longer stand out. In a capsule the capsule has the fill.
            var circle = barLook.isInCapsule ? theme.fill(.ghost) : theme.fill(.sunken, stroke: barLook.stroke)
            if emphasis == .primary { circle = fill }
            if emphasis == .danger { circle.content = fill.content }
            return DSBox(circle, radius: theme.shape.full).glass(barLook.isGlass && !barLook.isInCapsule && emphasis != .primary, holds: .glyphs)
        }
        if let cell { return DSBox(.plain(cell.color), radius: style.radius("radius")) }
        return DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))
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
    let gap: CGFloat
    let words: Words

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) {
            DSLabelledShape(box: box, gap: gap, words: words, shape: configuration.label, isPressed: $0)
        }
    }
}

private struct DSLabelledShape<Words: View, Shape: View>: View {
    let box: DSBox
    let gap: CGFloat
    let words: Words
    let shape: Shape
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        VStack(spacing: gap) {
            shape
                .modifier(DSBoxModifier(box: box, isPressed: isPressed, scales: false))
                .dsFocusRing(radius: box.radius, isFocused: isFocused)
            words.multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
        }
        .scaleEffect(isPressed ? theme.pressScale : 1)
        .dsDimsWhenDisabled()
        .dsTouchTarget()
        .focusEffectDisabled()
        .animation(theme.motion.animation(.quick), value: isPressed)
    }
}
