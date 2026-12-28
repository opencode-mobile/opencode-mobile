import SwiftUI

/// What a surface is made of. Only what floats over the page has the setting.
enum DSMaterial: String, CaseIterable { case solid, glass }

/// What stands around a surface that asks for glass.
struct DSGlassRoom: Equatable {
    var isOnGlass = false
    var reducesTransparency = false
    var increasesContrast = false
    var canDraw = true

    /// Before iOS 26 there is no glass. The tests run on macOS, which draws the fallback.
    static var systemDraws: Bool {
        #if os(iOS)
            if #available(iOS 26, *) { return true }
        #endif
        return false
    }
}

extension DSComponentStyle {
    /// "When it is drawn" in the spec's section on glass, in its order: the setting and the place, then what is around, then
    /// whether it could be read, then the person and the system. Where this is false inside glass the surface is a wash, by the colours of `onGlass`, and
    /// elsewhere it is solid. The settings a material needs count already in its value.
    /// `isInPlace` is false where the component is never glass, such as a Toolbar in the page.
    func isGlass(_ key: String, isInPlace: Bool = true, in room: DSGlassRoom) -> Bool {
        option(key, as: DSMaterial.self) == .glass && isInPlace
            && !room.isOnGlass && !refusesGlass && !room.reducesTransparency && !room.increasesContrast && room.canDraw
    }
}

/// What a surface of glass holds. It decides how strong the surface's own fill lies on the system's glass.
///
/// The numbers are those of the spec: the lowest at which `text` can be read over white and over black, with no credit for the
/// glass. `tool.mjs check` calculates them.
enum DSGlassContent: CaseIterable {
    case glyphs
    /// A number, a time and a count beside a glyph too. A Badge stands on a fill of its own.
    case words

    var fillOpacity: Double {
        switch self {
        case .glyphs: 0.65
        case .words: 0.84
        }
    }
}

enum DSMark: CaseIterable {
    case word, glyph
    /// The glyph of an action whose word is drawn beside it, in the same control or item.
    case glyphBesideItsWord
}

extension DSColorRole {
    /// The role that is drawn on glass for a word or a glyph that has this one on a solid surface. Only the glyph of a
    /// destructive action that shows its word keeps its colour, since the word says the same.
    func onGlass(_ mark: DSMark) -> DSColorRole { self == .dangerText && mark == .glyphBesideItsWord ? .dangerText : .text }
}

/// Whether there are words inside, for a surface that takes any content.
struct DSHoldsWords: PreferenceKey {
    static var defaultValue: Bool { false }
    static func reduce(value: inout Bool, nextValue: () -> Bool) { value = value || nextValue() }
}

/// The room of the view it is in.
@propertyWrapper
struct DSGlassReader: DynamicProperty {
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsDrawsGlass) private var drawsGlass
    @Environment(\.accessibilityReduceTransparency) private var reducesTransparency
    @Environment(\.colorSchemeContrast) private var contrast

    var wrappedValue: DSGlassRoom {
        DSGlassRoom(
            isOnGlass: theme.isOnGlass, reducesTransparency: reducesTransparency, increasesContrast: contrast == .increased, canDraw: drawsGlass
        )
    }
}

extension EnvironmentValues {
    @Entry var dsDrawsGlass = DSGlassRoom.systemDraws
}

public extension View {
    /// Draws the fallback of every glass surface inside, as a system without glass does. For the playground and captures only.
    func dsWithoutGlass(_ isOff: Bool = true) -> some View { transformEnvironment(\.dsDrawsGlass) { if isOff { $0 = false } } }
}

extension View {
    /// Everything inside stands on glass, where a neutral fill is a wash. A box of glass says so by itself.
    func dsOnGlass(_ isOn: Bool) -> some View { transformEnvironment(\.dsTheme) { if isOn { $0 = $0.onGlass } } }

    /// Glass shapes `gap` apart are drawn together. A container's spacing above their gap would join them at rest.
    @ViewBuilder func dsGlassGroup(gap: CGFloat) -> some View {
        #if os(iOS)
            if #available(iOS 26, *) { GlassEffectContainer(spacing: gap / 2) { self } } else { self }
        #else
            self
        #endif
    }
}

