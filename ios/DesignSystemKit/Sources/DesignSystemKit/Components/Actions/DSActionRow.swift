import SwiftUI

/// The answers to one question: the first action at the start, the others at the end. Before their words would be cut the row
/// tightens step by step, and then it takes a second line. It holds Buttons, Split Buttons and things of a fixed size, in any wrapper.
public struct DSActionRow<Content: View>: View {
    private let actions: Content
    @Environment(\.dsTheme) private var theme
    @Environment(\.displayScale) private var displayScale

    public init(@ViewBuilder actions: () -> Content) { self.actions = actions() }

    public var body: some View {
        let style = theme.component("actionRow"), button = theme.component("button"), sides = DSActionRowSides(style)
        let layout = DSActionRowLayout(gap: style.space("gap"), padX: button.between("padX") ?? button.space("padX"), sides: sides, pixel: 1 / max(1, displayScale), fit: style.option("fit", as: DSActionRowPlan.Fit.self), overflow: style.option("overflow", as: DSActionRowPlan.Overflow.self))
        layout { actions }
            .environment(\.dsActionRowSides, sides)
            .dsTouchGap(horizontal: layout.gap, vertical: layout.gap)
    }
}

/// How far the buttons of an Action Row give way.
struct DSActionRowSides: Equatable {
    /// The side room of a button after the first step, and the least it ever has.
    var padStep: CGFloat, padLeast: CGFloat
    /// The least width of the menu's half of a Split Button.
    var menuLeast: CGFloat
}

extension DSActionRowSides {
    /// The sizes the style gives, or those of the spec.
    init(_ style: DSComponentStyle) { self.init(padStep: style.between("padStep") ?? 12, padLeast: style.between("padLeast") ?? 10, menuLeast: style.between("menuLeast") ?? 36) }
}

extension EnvironmentValues {
    /// Set inside an Action Row: the side room of a button goes by the width it is offered.
    @Entry var dsActionRowSides: DSActionRowSides?
}

/// Which actions share a line, and how wide each is.
struct DSActionRowPlan: Equatable {
    /// `wrap` goes to two lines without tightening, and does not tighten those either.
    enum Fit: String, CaseIterable { case tighten, wrap }
    /// `stack` gives every action a line when one line is not enough.
    enum Overflow: String, CaseIterable { case share, stack }

    let lines: [Range<Int>]
    let widths: [CGFloat]

    /// A width in whole points. What a float adds to it does not count.
    static func whole(_ width: CGFloat) -> CGFloat { (width - 0.05).rounded(.up) }

    /// The room in whole points. One that is less than half a pixel short is drawn as if it was whole, and so it counts as whole.
    static func wholeRoom(_ room: CGFloat, pixel: CGFloat) -> CGFloat { (room + max(0.05, pixel / 2)).rounded(.down) }

    /// `steps` are the widths of all actions, the widest first.
    init(steps: [[CGFloat]], room: CGFloat, gap: CGFloat, pixel: CGFloat = 0, fit: Fit = .tighten, overflow: Overflow = .share) {
        let room = Self.wholeRoom(room, pixel: pixel), count = steps[0].count, steps = fit == .tighten ? steps : [steps[0]]
        func fits(_ widths: some Collection<CGFloat>) -> Bool { widths.reduce(0, +) + gap * CGFloat(widths.count - 1) <= room }
        if let widths = steps.first(where: fits) {
            (lines, self.widths) = ([0 ..< count], widths)
        } else if count > 1, overflow == .share, let shared = steps.map({ $0.dropLast() }).first(where: fits) {
            lines = [0 ..< count - 1, count - 1 ..< count]
            widths = Self.parts(Array(shared), of: room - gap * CGFloat(count - 2)) + [room]
        } else {
            (lines, widths) = ((0 ..< count).map { $0 ..< $0 + 1 }, Array(repeating: room, count: count))
        }
    }

    /// Equal parts. One that needs more takes what it needs, and the others divide the rest.
    private static func parts(_ needs: [CGFloat], of room: CGFloat) -> [CGFloat] {
        var long: Set<Int> = []
        while true {
            let rest = room - long.reduce(0) { $0 + needs[$1] }, part = rest / CGFloat(max(1, needs.count - long.count))
            let more = needs.indices.filter { !long.contains($0) && needs[$0] > part }
            if more.isEmpty { return needs.indices.map { long.contains($0) ? needs[$0] : part } }
            long.formUnion(more)
        }
    }
}

/// One pass over the same views at every width, so an open menu, the focus and a press stay when the room changes. An action is told
/// nothing but its width.
struct DSActionRowLayout: Layout {
    let gap: CGFloat
    /// The side room of a Button outside a row.
    let padX: CGFloat
    let sides: DSActionRowSides
    /// The width of one, in points.
    let pixel: CGFloat
    var fit = DSActionRowPlan.Fit.tighten
    var overflow = DSActionRowPlan.Overflow.share

    /// The widths of all actions at each step. Offered nothing, an action says the least it can do with, and offered no end the least with
    /// a whole arrow half.
    private func steps(_ actions: Subviews) -> [[CGFloat]] {
        let usual = actions.map { DSActionRowPlan.whole($0.sizeThatFits(.unspecified).width) }
        func asked(_ width: CGFloat) -> [CGFloat] { zip(actions, usual).map { min($1, DSActionRowPlan.whole($0.sizeThatFits(ProposedViewSize(width: width, height: nil)).width)) } }
        let least = asked(0), tight = zip(asked(.infinity), least).map(max)
        return Self.steps(usual: usual, tight: tight, least: least, padX: padX, sides: sides)
    }

