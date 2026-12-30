import DesignSystemKit
import SwiftUI

/// Something centred that takes a share of the content width.
struct ScreenInset<Content: View>: View {
    let share: CGFloat
    @ViewBuilder let content: Content

    var body: some View {
        ShareLayout(share: share) { content }
    }
}

private struct ShareLayout: Layout {
    let share: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions().width
        return CGSize(width: width, height: subviews[0].sizeThatFits(ProposedViewSize(width: width * share, height: nil)).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(
            at: CGPoint(x: bounds.midX, y: bounds.minY),
            anchor: .top,
            proposal: ProposedViewSize(width: bounds.width * share, height: bounds.height)
        )
    }
}

/// Parts of a page that each start with a header.
struct ScreenBlocks<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View { VStack(alignment: .leading, spacing: theme.space.xl) { content } }
}

extension Color {
    /// A colour of a picture or of an app's own, not of the style: `0xE4572E`.
    init(drawn hex: Int) {
        self.init(.sRGB, red: Double(hex >> 16 & 0xFF) / 255, green: Double(hex >> 8 & 0xFF) / 255, blue: Double(hex & 0xFF) / 255)
    }
}

extension DSImageSource {
    /// A picture of a sample screen, from `Drawings.xcassets`.
    static func drawing(_ name: String) -> DSImageSource { .image(Image(name)) }
}

/// Cards that scroll sideways to both edges of the page. A `width` for words grows with the text, up to the width of the page.
struct ScreenCarousel<Page: View>: View {
    let label: String
    let width: DSCarouselItemWidth
    let growsWithText: Bool
    let itemHeight: CGFloat?
    let count: Int
    let page: (Int) -> Page
    /// Of a hundred: one of a unit would be rounded to a pixel.
    @ScaledMetric(relativeTo: .body) private var percent: CGFloat = 100

    init(
        _ label: String, width: DSCarouselItemWidth, growsWithText: Bool = false, itemHeight: CGFloat? = nil, count: Int,
        @ViewBuilder page: @escaping (Int) -> Page
    ) {
        self.label = label
        self.width = width
        self.growsWithText = growsWithText
        self.itemHeight = itemHeight
        self.count = count
        self.page = page
    }

    private var itemWidth: DSCarouselItemWidth {
        if growsWithText, case let .units(units) = width { .units(units * max(100, percent) / 100) } else { width }
    }

    var body: some View {
        DSEdgeToEdge(kind: .scroll) {
            DSCarousel(
                kind: .peek, itemWidth: itemWidth, heights: itemHeight == nil ? .own : .equal, itemHeight: itemHeight, count: count,
                accessibilityLabel: label, page: page
            )
        }
    }
}
