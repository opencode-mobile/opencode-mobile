import SwiftUI

/// `ledger.switch`: a bead on a rule. On moves the bead to the end and inks both.
struct LedgerSwitch: View {
    let configuration: DSSwitchConfiguration
    @Environment(\.dsTheme) private var theme

    private static let length: CGFloat = 44
    private static let bead: CGFloat = 16

    var body: some View {
        let on = configuration.onFill.background ?? theme.colors.primary
        let line = configuration.isOn ? on : theme.colors.borderStrong
        ZStack(alignment: configuration.isOn ? .trailing : .leading) {
            Rectangle().fill(line).frame(height: configuration.isOn ? theme.stroke.thick : theme.stroke.thin)
            Circle()
                .fill(configuration.isOn ? on : theme.colors.bg)
                .strokeBorder(line, lineWidth: theme.stroke.thin)
                .frame(width: Self.bead, height: Self.bead)
                .background {
                    // The press shows as a halo; the rule has no fill to darken.
                    Circle().fill(theme.colors.text)
                        .opacity(configuration.isPressed ? theme.state.pressedOverlay : 0)
                        .padding(-Self.bead / 2)
                }
        }
        .frame(width: Self.length, height: Self.bead)
        .dsFocusRing(radius: configuration.radius, isFocused: configuration.isFocused)
    }
}
