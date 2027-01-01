import SwiftUI

/// The outline every component uses for a radius from the style.
public func dsShape(_ radius: CGFloat) -> DSBoxShape { DSBoxShape(radius: radius) }

/// A component's container: fill, border, corner radius and shadow. Only a filled box has a shadow,
/// so an `outline`, `ghost` or `underline` fill drops the elevation.
public struct DSBox: Sendable {
    public private(set) var fill: DSFillStyle
    public private(set) var radius: CGFloat
    public private(set) var elevation: DSElevation
    /// Cuts the content to the shape, for rows and pictures that touch the edge.
    public let clipsContent: Bool
    /// Edges whose corners are square, where the box joins its neighbour.
    public var squareEdges: Edge.Set = []
    /// Corners that differ, such as those of a bubble in a group. They take the place of `radius`.
    var corners: RectangleCornerRadii?
    /// Those are arcs, and not the usual corners.
    var hasArcs = false
    /// The fill ends exactly where the content does, between two pixels too. A view behind the content, as it is otherwise, ends on a whole one.
    var fillsExactly = false
    /// It is as wide as it is high. SwiftUI rounds its own circle to pixels as it does no other shape, so the fill is one.
    var isCircle = false
    /// Its line is dashed.
    var isDashed = false
    /// Its line lies half on each side of the edge, not inside it.
    var hasLineOnEdge = false
    /// False for a box that floats over a page and lets a tap through to it.
    public let takesTaps: Bool
    /// Drawn as the system's glass. The room for the line stays, so nothing moves.
    var isGlass: Bool { glass == true }
    /// Nil for a box that never is glass.
    private(set) var glass: Bool?
    private(set) var glassFill: DSGlassFill?
    /// How far the fill stays inside the edges.
    var fillInset: CGFloat = 0
    /// Lies under the fill inside glass, so that nothing of the glass shows through, and over a page or a picture.
    var ground: Color?
    /// Its fill lets a picture through, as the style asks.
    private(set) var isHalved = false
    /// A quiet button, which has no fill over a page either. See `DSOver`.
    var isBare = false

    public init(_ fill: DSFillStyle, radius: CGFloat, elevation: DSElevation = .none, clipsContent: Bool = false, takesTaps: Bool = true) {
        self.fill = fill
        self.radius = radius
        self.elevation = fill.background == nil ? .none : elevation
        self.clipsContent = clipsContent
        self.takesTaps = takesTaps
    }

    /// The same box, no rounder than one that is this tall. A pill round one line of text keeps its corners when it gets a second one, where
    /// rounder ones would cut into the words: "A pill round several lines" in the spec.
    func round(oneLine height: CGFloat) -> DSBox {
        var box = self
        box.radius = Self.radius(radius, oneLine: height)
        return box
    }

    /// Layout rounds a height to pixels, so half a unit more: one line has to come out as before.
    static func radius(_ radius: CGFloat, oneLine height: CGFloat) -> CGFloat { min(radius, height / 2 + 0.5) }

    /// The same box with its fill at half its strength.
    var halved: DSBox {
        guard let background = fill.background else { return self }
        var box = filled(background.opacity(0.5))
        box.isHalved = true
        return box
    }

    func pressed(_ look: DSPressLook) -> DSBox {
        var box = look.ground.map(filled) ?? self
        if let line = look.line, box.fill.border != nil { box.fill.border = line }
        return box
    }

    func withContent(_ content: Color) -> DSBox {
        var box = self
        box.fill.content = content
        return box
    }

    func filled(_ background: Color) -> DSBox {
        var box = self
        box.fill.background = background
        return box
    }

    /// The words in `ink`, and then the words, the ground and the line each at this strength.
    func faint(_ ink: Color, _ strength: CGFloat) -> DSBox {
        var box = self
        (box.fill.content, box.fill.background, box.fill.border) = (ink.opacity(strength), fill.background?.opacity(strength), fill.border?.opacity(strength))
        return box
    }

