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
    /// "When it is drawn" in the spec's section on glass. The settings a material needs count already in its value.
    /// `isInPlace` is false where the component is never glass, such as a Toolbar in the page.
    func isGlass(_ key: String, isInPlace: Bool = true, in room: DSGlassRoom) -> Bool {
        option(key, as: DSMaterial.self) == .glass && isInPlace
            && !room.isOnGlass && !room.reducesTransparency && !room.increasesContrast && room.canDraw
    }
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
    @ViewBuilder func dsGlass(_ isGlass: Bool?, fill: Color?, in shape: some Shape) -> some View {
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

/// The system's glass alone lets so much through that muted and accent text on it is hard to read over a strong colour.
/// Not a tint of the glass: that turns nearly black in dark mode, and in light mode it takes the rim away.
struct DSSeeThroughFill<S: Shape>: View {
    /// The lowest at which small text reaches a contrast of 4.5 over the playground's backdrop, but for muted and accent
    /// text on a fill that leaves it little more than that by itself. From 0.9 on hardly anything shows through.
    static var opacity: Double { 0.8 }

    let fill: Color
    let shape: S
    @Environment(\.dsTheme) private var theme

    var body: some View {
        // A fill that is see-through itself lies over the page's colour first.
        shape.fill(theme.colors.bg).overlay { shape.fill(fill) }
            .compositingGroup()
            .opacity(Self.opacity)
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
        return with(colors: colors.replacing([.surface: wash, .surfaceRaised: wash, .surfaceSunken: wash]), isOnGlass: true)
    }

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
