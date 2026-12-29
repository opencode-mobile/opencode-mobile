import SwiftUI

/// Pages or cards the user swipes through sideways. The row comes to rest with an item at its start, or at its end.
///
/// Inside a scrolling Edge to Edge it runs to both edges of the screen while its first item starts on the page's text edge.
public struct DSCarousel<Page: View>: View {
    /// `paged` shows one item across the whole width with a Page Indicator. In `peek` the next item shows
    /// at the edge, and `current` tells which one is first.
    public typealias Kind = DSCarouselKind
    public typealias ItemWidth = DSCarouselItemWidth
    public typealias Indicator = DSCarouselIndicator
    /// `equal` makes every item as tall as the tallest one, and a Card or a Surface fills it.
    public typealias Heights = DSCarouselHeights

    private let kind: Kind
    private let itemWidth: ItemWidth
    private let indicator: Indicator
    private let heights: Heights
    private let itemHeight: CGFloat?
    private let look: DSCarouselLook?
    private let count: Int
    private let label: String
    private let positionLabel: (Int) -> String
    private let page: (Int) -> Page
    private let outerCurrent: Binding<Int>?
    @State private var ownCurrent = 0
    /// The item to stay on while the sizes change, with another style or window. By itself SwiftUI goes back to the
    /// item at the start of the window, which at the end of the row is not the one that counts as first.
    @State private var held: Int?
    /// Counts the changes of size, which can also go back to where they were.
    @State private var changes = 0
    /// The row of items in the window it scrolls in, and how wide that is.
    @State private var row = CGRect.zero
    @State private var width: CGFloat = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsFillsCell) private var isInGrid
    @Environment(\.dsBleed) private var bleed
    @Environment(\.layoutDirection) private var layoutDirection

    /// - Parameters:
    ///   - itemWidth: For `peek`.
    ///   - indicator: Whether the Page Indicator of `paged` stands under the row, or on its pictures.
    ///   - itemHeight: The least height of the items, for `heights: .equal`.
    ///   - current: The place of the first item in view, from 0. The last item counts as first at the end of the row.
    ///   - positionLabel: Says a place in words for the indicator of `paged`, such as "Page 2 of 5".
    public init(
        kind: Kind = .paged,
        itemWidth: ItemWidth = .share(0.88),
        indicator: Indicator = .below,
        heights: Heights = .own,
        itemHeight: CGFloat? = nil,
        look: DSCarouselLook? = nil,
        count: Int,
        current: Binding<Int>? = nil,
        accessibilityLabel: String,
        positionLabel: @escaping (Int) -> String = { _ in "" },
        @ViewBuilder page: @escaping (Int) -> Page
    ) {
        self.kind = kind
        self.itemWidth = itemWidth
        self.indicator = indicator
        self.heights = heights
        self.itemHeight = itemHeight
        self.look = look
        self.count = count
        outerCurrent = current
        label = accessibilityLabel
        self.positionLabel = positionLabel
        self.page = page
    }

    public var body: some View {
        // What scrolls does not say how much room its content needs.
        row(of: items).dsNamesLeast(isInGrid) {
            DSCarouselLeast(width: kind == .paged ? .share(1) : itemWidth) { ForEach(0 ..< count, id: \.self) { page($0) } }
        }
    }

    @ViewBuilder private func row(of items: some View) -> some View {
        if kind == .paged, indicator == .over {
            items.overlay(alignment: .bottom) {
                dots.dsPicturePill().modifier(DSOnPicture(isDark: true)).padding(.bottom, theme.space.sm).allowsHitTesting(false)
            }
        } else {
            VStack(spacing: theme.space.md) {
                items
                if kind == .paged { dots }
            }
        }
    }

    private var dots: DSPageIndicator {
        DSPageIndicator(count: count, current: current.wrappedValue + 1, accessibilityLabel: positionLabel(current.wrappedValue))
    }

    private var current: Binding<Int> { outerCurrent ?? $ownCurrent }

    private var items: some View {
        let gap = theme.component("carousel", look: look).space("gap")
        // A focus ring round what is in the row is not cut off.
        let ring = theme.state.focusWidth + theme.state.focusOffset
        let margin = max(bleed, ring)
        return ScrollViewReader { reader in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: gap) {
                    ForEach(0 ..< count, id: \.self) { index in
                        item(index).dsFocusMark(.page).accessibilityElement(children: .contain)
                    }
                }
                .fixedSize(horizontal: false, vertical: heights == .equal)
                .scrollTargetLayout()
                .onGeometryChange(for: CGRect.self) { $0.frame(in: .dsCarouselRow) } action: {
                    if row.width > 0, $0.width != row.width { hold() }
                    row = $0
                }
                .padding(.vertical, ring)
                .dsFocusMark(.restsItself)
            }
            .contentMargins(.horizontal, margin, for: .scrollContent)
            .scrollTargetBehavior(.viewAligned)
            .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
            .coordinateSpace(.dsCarouselRow)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: {
                if width > 0, $0 != width { hold() }
                width = $0
            }
            .onChange(of: first(gap: gap, margin: margin)) { _, first in
                if held == nil, first != current.wrappedValue { current.wrappedValue = first }
            }
            .task(id: changes) {
                guard let held else { return }
                reader.scrollTo(held, anchor: start)
                // Until a turn of the device or another change of size has come to rest.
                do { try await Task.sleep(for: .milliseconds(500)) } catch { return }
                reader.scrollTo(held, anchor: start)
                self.held = nil
            }
        }
        .padding(.vertical, -ring)
        .padding(.horizontal, bleed - margin)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }

    /// The side a row starts at. From right to left iOS turns the anchor round by itself, and macOS, where only tests run, does not.
    private var start: UnitPoint {
        #if os(macOS)
            layoutDirection == .rightToLeft ? .trailing : .leading
        #else
            .leading
        #endif
    }

    private func hold() {
        held = held ?? current.wrappedValue
        changes += 1
    }

    private func first(gap: CGFloat, margin: CGFloat) -> Int {
        DSCarouselPlace.first(
            offset: layoutDirection == .rightToLeft ? row.maxX - (width - margin) : margin - row.minX,
            end: row.width + margin * 2 - width, stride: (row.width + gap) / CGFloat(max(1, count)), count: count
        )
    }

    private func item(_ index: Int) -> some View {
        let content = page(index).environment(\.dsBleed, 0).environment(\.dsScreenMargin, nil).environment(\.dsCarouselItem, heights == .equal ? .equal : .own)
        let itemWidth = kind == .paged ? .share(1) : itemWidth
        return content.containerRelativeFrame(.horizontal, alignment: .leading) { width, _ in itemWidth.width(in: width) }
            .frame(minHeight: heights == .equal ? itemHeight : nil, maxHeight: heights == .equal ? .infinity : nil, alignment: .top)
    }
}

