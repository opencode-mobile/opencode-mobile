import SwiftUI

/// Whether a Floating Action Button in a corner of a Screen Scaffold stands clear of the side of the screen, or touches it.
public enum DSScreenScaffoldFloatingEdge: String, CaseIterable, Sendable { case inset, attached }

/// Where `floatingStart` of a Screen Scaffold stands: in the corner at the bottom, or at the side of the page.
public enum DSScreenScaffoldStartPlace: String, CaseIterable, Sendable { case corner, side }

/// One part at the side of a page, its middle three fifths of the way down.
struct DSSidePlace: Layout {
    let margin: CGFloat
    /// What the area lacks at its end of the page's whole height.
    let below: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize { proposal.replacingUnspecifiedDimensions() }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let place = CGPoint(x: bounds.minX + margin, y: bounds.minY + (bounds.height + below) * 0.6)
        for subview in subviews { subview.place(at: place, anchor: .leading, proposal: ProposedViewSize(width: max(0, bounds.width - 2 * margin), height: nil)) }
    }
}

/// The colour of a Top Bar filled `surface`, which shows in the corners of the page under it.
struct DSBarGround: PreferenceKey {
    static var defaultValue: Color? { nil }
    static func reduce(value: inout Color?, nextValue: () -> Color?) { value = value ?? nextValue() }
}

/// What the round top corners of a page leave free.
struct DSPageCorners: Shape {
    let radius: CGFloat

    func path(in rect: CGRect) -> Path {
        Path(rect).subtracting(UnevenRoundedRectangle(topLeadingRadius: radius, topTrailingRadius: radius, style: .continuous).path(in: CGRect(x: rect.minX, y: rect.minY, width: rect.width, height: radius * 3)))
    }
}

/// Set by a part that scrolls sideways. At an end of a floating row it runs on to the edge of the screen.
struct DSScrollsSideways: LayoutValueKey {
    static let defaultValue = false
}

/// How far a row that scrolls reaches past the text edge at its two sides, and keeps its first and last items from the edge.
struct DSSideReach: Equatable {
    var leading: CGFloat = 0, trailing: CGFloat = 0

    init(_ both: CGFloat = 0) { leading = both; trailing = both }

    /// For one that takes `frame` of a floating row this wide: past an end of that it has run on to the edge.
    init(frame: CGRect, row: CGFloat, bleed: CGFloat, isRightToLeft: Bool) {
        let left = frame.minX < -0.5 ? bleed : 0, right = frame.maxX > row + 0.5 ? bleed : 0
        leading = isRightToLeft ? right : left
        trailing = isRightToLeft ? left : right
    }
}

/// Gives a row that scrolls the room it keeps at its two sides: that of an Edge to Edge, or of the floating row it is in.
struct DSSideways<Content: View>: View {
    @ViewBuilder let content: (DSSideReach) -> Content
    @State private var own = DSSideReach()
    @Environment(\.dsBleed) private var bleed
    @Environment(\.dsRowBleed) private var rowBleed
    @Environment(\.layoutDirection) private var direction

    var body: some View {
        content(rowBleed > 0 ? own : DSSideReach(bleed))
            .onGeometryChange(for: DSSideReach.self) { [rowBleed, direction] area in
                guard rowBleed > 0, let row = area.bounds(of: .named(DSFloatingRowLayout.space)) else { return DSSideReach() }
                let frame = CGRect(x: -row.minX, y: 0, width: area.size.width, height: 0)
                return DSSideReach(frame: frame, row: row.width, bleed: rowBleed, isRightToLeft: direction == .rightToLeft)
            } action: { own = $0 }
    }
}

extension EnvironmentValues {
    /// How far a row that scrolls straight in a floating row may run on past its ends.
    @Entry var dsRowBleed: CGFloat = 0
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
        // One that fills its place takes all of the width, and so goes above the corners.
        let fills = center.filter { subviews[$0].sizeThatFits(ProposedViewSize(width: 10000, height: nil)).width > 5000 }
        func widest(_ indices: [Int]) -> CGFloat { indices.map { subviews[$0].sizeThatFits(.unspecified).width }.max() ?? 0 }
        let most = DSPicturePlaces.cornerWidths(start: widest(start), end: widest(end), room: width, gap: gap)
        for index in start + center + end {
            let own = subviews[index].sizeThatFits(.unspecified), room = center.contains(index) ? width : most[start.contains(index) ? 0 : 1]
            plan.sizes[index] = own.width <= room + 0.01 && !fills.contains(index) ? own : subviews[index].sizeThatFits(ProposedViewSize(width: room, height: nil))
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
    /// How far the row stands in from the edges of the screen.
    var bleed: CGFloat = 0
    @ViewBuilder let content: Content
    @State private var hasField = false
    /// How much the buttons may grow with the text size before a field has too little room.
    @State private var most = CGFloat.infinity
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var iconScale

    var body: some View {
        DSFloatingRowLayout(gap: theme.space.sm, leastField: hasField ? 160 : 0, bleed: bleed) {
            content.transformEnvironment(\.dsIconGrowth) { if hasField, most < iconScale { $0 = most } }
            if hasField, iconScale > 1 {
                Color.clear.allowsHitTesting(false).accessibilityHidden(true)
                    .onGeometryChange(for: CGSize.self) { $0.size } action: { size in
                        // As wide as the buttons are, and as tall as they may be wide.
                        guard size.width > 0 else { return }
                        let next = min(most, iconScale) * size.height / size.width
                        most = next >= iconScale ? .infinity : max(1, next)
                    }
                    .layoutValue(key: DSFloatingRowLayout.Measure.self, value: true)
            }
        }
            .coordinateSpace(.named(DSFloatingRowLayout.space))
            .environment(\.dsRowBleed, bleed)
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
    /// How far a part that scrolls sideways runs on past the end of the row it stands at.
    var bleed: CGFloat = 0

    static let space = "dsFloatingRow"

    /// A part that is not drawn. It gets the width of the buttons beside the fields, and as its height the most they may have.
    struct Measure: LayoutValueKey { static let defaultValue = false }

    private func parts(_ subviews: Subviews) -> [LayoutSubview] { subviews.filter { !$0[Measure.self] } }

    private func sizes(_ subviews: [LayoutSubview], width: CGFloat) -> (sizes: [CGSize], own: CGSize) {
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
        let taken = own.map { sizes[$0].width }.reduce(0, +)
        return (sizes, CGSize(width: taken, height: max(0, width - gaps - leastField * CGFloat(fills.count))))
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let parts = parts(subviews), width = proposal.width ?? parts.map { $0.sizeThatFits(.unspecified).width }.reduce(0, +)
        return CGSize(width: width, height: sizes(parts, width: width).sizes.map(\.height).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var x = bounds.minX
        let measure = subviews.first { $0[Measure.self] }, subviews = parts(subviews), (sizes, own) = sizes(subviews, width: bounds.width)
        measure?.place(at: bounds.origin, proposal: ProposedViewSize(own))
        for (index, size) in sizes.enumerated() {
            let reach = subviews[index][DSScrollsSideways.self] ? bleed : 0, before = index == 0 ? reach : 0, after = index == subviews.count - 1 ? reach : 0
            let room = ProposedViewSize(width: size.width + before + after, height: size.height)
            subviews[index].place(at: CGPoint(x: x - before, y: bounds.midY), anchor: .leading, proposal: room)
            x += size.width + gap
        }
    }
}
