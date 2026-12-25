import SwiftUI

/// A set of rows shown as one block, with an optional header and footer. Every view in `rows` is one
/// row: a List Item, a Key Value Row or a view of your own.
public struct DSListGroup<Rows: View>: View {
    private let header: String?
    private let footer: String?
    private let rows: Rows
    @Environment(\.dsTheme) private var theme

    public init(header: String? = nil, footer: String? = nil, @ViewBuilder rows: () -> Rows) {
        self.header = header
        self.footer = footer
        self.rows = rows()
    }

    public var body: some View {
        let block = DSGroupedRows(theme: theme)
        VStack(alignment: .leading, spacing: theme.space.sm) {
            if let header { DSSectionHeader(header) }
            _VariadicView.Tree(block) {
                // Rows take their environment from here. What the block sets around a single row does not reach it.
                rows.environment(\.dsGroupCorner, block.corner)
            }
            if let footer {
                DSText(footer, role: .caption, tone: .muted)
                    .padding(.horizontal, theme.component("sectionHeader").space("padX"))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(header ?? "")
    }
}

/// Puts the separators between the rows and the container around them, or around each one.
private struct DSGroupedRows: _VariadicView_UnaryViewRoot {
    private enum Container: String, CaseIterable { case card, plain, inset }
    private enum Separator: String, CaseIterable { case divider, none, gap }

    private let theme: DSTheme
    private let container: Container
    private let separator: Separator
    private let box: DSBox?

    init(theme: DSTheme) {
        let style = theme.component("listGroup")
        let stroke = style.stroke("stroke")
        let radius = style.radius("radius")
        self.theme = theme
        container = style.option("container", as: Container.self)
        separator = style.option("separator", as: Separator.self)
        box = switch container {
        case .card: DSBox(theme.fill(.surface, stroke: stroke), radius: radius, elevation: style.elevation("elevation"))
        case .inset: DSBox(theme.fill(.sunken, stroke: stroke), radius: radius)
        case .plain: nil
        }
    }

    /// The radius inside the border.
    var corner: CGFloat { box.map { max(0, $0.radius - $0.fill.borderWidth) } ?? 0 }

    func body(children: _VariadicView.Children) -> some View {
        if separator == .gap {
            VStack(spacing: theme.space.xs) {
                ForEach(children) { child in
                    row(child).coordinateSpace(.dsRowBlock).modifier(DSGroupBox(box: box))
                }
            }
        } else {
            VStack(spacing: 0) {
                ForEach(children) { child in
                    if separator == .divider, child.id != children.first?.id { DSDivider() }
                    row(child)
                }
            }
            .coordinateSpace(.dsRowBlock)
            // An inset block holds its rows off its own edge.
            .padding(container == .inset ? theme.space.xs : 0)
            .modifier(DSGroupBox(box: box))
        }
    }

    private func row(_ child: _VariadicView.Children.Element) -> some View {
        child.frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// The container with its content inside the border, or nothing.
private struct DSGroupBox: ViewModifier {
    let box: DSBox?

    func body(content: Content) -> some View {
        if let box { content.padding(box.fill.borderWidth).dsBox(box) } else { content }
    }
}

extension EnvironmentValues {
    /// The corner radius of the List Group this view is a row of. Nil outside a group.
    @Entry var dsGroupCorner: CGFloat?
}

private extension CoordinateSpaceProtocol where Self == NamedCoordinateSpace {
    /// The rows that share one shape: a whole group, or a single row when the rows are apart.
    static var dsRowBlock: NamedCoordinateSpace { .named("dsRowBlock") }
}

/// Gives a row's corners to `content`: the first row of a block rounds its top ones and the last row
/// its bottom ones. A row finds its place by comparing its bounds with the block's.
struct DSRowCornerReader<Content: View>: View {
    @ViewBuilder let content: (RectangleCornerRadii) -> Content
    @Environment(\.dsGroupCorner) private var radius

    var body: some View {
        GeometryReader { row in
            content(.dsRow(radius ?? 0, height: row.size.height, block: row.bounds(of: .dsRowBlock)))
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