public enum DSCarouselKind: String, CaseIterable, Sendable { case paged, peek }
public enum DSCarouselHeights: String, CaseIterable, Sendable { case own, equal }
public enum DSCarouselIndicator: String, CaseIterable, Sendable { case below, over }

/// A number of units, or a share of the width of the page's content. An item is never wider than that content: at rest its end
/// would be off the screen, with what is on it.
public enum DSCarouselItemWidth: Equatable, Sendable {
    case units(CGFloat), share(CGFloat)

    func width(in content: CGFloat) -> CGFloat {
        switch self {
        case let .units(units): min(units, content)
        case let .share(share): min(share, 1) * content
        }
    }
}

/// The place in which each of some items is as wide as it needs.
private struct DSCarouselLeast: Layout {
    let width: DSCarouselItemWidth

    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let least = subviews.leastWidth
        return switch width {
        case let .units(units): CGSize(width: min(units, least), height: 0)
        case let .share(share): CGSize(width: least / max(0.01, min(share, 1)), height: 0)
        }
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for item in subviews { item.place(at: bounds.origin, proposal: ProposedViewSize(width: bounds.width, height: nil)) }
    }
}

enum DSCarouselPlace {
    /// The first item in view. At the end of the row it is the last one, which may never reach the start.
    static func first(offset: CGFloat, end: CGFloat, stride: CGFloat, count: Int) -> Int {
        guard count > 1, end > 1, stride > 0 else { return 0 }
        if offset >= end - 1 { return count - 1 }
        return min(count - 1, max(0, Int((offset / stride).rounded())))
    }
}

private extension CoordinateSpaceProtocol where Self == NamedCoordinateSpace {
    static var dsCarouselRow: NamedCoordinateSpace { .named("dsCarouselRow") }
}