    /// This box as glass, with its fill see-through and without a line or a shadow of its own, or the same box as its fallback.
    /// What it holds decides how strong the fill is, unless the style says it itself.
    func glass(_ isGlass: Bool, holds content: DSGlassContent, strength: CGFloat? = nil) -> DSBox {
        var box = self
        box.glass = isGlass
        box.glassFill = isGlass ? DSGlassFill(fill.background, holds: content, strength: strength) : nil
        if isGlass { (box.fill.background, box.fill.border, box.elevation) = (nil, nil, .none) }
        return box
    }
}

extension DSBox {
    /// The same box where it keeps a solid fill of its own inside glass: a field, an empty Checkbox or Radio. `theme` is the one
    /// around it. Its fill has to come from `offGlass`.
    func solid(in theme: DSTheme) -> DSBox {
        var box = self
        box.ground = theme.isOnGlass ? theme.colors.bg : nil
        return box
    }
}

public extension View {
    /// Draws the container behind and around this view. Pressable components use `.buttonStyle(.dsPressable(box))` instead.
    func dsBox(_ box: DSBox) -> some View { modifier(DSBoxModifier(box: box, isPressed: false, hovers: false)) }

    /// Draws the spec's shadow of `shape` behind this view.
    func dsShadow(_ elevation: DSElevation, _ shape: some Shape) -> some View {
        background { DSShadow(elevation: elevation, shape: shape) }
    }
}

private struct DSShadow<S: Shape>: View {
    let elevation: DSElevation
    let shape: S
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection

    var body: some View {
        if !elevation.isNone {
            // A CSS blur of `b` is a Gaussian with half that radius.
            shape.fill(theme.colors.shadow.opacity(elevation.opacity))
                .blur(radius: elevation.blur / 2)
                // The light stays where it is, and an offset would turn round.
                .offset(x: layoutDirection == .rightToLeft ? -elevation.x : elevation.x, y: elevation.y)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
    }
}

struct DSBoxModifier: ViewModifier {
    let box: DSBox
    let isPressed: Bool
    var look = DSPressLook()
    /// False for a part of a control that shrinks as a whole.
    var scales = true
    /// It lies over the box's own line, and is part of its glass, which would cover it.
    var mark: DSCornerMark?
    /// Whether it answers a pointer that rests over it.
    var hovers = true
    /// See `DSPressableStyle.framesWords`. To ask for the pointer, or a tint of no strength, would widen the frame.
    var framesWords = false
    @State private var isUnderPointer = false
    @DSPointer private var pointer
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.dsOver) private var over

