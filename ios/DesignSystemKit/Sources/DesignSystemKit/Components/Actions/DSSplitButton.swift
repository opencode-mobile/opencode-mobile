import SwiftUI

/// A main action with a second part that opens more choices. The menu belongs to the caller: show it
/// while `isMenuOpen`, which also turns the glyph.
public struct DSSplitButton: View {
    public enum Emphasis: String, CaseIterable, Sendable { case primary, secondary, accent }
    /// `medium` differs from `regular` in its height only.
    public enum Size: String, CaseIterable, Sendable { case regular, medium }
    private enum Halves: String, CaseIterable { case joined, apart }

    private let label: String
    private let emphasis: Emphasis
    private let size: Size
    private let maxLines: Int?
    private let opensWhenHeld: Bool
    private let menuGlyph: DSGlyph
    private let menuLabel: String
    private let look: DSButtonLook?
    private let isLoading: Bool
    @Binding private var isMenuOpen: Bool
    private let action: () -> Void
    @State private var held = DSHeld()
    @State private var isMainPressed = false
    @State private var isMenuPressed = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsContentColor) private var contentColor
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.dsActionRowSides) private var rowSides
    @Environment(\.dsSplitMenuWidth) private var menuWidth
    @DSTextScale private var lineHeight
    @DSIconScale private var iconScale

    /// Opacity of a separator drawn in the content colour.
    private static let lineOnFill = 0.35

    /// `opensWhenHeld` lets a long press on the main half open the menu too, as a click with the secondary button does. While `isLoading`
    /// a spinner stands for the word, and neither half takes a touch.
    public init(
        _ label: String,
        emphasis: Emphasis = .primary,
        size: Size = .regular,
        maxLines: Int? = nil,
        opensWhenHeld: Bool = false,
        menuGlyph: DSGlyph = .chevronDown,
        menuAccessibilityLabel: String,
        look: DSButtonLook? = nil,
        isLoading: Bool = false,
        isMenuOpen: Binding<Bool>,
        action: @escaping () -> Void
    ) {
        self.label = label
        self.emphasis = emphasis
        self.size = size
        self.maxLines = maxLines
        self.opensWhenHeld = opensWhenHeld
        self.menuGlyph = menuGlyph
        menuLabel = menuAccessibilityLabel
        self.look = look
        self.isLoading = isLoading
        _isMenuOpen = isMenuOpen
        self.action = action
    }

    public var body: some View {
        let style = theme.component("splitButton", look: look)
        // A choice at the very outside rounds the place of what it holds once more: joined halves from right to left would stand a pixel further on.
        HStack(spacing: 0) {
            if style.option("halves", as: Halves.self) == .apart { apart(style) } else { joined(style) }
        }
    }

    private var longPress: DSLongPress? { opensWhenHeld && !isLoading ? DSLongPress(menuLabel) { isMenuOpen = true } : nil }

    /// `halves: apart`: two buttons, each pressed by itself, whose corners are small where they meet.
    private func apart(_ style: DSComponentStyle) -> some View {
        let outer = style.radius("radius"), inner = style.between("innerRadius") ?? theme.shape.xs, hasArcs = hasArcs(style, outer: outer)
        var main = DSButton(label, emphasis: DSButton.Emphasis(rawValue: emphasis.rawValue) ?? .primary, size: size == .medium ? .medium : .regular, maxLines: maxLines, look: look, isLoading: isLoading, longPress: longPress, action: action)
        main.corners = RectangleCornerRadii(topLeading: outer, bottomLeading: outer, bottomTrailing: inner, topTrailing: inner)
        main.hasArcs = hasArcs
        main.previewPart = .main
        var menu = DSIconButton(menuGlyph, accessibilityLabel: menuLabel, emphasis: DSIconButton.Emphasis(rawValue: emphasis.rawValue) ?? .primary, size: size == .medium ? .regular : .match) { isMenuOpen.toggle() }
        menu.corners = RectangleCornerRadii(topLeading: inner, bottomLeading: inner, bottomTrailing: outer, topTrailing: outer)
        menu.hasArcs = hasArcs
        menu.halfWidth = style.between("menuWidth")
        menu.halfRadius = outer
        menu.glyphSide = theme.size.iconSm
        menu.previewPart = .menu
        let usual = menu.halfWidth ?? (size == .medium ? theme.size.controlMd : style.size("height"))
        if let rowSides { (menu.halfWidth, menu.halfLeast) = (usual, min(usual, rowSides.menuLeast)) }
        let gap = style.between("halfGap") ?? theme.space.xxs
        return halves(gap: gap, main, menu.dsBusy(isLoading).modifier(DSTellsMenuWidth(width: menuWidth)))
        // The halves meet in the middle of the gap.
        .environment(\.dsTouchReachStart, nil)
        .transformEnvironment(\.dsTouchReach) { $0.width = min($0.width, gap / 2) }
        .fixedSize(horizontal: rowSides == nil, vertical: true)
        .accessibilityElement(children: .contain)
    }

    /// Both halves have one kind of corner: arcs where the style asks for them, or where the outer ones take up most of a side.
    private func hasArcs(_ style: DSComponentStyle, outer: CGFloat) -> Bool {
        if style.option("corners") == "round" { return true }
        let half = CGSize(width: style.between("menuWidth") ?? theme.size.controlSm, height: style.size(size == .medium ? "heightMedium" : "height"))
        return !theme.style.hasSystemCorners && dsCornerStyle(outer, in: half) == .circular
    }

    private func joined(_ style: DSComponentStyle) -> some View {
        let height = style.size(size == .medium ? "heightMedium" : "height")
        let box = box(style).round(oneLine: max(height, theme.size.iconMd * iconScale, lineHeight(style.text("text")) + 2 * theme.space.xs))
        let isPressed = isMainPressed || isMenuPressed || previewState == .pressed, press = press(style, box)
        let glyph = theme.size.iconMd * iconScale, touch = theme.size.touch
        return halves(
            gap: 0,
            Button { held.tap(tap) } label: {
                DSWords(label, style.text("text"))
                    .lineLimit(maxLines)
                    .multilineTextAlignment(style.labelAlignment)
                    .opacity(isLoading ? 0 : 1)
                    .overlay { if isLoading { DSSpinner().sized(glyph) } }
                    .modifier(DSSideRoom(usual: style.space("padX"), least: touch))
                    .padding(.vertical, theme.space.xs)
                    .dsLeastFrame(width: rowSides == nil ? touch : 0)
                    .frame(minHeight: height, maxHeight: .infinity)
            }
            .buttonStyle(DSHalfStyle(isPressed: $isMainPressed, press: press.half, radius: box.radius, squareEdges: .trailing))
            .modifier(DSHolds(longPress: longPress, time: style.between("hold"), held: held))
            .dsHooksFocus(radius: box.radius, activate: tap)
            .dsLoading(isLoading)
            .modifier(DSPreviewsHalf(part: .main)),
            Button { isMenuOpen.toggle() } label: {
                DSIcon(menuGlyph)
                    .rotationEffect(.degrees(isMenuOpen ? 180 : 0))
                    .animation(theme.motion.animation(.quick), value: isMenuOpen)
                    .frame(
                        minWidth: rowSides.map { max(glyph, min(touch, $0.menuLeast)) } ?? touch, idealWidth: rowSides == nil ? nil : max(glyph, touch),
                        maxWidth: rowSides == nil ? nil : .infinity, maxHeight: .infinity
                    )
                    .overlay(alignment: .leading) {
                        Rectangle().fill(separator(box.fill)).frame(width: style.stroke("separator"))
                    }
            }
            .buttonStyle(DSHalfStyle(isPressed: $isMenuPressed, press: press.half, radius: box.radius, squareEdges: .leading, reachesOverGap: rowSides != nil))
            .accessibilityLabel(menuLabel)
            .dsHooksFocus(radius: box.radius) { isMenuOpen.toggle() }
            .modifier(DSPreviewsHalf(part: .menu))
            .dsBusy(isLoading)
            .modifier(DSTellsMenuWidth(width: menuWidth))
        )
        .fixedSize(horizontal: false, vertical: true)
        .modifier(DSBoxModifier(box: box, isPressed: isPressed, look: press.whole, hovers: false))
        .dsDimsWhenDisabled()
        .accessibilityElement(children: .contain)
    }

    private func tap() { if !isLoading { action() } }

    @ViewBuilder private func halves(gap: CGFloat, _ main: some View, _ menu: some View) -> some View {
        if rowSides == nil {
            HStack(spacing: gap) {
                main
                menu
            }
        } else {
            DSElasticHalves(gap: gap) {
                main
                menu
            }
        }
    }

    /// Fill, line and press are those of a Button, so that one beside it differs in the menu's part alone.
    private func ground(_ style: DSComponentStyle) -> DSButtonGround { DSButtonGround(theme: theme, style: style, contentColor: contentColor) }
    private var buttonEmphasis: DSButton.Emphasis { DSButton.Emphasis(rawValue: emphasis.rawValue) ?? .primary }

    private func box(_ style: DSComponentStyle) -> DSBox {
        DSBox(ground(style).fill(buttonEmphasis), radius: style.radius("radius"), elevation: style.elevation("elevation"))
    }

    /// How the whole is pressed, and what the half under the finger shows.
    private func press(_ style: DSComponentStyle, _ box: DSBox) -> (whole: DSPressLook, half: DSHalfPress) {
        let changesGround = emphasis == .secondary && style.option("secondaryFill") == "surface"
        var whole = DSButtonPress(theme, isAccent: emphasis == .accent, isFilled: ground(style).isFilled(buttonEmphasis), changesGround: changesGround).look(isEnabled: isEnabled, isPlain: false)
        let box = theme.settled(box), rest = theme.inside(box), sinks = theme.sinks(theme.isWash(box.fill.background) ? .none : box.elevation)
        let half = DSHalfPress(
            tint: rest.isOnGlass ? theme.colors.text : box.fill.content, strength: whole.hasTint && !sinks ? rest.pressStrength : 0, hovered: rest.hoverStrength, ground: whole.ground
        )
        (whole.hasTint, whole.ground, whole.isOfParts) = (false, nil, true)
        return (whole, half)
    }

    /// The border's colour, also where the button has no line of its own. A solid fill whose border is the fill itself takes a tint of
    /// its content.
    private func separator(_ fill: DSFillStyle) -> Color {
        if let border = fill.border, border != fill.background { return border }
        if fill.border == nil, emphasis == .secondary, fill.background != theme.fill(.solid).background { return theme.colors.border }
        return fill.content.opacity(Self.lineOnFill)
    }
}

