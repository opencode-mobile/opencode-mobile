import SwiftUI

/// One row of a List Group. `DSListRowBuilder` makes them; there is no need to name this type.
public struct DSListRow {
    let content: AnyView
}

/// Turns every view, and every element of a `ForEach` or `for` loop, into one row.
@resultBuilder
public enum DSListRowBuilder {
    public static func buildExpression(_ row: some View) -> [DSListRow] { [DSListRow(content: AnyView(row))] }

    public static func buildExpression<Data: RandomAccessCollection>(_ rows: ForEach<Data, some Hashable, some View>) -> [DSListRow] {
        rows.data.map { DSListRow(content: AnyView(rows.content($0))) }
    }

    public static func buildBlock(_ rows: [DSListRow]...) -> [DSListRow] { rows.flatMap(\.self) }
    public static func buildArray(_ rows: [[DSListRow]]) -> [DSListRow] { rows.flatMap(\.self) }
    public static func buildOptional(_ rows: [DSListRow]?) -> [DSListRow] { rows ?? [] }
    public static func buildEither(first rows: [DSListRow]) -> [DSListRow] { rows }
    public static func buildEither(second rows: [DSListRow]) -> [DSListRow] { rows }
    public static func buildLimitedAvailability(_ rows: [DSListRow]) -> [DSListRow] { rows }
}

/// A set of rows shown as one block, with an optional header and footer. Every view in `rows` is one
/// row: a List Item, a Key Value Row or a view of your own. Rows are told apart by their place, so it is
/// for short, settled lists.
public struct DSListGroup: View {
    private enum Container: String, CaseIterable { case card, plain, inset }
    private enum Separator: String, CaseIterable { case divider, none, gap }

    private let header: String?
    private let footer: String?
    private let look: DSListGroupLook?
    private let rows: [DSListRow]
    @Environment(\.dsTheme) private var theme

    public init(header: String? = nil, footer: String? = nil, look: DSListGroupLook? = nil, @DSListRowBuilder rows: () -> [DSListRow]) {
        self.header = header
        self.footer = footer
        self.look = look
        self.rows = rows()
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: theme.space.sm) {
            if let header { DSSectionHeader(header) }
            block
            if let footer {
                DSText(footer, role: .caption, tone: .muted)
                    .padding(.horizontal, theme.component("sectionHeader").space("padX"))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(header ?? "")
    }

    /// Separators between the rows, and the container around them or around each one.
    /// The same views in every style, so a row keeps its state and the keyboard's focus when the style changes.
    private var block: some View {
        let style = theme.component("listGroup", look: look)
        let container = style.option("container", as: Container.self)
        let separator = style.option("separator", as: Separator.self)
        let box = box(container, style)
        // The radius inside the border.
        let corner = box.map { max(0, $0.radius - $0.fill.borderWidth) } ?? 0
        // Each row is a block of its own.
        let isApart = separator == .gap
        return VStack(spacing: isApart ? theme.space.xs : 0) {
            ForEach(rows.indices, id: \.self) { index in
                if separator == .divider, index > 0 { DSDivider(color: style.separatorColor) }
                row(index, corner: corner, hasEdges: box != nil)
                    .coordinateSpace(isApart ? .dsRowBlock : .named("dsRowInBlock"))
                    .modifier(DSGroupBox(box: isApart ? box : nil))
            }
        }
        .coordinateSpace(isApart ? .named("dsRowsApart") : .dsRowBlock)
        // An inset block holds its rows off its own edge.
        .padding(container == .inset && !isApart ? theme.space.xs : 0)
        .modifier(DSGroupBox(box: isApart ? nil : box))
    }

    private func box(_ container: Container, _ style: DSComponentStyle) -> DSBox? {
        let stroke = style.stroke("stroke")
        let radius = style.radius("radius")
        return switch container {
        case .card: DSBox(theme.grounds.fill(style.fill("fill"), stroke: stroke), radius: radius, elevation: style.elevation("elevation"))
        case .inset: DSBox(theme.grounds.fill(.sunken, stroke: stroke), radius: radius)
        case .plain: nil
        }
    }

    private func row(_ index: Int, corner: CGFloat, hasEdges: Bool) -> some View {
        rows[index].content.frame(maxWidth: .infinity, alignment: .leading)
            .environment(\.dsGroupCorner, corner)
            .environment(\.dsGroupHasEdges, hasEdges)
            .environment(\.dsRowGround, ground)
    }

    private var ground: Color? {
        let style = theme.component("listGroup", look: look)
        return switch style.option("container", as: Container.self) {
        case .card: theme.grounds.fill(style.fill("fill")).background
        case .inset: theme.grounds.colors.surfaceSunken
        case .plain: nil
        }
    }
}

/// The container with its content inside the border, or nothing. The content stays the same view with and without one, so
/// a change of style does not take the keyboard's focus from it.
struct DSGroupBox: ViewModifier {
    let box: DSBox?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor

