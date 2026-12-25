import DesignSystemKit
import SwiftUI

// Plain stand-ins for what a row can hold, drawn from the settings of the components they stand for.
// Replace them with DSAvatar, DSBadge, DSSwitch and DSCheckbox once the library has those.

struct SampleAvatar: View {
    let initials: String
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("avatar")
        Text(initials)
            .dsTextStyle(style.text("text"))
            .frame(width: theme.size.controlMd, height: theme.size.controlMd)
            .dsBox(DSBox(theme.fill(style.fill("fill"), stroke: style.stroke("stroke")), radius: style.radius("radius")))
            .accessibilityHidden(true)
    }
}

struct SampleBadge: View {
    let count: Int
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("badge")
        Text(count, format: .number)
            .dsTextStyle(style.text("text"))
            .padding(.horizontal, theme.space.xs)
            .padding(.vertical, theme.space.xxs)
            .frame(minWidth: style.text("text").lineHeight + theme.space.xxs * 2)
            .dsBox(DSBox(theme.fill(.solid, tone: .danger, stroke: style.stroke("stroke")), radius: style.radius("radius")))
    }
}

struct SampleSwitch: View {
    @Binding var isOn: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("switch")
        let radius = style.radius("radius")
        let height = theme.size.controlSm * 0.875
        let inset = style.stroke("stroke") + (style.option("thumb") == "flush" ? 0 : theme.space.xxs * 1.5)
        let fill = theme.fill(.solid, tone: style.tone("onColor"), stroke: style.stroke("stroke"))
        Button { isOn.toggle() } label: {
            dsShape(max(0, radius - inset))
                .fill(isOn ? fill.content : theme.colors.bg)
                .frame(width: height - inset * 2, height: height - inset * 2)
                .padding(inset)
                .frame(width: height * 1.7, alignment: isOn ? .trailing : .leading)
                .background { if !isOn { dsShape(radius).fill(theme.colors.textSubtle) } }
        }
        .buttonStyle(.dsPressable(DSBox(fill, radius: radius)))
        .animation(theme.motion.animation(.standard), value: isOn)
        .accessibilityAddTraits(isOn ? [.isToggle, .isSelected] : .isToggle)
    }
}

struct SampleCheckbox: View {
    @Binding var isOn: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("checkbox")
        let stroke = max(style.stroke("stroke"), theme.stroke.thin)
        let fill = isOn ? theme.fill(.solid, tone: style.tone("onColor"), stroke: stroke) : theme.fill(.outline, stroke: stroke)
        Button { isOn.toggle() } label: {
            DSIcon(style.option("mark") == "cross" ? .close : .check, size: .small)
                .opacity(isOn ? 1 : 0)
                .frame(width: theme.size.iconLg, height: theme.size.iconLg)
        }
        .buttonStyle(.dsPressable(DSBox(fill, radius: style.radius("radius"))))
        .frame(minWidth: theme.size.touch, alignment: .leading)
        .accessibilityAddTraits(isOn ? [.isToggle, .isSelected] : .isToggle)
    }
}
