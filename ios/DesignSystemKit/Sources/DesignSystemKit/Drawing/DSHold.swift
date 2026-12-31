import SwiftUI

/// A second thing a control does when it is held, or clicked with the secondary button. The control is then not pressed.
public struct DSLongPress {
    let label: String?
    let action: () -> Void

    /// `label` is what VoiceOver offers it as. Without one it is not offered.
    public init(_ label: String? = nil, action: @escaping () -> Void) {
        self.label = label
        self.action = action
    }
}

public extension EnvironmentValues {
    /// For an app with haptics of its own: it gives the one of a long press in place of the library.
    @Entry var dsHeldHaptic: (@MainActor @Sendable () -> Void)?
}

/// Whether the finger that is down has been held. The button asks when the finger goes up.
@MainActor final class DSHeld {
    var isHeld = false

    /// Does `action`, unless this is the end of a long press.
    func tap(_ action: () -> Void) {
        if isHeld { isHeld = false } else { action() }
    }
}

extension EnvironmentValues {
    @Entry var dsHeld: DSHeld?
}

struct DSHolds: ViewModifier {
    let longPress: DSLongPress?
    /// In milliseconds.
    let time: CGFloat?
    let held: DSHeld
    /// How far the finger may slip.
    var slip: CGFloat = 10
    var onHeld: () -> Void = {}
    @State private var count = 0
    @State private var hasFocus = false
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.dsHeldHaptic) private var ownHaptic

    func body(content: Content) -> some View {
        if let longPress {
            content
                .environment(\.dsHeld, held)
                .simultaneousGesture(LongPressGesture(minimumDuration: (time ?? 500) / 1000, maximumDistance: slip).onEnded { _ in
                    guard isEnabled else { return }
                    held.isHeld = true
                    if let ownHaptic { ownHaptic() } else { count += 1 }
                    onHeld()
                    longPress.action()
                })
                .modifier(DSSecondaryClicks(action: longPress.action))
                .dsHaptic(.held, count)
                .dsKeyboardFocus { hasFocus = $0 }
                .dsKeys([DSKey(.dsF10, modifiers: .shift, action: longPress.action), DSKey(.dsMenu, action: longPress.action)], isOn: hasFocus && isEnabled)
                .accessibilityActions { if let label = longPress.label { Button(label, action: longPress.action) } }
        } else {
            content
        }
    }
}
