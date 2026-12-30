import SwiftUI

/// A main action with a second part that opens more choices. The menu belongs to the caller: show it
/// while `isMenuOpen`, which also turns the glyph.
public struct DSSplitButton: View {
    public enum Emphasis: String, CaseIterable, Sendable { case primary, secondary }

    private let label: String
    private let emphasis: Emphasis
    private let menuGlyph: DSGlyph
    private let menuLabel: String
    private let look: DSButtonLook?
    @Binding private var isMenuOpen: Bool
    private let action: () -> Void
    @State private var isMainPressed = false
    @State private var isMenuPressed = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @DSTextScale private var lineHeight
    @DSIconScale private var iconScale

    /// Opacity of a separator drawn in the content colour.
    private static let lineOnFill = 0.35

    public init(
        _ label: String,
        emphasis: Emphasis = .primary,
        menuGlyph: DSGlyph = .chevronDown,
        menuAccessibilityLabel: String,
        look: DSButtonLook? = nil,
        isMenuOpen: Binding<Bool>,
        action: @escaping () -> Void
    ) {
        self.label = label
        self.emphasis = emphasis
        self.menuGlyph = menuGlyph
        menuLabel = menuAccessibilityLabel
        self.look = look
        _isMenuOpen = isMenuOpen
        self.action = action
    }

    public var body: some View {
        let style = theme.component("splitButton", look: look)
        let box = box(style).round(oneLine: max(style.size("height"), theme.size.iconMd * iconScale, lineHeight(style.text("text")) + 2 * theme.space.xs))
        let isPressed = isMainPressed || isMenuPressed || previewState == .pressed
        HStack(spacing: 0) {
            Button(action: action) {
                DSWords(label, style.text("text"))
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, style.space("padX"))
                    .padding(.vertical, theme.space.xs)
                    .dsLeastFrame(width: theme.size.touch)
                    .frame(minHeight: style.size("height"), maxHeight: .infinity)
            }
            .buttonStyle(DSHalfStyle(isPressed: $isMainPressed, radius: box.radius, squareEdges: .trailing))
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
