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
    /// On `surfaceRaised`, which is lighter in the dark.
    case glyphsOnRaised
    /// A number, a time and a count beside a glyph too. A Badge stands on a fill of its own.
    case words

    var fillOpacity: Double {
        switch self {
        case .glyphs: 0.65
        case .glyphsOnRaised: 0.7
        case .words: 0.84
        }
    }
}

/// How strong a wash of `text` is on glass. Under a word or a glyph all of them together come to the strongest, and so to `most`.
enum DSGlassWash: CaseIterable, Comparable {
    case none
    /// A neutral fill.
    case plain
    /// A neutral fill with a pointer over it.
    case plainHovered
    /// What is selected or pressed.
    case most

    var strength: Double {
        switch self {
        case .none: 0
        case .plain: 0.06
        case .plainHovered: 0.09
        case .most: 0.12
        }
    }

    /// The same with a pointer over it, half way to a press.
    var hovered: DSGlassWash {
        switch self {
        case .none: .plain
        case .plain, .plainHovered: .plainHovered
        case .most: .most
        }
    }

    /// How strong `other` is drawn where this one is already.
    func adding(_ other: DSGlassWash) -> Double { self == .none ? other.strength : max(0, 1 - (1 - other.strength) / (1 - strength)) }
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

    /// Everything inside stands in `box`, which draws itself elsewhere, such as behind a bar.
    func dsStands(in box: DSBox, isPressed: Bool = false, isHovered: Bool = false) -> some View {
        transformEnvironment(\.dsTheme) { $0 = $0.inside(box, isPressed: isPressed, isHovered: isHovered) }
    }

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
    /// - Parameters:
    ///   - fill: The surface's own fill, which lies see-through between the glass and this view.
    ///   - isExact: See `DSBox.fillsExactly`.
    @ViewBuilder func dsGlass(_ isGlass: Bool?, fill: DSGlassFill?, in shape: some Shape, isExact: Bool = false) -> some View {
        #if os(iOS)
            if #available(iOS 26, *), let isGlass {
                modifier(DSGlassGround(fill: isGlass ? fill : nil, shape: shape, isExact: isExact))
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
    init?(_ color: Color?, holds content: DSGlassContent, strength: CGFloat? = nil) {
        guard let color else { return nil }
        self.color = color
        opacity = strength.map(Double.init) ?? content.fillOpacity
    }

    /// Whether the colour lets nothing through by itself.
    var isWhole: Bool { color.resolve(in: EnvironmentValues()).opacity == 1 }
}

/// The fill between glass and what stands on it.
private struct DSGlassGround<S: Shape>: ViewModifier {
    let fill: DSGlassFill?
    let shape: S
    let isExact: Bool

    @ViewBuilder func body(content: Content) -> some View {
        if isExact {
            // One that is see-through itself needs the page's colour under it, and so a view of its own.
            let isWhole = fill?.isWhole ?? true
            content
                .background { if !isWhole, let fill { DSSeeThroughFill(fill: fill, shape: shape) } }
                .background(isWhole ? fill.map { $0.color.opacity($0.opacity) } ?? .clear : .clear, in: shape)
        } else {
            content.background { if let fill { DSSeeThroughFill(fill: fill, shape: shape) } }
        }
    }
}

/// Not a tint of the glass: that turns nearly black in dark mode, and in light mode it takes the rim away.
struct DSSeeThroughFill<S: Shape>: View {
    let fill: DSGlassFill
    let shape: S
    @Environment(\.dsTheme) private var theme

    var body: some View {
        // A fill that is see-through itself lies over the page's colour first.
        Group {
            // Two fills soften an edge twice.
            if fill.isWhole { shape.fill(fill.color) } else { shape.fill(theme.colors.bg).overlay { shape.fill(fill.color) }.compositingGroup() }
        }
            .opacity(fill.opacity)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
    }
}

extension DSTheme {
    /// The same theme for what stands on glass: a second layer there would look like a grey slab.
    var onGlass: DSTheme { isOnGlass ? self : onGlass(over: .none) }

