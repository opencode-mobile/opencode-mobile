import SwiftUI

/// A style with one of its colour themes in light or dark. Components read it from the environment:
/// `@Environment(\.dsTheme) private var theme`.
public struct DSTheme: Equatable, Sendable {
    public let library: DSLibrary
    public private(set) var style: DSStyle
    public let colorTheme: DSColorTheme
    public let isDark: Bool
    public private(set) var colors: DSScale<DSColorRole, Color>
    /// The style's own colours, on glass too, for what is neither a word nor a glyph: a track, a line that shows what is selected.
    let marks: DSScale<DSColorRole, Color>
    /// Whether this is the theme of what stands inside a surface of glass.
    private(set) var isOnGlass = false

    /// `themeID` falls back to the style's first theme.
    public init(style: DSStyle, themeID: String? = nil, dark: Bool = false, library: DSLibrary = .shared) {
        self.library = library
        self.style = style
        let colorTheme = style.themes.first { $0.id == themeID } ?? style.themes[0]
        self.colorTheme = colorTheme
        isDark = dark
        marks = (dark ? colorTheme.dark : colorTheme.light).mapValues(\.color)
        colors = marks
    }

    public var type: DSScale<DSTextRole, DSTextStyle> { style.typography }
    public var shape: DSScale<DSRadiusStep, CGFloat> { style.shape }
    public var space: DSScale<DSSpaceStep, CGFloat> { style.spacing }
    public var size: DSScale<DSSizeStep, CGFloat> { style.size }
    public var stroke: DSScale<DSStrokeStep, CGFloat> { style.stroke }
    public var elevation: DSScale<DSElevationLevel, DSElevation> { style.elevation }
    public var motion: DSMotion { style.motion }
    public var state: DSStateStyle { style.state }
    public var iconStrokeWidth: CGFloat { style.icon.strokeWidth }

    /// The resolved settings of a component, by catalogue id.
    public func component(_ id: String) -> DSComponentStyle { DSComponentStyle(id: id, theme: self) }

    /// The same theme with some settings of one component replaced. For tests and the playground.
    public func overriding(_ component: String, _ settings: [String: String]) -> DSTheme {
        var copy = self
        copy.style.components[component, default: [:]].merge(settings) { _, new in new }
        return copy
    }

    func with(colors: DSScale<DSColorRole, Color>, isOnGlass: Bool) -> DSTheme {
        var copy = self
        copy.colors = colors
        copy.isOnGlass = isOnGlass
        return copy
    }

    public static func == (lhs: DSTheme, rhs: DSTheme) -> Bool {
        lhs.style.id == rhs.style.id && lhs.colorTheme.id == rhs.colorTheme.id && lhs.isDark == rhs.isDark && lhs.isOnGlass == rhs.isOnGlass
            && lhs.style.components == rhs.style.components
    }
}

public extension EnvironmentValues {
    @Entry var dsTheme = DSTheme(style: DSLibrary.shared.defaultStyle)
    /// The content colour of the box a view sits in, so plain text and icons read on any fill.
    @Entry internal(set) var dsContentColor: Color?
}

public extension View {
    /// Draws everything inside in `style`. `dark` nil follows the system. Themes can nest.
    func dsTheme(style: DSStyle, themeID: String? = nil, dark: Bool? = nil) -> some View {
        modifier(DSThemeModifier(style: style, themeID: themeID, dark: dark))
    }
}

private struct DSThemeModifier: ViewModifier {
    let style: DSStyle
    let themeID: String?
    let dark: Bool?
    @Environment(\.colorScheme) private var colorScheme

    func body(content: Content) -> some View {
        let isDark = dark ?? (colorScheme == .dark)
        let theme = DSTheme(style: style, themeID: themeID, dark: isDark)
        content
            .dsTooltipHost()
            .dsKeepsFocusInView(theme)
            .foregroundStyle(theme.colors.text)
            .tint(theme.colors.accent)
            .environment(\.dsTheme, theme)
            .environment(\.dsContentColor, nil)
            .environment(\.colorScheme, isDark ? .dark : .light)
    }
}
