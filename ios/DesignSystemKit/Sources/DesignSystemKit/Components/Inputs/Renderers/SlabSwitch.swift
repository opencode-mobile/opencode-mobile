import SwiftUI

/// `slab.switch`: two square cells in a thick border, the active one filled and named.
struct SlabSwitch: View {
    let configuration: DSSwitchConfiguration
    @Environment(\.dsTheme) private var theme

    /// Part of the drawing, like the marks on a hardware switch.
    private static let on = "ON"
    private static let off = "OFF"

    var body: some View {
        let line = theme.stroke.thick
        let radius = configuration.radius
        HStack(spacing: 0) {
            cell(Self.off, fill: configuration.isOn ? nil : theme.fill(.inverse))
            Rectangle().fill(theme.colors.borderStrong).frame(width: line)
            cell(Self.on, fill: configuration.isOn ? configuration.onFill : nil)
        }
        .padding(line)
        .frame(height: theme.size.controlSm)
        .fixedSize()
        .modifier(DSBoxModifier(
            box: DSBox(theme.fill(.surface, stroke: line), radius: radius, elevation: theme.elevation.low, clipsContent: true),
            isPressed: configuration.isPressed
        ))
        .dsFocusRing(radius: radius, isFocused: configuration.isFocused)
        .accessibilityHidden(true)
    }

    /// Both words set the width, so the two cells are equal.
    private func cell(_ word: String, fill: DSFillStyle?) -> some View {
        ZStack {
            Text(verbatim: Self.off).hidden()
            Text(verbatim: Self.on).hidden()
            if let fill { Text(verbatim: word).foregroundStyle(fill.content) }
        }
        .dsTextStyle(theme.type.labelSmall)
        // The labels must fit the fixed height.
        .dynamicTypeSize(...DynamicTypeSize.xLarge)
        .padding(.horizontal, theme.space.sm)
        .frame(maxHeight: .infinity)
        .background(fill?.background ?? .clear)
    }
}