    private func onGlass(over wash: DSGlassWash) -> DSTheme {
        let fill = colors.text.opacity(wash.adding(.plain))
        var changes: [DSColorRole: Color] = [.surface: fill, .surfaceRaised: fill, .surfaceSunken: fill]
        // Roles that are only for words and glyphs. The others are fills too: `content(_:_:)` tells them apart.
        for role in [DSColorRole.textStrong, .textSoft, .textMuted, .textSubtle, .textFaint, .accentText, .link] { changes[role] = colors[role.onGlass(.word)] }
        return with(colors: colors.replacing(changes), wash: wash)
    }

    /// The same theme for what stands in `box`. A wash there is not drawn a second time, and what has a fill of its own is
    /// no glass any more.
    func inside(_ box: DSBox, isPressed: Bool = false, isHovered: Bool = false) -> DSTheme {
        if ink != nil, let background = box.fill.background, background != .clear { return offInk }
        guard isOnGlass || box.isGlass && !style.keepsColorsOnGlass else { return self }
        let glass = onGlass, background = box.isGlass ? nil : box.fill.background, kind = glass.washKind(background)
        if !box.isGlass, box.ground != nil || background != nil && kind == nil { return offGlass }
        let still = max(glass.wash ?? .none, kind ?? .none), wash = isPressed ? .most : isHovered ? still.hovered : still
        return wash == glass.wash ? glass : glass.onGlass(over: wash)
    }

    /// Which wash a fill is, whatever the wash was that it was made on. Nil for any other colour.
    private func washKind(_ background: Color?) -> DSGlassWash? {
        guard isOnGlass, let background else { return nil }
        return [DSGlassWash.plain, .most].first { kind in DSGlassWash.allCases.contains { background == colors.text.opacity($0.adding(kind)) } }
    }

    /// A box that is a wash, as strong as it has to be here.
    func settled(_ box: DSBox) -> DSBox {
        guard box.ground == nil, let kind = washKind(box.fill.background) else { return box }
        return box.filled(colors.text.opacity((wash ?? .none).adding(kind)))
    }

    /// Whether the spec refuses glass for a component here, since what stands on it could not be read. It is solid then,
    /// whatever its setting says. The shapes round the buttons of a Top Bar go by `topBar`.
    public func refusesGlass(_ component: String) -> Bool {
        library.refusedGlass[style.id]?[colorTheme.id]?[isDark ? "dark" : "light"]?[component]?.contains("ios") ?? false
    }

    /// The same theme for what is presented over the page by itself, also from a surface of glass.
    var offGlass: DSTheme { isOnGlass ? with(colors: marks, wash: nil) : self }

    /// For something on glass that slides over something else.
    var solidGround: Color { offGlass.grounds.colors.surfaceRaised }

    /// The colour of a word or a glyph that has `role` on a solid surface.
    func content(_ role: DSColorRole, _ mark: DSMark) -> Color { colors[isOnGlass ? role.onGlass(mark) : role] }

    /// Whether `background` is a neutral fill on glass, which has no line and no shadow.
    func isWash(_ background: Color?) -> Bool {
        washKind(background) != nil
    }

    /// Behind what is selected on glass.
    var selectedWash: Color { colors.text.opacity((wash ?? .none).adding(.most)) }

    /// What is selected where the style changes only its ink. On glass there is no ink to tell it by, so it gets a wash.
    func selectedByInk(_ fill: DSFillStyle) -> DSFillStyle {
        guard isOnGlass else { return fill }
        var fill = fill
        fill.background = selectedWash
        return fill
    }

    /// `fill` for what is selected. Only on glass does a neutral one look different.
    func selected(_ fill: DSFillStyle) -> DSFillStyle {
        guard isWash(fill.background) else { return fill }
        var fill = fill
        fill.background = selectedWash
        return fill
    }
}