/// A half of a Split Button.
public enum DSSplitButtonHalf: Sendable { case main, menu }

public extension EnvironmentValues {
    /// Shows only this half in the state that `dsPreviewState` asks for.
    @Entry var dsPreviewHalf: DSSplitButtonHalf?
    /// Which half this is, for a `DSFocusHook` that tells them apart. Nil outside a Split Button.
    @Entry var dsSplitHalf: DSSplitButtonHalf?
    /// Hears how wide the menu's half is, which an Action Row may narrow.
    @Entry var dsSplitMenuWidth: Binding<CGFloat>?
}

private struct DSTellsMenuWidth: ViewModifier {
    let width: Binding<CGFloat>?

    func body(content: Content) -> some View { content.onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width?.wrappedValue = $0 } }
}

/// In an Action Row the menu's half may be narrower than a touch. It then reaches to the middle of the gap beside it, and never over the other half.
private struct DSMenuHalfTouch: Shape {
    let touch: CGFloat, gap: CGFloat

    func path(in rect: CGRect) -> Path {
        let end = max(0, min(gap / 2, touch - rect.width)), tall = max(0, min(gap / 2, (touch - rect.height) / 2))
        return Path(CGRect(x: rect.minX, y: rect.minY - tall, width: rect.width + end, height: rect.height + tall * 2))
    }
}

