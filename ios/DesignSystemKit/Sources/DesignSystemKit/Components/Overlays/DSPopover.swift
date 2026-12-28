import SwiftUI

/// A small panel next to the element that opened it. This is the open panel beside its `anchor`, in place. Screens open
/// one from any view with `dsPopover(isPresented:)`.
public struct DSPopover<Anchor: View, Content: View>: View {
    public typealias Edge = DSPopoverEdge
    public typealias Align = DSPopoverAlign

    private let label: String
    private let edge: Edge
    private let align: Align
    private let anchor: Anchor
    private let content: Content
    @State private var place = CGRect.zero
    @Environment(\.dsTheme) private var theme

    /// `label` names the panel for VoiceOver.
    public init(
        _ label: String, edge: Edge = .below, align: Align = .start, @ViewBuilder anchor: () -> Anchor, @ViewBuilder content: () -> Content
    ) {
        self.label = label
        self.edge = edge
        self.align = align
        self.anchor = anchor()
        self.content = content()
    }

    public var body: some View {
        VStack(alignment: align.horizontal, spacing: theme.popoverGap) {
            if edge == .above { panel }
            anchor.onGeometryChange(for: CGRect.self) { $0.frame(in: .named(popoverSpace)) } action: { place = $0 }
            if edge == .below { panel }
        }
        .coordinateSpace(.named(popoverSpace))
    }

    private var panel: some View { DSPopoverPanel(label: label, anchor: place, space: .named(popoverSpace)) { content } }

}

private let popoverSpace = "dsPopover"

public enum DSPopoverEdge: String, CaseIterable, Sendable { case below, above }

/// Which part of the panel lines up with the same part of the anchor, in the reading direction.
public enum DSPopoverAlign: String, CaseIterable, Sendable {
    case start, center, end

    fileprivate var horizontal: HorizontalAlignment {
        switch self {
        case .start: .leading
        case .center: .center
        case .end: .trailing
        }
    }

    fileprivate var placement: DSAnchoredPlacement.Alignment {
        switch self {
        case .start: .start
        case .center: .center
        case .end: .end
        }
    }
}

public extension View {
    /// Opens a Popover next to this view, usually its button. Escape, a tap outside and a scroll close it. It goes to the
    /// other edge when it does not fit on its own. `dismissLabel` is what VoiceOver reads for the area outside.
    func dsPopover(
        isPresented: Binding<Bool>, label: String, edge: DSPopoverEdge = .below, align: DSPopoverAlign = .start, dismissLabel: String? = nil,
        @ViewBuilder content: @escaping () -> some View
    ) -> some View {
        modifier(DSPopoverPresenter(isPresented: isPresented, label: label, edge: edge, align: align, dismissLabel: dismissLabel, panel: content))
    }
}

private struct DSPopoverPresenter<Panel: View>: ViewModifier {
    @Binding var isPresented: Bool
    let label: String
    let edge: DSPopoverEdge
    let align: DSPopoverAlign
    let dismissLabel: String?
    @ViewBuilder let panel: () -> Panel
    @State private var anchor = CGRect.zero

    func body(content: Content) -> some View {
        let anchor = anchor
        content
            .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { self.anchor = $0 }
            .modifier(DSOverlayPresenter(isPresented: $isPresented, speed: .quick, isInstantWhenReduced: true) {
                DSPopoverStage(label: label, edge: edge, align: align, anchor: anchor, dismissLabel: dismissLabel, onDismiss: { isPresented = false }, content: panel)
            })
    }
}

private struct DSPopoverStage<Content: View>: View {
    let label: String
    let edge: DSPopoverEdge
    let align: DSPopoverAlign
    /// In window coordinates.
    let anchor: CGRect
    let dismissLabel: String?
    let onDismiss: () -> Void
    @ViewBuilder let content: () -> Content
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection

