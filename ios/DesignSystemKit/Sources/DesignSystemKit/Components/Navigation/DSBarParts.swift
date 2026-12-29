import SwiftUI

/// One icon action of a Top Bar, Toolbar or Floating Dock.
public struct DSBarAction {
    let glyph: DSGlyph
    let label: String
    let emphasis: DSIconButton.Emphasis
    let isEnabled: Bool
    let hasBadge: Bool
    let look: DSIconButtonLook?
    let badge: DSBadge?
    let badgePlace: DSBadgePlace
    let action: () -> Void
    private(set) var decorate: (AnyView) -> AnyView = { $0 }

    /// `label` is what VoiceOver reads. `hasBadge` puts a dot on the icon; say what is new in `label`.
    /// `badge` is a count, a dot or a glyph as on an Icon Button.
    /// With a `look` that the style defines, a Top Bar draws the action as its emphasis and that look say, and not as its own settings do.
    public init(
        _ glyph: DSGlyph,
        label: String,
        emphasis: DSIconButton.Emphasis = .tertiary,
        isEnabled: Bool = true,
        hasBadge: Bool = false,
        look: DSIconButtonLook? = nil,
        badge: DSBadge? = nil,
        badgePlace: DSBadgePlace = .top,
        action: @escaping () -> Void
    ) {
        self.glyph = glyph
        self.label = label
        self.emphasis = emphasis
        self.isEnabled = isEnabled
        self.hasBadge = hasBadge
        self.look = look
        self.badge = badge
        self.badgePlace = badgePlace
        self.action = action
    }

    /// The same action as a `secondary` button.
    var quiet: DSBarAction {
        var copy = DSBarAction(glyph, label: label, emphasis: .secondary, isEnabled: isEnabled, hasBadge: hasBadge, look: look, badge: badge, badgePlace: badgePlace, action: action)
        copy.decorate = decorate
        return copy
    }

    /// Adds something to the button that needs its place on screen, such as `dsMenu` or `dsTooltip`.
    public func anchoring(@ViewBuilder _ decorate: @escaping (AnyView) -> some View) -> DSBarAction {
        var copy = self
        copy.decorate = { AnyView(decorate($0)) }
        return copy
    }
}

/// The size of the glyphs of a bar.
enum DSBarGlyph {
    case small, medium, large
    /// A third larger, for a chevron or a back arrow, whose drawing fills little of its box.
    case extraLarge

    func length(_ theme: DSTheme) -> CGFloat {
        switch self {
        case .small: theme.size.iconSm
        case .medium: theme.size.iconMd
        case .large: theme.size.iconLg
        case .extraLarge: theme.size.iconLg * 4 / 3
        }
    }
}

/// How a bar draws its icon buttons.
struct DSBarButtonLook {
    /// The diameter of the circle behind the glyph. Nil for a plain compact button.
    var circle: CGFloat?
    /// The line round that circle.
    var stroke: CGFloat = 0
    var glyph = DSBarGlyph.small
    /// The button is a cell of a capsule, which has the fill. Its circle shows only its state.
    var isInCapsule = false
    /// The circle is glass.
    var isGlass = false
    /// The bar lies on a picture, so every button has a disc of its own there.
    var isOnPicture = false
}

/// A bar action as a compact Icon Button.
struct DSBarActionButton: View {
    let action: DSBarAction
    let look: DSBarButtonLook
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var iconScale

    init(_ action: DSBarAction, look: DSBarButtonLook = DSBarButtonLook()) {
        self.action = action
        self.look = look
    }

    var body: some View {
        action.decorate(AnyView(button))
            .disabled(!action.isEnabled)
    }

    private var button: DSIconButton {
        var button = DSIconButton(action.glyph, accessibilityLabel: action.label, emphasis: action.emphasis, size: .compact, look: action.look, badge: action.badge, badgePlace: action.badgePlace, action: action.action)
        button.barLook = look
        if action.hasBadge { button.badgeOffset = badgeOffset }
        return button
    }
}