    func body(content: Content) -> some View {
        content.padding(box?.fill.borderWidth ?? 0).dsBox(box ?? DSBox(.plain(contentColor ?? theme.colors.text), radius: 0))
    }
}

extension EnvironmentValues {
    /// The corner radius of the List Group this view is a row of. Nil outside a group.
    @Entry var dsGroupCorner: CGFloat?
    /// Whether the group this view is a row of draws a card or an inset block around its rows.
    @Entry var dsGroupHasEdges = false
}

/// Where a row's content starts, from List Item's `padX`. A fill clears its content by at least a small step.
/// With less padding than that the content keeps its place and the fill reaches out.
struct DSRowInsets {
    /// From the edge of the fill to the content.
    let content: CGFloat
    /// How far the fill reaches out past the row. Inside a card it would leave the card, so the content moves in.
    let outset: CGFloat

    init(content: CGFloat, outset: CGFloat) {
        self.content = content
        self.outset = outset
    }

    init(_ theme: DSTheme, look: DSListItemLook? = nil, hasEdges: Bool) {
        let padding = theme.component("listItem", look: look).space("padX")
        content = max(padding, theme.space.sm)
        outset = hasEdges ? 0 : content - padding
    }
}

private extension CoordinateSpaceProtocol where Self == NamedCoordinateSpace {
    /// The rows that share one shape: a whole group, or a single row when the rows are apart.
    static var dsRowBlock: NamedCoordinateSpace { .named("dsRowBlock") }
}

/// Gives a row's corners to `content`: the first row of a block rounds its top ones and the last row
/// its bottom ones. A row finds its place by comparing its bounds with the block's.
struct DSRowCornerReader<Content: View>: View {
    /// The radius of every corner of a row that is on the page or in a plain group.
    let freeRadius: CGFloat
    @ViewBuilder let content: (RectangleCornerRadii) -> Content
    @Environment(\.dsGroupCorner) private var groupCorner
    @Environment(\.dsGroupHasEdges) private var groupHasEdges

    var body: some View {
        GeometryReader { row in
            if groupHasEdges, let groupCorner {
                content(.dsRow(groupCorner, height: row.size.height, block: row.bounds(of: .dsRowBlock)))
            } else {
                let radius = min(freeRadius, row.size.height / 2)
                content(RectangleCornerRadii(topLeading: radius, bottomLeading: radius, bottomTrailing: radius, topTrailing: radius))
            }
        }
    }
}

extension RectangleCornerRadii {
    /// `block` is in the row's own coordinates. Without one the row is square.
    static func dsRow(_ radius: CGFloat, height: CGFloat, block: CGRect?) -> RectangleCornerRadii {
        guard let block else { return RectangleCornerRadii() }
        // Half a point forgives rounding to the pixel grid.
        let top = block.minY > -0.5 ? radius : 0
        let bottom = block.maxY < height + 0.5 ? radius : 0
        return RectangleCornerRadii(topLeading: top, bottomLeading: bottom, bottomTrailing: bottom, topTrailing: top)
    }
}
