import SwiftUI

/// Turns one setting on or off at once.
public struct DSSwitch: View {
    @Binding private var isOn: Bool
    private let label: String
    /// Counts what the person changed.
    @State private var changes = 0
    @Environment(\.dsTheme) private var theme

    public init(isOn: Binding<Bool>, accessibilityLabel: String) {
        _isOn = isOn
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("switch")
        Button { change(to: !isOn) } label: { EmptyView() }
            .buttonStyle(DSControlStyle { phase in
                DSRendered(renderer: style.renderer, configuration: configuration(style, phase)) { DefaultSwitch(configuration: $0) }
                    .dsAnimates(.standard, value: isOn)
            })
            .accessibilityRepresentation { Toggle(isOn: Binding { isOn } set: { change(to: $0) }) { Text(label) } }
            .dsHaptic(.changed, changes)
    }

    private func change(to new: Bool) {
        guard new != isOn else { return }
        isOn = new
        changes += 1
    }

    private enum ThumbColor: String, CaseIterable { case content, inverse, light }

    private func configuration(_ style: DSComponentStyle, _ phase: DSControlPhase) -> DSSwitchConfiguration {
        let stroke = style.stroke("stroke")
        let onFill = theme.fill(.solid, tone: style.tone("onColor"), stroke: stroke)
        let thumbColor = switch style.option("thumbColor", as: ThumbColor.self) {
        case .content: isOn ? onFill.content : theme.colors.bg
        case .inverse: theme.colors.surfaceInverse
        case .light: Color.white
        }
        return DSSwitchConfiguration(
            isOn: isOn,
            isPressed: phase.isPressed,
            isFocused: phase.isFocused,
            onFill: onFill,
            radius: style.radius("radius"),
            stroke: stroke,
            thumb: style.option("thumb", as: DSSwitchConfiguration.Thumb.self),
            thumbColor: thumbColor
        )
    }
}

/// What a switch renderer draws from. It also draws the focus ring, around its own shape.
public struct DSSwitchConfiguration: Sendable {
    public enum Thumb: String, CaseIterable, Sendable { case inset, flush }

    public let isOn: Bool
    public let isPressed: Bool
    public let isFocused: Bool
    /// The colours of the "on" look.
    public let onFill: DSFillStyle
    public let radius: CGFloat
    public let stroke: CGFloat
    public let thumb: Thumb
    /// The thumb's colour in the current state.
    public let thumbColor: Color
}

private struct DefaultSwitch: View {
    let configuration: DSSwitchConfiguration
    @Environment(\.dsTheme) private var theme

    /// Track height as a share of the small control height, and track width as a share of its height.
    private static let heightRatio: CGFloat = 0.875
    private static let widthRatio: CGFloat = 1.7

    var body: some View {
        let height = theme.size.controlSm * Self.heightRatio
        let gap = configuration.stroke + (configuration.thumb == .inset ? theme.space.xxs * 1.5 : 0)
        dsShape(max(0, configuration.radius - gap))
            .fill(configuration.thumbColor)
            .frame(width: height - 2 * gap, height: height - 2 * gap)
            .padding(gap)
            .frame(width: height * Self.widthRatio, alignment: configuration.isOn ? .trailing : .leading)
            .modifier(DSBoxModifier(box: DSBox(track, radius: configuration.radius), isPressed: configuration.isPressed))
            .dsFocusRing(radius: configuration.radius, isFocused: configuration.isFocused)
    }

    private var track: DSFillStyle {
        guard !configuration.isOn else { return configuration.onFill }
        return DSFillStyle(
            background: theme.marks.textSubtle,
            content: theme.colors.text,
            border: configuration.stroke > 0 ? theme.colors.borderStrong : nil,
            borderWidth: configuration.stroke
        )
    }
}
