import SwiftUI

/// The bar at the top of a screen with its title and actions.
public struct DSTopBar: View {
    public enum Size: String, CaseIterable, Sendable { case regular, large }
    public enum Leading: String, CaseIterable, Sendable { case none, back, close, menu }
    private enum TitleAlign: String, CaseIterable { case start, center }
    private enum Fill: String, CaseIterable { case bg, surface, transparent }
    private enum ActionFill: String, CaseIterable { case ghost, tonal }
    private enum ActionGlyph: String, CaseIterable { case auto, iconMd, iconLg }
    private enum ActionGroup: String, CaseIterable { case separate, joined }
    private enum BackGlyph: String, CaseIterable { case arrow, chevron }

    private let title: String?
    private let subtitle: String?
    private let status: DSStatusLabel.Tone?
    private let size: Size
    private let leading: Leading
    private let leadingLabel: String
    private let isMarkedScrolled: Bool
    private let actions: [DSBarAction]
    private let onLeading: () -> Void
    private let leadingContent: AnyView?
    private let actionsContent: AnyView?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenIsScrolled) private var screenIsScrolled
    @Environment(\.dsScreenHasWash) private var screenHasWash
    @Environment(\.dsPreviewState) private var previewState

    /// - Parameters:
    ///   - title: Without one the bar holds only its buttons, for a page with a heading of its own.
    ///   - status: The state of what the page is about: its dot before the title, and the title in its colour.
    ///     Such a title may take a second line, and the bar grows with it.
    ///   - leadingLabel: What VoiceOver reads for the button of the `leading` variant.
    ///   - isScrolled: Whether content has moved under the bar. The large title collapses then. In a Screen
    ///     Scaffold that scrolls, the bar knows by itself.
    ///   - onLeading: Runs for the button of the `leading` variant.
    ///   - leadingContent: Takes the place of that button: a compact Button with a label, or an Avatar.
    ///   - actionsContent: Follows `actions`, for compact Buttons with a label. They wrap to a line of their own
    ///     when they do not fit.
    public init<LeadingContent: View, ActionsContent: View>(
        _ title: String? = nil,
        subtitle: String? = nil,
        status: DSStatusLabel.Tone? = nil,
        size: Size = .regular,
        leading: Leading = .none,
        leadingLabel: String = "",
        isScrolled: Bool = false,
        actions: [DSBarAction] = [],
        onLeading: @escaping () -> Void = {},
        @ViewBuilder leadingContent: () -> LeadingContent = { EmptyView() },
        @ViewBuilder actionsContent: () -> ActionsContent = { EmptyView() }
    ) {
        self.title = title
        self.subtitle = subtitle
        self.status = status
        self.size = size
        self.leading = leading
        self.leadingLabel = leadingLabel
        isMarkedScrolled = isScrolled
        self.actions = actions
        self.onLeading = onLeading
        self.leadingContent = LeadingContent.self == EmptyView.self ? nil : AnyView(leadingContent())
        self.actionsContent = ActionsContent.self == EmptyView.self ? nil : AnyView(actionsContent())
    }

    public var body: some View {
        let style = theme.component("topBar")
        let align = style.option("titleAlign", as: TitleAlign.self)
        let rule = style.stroke("rule")
        let showsRule = isScrolled || style.option("ruleAlways") == "true"
        let showsLargeTitle = size == .large && !isScrolled && title != nil
        VStack(spacing: 0) {
            DSTopBarRow(isCentered: align == .center, wrapGap: actionsContent == nil ? nil : theme.space.xs) {
                leadingSide
                smallTitles(style.text("titleText"), align: align)
                    .opacity(showsLargeTitle ? 0 : 1)
                    .accessibilityHidden(showsLargeTitle)
                trailingSide
            }
            .frame(minHeight: theme.size.controlLg)
            // Larger icons would leave the title no room.
            .dynamicTypeSize(...DynamicTypeSize.accessibility1)
            if showsLargeTitle {
                titles(style.text("largeTitleText"), align: align, isLarge: true)
                    .frame(maxWidth: .infinity, alignment: align == .center ? .center : .leading)
                    .padding(.top, theme.space.xs)
                    .padding(.bottom, theme.space.md)
                    .transition(.opacity)
            }
        }
        .padding(.horizontal, theme.space.screen)
        .padding(.vertical, theme.space.xs)
        .padding(.bottom, rule)
        .overlay(alignment: .bottom) {
            Rectangle().fill(theme.colors.border).frame(height: rule).opacity(showsRule ? 1 : 0)
                .ignoresSafeArea(edges: .horizontal).accessibilityHidden(true)
        }
        .background(background(style.option("fill", as: Fill.self)), ignoresSafeAreaEdges: [.top, .horizontal])
        .animation(theme.motion.animation(.quick), value: isScrolled)
        .accessibilityElement(children: .contain)
    }

    private var isScrolled: Bool { isMarkedScrolled || screenIsScrolled }

    private func background(_ fill: Fill) -> Color {
        switch fill {
        case _ where screenHasWash && !isScrolled: .clear
        case .bg: theme.colors.bg
        case .surface: theme.colors.surface
        case .transparent: .clear
        }
    }

    /// The titles in the row. A collapsed large title shows only where enough of it can be read. It has been seen in
    /// full above, so three letters of it would only be noise.
    @ViewBuilder private func smallTitles(_ text: DSTextStyle, align: TitleAlign) -> some View {
        let titles = titles(text, align: align, isLarge: false)
        if size == .large, status == nil, let title {
            ViewThatFits(in: .horizontal) {
                DSReadableTitle {
                    titles
                    ForEach([title, title.prefix(Self.readableLength) + "…"], id: \.self) {
                        Text($0).dsTextStyle(text).lineLimit(1).hidden().accessibilityHidden(true)
                    }
                }
                // The bar keeps its height, and VoiceOver still reads them.
                titles.hidden().overlay {
                    if isScrolled { Color.clear.accessibilityRepresentation { titles } }
                }
            }
        } else {
            titles
        }
    }

    private static let readableLength = 12

    private func titles(_ text: DSTextStyle, align: TitleAlign, isLarge: Bool) -> some View {
        VStack(alignment: align == .center ? .center : .leading, spacing: 0) {
            if let title {
                DSTopBarTitle(title: title, text: text, status: status)
                    // A state is worth reading whole.
                    .lineLimit(isLarge ? nil : status == nil ? 1 : 2)
            }
            if let subtitle, title != nil { DSText(subtitle, role: .caption, tone: .muted).lineLimit(isLarge ? nil : 1) }
        }
        .multilineTextAlignment(align == .center ? .center : .leading)
        .foregroundStyle(theme.colors.text)
    }

    private var hasCircles: Bool { theme.component("topBar").option("actionFill", as: ActionFill.self) == .tonal }

    private var look: DSBarButtonLook {
        let style = theme.component("topBar")
        let glyph: DSIcon.Size = switch style.option("actionGlyph", as: ActionGlyph.self) {
        case .auto: hasCircles ? .medium : .small
        case .iconMd: .medium
        case .iconLg: .large
        }
        return DSBarButtonLook(circle: hasCircles ? style.size("actionSize") : nil, stroke: style.stroke("actionStroke"), glyph: glyph)
    }

    /// Moves a plain icon button out so its glyph, not its empty frame, lines up with the page edge. The
    /// edge of a circle is visible and stays on it.
    private var hang: CGFloat {
        hasCircles ? 0 : (look.glyph.length(theme) - theme.component("iconButton").size("sizeCompact")) / 2
    }

    @ViewBuilder private var leadingSide: some View {
        HStack(spacing: 0) {
            if let leadingContent {
                leadingContent.environment(\.dsBarButtonHeight, look.circle).padding(.trailing, theme.space.sm)
            } else if let glyph = leadingGlyph {
                DSBarActionButton(DSBarAction(glyph, label: leadingLabel, action: onLeading), look: look)
                    .padding(.leading, hang)
                    .padding(.trailing, hasCircles ? theme.space.sm : theme.space.xs)
            }
        }
    }

    @ViewBuilder private var trailingSide: some View {
        let gap = hasCircles || actionsContent != nil ? theme.space.sm : theme.space.xs
        let line = actionsContent == nil ? AnyLayout(HStackLayout(spacing: gap)) : AnyLayout(DSFlow(gap: gap, alignsToEnd: true))
        line {
            let joined = joinedActions
            ForEach(actions.indices, id: \.self) { index in
                if index == joined.first {
                    capsule(joined)
                } else if !joined.contains(index) {
                    DSBarActionButton(actions[index], look: look)
                }
            }
            actionsContent.environment(\.dsBarButtonHeight, look.circle)
        }
        .dsTouchGap(horizontal: gap)
        .padding(.leading, actions.isEmpty && actionsContent == nil ? 0 : theme.space.sm)
        .padding(.trailing, actionsContent == nil && [.tertiary, .danger].contains(actions.last?.emphasis) ? hang : 0)
    }

    private var leadingGlyph: DSGlyph? {
        switch leading {
        case .none: nil
        case .back: theme.component("topBar").option("backGlyph", as: BackGlyph.self) == .chevron ? .chevronLeft : .arrowLeft
        case .close: .close
        case .menu: .menu
        }
    }

    /// The places of the actions that share a capsule. A primary action stands out on its own, and one
    /// action alone is a plain circle.
    private var joinedActions: [Int] {
        guard hasCircles, theme.component("topBar").option("actionGroup", as: ActionGroup.self) == .joined else { return [] }
        let quiet = actions.indices.filter { actions[$0].emphasis != .primary }
        return quiet.count > 1 ? quiet : []
    }

    private func capsule(_ places: [Int]) -> some View {
        var look = look
        look.isInCapsule = true
        return HStack(spacing: 0) {
            ForEach(Array(places.enumerated()), id: \.element) { index, place in
                DSBarActionButton(actions[place], look: look).dsPreviewState(previewState, onItem: index)
            }
        }
        .dsTouchGap(horizontal: 0)
        .dsBox(DSBox(theme.fill(.sunken, stroke: look.stroke), radius: theme.shape.full))
    }
}

