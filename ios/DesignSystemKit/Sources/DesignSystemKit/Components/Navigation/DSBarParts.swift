import SwiftUI

/// One icon action of a Top Bar, Toolbar or Floating Dock.
public struct DSBarAction {
    let glyph: DSGlyph
    let label: String
    let emphasis: DSIconButton.Emphasis
    let isEnabled: Bool
    let action: () -> Void

    /// `label` is what VoiceOver reads.
    public init(
        _ glyph: DSGlyph,
        label: String,
        emphasis: DSIconButton.Emphasis = .tertiary,
        isEnabled: Bool = true,
        action: @escaping () -> Void
    ) {
        self.glyph = glyph
        self.label = label
        self.emphasis = emphasis
        self.isEnabled = isEnabled
        self.action = action
    }
}

/// A bar action as a compact Icon Button.
struct DSBarActionButton: View {
    let action: DSBarAction

    init(_ action: DSBarAction) { self.action = action }

    var body: some View {
        DSIconButton(action.glyph, accessibilityLabel: action.label, emphasis: action.emphasis, size: .compact, action: action.action)
            .disabled(!action.isEnabled)
    }
}

/// What the selected item of a Tab Bar or Tabs draws with, from their `selectedColor` setting.
struct DSSelectionColors {
    enum Word: String, CaseIterable { case text, accent, primary }

    /// The selected label, and the line of a `bar` or `underline` indicator.
    let line: Color
    let pill: DSFillStyle
    let block: DSFillStyle

    init(_ word: Word, theme: DSTheme) {
        switch word {
        case .text:
            line = theme.colors.text
            pill = theme.fill(.tonal)
            block = theme.fill(.inverse)
        case .accent:
            line = theme.colors.accentText
            pill = theme.fill(.tonal, tone: .accent)
            block = theme.fill(.solid, tone: .accent)
        case .primary:
            line = theme.colors.primary
            var soft = theme.fill(.tonal)
            soft.content = theme.colors.primary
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

    func makeBody(configuration: Configuration) -> some View {
        DSInsetPressableBody(box: box, label: configuration.label, isPressed: configuration.isPressed)
    }
}

private struct DSInsetPressableBody<Label: View>: View {
    let box: DSBox
    let label: Label
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        let pressed = isPressed || previewState == .pressed
        label
            .modifier(DSBoxModifier(box: box, isPressed: pressed))
            .overlay {
                if isFocused || previewState == .focused {
                    dsShape(box.radius)
                        .strokeBorder(theme.colors.focus, lineWidth: theme.state.focusWidth)
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                }
            }
            .dsDimsWhenDisabled()
            .contentShape(DSTouchTarget(minimum: theme.size.touch))
            .focusEffectDisabled()
            .animation(theme.motion.animation(.quick), value: pressed)
    }
}

extension View {
    /// A container cannot be pressed itself: a state the playground sets on it shows on its second item.
    func dsPreviewState(_ state: DSPreviewState?, onItem index: Int) -> some View {
        environment(\.dsPreviewState, index == 1 ? state : nil)
    }
}
