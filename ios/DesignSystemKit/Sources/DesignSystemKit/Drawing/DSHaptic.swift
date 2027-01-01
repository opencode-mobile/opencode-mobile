import SwiftUI

/// What a person feels, by the table of "Press, hover and haptics" in the spec. A Button, a row, a tab and a choice in a menu give none.
enum DSHaptic: CaseIterable {
    /// A value that the person changed: turned on or off, chosen, or a step further.
    case changed
    /// A long press that opens something.
    case held
    /// A row that comes off its list.
    case lifted
    /// A pull or a swipe is where letting go acts.
    case armed
    /// The component itself knows that it is wrong.
    case rejected

    func feedback(_ state: DSStateStyle) -> SensoryFeedback {
        switch self {
        case .changed: .selection
        case .held: state.holdHaptic == .soft ? .impact(flexibility: .soft, intensity: 0.9) : .impact(weight: .medium)
        case .lifted: .impact
        case .armed: .impact(weight: .light)
        case .rejected: .error
        }
    }
}

extension EnvironmentValues {
    /// Hears of every haptic that is asked for. For tests.
    @Entry var dsHapticHeard: (@MainActor (DSHaptic) -> Void)?
}

extension View {
    /// Asks the system for `haptic` when `trigger` changes. What the app changes gives none, so a control counts what its person did.
    func dsHaptic<Trigger: Equatable>(_ haptic: DSHaptic, _ trigger: Trigger, when: @escaping (Trigger, Trigger) -> Bool = { _, _ in true }) -> some View {
        modifier(DSHapticGiver(haptic: haptic, trigger: trigger, component: nil, when: when))
    }

    /// The tick of a value that a person changed in `component`, where the style lets that one tick.
    func dsTicks(_ component: String, _ changes: some Equatable) -> some View {
        modifier(DSHapticGiver(haptic: .changed, trigger: changes, component: component) { _, _ in true })
    }
}

private struct DSHapticGiver<Trigger: Equatable>: ViewModifier {
    let haptic: DSHaptic
    let trigger: Trigger
    /// Nil for a haptic that is no change of a value, which no style takes away.
    let component: String?
    let when: (Trigger, Trigger) -> Bool
    @Environment(\.dsHapticHeard) private var heard
    @Environment(\.dsTheme) private var theme

    private var ticks: Bool { component.map { theme.state.haptics?.contains($0) ?? true } ?? true }

    func body(content: Content) -> some View {
        content
            .sensoryFeedback(haptic.feedback(theme.state), trigger: trigger) { ticks && when($0, $1) }
            .onChange(of: trigger) { if ticks, when($0, $1) { heard?(haptic) } }
    }
}