/// Leaves the state out on the other half.
struct DSPreviewsHalf: ViewModifier {
    let part: DSSplitButtonHalf?
    @Environment(\.dsPreviewHalf) private var shown

    func body(content: Content) -> some View { content.environment(\.dsSplitHalf, part).transformEnvironment(\.dsPreviewState) { if let part, let shown, part != shown { $0 = nil } } }
}

/// What a half of one shape shows while a finger is on it, as strong as on a Button.
private struct DSHalfPress {
    let tint: Color
    let strength: Double
    let hovered: Double
    /// `press: fade` of a Button that is a `surface`: the fill changes to this.
    let ground: Color?
}

/// One part of the split button. The part under the finger is tinted, and the whole shrinks.
private struct DSHalfStyle: ButtonStyle {
    @Binding var isPressed: Bool
    let press: DSHalfPress
    let radius: CGFloat
    let squareEdges: Edge.Set
    var reachesOverGap = false

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) { pressedNow in
            DSHalfBody(label: configuration.label, isPressed: pressedNow, press: press, radius: radius, squareEdges: squareEdges, reachesOverGap: reachesOverGap)
                .onChange(of: pressedNow) { isPressed = pressedNow }
        }
    }
}

private struct DSHalfBody<Label: View>: View {
    let label: Label
    let isPressed: Bool
    let press: DSHalfPress
    let radius: CGFloat
    let squareEdges: Edge.Set
    let reachesOverGap: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.isFocused) private var isFocused
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @State private var isUnderPointer = false
    @DSPointer private var pointer

    var body: some View {
        let shape = DSBoxShape(radius: radius, squareEdges: squareEdges).like(theme), isHovered = isUnderPointer && pointer.canRest && !isPressed
        label
            .background {
                ZStack {
                    if let ground = press.ground { shape.fill(ground).opacity(isPressed ? 1 : 0) }
                    shape.fill(press.tint)
                        .modifier(DSTintStrength(strength: isPressed ? press.strength : isHovered ? press.hovered : 0, limit: press.strength))
                        .animation(DSPressMotion.move(theme.motion, reducesMotion: reducesMotion), value: isHovered)
                }
                .dsAnimatesTint(isPressed)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
            }
            .dsAnswersPointer(true, in: shape, highlights: !theme.isOnGlass, isUnder: $isUnderPointer)
            .dsFocusRing(radius: radius, squareEdges: squareEdges, isFocused: isFocused)
            .modifier(DSHalfTouch(reachesOverGap: reachesOverGap))
            .focusEffectDisabled()
    }
}

private struct DSHalfTouch: ViewModifier {
    let reachesOverGap: Bool
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        if reachesOverGap { content.contentShape(DSMenuHalfTouch(touch: theme.size.touch, gap: theme.component("actionRow").space("gap"))) } else { content.dsTouchTarget() }
    }
}
