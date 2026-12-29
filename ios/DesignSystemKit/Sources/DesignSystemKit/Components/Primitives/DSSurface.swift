import SwiftUI

/// The container shape other components sit on. With an action it is pressable. The style's `pad` is round the content.
public struct DSSurface<Content: View>: View {
    public typealias Level = DSSurfaceLevel

    public typealias Corner = DSSurfaceCorner

    private let level: Level
    private let corner: Corner
    private let look: DSSurfaceLook?
    private let action: (() -> Void)?
    private let content: Content
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsCarouselItem) private var carouselItem

    public init(level: Level = .base, corner: Corner = .style, look: DSSurfaceLook? = nil, action: (() -> Void)? = nil, @ViewBuilder content: () -> Content) {
        self.level = level
        self.corner = corner
        self.look = look
        self.action = action
        self.content = content()
    }

    public var body: some View {
        Group {
            if let action {
                Button(action: action) { filling }.buttonStyle(.dsPressable(box))
            } else {
                filling.dsBox(box)
            }
        }
        .modifier(DSOutset(distance: theme.component("surface", look: look).space("outset")))
    }

    @ViewBuilder private var filling: some View {
        let part = padded.environment(\.dsCarouselItem, carouselItem.map { _ in .own })
        if carouselItem == .equal { part.fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading) } else { part }
    }

    /// Without content it is as large as its place, and has no padding.
    @ViewBuilder private var padded: some View {
        if Content.self == EmptyView.self { Color.clear } else { content.padding(theme.component("surface", look: look).space("pad")) }
    }

    private var box: DSBox {
        let style = theme.component("surface", look: look)
        let fill: DSFill = switch level {
        case .base: style.fill("fill")
        case .raised: .raised
        case .sunken: .sunken
        case .inverse: .inverse
        }
        return DSBox(
            theme.grounds.fill(fill, stroke: style.stroke("stroke")),
            radius: corner.step.map { theme.shape[$0] } ?? style.radius("radius"),
            elevation: level == .raised ? style.elevation("elevation") : .none
        )
    }
}

public enum DSSurfaceLevel: String, CaseIterable, Sendable { case base, raised, sunken, inverse }

/// The corners of one Surface. `style` keeps the style's own radius.
public enum DSSurfaceCorner: String, CaseIterable, Sendable {
    case style, none, xs, sm, md, lg, xl

    var step: DSRadiusStep? { DSRadiusStep(rawValue: rawValue) }
}