extension View {
    /// The system's regular glass under this view, with its own rim and shadow. The view has to be part of the glass: in a
    /// group the system draws all glass over everything else, so glass in a background would blur what stands on it.
    /// Nil is for a surface that never is glass. One that may be keeps its identity when `isGlass` changes.
    /// - Parameter fill: The surface's own fill, which lies see-through between the glass and this view.
    @ViewBuilder func dsGlass(_ isGlass: Bool?, fill: DSGlassFill?, in shape: some Shape) -> some View {
        #if os(iOS)
            if #available(iOS 26, *), let isGlass {
                background { if isGlass, let fill { DSSeeThroughFill(fill: fill, shape: shape) } }
                    .glassEffect(isGlass ? .regular : .identity, in: shape)
            } else { self }
        #else
            self
        #endif
    }

    /// For glass that lies behind a view as its background: a group of its own keeps it there.
    func dsGlassStaysBehind() -> some View { dsGlassGroup(gap: 0) }
}

/// What lies on the system's glass: the fill the surface has as its fallback, see-through.
struct DSGlassFill: Equatable {
    let color: Color
    let opacity: Double

    /// Nil for a surface without a fill.
    init?(_ color: Color?, holds content: DSGlassContent) {
        guard let color else { return nil }
        self.color = color
        opacity = content.fillOpacity
    }
}

/// Not a tint of the glass: that turns nearly black in dark mode, and in light mode it takes the rim away.
struct DSSeeThroughFill<S: Shape>: View {
    let fill: DSGlassFill
    let shape: S
    @Environment(\.dsTheme) private var theme

    var body: some View {
        // A fill that is see-through itself lies over the page's colour first.
        shape.fill(theme.colors.bg).overlay { shape.fill(fill.color) }
            .compositingGroup()
            .opacity(fill.opacity)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}

extension DSTheme {
    private static let washOpacity = 0.06
    private static let selectedOpacity = 0.12

    /// The same theme for what stands on glass: a second layer there would look like a grey slab.
    var onGlass: DSTheme {
        guard !isOnGlass else { return self }
        let wash = colors.text.opacity(Self.washOpacity)
        var changes: [DSColorRole: Color] = [.surface: wash, .surfaceRaised: wash, .surfaceSunken: wash]
        // Roles that are only for words and glyphs. The others are fills too: `content(_:_:)` tells them apart.
        for role in [DSColorRole.textMuted, .textSubtle, .accentText] { changes[role] = colors[role.onGlass(.word)] }
        return with(colors: colors.replacing(changes), isOnGlass: true)
    }

    /// Whether the spec refuses glass for a component here, since what stands on it could not be read. It is solid then,
    /// whatever its setting says. The shapes round the buttons of a Top Bar go by `topBar`.
    public func refusesGlass(_ component: String) -> Bool {
        library.refusedGlass[style.id]?[colorTheme.id]?[isDark ? "dark" : "light"]?[component]?.contains("ios") ?? false
    }

    /// The same theme for what is presented over the page by itself, also from a surface of glass.
    var offGlass: DSTheme { isOnGlass ? with(colors: marks, isOnGlass: false) : self }

    /// The colour of a word or a glyph that has `role` on a solid surface.
    func content(_ role: DSColorRole, _ mark: DSMark) -> Color { colors[isOnGlass ? role.onGlass(mark) : role] }

    /// Whether `background` is a neutral fill on glass, which has no line and no shadow.
    func isWash(_ background: Color?) -> Bool {
        isOnGlass && (background == colors.surface || background == colors.text.opacity(Self.selectedOpacity))
    }

    /// `fill` for what is selected. Only on glass does a neutral one look different.
    func selected(_ fill: DSFillStyle) -> DSFillStyle {
        guard isWash(fill.background) else { return fill }
        var fill = fill
        fill.background = colors.text.opacity(Self.selectedOpacity)
        return fill
    }
}
