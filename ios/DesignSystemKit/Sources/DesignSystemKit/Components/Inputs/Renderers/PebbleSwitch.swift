import SwiftUI

/// `pebble.switch`: a soft pill whose round thumb stretches while held and carries a check when on.
struct PebbleSwitch: View {
    let configuration: DSSwitchConfiguration
    @Environment(\.dsTheme) private var theme

    private static let size = CGSize(width: 56, height: 34)
    private static let thumb: CGFloat = 26
    private static let stretchedThumb: CGFloat = 32
    private static let inset: CGFloat = 4

    var body: some View {
        let on = configuration.onFill.background ?? theme.colors.accent
        Capsule()
            .fill(theme.colors.surface)
            .frame(width: configuration.isPressed ? Self.stretchedThumb : Self.thumb, height: Self.thumb)
            .dsShadow(theme.elevation.low, Capsule())
            .overlay {
                DSGlyphView(glyph: .check, size: theme.size.iconSm)
                    .foregroundStyle(theme.colors.accentText)
                    .opacity(configuration.isOn ? 1 : 0)
            }
            .padding(Self.inset)
            .frame(width: Self.size.width, height: Self.size.height, alignment: configuration.isOn ? .trailing : .leading)
            .background { Capsule().fill(configuration.isOn ? on : theme.colors.borderStrong) }
            .dsFocusRing(radius: theme.shape.full, isFocused: configuration.isFocused)
    }
}