/// The title, after the dot of its state when it has one.
private struct DSTopBarTitle: View {
    let title: String
    let text: DSTextStyle
    let status: DSStatusLabel.Tone?
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let words = Text(title).dsTextStyle(text).accessibilityAddTraits(.isHeader)
        if let status {
            HStack(alignment: .firstTextBaseline, spacing: theme.space.sm) {
                // A title has no pill round it, so a style with pills shows the dot.
                if theme.component("statusLabel").option("marker", as: DSStatusLabel.Marker.self) != .none {
                    // In the middle of the small letters, on the first line of a long title.
                    DSStatusDot(color: theme.marker(status), isPulsing: status == .working)
                        .alignmentGuide(.firstTextBaseline) { $0[VerticalAlignment.center] + text.size * 0.26 }
                }
                words.foregroundStyle(theme.marker(status))
            }
        } else {
            words
        }
    }
}

/// The titles, then the title written whole and cut short. Asks for the width of the shorter of those two.
private struct DSReadableTitle: Layout {
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let needed = subviews.dropFirst().map { $0.sizeThatFits(.unspecified).width }.min() ?? 0
        let width = proposal.width ?? needed
        let size = subviews[0].sizeThatFits(ProposedViewSize(width: width, height: proposal.height))
        // Never less than was asked for, or it would not fit in its own width.
        return CGSize(width: proposal.width == nil ? needed : max(size.width, min(needed, width)), height: size.height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for subview in subviews { subview.place(at: bounds.origin, proposal: ProposedViewSize(bounds.size)) }
    }
}

