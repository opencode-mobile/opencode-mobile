import SwiftUI

/// For an app with a keyboard focus system of its own, with groups and keys the system has no word for: it makes each control inside
/// a component take the keyboard, and draws the ring. The library then draws none there.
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
    /// Read by Segmented Control and Chips.
    @Entry var dsFocusHook: DSFocusHook?
}

extension View {
    /// `activate` is what the control does when it is chosen with a key.
    func dsHooksFocus(radius: CGFloat, activate: @escaping () -> Void) -> some View { modifier(DSHooksFocus(radius: radius, activate: activate)) }
}

private struct DSHooksFocus: ViewModifier {
    let radius: CGFloat
    let activate: () -> Void
    @Environment(\.dsFocusHook) private var hook

    func body(content: Content) -> some View {
        if let hook { hook.wrap(AnyView(content), radius, activate) } else { content }
    }
}