    func body(content: Content) -> some View {
        let shape = DSBoxShape(radius: box.radius, squareEdges: box.squareEdges, corners: box.corners, hasArcs: box.hasArcs).like(theme)
        let own = isPressed ? box.pressed(look) : box
        let box = theme.settled(over.map { own.over($0, in: theme) } ?? own), rest = theme.inside(box)
        let elevation = theme.isWash(box.fill.background) ? .none : box.elevation
        let isHovered = isUnderPointer && hovers && pointer.canRest && rest.isOnGlass && !isPressed
        let canBeExact = theme.drawsAsSystem && box.fillsExactly && box.takesTaps
        let isExact = canBeExact && box.ground == nil && box.fillInset == 0 && box.fill.background != nil
        let sinks = isPressed && theme.sinks(elevation)
        // Over what it holds a tint is a wash of the text's colour. On glass it stays under it.
        let isOver = theme.state.pressPlace == .over && !look.isUnder && !rest.isOnGlass, hasTint = isPressed && !sinks && look.hasTint
        content
            .underline(box.fill.isUnderlined)
            .foregroundStyle(box.fill.content)
            .environment(\.dsContentColor, box.fill.content)
            .environment(\.dsGlyphSide, nil)
            .environment(\.dsGlyphInk, nil)
            .dsStands(in: box, isPressed: isPressed, isHovered: isHovered)
            .environment(\.dsOver, nil)
            .background {
                ZStack {
                    if let ground = box.ground { DSBoxFill(color: ground, shape: shape, isCircle: box.isCircle) }
                    if !isExact, let background = box.fill.background { DSBoxFill(color: background, shape: shape, isCircle: box.isCircle) }
                    // On glass a press is a wash.
                    DSBoxFill(color: framesWords && !(hasTint && !isOver) ? .clear : rest.isOnGlass ? theme.colors.text : box.fill.content, shape: shape, isCircle: box.isCircle)
                        .modifier(DSTintStrength(strength: hasTint && !isOver ? rest.pressStrength : isHovered ? rest.hoverStrength : 0, limit: rest.pressStrength))
                }
                .padding(box.fillInset)
                .allowsHitTesting(box.takesTaps)
                .accessibilityHidden(true)
            }
            .modifier(DSExactFill(color: isExact ? box.fill.background : nil, shape: shape))
            .modifier(DSBoxClip(shape: box.clipsContent ? shape : nil))
            .overlay {
                if let border = box.fill.border {
                    shape.inset(by: box.hasLineOnEdge ? -box.fill.borderWidth / 2 : 0)
                        .strokeBorder(border, style: StrokeStyle(lineWidth: box.fill.borderWidth, dash: box.isDashed ? [box.fill.borderWidth * 4, box.fill.borderWidth * 3] : []))
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                }
            }
            .modifier(DSPressOver(isOn: isOver && hovers && look.hasTint, strength: hasTint ? rest.pressStrength : 0, shape: shape, isCircle: box.isCircle))
            .dsBadge(mark)
            // Outside the clip, which would cut off its rim.
            .dsGlass(box.glass, fill: box.glassFill, in: shape, isExact: canBeExact)
            .animation(DSPressMotion.move(theme.motion, reducesMotion: reducesMotion), value: isHovered)
            .modifier(DSPressTint(isPressed: isPressed, isOn: look.move == nil))
            .dsShadow(sinks ? .none : elevation, shape)
            .offset(x: sinks ? layoutDirection == .rightToLeft ? -elevation.x : elevation.x : 0, y: sinks ? elevation.y : 0)
            .modifier(DSPressStrength(strength: look.strength, isPressed: isPressed))
            .modifier(DSPressScale(isPressed: isPressed && scales, canPress: (hovers || look.isOfParts) && scales, own: look.scale, rest: look.rest))
            .modifier(DSPressMove(isPressed: isPressed, move: look.move))
            .modifier(DSSettles(rest: look.rest, move: look.settle))
            .dsAnswersPointer(hovers, in: shape, highlights: !rest.isOnGlass, isUnder: framesWords ? nil : $isUnderPointer)
    }
}

/// What something lies over that must not show through it. What stands in it is on its own fill, and no longer over anything.
enum DSOver { case page, picture }

extension EnvironmentValues {
    /// Set in a floating place of a Screen Scaffold and on a picture.
    @Entry var dsOver: DSOver?
}

extension DSBox {
    /// See `fillsExactly`.
    var filledExactly: DSBox {
        var box = self
        box.fillsExactly = true
        return box
    }

    /// The same box with a fill that hides what it lies over. Glass stays glass. Over a page a quiet button stays bare; on a
    /// picture nothing does.
    func over(_ over: DSOver, in theme: DSTheme) -> DSBox {
        guard !isGlass, ground == nil, !(isHalved && over == .picture) else { return self }
        let colors = theme.offGlass.grounds.colors
        guard let background = fill.background else {
            return over == .picture ? filled(colors.surface) : isBare ? self : filled(colors.bg)
        }
        guard background.resolve(in: EnvironmentValues()).opacity < 1 else { return self }
        var box = self
        box.ground = colors.bg
        return box
    }
}

