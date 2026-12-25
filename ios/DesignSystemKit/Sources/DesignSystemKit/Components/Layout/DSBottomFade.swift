import SwiftUI

/// Fades scrolling content out under floating controls. Put it over the content with
/// `.overlay(alignment: .bottom)`. It fades to the background of the Screen Scaffold around it and lets
/// touches through.
public struct DSBottomFade: View {
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenColor) private var screenColor

    public init() {}

    public var body: some View {
        let color = screenColor ?? theme.colors.bg
        LinearGradient(colors: [color.opacity(0), color], startPoint: .top, endPoint: .bottom)
            .frame(height: theme.component("bottomFade").space("height"))
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}

extension EnvironmentValues {
    /// The background of the scaffold around, which a Bottom Fade fades to. Nil outside a scaffold.
    @Entry var dsScreenColor: Color?
}
