import SwiftUI

/// The title of a sheet with buttons beside it. It wraps between words there, and goes on a line of its own under the buttons
/// when a word would break.
struct DSOverlayHead: View {
    let title: String
    let text: DSTextStyle
    let start: DSBarAction?
    let end: [DSBarAction]
    let endContent: AnyView?
    /// Tells where the buttons are, in the window: a drag that starts there is not for the sheet.
    let onButtons: (_ place: Side, _ frame: CGRect) -> Void
    @Environment(\.dsTheme) private var theme

    enum Side { case start, end }

    var body: some View {
        DSOverlayHeadLayout(gap: theme.space.sm, least: theme.size.touch) {
            DSWholeWords {
                DSWords(title, text).dsTitleInk(text).multilineTextAlignment(.leading).accessibilityAddTraits(.isHeader).accessibilityHidden(title.isEmpty)
                ForEach(Array(title.dsWholeParts.enumerated()), id: \.offset) {
                    Text($1).dsTextStyle(text).hidden().accessibilityHidden(true)
                }
            }
            .accessibilitySortPriority(3)
            .layoutValue(key: DSOverlayHeadPart.self, value: .title)
            if let start { buttons(.start, [start]).accessibilitySortPriority(2).layoutValue(key: DSOverlayHeadPart.self, value: .start) }
            if !end.isEmpty || endContent != nil {
                buttons(.end, end, endContent).accessibilitySortPriority(1).layoutValue(key: DSOverlayHeadPart.self, value: .end)
            }
        }
        .accessibilityElement(children: .contain)
    }

    private func buttons(_ side: Side, _ actions: [DSBarAction], _ content: AnyView? = nil) -> some View {
        Group {
            if let content { bar(side, DSTopBar(actions: actions, actionsContent: { content })) } else { bar(side, DSTopBar(actions: actions)) }
        }
        .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { onButtons(side, $0) }
    }

    private func bar(_ side: Side, _ bar: DSTopBar) -> some View {
        var bar = bar
        bar.side = side == .start ? .leading : .trailing
        return bar
    }
}

private struct DSOverlayHeadPart: LayoutValueKey {
    enum Part { case title, start, end }
    static let defaultValue = Part.title
}

private struct DSOverlayHeadLayout: Layout {
    let gap: CGFloat
    /// The height of the row, at least.
    let least: CGFloat

    private struct Plan {
        var start = CGSize.zero, end = CGSize.zero, title = CGSize.zero
        var isUnder = false
        var row: CGFloat = 0
    }

    private func part(_ part: DSOverlayHeadPart.Part, _ subviews: Subviews) -> LayoutSubview? { subviews.first { $0[DSOverlayHeadPart.self] == part } }

    private func plan(_ subviews: Subviews, width: CGFloat) -> Plan {
        var plan = Plan()
        plan.start = part(.start, subviews)?.sizeThatFits(.unspecified) ?? .zero
        plan.end = part(.end, subviews)?.sizeThatFits(.unspecified) ?? .zero
        let sides = [plan.start.width, plan.end.width].filter { $0 > 0 }.map { $0 + gap }.reduce(0, +), title = part(.title, subviews)
        // Without any width it is as wide as its longest word.
        plan.isUnder = (title?.sizeThatFits(.zero).width ?? 0) > width - sides + 0.01
        plan.title = title?.sizeThatFits(ProposedViewSize(width: plan.isUnder ? width : width - sides, height: nil)) ?? .zero
        plan.row = max(least, plan.start.height, plan.end.height, plan.isUnder ? 0 : plan.title.height)
        return plan
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let sides = [part(.start, subviews), part(.end, subviews)].compactMap { $0?.sizeThatFits(.unspecified).width }
        let least = max(part(.title, subviews)?.leastWidth ?? 0, sides.reduce(0, +) + gap * CGFloat(max(0, sides.count - 1)))
        let width = proposal.asksForLeast ? least : proposal.width ?? subviews.map { $0.sizeThatFits(.unspecified).width }.reduce(0, +) + gap * CGFloat(max(0, subviews.count - 1))
        let plan = plan(subviews, width: width)
        return CGSize(width: width, height: plan.row + (plan.isUnder ? gap + plan.title.height : 0))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width), middle = bounds.minY + plan.row / 2
        part(.start, subviews)?.place(at: CGPoint(x: bounds.minX, y: middle), anchor: .leading, proposal: .unspecified)
        part(.end, subviews)?.place(at: CGPoint(x: bounds.maxX, y: middle), anchor: .trailing, proposal: .unspecified)
        let x = bounds.minX + (plan.isUnder || plan.start.width == 0 ? 0 : plan.start.width + gap), room = ProposedViewSize(width: plan.title.width, height: plan.title.height)
        if plan.isUnder {
            part(.title, subviews)?.place(at: CGPoint(x: x, y: bounds.maxY), anchor: .bottomLeading, proposal: room)
        } else {
            part(.title, subviews)?.place(at: CGPoint(x: x, y: middle), anchor: .leading, proposal: room)
        }
    }
}

/// The Tab Bar that a sheet with the edge `aboveBar` stands on.
struct DSBarRoom: Equatable {
    /// What it, or the keyboard on it, takes of the end of the page.
    let height: CGFloat
    /// Nothing of the sheet lies over a docked bar. A floating one lies over the scrim.
    let isDocked: Bool
}

extension EnvironmentValues {
    /// For a sheet that a Screen Scaffold shows over its page. Nil anywhere else.
    @Entry var dsBarRoom: DSBarRoom?
    /// Whether the Screen Scaffold around has a Tab Bar to show a sheet above.
    @Entry var dsHasBarForSheet = false
    /// The sheets attached to a Screen Scaffold itself, for the nearest one that has a Tab Bar.
    @Entry var dsSheetsFromOutside: [DSBarSheets.Sheet] = []
    /// Closes the sheet above the Tab Bar that this is in.
    @Entry var dsClosesSheet: (@MainActor () -> Void)?
}

/// The sheets that a Screen Scaffold shows over its page, with its Tab Bar in use.
struct DSBarSheets: PreferenceKey {
    struct Sheet: Identifiable {
        let overlay: DSHostedOverlay
        let close: @MainActor () -> Void
        var id: Namespace.ID { overlay.id }
    }

    static var defaultValue: [Sheet] { [] }
    static func reduce(value: inout [Sheet], nextValue: () -> [Sheet]) { value += nextValue() }
}

/// How many Screen Scaffolds side by side have a Tab Bar to show a sheet above. With two no one could say which.
struct DSBarsForSheets: PreferenceKey {
    static var defaultValue: Int { 0 }
    static func reduce(value: inout Int, nextValue: () -> Int) { value += nextValue() }
}

/// All but the end of an area, and what lies round it.
struct DSAllButEnd: Shape {
    let end: CGFloat
    func path(in rect: CGRect) -> Path { Path(CGRect(x: rect.minX - 1000, y: rect.minY - 1000, width: rect.width + 2000, height: rect.height + 1000 - end)) }
}
