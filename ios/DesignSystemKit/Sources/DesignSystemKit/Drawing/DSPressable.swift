import SwiftUI

/// The button style behind every pressable component. It draws the box and adds the style's press
/// behaviour, the disabled opacity, the focus ring and the smallest touch target.
public struct DSPressableStyle: ButtonStyle {
    let box: DSBox

    public func makeBody(configuration: Configuration) -> some View {
        DSPressableBody(box: box, label: configuration.label, isPressed: configuration.isPressed)
    }
}

public extension ButtonStyle where Self == DSPressableStyle {
    static func dsPressable(_ box: DSBox) -> DSPressableStyle { DSPressableStyle(box: box) }
}

private struct DSPressableBody<Label: View>: View {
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
            .dsFocusRing(radius: box.radius, squareEdges: box.squareEdges, isFocused: isFocused)
            .dsDimsWhenDisabled()
            .contentShape(DSTouchTarget(minimum: theme.size.touch))
            .focusEffectDisabled()
            .animation(theme.motion.animation(.quick), value: pressed)
    }
}

/// The view's bounds, grown to the smallest touch size without changing the layout.
public struct DSTouchTarget: Shape {
    let minimum: CGFloat

    public init(minimum: CGFloat) { self.minimum = minimum }

    public func path(in rect: CGRect) -> Path {
        Path(rect.insetBy(dx: min(0, (rect.width - minimum) / 2), dy: min(0, (rect.height - minimum) / 2)))
    }
}

/// A state the playground shows without anyone touching the control.
public enum DSPreviewState: Sendable { case pressed, focused }

extension EnvironmentValues {
    @Entry var dsPreviewState: DSPreviewState?
    /// Set once a container has dimmed its content, or when it must not be dimmed.
    @Entry var dsSkipsDimming = false
}

public extension View {
    /// Shows components inside as pressed or focused. For the playground and captures only.
    func dsPreviewState(_ state: DSPreviewState?) -> some View { environment(\.dsPreviewState, state) }

    /// The keyboard focus ring around a shape of `radius`. Buttons get it from `dsPressable`; a text
    /// field passes its own `@FocusState`.
    func dsFocusRing(radius: CGFloat, squareEdges: Edge.Set = [], isFocused: Bool) -> some View {
        modifier(DSFocusRingModifier(radius: radius, squareEdges: squareEdges, isFocused: isFocused))
    }

    /// The style's disabled opacity while `isEnabled` is false. Nested components dim only once.
    func dsDimsWhenDisabled() -> some View { modifier(DSDisabledModifier()) }

    /// Takes no input while `isBusy`, without looking disabled.
    func dsBusy(_ isBusy: Bool) -> some View { modifier(DSBusyModifier(isBusy: isBusy)) }
}

private struct DSFocusRingModifier: ViewModifier {
    let radius: CGFloat
    let squareEdges: Edge.Set
    let isFocused: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState

    func body(content: Content) -> some View {
        content.overlay {
            if isFocused || previewState == .focused {
                let outset = theme.state.focusOffset + theme.state.focusWidth
                DSBoxShape(radius: radius == 0 ? 0 : radius + outset, squareEdges: squareEdges)
                    .strokeBorder(theme.component("focusRing").color("color"), lineWidth: theme.state.focusWidth)
                    .padding(-outset)
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
            }
        }
    }
}

private struct DSDisabledModifier: ViewModifier {
    @Environment(\.dsTheme) private var theme
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.dsSkipsDimming) private var skips

    func body(content: Content) -> some View {
        content
            .environment(\.dsSkipsDimming, skips || !isEnabled)
            .compositingGroup()
            .opacity(isEnabled || skips ? 1 : theme.state.disabledOpacity)
    }
}

private struct DSBusyModifier: ViewModifier {
    let isBusy: Bool
    @Environment(\.dsSkipsDimming) private var skips

    func body(content: Content) -> some View {
        content.disabled(isBusy).environment(\.dsSkipsDimming, skips || isBusy)
    }
}
