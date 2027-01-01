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
    @Binding private var isMenuOpen: Bool
    private let action: () -> Void
    @State private var held = DSHeld()
    @State private var isMainPressed = false
    @State private var isMenuPressed = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @DSTextScale private var lineHeight
    @DSIconScale private var iconScale

    /// Opacity of a separator drawn in the content colour.
    private static let lineOnFill = 0.35

    /// `opensWhenHeld` lets a long press on the main half open the menu too, as a click with the secondary button does.
    public init(
        _ label: String,
        emphasis: Emphasis = .primary,
        size: Size = .regular,
        maxLines: Int? = nil,
        opensWhenHeld: Bool = false,
        menuGlyph: DSGlyph = .chevronDown,
        menuAccessibilityLabel: String,
        look: DSButtonLook? = nil,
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

    private var longPress: DSLongPress? { opensWhenHeld ? DSLongPress(menuLabel) { isMenuOpen = true } : nil }

    /// `halves: apart`: two buttons, each pressed by itself, whose corners are small where they meet.
    private func apart(_ style: DSComponentStyle) -> some View {
        let outer = style.radius("radius"), inner = style.between("innerRadius") ?? theme.shape.xs, hasArcs = hasArcs(style, outer: outer)
        var main = DSButton(label, emphasis: DSButton.Emphasis(rawValue: emphasis.rawValue) ?? .primary, size: size == .medium ? .medium : .regular, maxLines: maxLines, look: look, longPress: longPress, action: action)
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
        let gap = style.between("halfGap") ?? theme.space.xxs
        return HStack(spacing: gap) {
            main
            menu
        }
        // The halves meet in the middle of the gap.
        .environment(\.dsTouchReachStart, nil)
        .transformEnvironment(\.dsTouchReach) { $0.width = min($0.width, gap / 2) }
        .fixedSize()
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
        let isPressed = isMainPressed || isMenuPressed || previewState == .pressed
        return HStack(spacing: 0) {
            Button { held.tap(action) } label: {
                DSWords(label, style.text("text"))
                    .lineLimit(maxLines)
                    .multilineTextAlignment(style.labelAlignment)
                    .padding(.horizontal, style.space("padX"))
                    .padding(.vertical, theme.space.xs)
                    .dsLeastFrame(width: theme.size.touch)
                    .frame(minHeight: height, maxHeight: .infinity)
            }
            .buttonStyle(DSHalfStyle(isPressed: $isMainPressed, radius: box.radius, squareEdges: .trailing))
            .modifier(DSHolds(longPress: longPress, time: style.between("hold"), held: held))
            Button { isMenuOpen.toggle() } label: {
                DSIcon(menuGlyph)
                    .rotationEffect(.degrees(isMenuOpen ? 180 : 0))
                    .animation(theme.motion.animation(.quick), value: isMenuOpen)
                    .frame(minWidth: theme.size.touch, maxHeight: .infinity)
                    .overlay(alignment: .leading) {
                        Rectangle().fill(separator(box.fill)).frame(width: style.stroke("separator"))
                    }
            }
            .buttonStyle(DSHalfStyle(isPressed: $isMenuPressed, radius: box.radius, squareEdges: .leading))
            .accessibilityLabel(menuLabel)
        }
        .fixedSize(horizontal: false, vertical: true)
        .modifier(DSBoxModifier(box: box, isPressed: isPressed, hovers: false))
        .dsDimsWhenDisabled()
        .accessibilityElement(children: .contain)
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        let stroke = style.stroke("stroke")
        let fill = switch emphasis {
        case .primary: theme.fill(style.fill("primaryFill"), tone: style.tone("primaryColor"), stroke: stroke)
        case .accent: theme.fill(.solid, tone: .accent, stroke: stroke)
        case .secondary:
            style.lined(
                style.fill("secondaryFill") == .soft || style.option("secondaryColor") == "text" || theme.isOnGlass
                    ? theme.fill(style.fill("secondaryFill"), stroke: stroke)
                    : theme.fill(style.fill("secondaryFill"), stroke: stroke).withContent(style.color("secondaryColor")),
                as: style.fill("secondaryFill"), "outlineColor"
            )
        }
        return DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))
    }

    /// The border's colour, also where the button has no line of its own. A solid fill whose border is the fill itself takes a tint of
    /// its content.
    private func separator(_ fill: DSFillStyle) -> Color {
        if let border = fill.border, border != fill.background { return border }
        if fill.border == nil, emphasis == .secondary, fill.background != theme.fill(.solid).background { return theme.colors.border }
        return fill.content.opacity(Self.lineOnFill)
    }
}

/// A half of a Split Button with `halves: apart`.
public enum DSSplitButtonHalf: Sendable { case main, menu }

public extension EnvironmentValues {
    /// Shows only this half in the state that `dsPreviewState` asks for.
    @Entry var dsPreviewHalf: DSSplitButtonHalf?
    /// Which half this is, for a `DSFocusHook` that tells them apart. Nil outside a Split Button.
    @Entry var dsSplitHalf: DSSplitButtonHalf?
}

/// Leaves the state out on the other half.
struct DSPreviewsHalf: ViewModifier {
    let part: DSSplitButtonHalf?
    @Environment(\.dsPreviewHalf) private var shown

    func body(content: Content) -> some View { content.environment(\.dsSplitHalf, part).transformEnvironment(\.dsPreviewState) { if let part, let shown, part != shown { $0 = nil } } }
}

/// One part of the split button. The whole shape shows the press; the part under the finger is tinted once more.
private struct DSHalfStyle: ButtonStyle {
    @Binding var isPressed: Bool
    let radius: CGFloat
    let squareEdges: Edge.Set

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed, showsPreview: false) { pressedNow in
            DSHalfBody(label: configuration.label, isPressed: pressedNow, radius: radius, squareEdges: squareEdges)
                .onChange(of: pressedNow) { isPressed = pressedNow }
        }
    }
}

private struct DSHalfBody<Label: View>: View {
    let label: Label
    let isPressed: Bool
    let radius: CGFloat
    let squareEdges: Edge.Set
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor
    @Environment(\.isFocused) private var isFocused
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @State private var isUnderPointer = false
    @DSPointer private var pointer

    var body: some View {
        let shape = DSBoxShape(radius: radius, squareEdges: squareEdges), isHovered = isUnderPointer && pointer.canRest && !isPressed
        label
            .background {
                let press = theme.wash?.adding(.most) ?? theme.state.pressedOverlay
                shape
                    .fill(contentColor ?? theme.colors.text)
                    .modifier(DSTintStrength(strength: isPressed ? press : isHovered ? theme.hoverStrength : 0, limit: press))
                    .animation(DSPressMotion.move(theme.motion, reducesMotion: reducesMotion), value: isHovered)
                    .dsAnimatesTint(isPressed)
            }
            .dsAnswersPointer(true, in: shape, highlights: !theme.isOnGlass, isUnder: $isUnderPointer)
            .dsFocusRing(radius: radius, squareEdges: squareEdges, isFocused: isFocused)
            .dsTouchTarget()
            .focusEffectDisabled()
    }
}
