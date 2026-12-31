import SwiftUI

/// Fades scrolling content out under floating controls. Anywhere in the page of a Screen Scaffold that scrolls, it stays at the
/// foot of the screen, over the page and under what floats. Elsewhere, put it over the content with `.overlay(alignment: .bottom)`.
/// It fades to the background of the Screen Scaffold around it and lets touches through.
public struct DSBottomFade: View {
    /// `part` is a veil for a page whose own bar lies over it: 70% of the page's colour from half way down.
    public enum Strength: String, CaseIterable, Sendable { case full, part }

    private let height: CGFloat?
    private let strength: Strength
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenColor) private var screenColor
    @Environment(\.dsIsInPage) private var isInPage

    /// `height`, in units, takes the place of the style's.
    public init(height: CGFloat? = nil, strength: Strength = .full) {
        self.height = height
        self.strength = strength
    }

    public var body: some View {
        // The page would take it along, so the scaffold draws it.
        if isInPage { Color.clear.frame(width: 0, height: 0).accessibilityHidden(true).preference(key: DSPageFades.self, value: true) } else { fade }
    }

    private var fade: some View {
        let color = screenColor ?? theme.colors.bg
        let colors = strength == .full ? [color.opacity(0), color] : [color.opacity(0), color.opacity(0.7), color.opacity(0.7)]
        return LinearGradient(colors: colors, startPoint: .top, endPoint: .bottom)
            .frame(height: height.map { max(0, $0) } ?? theme.component("bottomFade").space("height"))
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}

/// Whether the page of a scaffold has a Bottom Fade.
struct DSPageFades: PreferenceKey {
    static let defaultValue = false
    static func reduce(value: inout Bool, nextValue: () -> Bool) { value = value || nextValue() }
}

extension EnvironmentValues {
    /// Inside the page of a Screen Scaffold, which scrolls. What opens over it is not.
    @Entry var dsIsInPage = false
    /// The background of the scaffold around, which a Bottom Fade fades to. Nil outside a scaffold.
    @Entry var dsScreenColor: Color?
}
