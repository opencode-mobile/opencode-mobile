import DesignSystemKit
import SwiftUI

/// Picks the style of the whole playground.
struct StyleChips: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        DSChips(
            model.library.styles.map { DSInputOption($0.id, label: $0.name) },
            selection: Binding { model.style.id } set: { id in
                if let style = model.library.styles.first(where: { $0.id == id }) { model.select(style) }
            },
            accessibilityLabel: "Style"
        )
    }
}

/// The vertical scroll every page sits in, with the page margins.
struct PageScroll<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme
    @State private var position = ScrollPosition()
    @State private var height: CGFloat = 0

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: theme.space.xl) { content }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.vertical, theme.space.screen)
                .dsScreenInset()
        }
        .scrollPosition($position)
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
        .onChange(of: height) { position.scrollTo(y: height * CGFloat(model.startScreenful)) }
    }
}

/// Lays views out in a row and wraps to the next line.
struct WrapLayout: Layout {
    let spacing: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let rows = rows(subviews, width: proposal.width ?? .infinity)
        let height = rows.map(\.height).reduce(0, +) + spacing * CGFloat(max(0, rows.count - 1))
        return CGSize(width: proposal.width ?? rows.map(\.width).max() ?? 0, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var y = bounds.minY
        for row in rows(subviews, width: bounds.width) {
            var x = bounds.minX
            for index in row.indices {
                let size = subviews[index].sizeThatFits(ProposedViewSize(width: bounds.width, height: nil))
                subviews[index].place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
                x += size.width + spacing
            }
            y += row.height + spacing
        }
    }

    private struct Row {
        var indices: [Int] = []
        var width: CGFloat = 0
        var height: CGFloat = 0
    }

    private func rows(_ subviews: Subviews, width: CGFloat) -> [Row] {
        var rows = [Row()]
        for index in subviews.indices {
            let size = subviews[index].sizeThatFits(ProposedViewSize(width: width, height: nil))
            if !rows[rows.count - 1].indices.isEmpty, rows[rows.count - 1].width + spacing + size.width > width { rows.append(Row()) }
            var row = rows.removeLast()
            row.width += (row.indices.isEmpty ? 0 : spacing) + size.width
            row.height = max(row.height, size.height)
            row.indices.append(index)
            rows.append(row)
        }
        return rows
    }
}
