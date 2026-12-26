import SwiftUI

/// The outline every component uses for a radius from the style.
public func dsShape(_ radius: CGFloat) -> DSBoxShape { DSBoxShape(radius: radius) }

/// A component's container: fill, border, corner radius and shadow. Only a filled box has a shadow,
/// so an `outline`, `ghost` or `underline` fill drops the elevation.
public struct DSBox: Sendable {
    public let fill: DSFillStyle
    public let radius: CGFloat
    public let elevation: DSElevation
    /// Cuts the content to the shape, for rows and pictures that touch the edge.
    public let clipsContent: Bool
    /// Edges whose corners are square, where the box joins its neighbour.
    public var squareEdges: Edge.Set = []
    /// False for a box that floats over a page and lets a tap through to it.
    public let takesTaps: Bool

    public init(_ fill: DSFillStyle, radius: CGFloat, elevation: DSElevation = .none, clipsContent: Bool = false, takesTaps: Bool = true) {
        self.fill = fill
        self.radius = radius
        self.elevation = fill.background == nil ? .none : elevation
        self.clipsContent = clipsContent
        self.takesTaps = takesTaps
    }
}

public extension View {
    /// Draws the container behind and around this view. Pressable components use `.buttonStyle(.dsPressable(box))` instead.
    func dsBox(_ box: DSBox) -> some View { modifier(DSBoxModifier(box: box, isPressed: false)) }

    /// Draws the spec's shadow of `shape` behind this view.
    func dsShadow(_ elevation: DSElevation, _ shape: some Shape) -> some View {
        background { DSShadow(elevation: elevation, shape: shape) }
    }
}

private struct DSShadow<S: Shape>: View {
    let elevation: DSElevation
    let shape: S
    @Environment(\.dsTheme) private var theme

    var body: some View {
        if !elevation.isNone {
            // A CSS blur of `b` is a Gaussian with half that radius.
            shape.fill(theme.colors.shadow.opacity(elevation.opacity))
                .blur(radius: elevation.blur / 2)
                .offset(x: elevation.x, y: elevation.y)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
    }
}

struct DSBoxModifier: ViewModifier {
    let box: DSBox
    let isPressed: Bool
    /// False for a part of a control that shrinks as a whole.
    var scales = true
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        let shape = DSBoxShape(radius: box.radius, squareEdges: box.squareEdges)
        let press = theme.state.press
        let sinks = isPressed && press == .sink && !box.elevation.isNone
        content
            .underline(box.fill.isUnderlined)
            .foregroundStyle(box.fill.content)
            .environment(\.dsContentColor, box.fill.content)
            .background {
                ZStack {
                    if let background = box.fill.background { shape.fill(background) }
                    shape.fill(box.fill.content).opacity(overlayOpacity(sinks: sinks))
                }
                .allowsHitTesting(box.takesTaps)
                .accessibilityHidden(true)
            }
            .clipShape(DSOptionalClip(shape: box.clipsContent ? shape : nil))
            .overlay {
                if let border = box.fill.border {
                    shape.strokeBorder(border, lineWidth: box.fill.borderWidth)
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                }
            }
            .dsShadow(sinks ? .none : box.elevation, shape)
            .offset(x: sinks ? box.elevation.x : 0, y: sinks ? box.elevation.y : 0)
            .scaleEffect(isPressed && scales ? theme.pressScale : 1)
    }

    private func overlayOpacity(sinks: Bool) -> Double {
        isPressed && !sinks ? theme.flatPressOverlay : 0
    }
}

extension DSTheme {
    /// How strong the press tint is on something that does not sink. The spec has its own value for `sink` without a shadow.
    var flatPressOverlay: Double { state.press == .sink ? 0.12 : state.pressedOverlay }
    /// The size of something pressed.
    var pressScale: CGFloat { state.press == .scale ? motion.pressScale : 1 }
}

/// Clips to a shape, or to nothing, without changing the view's identity.
private struct DSOptionalClip: Shape {
    let shape: DSBoxShape?

    func path(in rect: CGRect) -> Path {
        // Far enough out for a child's shadow or focus ring.
        shape?.path(in: rect) ?? Path(rect.insetBy(dx: -1000, dy: -1000))
    }
}
