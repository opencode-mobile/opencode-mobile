import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Picks the style of the whole playground.
struct StyleChips: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        DSChips(
            model.library.styles.map { DSInputOption($0.id, label: $0.name) },
            selection: Binding { model.style.id } set: { id in
                if let style = id.flatMap(model.library.style) { model.select(style) }
            },
            accessibilityLabel: "Style"
        )
    }
}

/// The colour theme by name, where the style has more than one, and the button for light and dark.
struct ThemeControls: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        @Bindable var model = model
        HStack(spacing: theme.space.xs) {
            if model.style.themes.count > 1 {
                DSSelect(
                    model.style.themes.map { DSInputOption($0.id, label: $0.name) },
                    selection: Binding { model.themeID } set: { if let id = $0 { model.themeID = id } },
                    placeholder: "Theme", shape: .chip, accessibilityLabel: "Theme"
                )
            }
            DSButton(theme.isDark ? "Dark" : "Light", emphasis: .tertiary, size: .compact, leadingIcon: theme.isDark ? .moon : .sun) {
                model.switchMode(from: theme.isDark)
            }
            .accessibilityLabel("Mode")
            .accessibilityValue(theme.isDark ? "Dark" : "Light")
        }
        .fixedSize()
    }
}
