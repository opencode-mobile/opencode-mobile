import SwiftUI

/// For an app with a keyboard focus system of its own, with groups and keys the system has no word for: it makes each control inside
/// a component take the keyboard, and draws the ring. The library draws none on a control it hands over, and its own on every other one, whatever
/// is set above it. An aid for an app that moves to the library, like `DSGlyphHook`.
public struct DSFocusHook: Equatable, Sendable {
    let id: String
    let wrap: @MainActor @Sendable (_ control: AnyView, _ radius: CGFloat, _ activate: @escaping () -> Void) -> AnyView

    /// Two hooks with the same `id` are the same. `activate` does what a tap on the control does.
    public init(id: String, wrap: @escaping @MainActor @Sendable (_ control: AnyView, _ radius: CGFloat, _ activate: @escaping () -> Void) -> AnyView) {
        self.id = id
        self.wrap = wrap
    }

    public static func == (lhs: DSFocusHook, rhs: DSFocusHook) -> Bool { lhs.id == rhs.id }
}

public extension EnvironmentValues {
    /// Read by Segmented Control, Chips, Slider, whose `activate` does nothing, and by a Tree Row whose caller opens and closes it.
    @Entry var dsFocusHook: DSFocusHook?
    /// For the host: how far inside a control its ring goes, for a row whose own edges are those of the page. Nil is round it.
    @Entry var dsFocusInset: CGSize?
}

extension EnvironmentValues {
    /// Set inside a control that was handed to the hook, which draws the ring there.
    @Entry var dsRingIsTheHosts = false
}

extension View {
    /// `activate` is what the control does when it is chosen with a key.
    func dsHooksFocus(radius: CGFloat, inset: CGSize? = nil, activate: @escaping () -> Void) -> some View { modifier(DSHooksFocus(radius: radius, inset: inset, activate: activate)) }
}

private struct DSHooksFocus: ViewModifier {
    let radius: CGFloat
    let inset: CGSize?
    let activate: () -> Void
    @Environment(\.dsFocusHook) private var hook

    func body(content: Content) -> some View {
        if let hook { hook.wrap(AnyView(content.environment(\.dsRingIsTheHosts, true)), radius, activate).environment(\.dsFocusInset, inset) } else { content }
    }
}