    var body: some View {
        GeometryReader { area in
            let origin = area.frame(in: .global).origin
            let place = anchor.offsetBy(dx: -origin.x, dy: -origin.y)
            let placement = DSAnchoredPlacement(
                edge: edge == .above ? .top : .bottom, alignment: align.placement, gap: theme.popoverGap, margin: theme.space.screen,
                isRightToLeft: layoutDirection == .rightToLeft
            )
            DSOverlayLayer(
                scrim: .clear, alignment: .topLeading, transition: .opacity, onTapOutside: onDismiss, onEscape: onDismiss,
                dismissLabel: dismissLabel, closesOnDrag: true, isInstantWhenReduced: true
            ) {
                DSAnchoredRoomLayout(placement: placement, anchor: place) {
                    DSPopoverPanel(label: label, anchor: anchor, space: .global, content: content)
                        .environment(\.dsScrollRoom, placement.room(anchor: place, in: CGRect(origin: .zero, size: area.size)))
                }
            }
        }
    }
}

private extension DSTheme {
    var popoverHasArrow: Bool { component("popover").option("arrow") == "true" }
    var popoverGap: CGFloat { popoverHasArrow ? space.md : space.xs }
}

private struct DSPopoverPanel<Content: View>: View {
    let label: String
    /// The element it belongs to, in `space`. The arrow points at its middle.
    let anchor: CGRect
    let space: CoordinateSpace
    @ViewBuilder let content: () -> Content
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom
    @Environment(\.layoutDirection) private var layoutDirection

    var body: some View {
        let isGlass = theme.component("popover").isGlass("material", in: glassRoom)
        let style = theme.component("popover")
        let fill = theme.grounds.fill(.raised, stroke: style.stroke("stroke"))
        let radius = style.radius("radius")
        DSHug(maxWidth: theme.size.touch * 7) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) { content() }.fixedSize(horizontal: false, vertical: true).padding(style.space("pad"))
                    .dsReadsFromTop(label)
            }
            .scrollBounceBehavior(.basedOnSize)
        }
        .clipShape(dsShape(radius))
        .foregroundStyle(fill.content)
        .environment(\.dsContentColor, fill.content)
        .dsOnGlass(isGlass)
        .background {
            GeometryReader { panel in
                let shape = DSPopoverShape(radius: radius, tip: tip(panel.frame(in: space)))
                if isGlass {
                    Color.clear.dsGlass(true, fill: DSGlassFill(fill.background, holds: .words), in: shape).dsGlassStaysBehind()
                } else {
                    ZStack {
                        if let background = fill.background { shape.fill(background) }
                        // Half of a line twice as wide, so it lies inside the edge.
                        if let border = fill.border { shape.stroke(border, lineWidth: fill.borderWidth * 2).clipShape(shape) }
                    }
                    .dsShadow(style.elevation("elevation"), shape)
                }
            }
            .accessibilityHidden(true)
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }

    private func tip(_ panel: CGRect) -> DSPopoverShape.Tip? {
        guard theme.popoverHasArrow else { return nil }
        return DSPopoverShape.Tip(
            x: layoutDirection == .rightToLeft ? panel.maxX - anchor.midX : anchor.midX - panel.minX,
            side: theme.space.md, isOnTop: anchor.midY < panel.midY
        )
    }
}

/// A rounded box with a corner of a square standing out of one edge.
struct DSPopoverShape: Shape {
    struct Tip: Equatable {
        /// Of its point, from the start of the box.
        let x: CGFloat
        /// Of the square.
        let side: CGFloat
        let isOnTop: Bool
    }

    let radius: CGFloat
    let tip: Tip?

    func path(in rect: CGRect) -> Path {
        let box = dsShape(radius).path(in: rect)
        guard let tip else { return box }
        let reach = tip.side * 0.5.squareRoot()
        let round = min(radius, rect.height / 2)
        let x = rect.minX + min(max(tip.x, round + reach), max(round + reach, rect.width - round - reach))
        let edge = tip.isOnTop ? rect.minY : rect.maxY, out = tip.isOnTop ? -reach : reach
        let corner = Path { path in
            // It starts inside the box, so the two become one outline.
            path.move(to: CGPoint(x: x - reach, y: edge))
            path.addLine(to: CGPoint(x: x, y: edge + out))
            path.addLine(to: CGPoint(x: x + reach, y: edge))
            path.addLine(to: CGPoint(x: x, y: edge - out))
            path.closeSubpath()
        }
        return box.union(corner)
    }
}
