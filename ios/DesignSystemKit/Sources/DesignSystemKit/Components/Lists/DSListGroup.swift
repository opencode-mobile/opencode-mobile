import SwiftUI

/// One row of a List Group. `DSListRowBuilder` makes them; there is no need to name this type.
public struct DSListRow {
    let content: AnyView
    /// What tells it apart from the others when rows are put in, taken out or moved. Nil for a row known by its place.
    var id: AnyHashable?
}

/// Turns every view, and every element of a `ForEach` or `for` loop, into one row.
@resultBuilder
public enum DSListRowBuilder {
    public static func buildExpression(_ row: some View) -> [DSListRow] { [DSListRow(content: AnyView(row))] }

    public static func buildExpression<Data: RandomAccessCollection>(_ rows: ForEach<Data, some Hashable, some View>) -> [DSListRow] {
        rows.data.map { DSListRow(content: AnyView(rows.content($0))) }
    }

    /// These rows are known by the ids of their elements.
    public static func buildExpression<Data: RandomAccessCollection>(_ rows: ForEach<Data, Data.Element.ID, some View>) -> [DSListRow]
        where Data.Element: Identifiable
    {
        rows.data.map { DSListRow(content: AnyView(rows.content($0)), id: $0.id) }
    }

    public static func buildBlock(_ rows: [DSListRow]...) -> [DSListRow] { rows.flatMap(\.self) }
    public static func buildArray(_ rows: [[DSListRow]]) -> [DSListRow] { rows.flatMap(\.self) }
    public static func buildOptional(_ rows: [DSListRow]?) -> [DSListRow] { rows ?? [] }
    public static func buildEither(first rows: [DSListRow]) -> [DSListRow] { rows }
    public static func buildEither(second rows: [DSListRow]) -> [DSListRow] { rows }
    public static func buildLimitedAvailability(_ rows: [DSListRow]) -> [DSListRow] { rows }
}

/// A set of rows shown as one block, with an optional header and footer. Every view in `rows` is one
/// row: a List Item, a Key Value Row or a view of your own. Rows from data with ids keep what they hold, such as focus,
/// when others come and go. All others are told apart by their place.
public struct DSListGroup: View {
    private enum Container: String, CaseIterable { case card, plain, inset }
    private enum Separator: String, CaseIterable { case divider, none, gap }
    private enum StrokePlace: String, CaseIterable { case beside, over, edge }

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

    /// One row for each element, known by its `id`. Two elements with the same one are an error.
    public init<Data: RandomAccessCollection>(
        _ data: Data, id: KeyPath<Data.Element, some Hashable>, header: String? = nil, footer: String? = nil, look: DSListGroupLook? = nil,
        @ViewBuilder row: (Data.Element) -> some View
    ) {
        self.header = header
        self.footer = footer
        self.look = look
        rows = data.map { DSListRow(content: AnyView(row($0)), id: $0[keyPath: id]) }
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

    /// The rows with what each is known by: its own id, or its place.
    private var placed: [(index: Int, id: AnyHashable)] { rows.indices.map { ($0, rows[$0].id ?? AnyHashable(DSRowPlace(index: $0))) } }

    /// Separators between the rows, and the container around them or around each one.
    /// The same views in every style, so a row keeps its state and the keyboard's focus when the style changes.
    private var block: some View {
        let style = theme.component("listGroup", look: look)
        let container = style.option("container", as: Container.self)
        let separator = style.option("separator", as: Separator.self)
        let box = box(container, style)
        // The radius inside the border, or of the block where the line lies on it.
        let corner = box.map { $0.clipsContent ? $0.radius : max(0, $0.radius - $0.fill.borderWidth) } ?? 0
        // Each row is a block of its own.
        let isApart = separator == .gap
        return VStack(spacing: isApart ? theme.space.xs : 0) {
            ForEach(placed, id: \.id) { index, _ in
                if separator == .divider, index > 0 { line(style) }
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
        case .card: card(style, radius: radius, stroke: stroke)
        case .inset: DSBox(theme.grounds.fill(.sunken, stroke: stroke), radius: radius)
        case .plain: nil
        }
    }

    /// The system's own divider is a pixel thick, and thicker at the large text sizes.
    @ViewBuilder private func line(_ style: DSComponentStyle) -> some View {
        if style.option("separatorStroke") == "system" {
            Divider().overlay(style.separatorColor.map { theme.colors[$0] } ?? theme.component("divider").color("color")).accessibilityHidden(true)
        } else {
            DSDivider(color: style.separatorColor)
        }
    }

    /// With `separator: gap` the line is always beside its row.
    private func card(_ style: DSComponentStyle, radius: CGFloat, stroke: CGFloat) -> DSBox {
        let place = style.option("separator", as: Separator.self) == .gap ? .beside : style.option("strokePlace", as: StrokePlace.self)
        var box = DSBox(
            theme.grounds.fill(style.fill("fill"), stroke: stroke), radius: radius, elevation: style.elevation("elevation"), clipsContent: place != .beside
        )
        box.hasLineOnEdge = place == .edge
        return box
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

/// Never equal to an id of the caller's, which may be a number too.
private struct DSRowPlace: Hashable { let index: Int }

/// The container with its content inside the border, or nothing. The content stays the same view with and without one, so
/// a change of style does not take the keyboard's focus from it.
struct DSGroupBox: ViewModifier {
    let box: DSBox?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor

    func body(content: Content) -> some View {
        // Rows that are cut to the shape begin at its edge, under the line.
        content.padding(box.map { $0.clipsContent ? 0 : $0.fill.borderWidth } ?? 0).dsBox(box ?? DSBox(.plain(contentColor ?? theme.colors.text), radius: 0))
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
