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
    /// The surface roles that let something through, laid over the page.
    private let opaque: [DSColorRole: Color]
    /// The wash that what is drawn with this theme already has under it on glass. Nil where it does not stand on glass.
    private(set) var wash: DSGlassWash?

    /// The one colour of all words and glyphs on a coloured ground, such as an accent bubble. Nil on any other.
    private(set) var ink: Color?

    /// Whether this is the theme of what stands inside a surface of glass.
    var isOnGlass: Bool { wash != nil }

    /// `themeID` falls back to the style's first theme.
    public init(style: DSStyle, themeID: String? = nil, dark: Bool = false, library: DSLibrary = .shared) {
        self.library = library
        self.style = style
        let colorTheme = style.themes.first { $0.id == themeID } ?? style.themes[0]
        self.colorTheme = colorTheme
        isDark = dark
        let values = dark ? colorTheme.dark : colorTheme.light
        marks = values.mapValues(\.color)
        opaque = [DSColorRole.surface, .surfaceRaised, .surfaceSunken].reduce(into: [:]) { if values[$1].alpha < 1 { $0[$1] = values[$1].over(values.bg) } }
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
    /// Something pressed shows only the tint, in its own size and place, as what an open menu belongs to.
    var pressIsOnlyTint = false
    public var iconStrokeWidth: CGFloat { style.icon.strokeWidth }

    /// The resolved settings of a component, by catalogue id. A `look` that the style does not define changes nothing.
    public func component(_ id: String, look: (any DSLook)? = nil) -> DSComponentStyle { DSComponentStyle(id: id, theme: self, look: look?.name) }

    /// The looks the style defines for a component: the common names in the catalogue's order, then the style's own.
    public func looks(of id: String) -> [String] {
        let defined = library.catalog.lineage(id).compactMap { style.looks[$0.id] }.reduce(into: Set<String>()) { $0.formUnion($1.keys) }
        let common = library.catalog.lineage(id).flatMap(\.looks).filter(defined.contains)
        return common + defined.subtracting(common).sorted()
    }

    func defines(_ look: (any DSLook)?, of id: String) -> Bool { look.map { looks(of: id).contains($0.name) } ?? false }

    /// The same theme with some settings of one component replaced. For tests and the playground.
    public func overriding(_ component: String, _ settings: [String: String]) -> DSTheme {
        var copy = self
        copy.style.components[component, default: [:]].merge(settings) { _, new in new }
        return copy
    }

    /// The same theme with sizes between two steps for one component. For tests.
    func sizing(_ component: String, _ sizes: [String: CGFloat], looks: [String: [String: CGFloat]] = [:]) -> DSTheme {
        var copy = self
        copy.style.between[component] = DSBetweenSizes(sizes, looks: looks)
        return copy
    }

    func with(colors: DSScale<DSColorRole, Color>, wash: DSGlassWash?) -> DSTheme {
        var copy = self
        copy.colors = colors
        copy.wash = wash
        copy.ink = nil
        return copy
    }

    /// The same theme for what stands on a coloured ground whose content has `color`. A line is that colour, fainter, and a
    /// neutral control has no fill of its own: only a ground inside, such as a Table, has the colours of the page.
    func inked(_ color: Color) -> DSTheme {
        var changes: [DSColorRole: Color] = [:]
        for role in [DSColorRole.text, .textStrong, .textSoft, .textMuted, .textSubtle, .textFaint, .accentText, .link, .dangerText] { changes[role] = color }
        for role in [DSColorRole.border, .borderStrong, .borderControl] { changes[role] = color.opacity(0.4) }
        for role in [DSColorRole.surface, .surfaceRaised, .surfaceSunken] { changes[role] = .clear }
        var copy = with(colors: marks.replacing(changes), wash: nil)
        copy.ink = color
        return copy
    }

    /// The colour of a title on what has `content` as its colour: "Strong titles" in the spec. On a fill, on glass and in a button it keeps that
    /// colour. Nil where a title is no stronger than the text round it.
    func titleInk(on content: Color?) -> Color? {
        guard !isOnGlass, ink == nil, marks.textStrong != marks.text, content == nil || content == colors.text else { return nil }
        return colors.textStrong
    }

    /// The same theme for a ground of its own on a coloured one.
    var offInk: DSTheme { ink == nil ? self : with(colors: marks, wash: nil) }

    /// The same theme for the fill of a ground, which other components stand on: "A see-through ground" in the spec. It is opaque,
    /// or the same colour would come out differently at every depth. A control's own fill stays as the style has it.
    var grounds: DSTheme {
        if ink != nil { return offInk.grounds }
        return isOnGlass || opaque.isEmpty ? self : with(colors: colors.replacing(opaque), wash: nil)
    }

    public static func == (lhs: DSTheme, rhs: DSTheme) -> Bool {
        lhs.style.id == rhs.style.id && lhs.colorTheme.id == rhs.colorTheme.id && lhs.isDark == rhs.isDark && lhs.wash == rhs.wash && lhs.ink == rhs.ink
            && lhs.pressIsOnlyTint == rhs.pressIsOnlyTint
            && lhs.style.components == rhs.style.components && lhs.style.looks == rhs.style.looks
            && lhs.style.between == rhs.style.between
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