extension DSBarActionButton {
    /// From the middle of the button to the top trailing corner of its glyph. An offset counts towards the end in both directions.
    private var badgeOffset: CGSize {
        let corner = look.glyph.length(theme) * iconScale / 2
        let dot = theme.space.sm + theme.component("badge").stroke("stroke") * 2
        let x = corner - theme.space.xs + dot / 2
        return CGSize(width: x, height: dot / 4 - corner - theme.space.xxs)
    }
}

/// What the selected item of a Tab Bar or Tabs draws with, from their `selectedColor` setting.
struct DSSelectionColors {
    enum Word: String, CaseIterable { case text, accent, primary }

    /// The selected label.
    let line: Color
    /// The line of a `bar` or `underline` indicator.
    let bar: Color
    let pill: DSFillStyle
    let block: DSFillStyle

    /// `ground` is the fill of a bar, which its items stand on. Without one they may stand on anything. `mark` is what has the colour there.
    init(_ word: Word, theme: DSTheme, on ground: DSColorValue? = nil, _ mark: DSMark = .word) {
        let grounds = ground.map { [$0] } ?? theme.everyGround
        switch word {
        case .text:
            line = theme.colors.text
            bar = line
            pill = theme.selected(theme.fill(.tonal))
            block = theme.fill(.inverse)
        case .accent:
            line = theme.colors.accentText
            bar = theme.marks.accentText
            pill = theme.fill(.tonal, tone: .accent)
            block = theme.fill(.solid, tone: .accent)
        case .primary:
            line = theme.content(theme.ink(.primary, mark, on: grounds), .word)
            bar = theme.marks[theme.ink(.primary, .glyph, on: grounds)]
            var soft = theme.selected(theme.fill(.tonal))
            soft.content = theme.content(theme.ink(.primary, mark, on: theme.withNeutralFill(grounds)), .word)
            pill = soft
            block = theme.fill(.solid, tone: .primary)
        }
    }
}

extension DSFillStyle {
    /// Content on nothing.
    static func plain(_ content: Color) -> DSFillStyle {
        DSFillStyle(background: nil, content: content, border: nil, borderWidth: 0)
    }
}

/// `dsPressable` for items that touch the edge of their container: the focus ring lies inside the
/// shape, where the container cannot cut it off.
struct DSInsetPressableStyle: ButtonStyle {
    let box: DSBox
    var mark: DSCornerMark?

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) { DSInsetPressableBody(box: box, label: configuration.label, isPressed: $0, mark: mark) }
    }
}

private struct DSInsetPressableBody<Label: View>: View {
    let box: DSBox
    let label: Label
    let isPressed: Bool
    let mark: DSCornerMark?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        label
            .modifier(DSBoxModifier(box: box, isPressed: isPressed, mark: mark))
            .overlay {
                if isFocused || previewState == .focused {
                    DSBoxShape(radius: box.radius, squareEdges: box.squareEdges)
                        .strokeBorder(theme.colors.focus, lineWidth: theme.state.focusWidth)
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                }
            }
            .dsDimsWhenDisabled()
            .dsTouchTarget()
            .focusEffectDisabled()
            .animation(theme.motion.animation(.quick), value: isPressed)
    }
}

extension View {
    /// A container cannot be pressed itself: a state the playground sets on it shows on its second item.
    func dsPreviewState(_ state: DSPreviewState?, onItem index: Int) -> some View {
        environment(\.dsPreviewState, index == 1 ? state : nil)
    }
}

extension View {
    /// Moves a bar clear of the buttons iPadOS puts in the top corner of a window that does not fill the screen.
    @ViewBuilder func dsClearOfWindowControls(_ edges: Edge.Set) -> some View {
        if #available(iOS 26, macOS 26, *) { containerCornerOffset(edges, sizeToFit: true) } else { self }
    }
}
