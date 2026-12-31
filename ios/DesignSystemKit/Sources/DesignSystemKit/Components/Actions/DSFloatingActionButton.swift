import SwiftUI

/// The main action of a screen, floating above its content. `labelContent` shows when `label` is
/// `extended`; otherwise VoiceOver reads it.
public struct DSFloatingActionButton: View {
    public enum Size: String, CaseIterable, Sendable { case regular, small }
    /// `fill` takes all the width its place offers: in a row, what the other items leave.
    public enum Width: String, CaseIterable, Sendable { case hug, fill }
    public enum Label: String, CaseIterable, Sendable { case icon, extended }

    private let glyph: DSGlyph?
    private let labelContent: String
    private let size: Size
    private let label: Label
    private let width: Width
    private let look: DSFloatingActionButtonLook?
    private let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom
    @Environment(\.dsAttached) private var attached
    @DSIconScale private var iconScale
    @Environment(\.isEnabled) private var isEnabled

    public init(
        _ glyph: DSGlyph,
        labelContent: String,
        size: Size = .regular,
        label: Label = .icon,
        width: Width = .hug,
        look: DSFloatingActionButtonLook? = nil,
        action: @escaping () -> Void
    ) {
        self.glyph = glyph
        self.labelContent = labelContent
        self.size = size
        self.label = label
        self.width = width
        self.look = look
        self.action = action
    }

    /// Only text, without a glyph.
    public init(_ labelContent: String, size: Size = .regular, width: Width = .hug, look: DSFloatingActionButtonLook? = nil, action: @escaping () -> Void) {
        glyph = nil
        self.labelContent = labelContent
        self.size = size
        label = .extended
        self.width = width
        self.look = look
        self.action = action
    }

    public var body: some View {
        let style = theme.component("fab", look: look)
        let space = theme.space
        let isSmall = size == .small
        let fills = width == .fill
        // One that fills its place is as tall as a Button there.
        let usual = isSmall ? style.between("sizeSmall") ?? theme.size.controlMd : fills ? theme.size.controlLg : style.between("size") ?? theme.size.controlLg + space.sm
        let glyphSize: DSIcon.Size = isSmall || fills ? .medium : .large
        let glyphSide = style.between("glyph")
        let side = label == .icon ? Self.side(usual, glyph: glyphSide ?? glyphSize.length(theme), scale: iconScale, pad: space.sm) : usual
        let padX = style.between("padX"), isPlain = isPlain(style), box = box(style, fill(style))
        Button(action: action) {
            HStack(spacing: style.between("gap") ?? space.sm) {
                if let glyph { DSIcon(glyph, size: glyphSize).sized(glyphSide) }
                if label == .extended { DSWords(labelContent, theme.type.label) }
            }
            .padding(.vertical, label == .extended ? space.xs : 0)
            .padding(.leading, label == .extended ? padX ?? (isSmall && glyph != nil && !fills ? space.md : space.lg) : 0)
            .padding(.trailing, label == .extended ? padX ?? (isSmall || glyph == nil || fills ? space.lg : space.xl) : 0)
            .dsLeastFrame(width: side)
            .frame(maxWidth: fills ? .infinity : nil, minHeight: side)
        }
        .buttonStyle(DSPressableStyle(box: box, look: press(style), disabledOpacity: isPlain ? 1 : nil, fadesInParts: theme.drawsAsSystem && style.option("disabledLook") == "plain"))
        .modifier(DSWeaker(strength: isPlain ? style.between("disabled") : nil, isOn: style.option("disabledLook") == "plain"))
        .dsHooksFocus(radius: box.radius, activate: action)
        .accessibilityLabel(labelContent)
        .padding(attached?.edge == .leading ? .leading : .trailing, -(attached?.distance ?? 0))
    }

    /// A glyph that has grown with the text stays inside the button.
    static func side(_ usual: CGFloat, glyph: CGFloat, scale: CGFloat, pad: CGFloat) -> CGFloat {
        scale > 1 ? max(usual, glyph * scale + pad * 2) : usual
    }

    /// `disabledLook: plain`: the content steps back and the fill lets more through.
    private func isPlain(_ style: DSComponentStyle) -> Bool { !isEnabled && style.option("disabledLook") == "plain" }

    /// `press: fade`: only what stands on the button moves.
    private func press(_ style: DSComponentStyle) -> DSPressLook {
        var look = DSPressLook(move: style.animation("press", or: nil))
        if style.option("press") == "fade", !theme.isOnGlass, !theme.pressIsOnlyTint {
            let button = theme.component("button")
            (look.hasTint, look.strength, look.scale) = (false, button.between("pressFade") ?? 0.92, button.between("pressScale") ?? 0.98)
            look.isOnContent = true
        }
        return look
    }

    private func box(_ style: DSComponentStyle, _ fill: DSFillStyle) -> DSBox {
        let isPlain = isPlain(style), isGlass = style.isGlass("material", in: glassRoom)
        // On glass the fill is see-through already, and is made weaker there.
        let weak = isPlain && !isGlass ? fill.background.map { DSBox(fill, radius: 0).filled($0.opacity(Self.plainFill)).fill } ?? fill : fill
        var box = DSBox(weak, radius: style.radius("radius"), elevation: isPlain ? .none : elevation(style)).filledExactly
        if let attached { box.squareEdges = attached.edge == .leading ? .leading : .trailing }
        return box.glass(isGlass, holds: label == .extended ? .words : .glyphsOnRaised, strength: (isEnabled ? nil : style.between("glassGroundDisabled")) ?? style.between("glassGround"))
    }

    /// "seven tenths of the fill" in the spec.
    private static let plainFill: CGFloat = 0.7

    private func elevation(_ style: DSComponentStyle) -> DSElevation {
        let step = style.elevation("elevation")
        // SwiftUI's own shadow, of a radius of half this blur: black at a third, right behind the button.
        if style.option("shadowForm") == "system" { return DSElevation(x: 0, y: 0, blur: style.between("shadow") ?? step.blur, opacity: 0.33) }
        guard let blur = style.between("shadow") else { return step }
        return DSElevation(x: step.x, y: style.between("shadowY") ?? step.y, blur: blur, opacity: style.between("shadowStrength").map(Double.init) ?? step.opacity)
    }

    private func fill(_ style: DSComponentStyle) -> DSFillStyle {
        // Nearly the colour of the page, so it has an edge of its own.
        guard style.option("color") == "surface" else { return theme.fill(.solid, tone: style.tone("color"), stroke: style.stroke("stroke")) }
        let colors = theme.colors, raised = theme.fill(.raised, stroke: style.stroke("surfaceStroke"))
        let line = switch style.option("surfaceLine") {
        case "borderSoft": colors[.borderSoft]
        case "text": colors.text.opacity(0.1)
        default: raised.border
        }
        return DSFillStyle(
            background: style.option("surfaceFill") == "floating" ? colors[.surfaceFloating] : raised.background, content: isPlain(style) ? colors.textMuted : raised.content,
            border: raised.border == nil ? nil : line, borderWidth: raised.borderWidth
        )
    }
}

/// The whole of it is weaker, its glass too.
private struct DSWeaker: ViewModifier {
    let strength: CGFloat?
    let isOn: Bool

    func body(content: Content) -> some View { if isOn { content.opacity(strength ?? 1) } else { content } }
}