    /// `tight` is `least` with an arrow half of its usual width, which only the last step narrows.
    static func steps(usual: [CGFloat], tight: [CGFloat], least: [CGFloat], padX: CGFloat, sides: DSActionRowSides) -> [[CGFloat]] {
        let tighter = [sides.padStep, sides.padLeast].filter { $0 < padX }.map { pad in
            zip(usual, tight).map { max($1, $0 - 2 * (padX - pad)) }
        }
        return [usual] + tighter + [least]
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        guard !subviews.isEmpty else { return .zero }
        let steps = steps(subviews), needed = steps[0].reduce(0, +) + gap * CGFloat(subviews.count - 1)
        // Asked for the least, it has room for its widest action on a line of its own, so a Grid gives it a column that wide.
        let room = proposal.asksForLeast ? steps.last?.max() ?? 0 : proposal.room ?? needed
        let plan = plan(steps, room), heights = heights(subviews, plan)
        return CGSize(width: room, height: heights.reduce(0, +) + gap * CGFloat(heights.count - 1))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        guard !subviews.isEmpty else { return }
        let plan = plan(steps(subviews), bounds.width)
        var top = bounds.minY
        for (line, height) in zip(plan.lines, heights(subviews, plan)) {
            let y = top + height / 2
            func place(_ index: Int, _ x: CGFloat, _ anchor: UnitPoint) {
                subviews[index].place(at: CGPoint(x: x, y: y), anchor: anchor, proposal: ProposedViewSize(width: plan.widths[index], height: nil))
            }
            var end = bounds.maxX
            for index in line.reversed() where index > 0 {
                place(index, end, .trailing)
                end -= plan.widths[index] + gap
            }
            if line.contains(0) { place(0, bounds.minX, .leading) }
            top += height + gap
        }
    }

    private func plan(_ steps: [[CGFloat]], _ room: CGFloat) -> DSActionRowPlan { DSActionRowPlan(steps: steps, room: room, gap: gap, pixel: pixel, fit: fit, overflow: overflow) }

    private func heights(_ actions: Subviews, _ plan: DSActionRowPlan) -> [CGFloat] {
        plan.lines.map { line in line.map { actions[$0].sizeThatFits(ProposedViewSize(width: plan.widths[$0], height: nil)).height }.max() ?? 0 }
    }
}

/// The room at both sides of a button's word. Outside an Action Row it is `usual`, and nothing else is different there.
struct DSSideRoom: ViewModifier {
    let usual: CGFloat
    /// Of the button.
    var least: CGFloat = 0
    @Environment(\.dsActionRowSides) private var sides

    func body(content: Content) -> some View {
        if let sides { DSElasticSides(usual: usual, tightest: min(usual, sides.padLeast), least: least) { content } } else { content.padding(.horizontal, usual) }
    }
}

/// As wide as it is offered, with the word in the middle. Without an offer it has the usual room, and with one of zero or without end the tightest.
private struct DSElasticSides: Layout {
    let usual: CGFloat, tightest: CGFloat, least: CGFloat

    private func word(_ subviews: Subviews) -> CGFloat { DSActionRowPlan.whole(subviews[0].sizeThatFits(.unspecified).width) }

    private func offer(_ width: CGFloat, _ word: CGFloat) -> ProposedViewSize { ProposedViewSize(width: max(0, min(word, width - 2 * tightest)), height: nil) }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let word = word(subviews)
        let width: CGFloat = switch proposal.width {
        case .some(0), .some(.infinity): max(least, word + 2 * tightest)
        case let .some(width) where width.isFinite: width
        default: max(least, word + 2 * usual)
        }
        return CGSize(width: width, height: subviews[0].sizeThatFits(offer(width, word)).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: offer(bounds.width, word(subviews)))
    }
}

/// The halves of a Split Button in an Action Row. The first gives up its side room before the menu's half gets narrower.
struct DSElasticHalves: Layout {
    let gap: CGFloat

    private func widths(_ subviews: Subviews, _ offered: CGFloat?) -> (main: CGFloat, menu: CGFloat) {
        func width(_ index: Int, _ offer: ProposedViewSize) -> CGFloat { subviews[index].sizeThatFits(offer).width }
        let none = ProposedViewSize(width: 0, height: nil), menu = width(1, .unspecified)
        guard let offered else { return (width(0, .unspecified), menu) }
        let least = (main: width(0, none), menu: width(1, none))
        if offered == 0 { return least }
        if !offered.isFinite { return (least.main, menu) }
        let narrowed = Self.menu(menu, least: least.menu, main: least.main, gap: gap, offered: offered)
        return (max(0, offered - gap - narrowed), narrowed)
    }

    /// The width of the menu's half, when the first needs at least `main`.
    static func menu(_ usual: CGFloat, least: CGFloat, main: CGFloat, gap: CGFloat, offered: CGFloat) -> CGFloat { max(least, min(usual, offered - gap - main)) }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let (main, menu) = widths(subviews, proposal.width)
        let heights = zip(subviews, [main, menu]).map { $0.sizeThatFits(ProposedViewSize(width: $1, height: nil)).height }
        return CGSize(width: main + gap + menu, height: heights.max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let (main, menu) = widths(subviews, bounds.width)
        subviews[0].place(at: CGPoint(x: bounds.minX, y: bounds.midY), anchor: .leading, proposal: ProposedViewSize(width: main, height: bounds.height))
        subviews[1].place(at: CGPoint(x: bounds.maxX, y: bounds.midY), anchor: .trailing, proposal: ProposedViewSize(width: menu, height: bounds.height))
    }
}
