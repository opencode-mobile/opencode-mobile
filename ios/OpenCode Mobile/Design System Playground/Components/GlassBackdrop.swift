import DesignSystemKit
import SwiftUI

extension View {
    /// Lays a specimen over something to see when its `material` is `glass`, also when the glass falls back.
    /// - Parameter isWide: The specimen fills the stage, so what is behind it runs on into the stage's margins.
    func overBackdrop(_ component: String, isWide: Bool = false) -> some View { modifier(GlassBackdrop(component: component, isWide: isWide)) }
}

private struct GlassBackdrop: ViewModifier {
    let component: String
    let isWide: Bool
    @Environment(\.dsTheme) private var theme

    private static let reach: CGFloat = 24

    func body(content: Content) -> some View {
        let isGlass = theme.component(component).option("material") == "glass"
        content
            .padding(.vertical, isGlass ? Self.reach : 0)
            .padding(.horizontal, isGlass && !isWide ? Self.reach : 0)
            .background { if isGlass { BackdropLines().padding(.horizontal, isWide ? -Self.reach : 0) } }
    }
}

/// Bars like lines of text, and two discs in colours over them.
private struct BackdropLines: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let thick = theme.space.sm, step = thick + theme.space.md, disc = theme.size.controlLg, colors = theme.colors
        Canvas { context, size in
            for (index, y) in stride(from: 0, to: size.height, by: step).enumerated() {
                let width = size.width * [1, 0.8, 0.6][index % 3]
                context.fill(Path(CGRect(x: 0, y: y, width: width, height: min(thick, size.height - y))), with: .color(colors.textSubtle))
            }
            let top = (size.height - disc) / 2
            for (x, color) in [(size.width * 0.12, colors.accent), (size.width * 0.88 - disc, colors.warning)] {
                context.fill(Path(ellipseIn: CGRect(x: x, y: top, width: disc, height: disc)), with: .color(color))
            }
        }
        .flipsForRightToLeftLayoutDirection(true)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}
