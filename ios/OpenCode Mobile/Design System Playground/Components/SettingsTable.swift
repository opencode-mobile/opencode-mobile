import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Every style setting of a component with the word and value it has now, and where the word came from.
struct SettingsTable: View {
    let id: String
    /// For the values only. The table itself looks the same in every style.
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component(id)
        VStack(alignment: .leading, spacing: 0) {
            ForEach(style.settings) { setting in
                row(setting.key, setting.value, detail: detail(setting), note: note(setting), color: color(setting))
            }
            if let renderer = style.renderer { row("renderer", renderer, detail: "set by the style") }
            if style.settings.isEmpty, style.renderer == nil {
                Text("This component has no settings of its own.").tool(.body, .muted)
            }
        }
        .toolLine(.top, style.settings.isEmpty && style.renderer == nil ? .page : .line)
    }

    private func row(_ key: String, _ value: String, detail: String, note: String? = nil, color: Color? = nil) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 16) {
            VStack(alignment: .leading, spacing: 2) {
                Text(key).tool(.code)
                Text(detail).tool(.caption, .muted)
                if let note { Text(note).tool(.caption, .muted) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            if let color {
                RoundedRectangle(cornerRadius: 3).fill(color).strokeBorder(ToolColor.edge).frame(width: 14, height: 14)
                    .alignmentGuide(.firstTextBaseline) { $0[.bottom] - 2 }
            }
            Text(value).tool(.code, .muted)
        }
        .padding(.vertical, 10)
        .toolLine(.bottom)
        .accessibilityElement(children: .combine)
    }

    /// Whatever the setting says, since it would be the same with `glass`.
    private func note(_ setting: DSResolvedSetting) -> String? {
        guard setting.key == (id == "topBar" ? "actionMaterial" : "material"), theme.refusesGlass(id) else { return nil }
        return "Glass is not readable enough in this theme, so it is drawn solid."
    }

    private func detail(_ setting: DSResolvedSetting) -> String {
        let source = switch setting.source {
        case .look: "set by the look"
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
