import SwiftUI

/// Whether a Floating Action Button in a corner of a Screen Scaffold stands clear of the side of the screen, or touches it.
public enum DSScreenScaffoldFloatingEdge: String, CaseIterable, Sendable { case inset, attached }

extension EnvironmentValues {
    /// The side of the screen that a Floating Action Button here touches, and how far away that is. Nil for none.
    @Entry var dsAttached: DSAttached?
}

struct DSAttached: Equatable {
    let edge: HorizontalEdge
    let distance: CGFloat
}

/// Set by a field: a floating row with one acts on what is being typed.
struct DSHasField: PreferenceKey {
    static var defaultValue: Bool { false }
    static func reduce(value: inout Bool, nextValue: () -> Bool) { value = value || nextValue() }
}

/// Where a part stands among those that float at the bottom of a page.
struct DSFloatingPlace: LayoutValueKey {
    enum Place { case start, center, end, bar }
    static let defaultValue = Place.end
}

/// What floats at the bottom of a page: a row as wide as the content, and over it the two corners and the middle on one line.
struct DSFloatingStack: Layout {
    let gap: CGFloat

    /// Whether something this wide has no room in the middle between the two corners.
    static func centerGoesAbove(start: CGFloat, center: CGFloat, end: CGFloat, room: CGFloat, gap: CGFloat) -> Bool {
        let side = max(start, end)
        return center > 0 && side > 0 && center + 2 * (side + gap) > room + 0.01
    }

    private struct Plan {
        var sizes: [Int: CGSize] = [:]
        /// How far the lower edge of each is above that of the whole.
        var lifts: [Int: CGFloat] = [:]
        var height: CGFloat = 0
    }

    private func plan(_ subviews: Subviews, width: CGFloat) -> Plan {
        func places(_ place: DSFloatingPlace.Place) -> [Int] { subviews.indices.filter { subviews[$0][DSFloatingPlace.self] == place } }
        var plan = Plan()
        for index in places(.bar) { plan.sizes[index] = subviews[index].sizeThatFits(ProposedViewSize(width: width, height: nil)) }
        let start = places(.start), center = places(.center), end = places(.end)
        func widest(_ indices: [Int]) -> CGFloat { indices.map { subviews[$0].sizeThatFits(.unspecified).width }.max() ?? 0 }
        let most = DSPicturePlaces.cornerWidths(start: widest(start), end: widest(end), room: width, gap: gap)
        for index in start + center + end {
            let own = subviews[index].sizeThatFits(.unspecified), room = center.contains(index) ? width : most[start.contains(index) ? 0 : 1]
            plan.sizes[index] = own.width <= room + 0.01 ? own : subviews[index].sizeThatFits(ProposedViewSize(width: room, height: nil))
        }
        func size(_ indices: [Int]) -> CGSize {
            indices.compactMap { plan.sizes[$0] }.reduce(.zero) { CGSize(width: max($0.width, $1.width), height: max($0.height, $1.height)) }
        }
        let bar = size(places(.bar)).height, line = bar > 0 ? bar + gap : 0, corners = max(size(start).height, size(end).height), middle = size(center)
        let isAbove = Self.centerGoesAbove(start: size(start).width, center: middle.width, end: size(end).width, room: width, gap: gap)
        for index in start + end { plan.lifts[index] = line }
        let lift = line + (isAbove ? corners + gap : 0)
        for index in center { plan.lifts[index] = lift }
        plan.height = max(bar, corners > 0 ? line + corners : 0, middle.height > 0 ? lift + middle.height : 0)
        return plan
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width ?? subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
        return CGSize(width: width, height: plan(subviews, width: width).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width)
        for (index, size) in plan.sizes {
            let y = bounds.maxY - (plan.lifts[index] ?? 0), room = ProposedViewSize(size)
            switch subviews[index][DSFloatingPlace.self] {
            case .start, .bar: subviews[index].place(at: CGPoint(x: bounds.minX, y: y), anchor: .bottomLeading, proposal: room)
            case .center: subviews[index].place(at: CGPoint(x: bounds.midX, y: y), anchor: .bottom, proposal: room)
            case .end: subviews[index].place(at: CGPoint(x: bounds.maxX, y: y), anchor: .bottomTrailing, proposal: room)
            }
        }
    }
}

/// The parts of `floatingBar` or `floatingTop` beside each other. Labelled Buttons there lose their labels before a field gets
/// too narrow.
struct DSFloatingRow<Content: View>: View {
    @ViewBuilder let content: Content
    @State private var hasField = false
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSFloatingRowLayout(gap: theme.space.sm, leastField: hasField ? 160 : 0) { content }
            .environment(\.dsBarGlyph, hasField ? .medium : nil)
            .dsTouchGap(horizontal: theme.space.sm)
            .dsGlassGroup(gap: theme.space.sm)
            .onPreferenceChange(DSHasField.self) { found in Task { @MainActor in hasField = found } }
            .accessibilityElement(children: .contain)
    }
}

struct DSFloatingRowLayout: Layout {
    let gap: CGFloat
    /// What each part that takes the rest of the room needs at least.
    let leastField: CGFloat

    private func sizes(_ subviews: Subviews, width: CGFloat) -> [CGSize] {
        var sizes = subviews.map { $0.sizeThatFits(.unspecified) }
        // A field, a button that fills and a row that scrolls take whatever they are offered.
        let fills = Set(subviews.indices.filter { subviews[$0].sizeThatFits(ProposedViewSize(width: 10000, height: nil)).width > max(5000, sizes[$0].width + 1) })
        let gaps = gap * CGFloat(max(0, subviews.count - 1)), own = subviews.indices.filter { !fills.contains($0) }
        func rest() -> CGFloat { width - gaps - own.map { sizes[$0].width }.reduce(0, +) }
        if leastField > 0, !fills.isEmpty {
            let labelled: [Int] = own.reversed().filter { subviews[$0][DSHasLabel.self] }
            let givesWay: [Int] = [DSLabelDropOrder.first, .last].flatMap { order in labelled.filter { subviews[$0][DSLabelDrop.self] == order } }
            for index in givesWay {
                if rest() >= leastField * CGFloat(fills.count) { break }
                sizes[index] = subviews[index].sizeThatFits(ProposedViewSize(width: 0, height: nil))
            }
        }
        if fills.isEmpty, rest() < 0, let widest = own.max(by: { sizes[$0].width < sizes[$1].width }) {
            sizes[widest] = subviews[widest].sizeThatFits(ProposedViewSize(width: max(0, sizes[widest].width + rest()), height: nil))
        }
        let share = max(0, rest() / CGFloat(max(1, fills.count)))
        for index in fills { sizes[index] = CGSize(width: share, height: subviews[index].sizeThatFits(ProposedViewSize(width: share, height: nil)).height) }
        return sizes
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width ?? subviews.map { $0.sizeThatFits(.unspecified).width }.reduce(0, +)
        return CGSize(width: width, height: sizes(subviews, width: width).map(\.height).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var x = bounds.minX
        for (index, size) in sizes(subviews, width: bounds.width).enumerated() {
            subviews[index].place(at: CGPoint(x: x, y: bounds.midY), anchor: .leading, proposal: ProposedViewSize(size))
            x += size.width + gap
        }
    }
}
