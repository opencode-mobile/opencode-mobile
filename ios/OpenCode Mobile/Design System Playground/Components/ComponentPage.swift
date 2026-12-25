import DesignSystemKit
import SwiftUI

/// One component: its specimens, or a "Planned" placeholder, then its settings in the current style.
/// Everything but the specimens comes from the catalogue.
struct ComponentPage: View {
    let id: String
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        PageScroll {
            if let component = model.library.catalog.component(id) {
                DSText(component.summary, tone: .muted)
                if let page = PageRegistry.pages[id] { page.content() } else { PlannedContract(component: component) }
                SettingsTable(id: id)
            } else {
                DSText("The catalogue has no component \"\(id)\".", tone: .danger)
            }
        }
    }
}

private struct PlannedContract: View {
    let component: DSCatalogComponent
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSSurface(level: .sunken) {
            VStack(alignment: .leading, spacing: theme.space.md) {
                DSText("Planned", role: .heading)
                ForEach(component.variants) { line($0.id, $0.values) }
                line("states", component.states)
                line("content", component.content)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(theme.space.lg)
        }
    }

    @ViewBuilder private func line(_ name: String, _ values: [String]) -> some View {
        if !values.isEmpty {
            VStack(alignment: .leading, spacing: theme.space.xxs) {
                DSText(name, role: .label)
                DSText(values.joined(separator: ", "), role: .caption, tone: .muted)
            }
        }
    }
}

/// Every style setting of a component with the word and value it has now, and where the word came from.
private struct SettingsTable: View {
    let id: String
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component(id)
        SpecimenSection("Settings in \(theme.style.name)") {
            DSSurface {
                VStack(alignment: .leading, spacing: 0) {
                    if let renderer = style.renderer { row("renderer", renderer, detail: "custom drawing") }
                    ForEach(style.settings) { setting in
                        row(setting.key, setting.value, detail: detail(setting), color: color(setting))
                    }
                    if style.settings.isEmpty, style.renderer == nil {
                        DSText("This component has no settings of its own.", role: .caption, tone: .muted).padding(theme.space.md)
                    }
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
        func points(_ value: CGFloat) -> String { "\(value.formatted()) pt" }
        switch setting.setting.type {
        case "radius": return points(style.radius(setting.key))
        case "stroke": return points(style.stroke(setting.key))
        case "space": return points(style.space(setting.key))
        case "size": return points(style.size(setting.key))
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