/// Leading side, title and trailing side in a row. A centred title sits in the middle of the bar and
/// gives way only when a side needs the room.
private struct DSTopBarRow: Layout {
    let isCentered: Bool
    /// Between the row and the trailing side, which goes under it when both sides do not fit in one. Nil keeps one row.
    let wrapGap: CGFloat?

    private struct Sizes {
        var leading, trailing: CGSize
        /// The width left for the title.
        var room: CGFloat
        var wraps: Bool
    }

    private func sizes(_ subviews: Subviews, width: CGFloat) -> Sizes {
        let leading = subviews[0].sizeThatFits(.unspecified)
        let trailing = subviews[2].sizeThatFits(.unspecified)
        guard wrapGap != nil, leading.width + trailing.width > width + 0.01 else {
            return Sizes(leading: leading, trailing: trailing, room: max(0, width - leading.width - trailing.width), wraps: false)
        }
        let under = subviews[2].sizeThatFits(ProposedViewSize(width: width, height: nil))
        return Sizes(leading: leading, trailing: under, room: max(0, width - leading.width), wraps: true)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width ?? subviews.map { $0.sizeThatFits(.unspecified).width }.reduce(0, +)
        let sizes = sizes(subviews, width: width)
        let title = subviews[1].sizeThatFits(ProposedViewSize(width: sizes.room, height: nil)).height
        let row = max(sizes.leading.height, title)
        return CGSize(width: width, height: sizes.wraps ? row + (wrapGap ?? 0) + sizes.trailing.height : max(row, sizes.trailing.height))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let sizes = sizes(subviews, width: bounds.width)
        let leading = sizes.leading.width
        let title = min(sizes.room, subviews[1].sizeThatFits(ProposedViewSize(width: sizes.room, height: nil)).width)
        let centered = min(max((bounds.width - title) / 2, leading), leading + sizes.room - title)
        let row = sizes.wraps ? bounds.height - sizes.trailing.height - (wrapGap ?? 0) : bounds.height
        let middle = bounds.minY + row / 2
        subviews[0].place(at: CGPoint(x: bounds.minX, y: middle), anchor: .leading, proposal: .unspecified)
        subviews[1].place(
            at: CGPoint(x: bounds.minX + (isCentered ? centered : leading), y: middle),
            anchor: .leading,
            proposal: ProposedViewSize(width: isCentered ? title : sizes.room, height: nil)
        )
        if sizes.wraps {
            subviews[2].place(at: CGPoint(x: bounds.maxX, y: bounds.maxY), anchor: .bottomTrailing, proposal: ProposedViewSize(width: bounds.width, height: nil))
        } else {
            subviews[2].place(at: CGPoint(x: bounds.maxX, y: middle), anchor: .trailing, proposal: .unspecified)
        }
    }
}

extension EnvironmentValues {
    /// The height of a compact Button in a Top Bar whose icon buttons have circles, so it stands level with them.
    @Entry var dsBarButtonHeight: CGFloat?
}