extension DSTheme {
    /// How strong the press tint is on something that does not sink. The spec has its own value for `sink` without a shadow.
    var flatPressOverlay: Double { state.press == .sink ? 0.12 : state.pressedOverlay }
    /// The same for what stands on glass too, where it is a wash whatever the style says.
    var pressStrength: Double { wash?.adding(.most) ?? flatPressOverlay }
    /// How strong the wash under a pointer is on glass: half way from the one that is there to that of a press.
    var hoverStrength: Double { wash.map { $0.adding($0.hovered) } ?? 0 }
    /// Whether something with this shadow goes down into it when pressed, and then has no tint.
    func sinks(_ elevation: DSElevation) -> Bool { state.press == .sink && !pressIsOnlyTint && !elevation.isNone }
    /// The size of something pressed.
    var pressScale: CGFloat { state.press == .scale && !pressIsOnlyTint ? motion.pressScale : 1 }
}

extension DSTheme {
    /// `pixels: system`: an edge or a text between two pixels ends where the platform's own views end it, so nothing that changes nothing goes
    /// round a component. For the others what is there stays: a clip or a scale of that kind still moves some of theirs by a pixel.
    var drawsAsSystem: Bool { style.hasSystemPixels }
}

/// Where a style draws as the system and does not shrink what is pressed, there is no scale at all: one of 1 still changes how a text between
/// two pixels is rounded.
struct DSPressScale: ViewModifier {
    let isPressed: Bool
    var canPress = true
    var own: CGFloat?
    var rest: CGFloat?
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        if canPress && theme.state.press == .scale || own != nil || rest != nil || !theme.drawsAsSystem {
            content.scaleEffect(isPressed ? own ?? theme.pressScale : rest ?? 1)
        } else {
            content
        }
    }
}

/// The tint comes at once and leaves over `quick`, unless the component moves its whole press in a way of its own.
private struct DSPressTint: ViewModifier {
    let isPressed: Bool
    let isOn: Bool

    func body(content: Content) -> some View { if isOn { content.dsAnimatesTint(isPressed) } else { content } }
}

private struct DSPressMove: ViewModifier {
    let isPressed: Bool
    let move: Animation?
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    func body(content: Content) -> some View {
        if let move { content.animation(reducesMotion ? nil : move, value: isPressed) } else { content.dsAnimates(.quick, value: isPressed) }
    }
}

/// `pressPlace: over`: the tint lies over the content and the line.
private struct DSPressOver: ViewModifier {
    let isOn: Bool
    let strength: Double
    let shape: DSBoxShape
    var isCircle = false
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        if isOn {
            content.overlay { DSBoxFill(color: theme.colors.text.opacity(strength), shape: shape, isCircle: isCircle).allowsHitTesting(false).accessibilityHidden(true) }
        } else {
            content
        }
    }
}

private struct DSPressStrength: ViewModifier {
    let strength: CGFloat?
    let isPressed: Bool

    func body(content: Content) -> some View { if let strength { content.opacity(isPressed ? strength : 1) } else { content } }
}

private struct DSSettles: ViewModifier {
    let rest: CGFloat?
    let move: Animation?
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    func body(content: Content) -> some View { if rest != nil { content.animation(reducesMotion ? nil : move, value: rest) } else { content } }
}

/// See `DSBox.isCircle`.
struct DSBoxFill: View {
    let color: Color
    let shape: DSBoxShape
    let isCircle: Bool

    var body: some View { if isCircle { Circle().fill(color) } else { shape.fill(color) } }
}

private struct DSExactFill: ViewModifier {
    let color: Color?
    let shape: DSBoxShape

    func body(content: Content) -> some View { if let color { content.background(color, in: shape) } else { content } }
}

/// A clip that cuts nothing still changes how the shadow of something faded inside is drawn, so a style that draws as the system has none.
/// Whether a box clips is its component's, and stays.
private struct DSBoxClip: ViewModifier {
    let shape: DSBoxShape?
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        if shape != nil || !theme.drawsAsSystem { content.clipShape(DSOptionalClip(shape: shape)) } else { content }
    }
}

/// Clips to a shape, or to nothing, without changing the view's identity.
struct DSOptionalClip: Shape {
    let shape: DSBoxShape?

    func path(in rect: CGRect) -> Path {
        // Far enough out for a child's shadow or focus ring.
        shape?.path(in: rect) ?? Path(rect.insetBy(dx: -1000, dy: -1000))
    }
}
