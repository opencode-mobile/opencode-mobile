import DesignSystemKit
import SwiftUI

/// Every style setting of a component with the word and value it has now, and where the word came from.
struct SettingsTable: View {
    let id: String
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component(id)
        DSSurface {
            VStack(alignment: .leading, spacing: 0) {
                ForEach(style.settings) { setting in
                    row(setting.key, setting.value, detail: detail(setting), color: color(setting))
                }
                if let renderer = style.renderer { row("renderer", renderer, detail: "set by the style") }
                if style.settings.isEmpty, style.renderer == nil {
                    DSText("This component has no settings of its own.", role: .caption, tone: .muted).padding(theme.space.md)
                }
            }
        }
    }

    private func row(_ key: String, _ value: String, detail: String, color: Color? = nil) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: theme.space.md) {
            VStack(alignment: .leading, spacing: 0) {
                DSText(key, role: .code)
                DSText(detail, role: .caption, tone: .muted)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if let color {
                Rectangle().fill(color).frame(width: theme.size.iconSm, height: theme.size.iconSm)
                    .dsBox(DSBox(theme.fill(.outline), radius: theme.shape.none))
            }
            DSText(value, role: .code)
        }
        .padding(.horizontal, theme.space.md)
        .padding(.vertical, theme.space.sm)
        .accessibilityElement(children: .combine)
    }

    private func detail(_ setting: DSResolvedSetting) -> String {
        let source = switch setting.source {
        case .style: "set by the style"
        case .parentStyle: "set by the style on the parent"
        case .default: "default"
        case .parentDefault: "default of the parent"
        }
        return [number(setting), source].compactMap(\.self).joined(separator: ", ")
    }

    /// What the word stands for in this style.
    private func number(_ setting: DSResolvedSetting) -> String? {
        let style = theme.component(id)
        switch setting.setting.type {
        case "radius": return style.radius(setting.key).formatted()
        case "stroke": return style.stroke(setting.key).formatted()
        case "space": return style.space(setting.key).formatted()
        case "size": return style.size(setting.key).formatted()
        case "text":
            let text = style.text(setting.key)
            return "\(text.family.rawValue) \(text.size.formatted()) / \(text.lineHeight.formatted()), \(text.weight)"
        case "elevation":
            let shadow = style.elevation(setting.key)
            return shadow.isNone ? "no shadow" : "x \(shadow.x.formatted()), y \(shadow.y.formatted()), blur \(shadow.blur.formatted())"
        default: return nil
        }
    }

    private func color(_ setting: DSResolvedSetting) -> Color? {
        setting.setting.type == "color" ? theme.component(id).color(setting.key) : nil
    }
}
