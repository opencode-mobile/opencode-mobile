import SwiftUI

/// The words for the button that switches a Navigation Rail between its two widths. The first two are its label, which
/// says what it will do, and the others what VoiceOver reads for the width it has.
public struct DSNavigationRailToggle: Sendable {
    let expandLabel, collapseLabel, expandedValue, collapsedValue: String

    public init(expandLabel: String, collapseLabel: String, expandedValue: String, collapsedValue: String) {
        self.expandLabel = expandLabel
        self.collapseLabel = collapseLabel
        self.expandedValue = expandedValue
        self.collapsedValue = collapsedValue
    }
}

public enum DSNavigationRailWidth: String, CaseIterable, Sendable { case compact, expanded }

/// The main places of an app down the side of a wide window. It goes in the `side` slot of a Screen Scaffold, which has
/// the Tab Bar with the same items for a narrow one.
public struct DSNavigationRail<ID: Hashable, Header: View, Footer: View>: View {
    public typealias Item = DSTabBarItem<ID>
    public typealias Width = DSNavigationRailWidth
    public typealias Toggle = DSNavigationRailToggle

    private let items: [Item]
    @Binding private var selection: ID
    @Binding private var width: Width
    private let toggle: Toggle?
    private let label: String
    private let header: Header
    private let footer: Footer
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsWindow) private var window
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    /// The widths grow with the text, up to a point.
    @ScaledMetric private var textScale: CGFloat = 1

    /// - Parameters:
    ///   - width: What the person chose. A window under 840 wide draws `compact` whatever this says, without a toggle.
    ///   - toggle: Adds the button that changes `width`, at the end of the footer.
    ///   - accessibilityLabel: What VoiceOver reads for the group, such as "Main".
    public init(
        _ items: [Item],
        selection: Binding<ID>,
        width: Binding<Width> = .constant(.compact),
        toggle: Toggle? = nil,
        accessibilityLabel: String,
        @ViewBuilder header: () -> Header = { EmptyView() },
        @ViewBuilder footer: () -> Footer = { EmptyView() }
    ) {
        self.items = items
        _selection = selection
        _width = width
        self.toggle = toggle
        label = accessibilityLabel
        self.header = header()
        self.footer = footer()
    }

    public var body: some View {
        let style = theme.component("navigationRail")
        let stroke = style.stroke("stroke")
        let isCompact = shown == .compact
        let length = isCompact ? min(128, max(80, 80 * textScale)) : min(360, max(280, 280 * textScale))
        VStack(spacing: 0) {
            if Header.self != EmptyView.self { end(isCompact: isCompact) { header } }
            list(style, isCompact: isCompact)
            if Footer.self != EmptyView.self || showsToggle {
                end(isCompact: isCompact) {
                    footer
                    if showsToggle, let toggle { button(toggle) }
                }
            }
        }
        .padding(.vertical, theme.space.sm)
        .dsClearOfWindowControls(.top)
        .frame(width: length - stroke)
        .padding(.trailing, stroke)
        // The parts take their new places at once and only the edge moves, so no word is wrapped on the way.
        .transaction { if $0.animation != nil { $0.animation = nil } }
        .frame(width: length, alignment: .leading)
        .clipShape(DSTallClip())
        .background(alignment: .trailing) {
            theme.grounds.component("navigationRail").color("fill")
                .overlay(alignment: .trailing) { Rectangle().fill(theme.colors.border).frame(width: stroke) }
                .ignoresSafeArea(edges: [.vertical, .leading])
                .accessibilityHidden(true)
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }

    private var shown: Width { window == .medium ? .compact : width }
    private var showsToggle: Bool { toggle != nil && window != .medium }

    private func list(_ style: DSComponentStyle, isCompact: Bool) -> some View {
        let gap = isCompact ? max(style.space("gap"), theme.space.xs) : style.space("gap")
        let side = isCompact ? theme.space.xs : theme.space.md
        return ScrollView(showsIndicators: false) {
            VStack(spacing: gap) {
                ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                    DSNavigationItem(item: item, isSelected: item.id == selection, isCompact: isCompact, side: side) {
                        if item.id != selection { selection = item.id }
                    }
                    .dsPreviewState(previewState, onItem: index)
                    .dsUnderKeyboard()
                }
            }
            .dsTouchGap(vertical: gap)
            .padding(.vertical, theme.space.sm)
            .padding(.horizontal, side)
            .dsFocusMark(.places)
        }
        .scrollBounceBehavior(.basedOnSize)
        // The words of a compact item share its width, so they stop growing before nothing of them is left.
        .dynamicTypeSize(...(isCompact ? DynamicTypeSize.accessibility2 : .accessibility5))
    }

    private func end(isCompact: Bool, @ViewBuilder _ content: () -> some View) -> some View {
        let layout = isCompact ? AnyLayout(VStackLayout(spacing: theme.space.xs)) : AnyLayout(HStackLayout(spacing: theme.space.xs))
        return layout { content() }
            .frame(maxWidth: .infinity, alignment: isCompact ? .center : .leading)
            .padding(.vertical, theme.space.xs)
            .padding(.horizontal, isCompact ? theme.space.xs : theme.space.md)
            .fixedSize(horizontal: false, vertical: true)
            .dsUnderKeyboard()
    }

    private func button(_ toggle: Toggle) -> some View {
        let isExpanded = shown == .expanded
        return DSIconButton(.sidebar, accessibilityLabel: isExpanded ? toggle.collapseLabel : toggle.expandLabel, emphasis: .tertiary) {
            withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) { width = isExpanded ? .compact : .expanded }
        }
        .accessibilityValue(isExpanded ? toggle.expandedValue : toggle.collapsedValue)
    }
}

/// Cuts at the sides only. What runs on above and below, such as a fill under the status bar, stays.
struct DSTallClip: Shape {
    func path(in rect: CGRect) -> Path { Path(rect.insetBy(dx: 0, dy: -1000)) }
}

/// One place of a Navigation Rail or a Navigation Drawer. Both draw with the Rail's settings.
struct DSNavigationItem<ID: Hashable>: View {
    private enum Indicator: String, CaseIterable { case pill, bar, block }
    private enum BarColor: String, CaseIterable { case selected, accent }

    let item: DSTabBarItem<ID>
    let isSelected: Bool
    /// The label is under the glyph.
    let isCompact: Bool
    /// The room between the item and the edge that a `bar` stands on.
    let side: CGFloat
    let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var iconScale

    var body: some View {
        let style = theme.component("navigationRail")
        let indicator = style.option("indicator", as: Indicator.self)
        let colors = DSSelectionColors(
            style.option("selectedColor", as: DSSelectionColors.Word.self), theme: theme, on: theme.ground(DSColorRole(rawValue: style.option("fill")) ?? .bg)
        )
        // A round item is a capsule only while it is one line high.
        let radius = isCompact ? min(style.radius("radius"), theme.shape.lg) : style.radius("radius")
        let fill: DSFillStyle = switch indicator {
        case _ where !isSelected: .plain(style.color("restColor"))
        case .bar: .plain(colors.line)
        case .pill: colors.pill
        case .block: colors.block
        }
        Button(action: action) {
            content(style)
                .overlay {
                    if isSelected, indicator == .bar {
                        GeometryReader { area in
                            Rectangle()
                                .fill(style.option("barColor", as: BarColor.self) == .accent ? theme.marks.accentText : colors.bar)
                                .frame(width: theme.space.xs, height: area.size.height * 0.6)
                                .padding(.top, area.size.height * 0.2)
                                .padding(.leading, -side)
                        }
                        .accessibilityHidden(true)
                    }
                }
        }
        .buttonStyle(DSInsetPressableStyle(box: DSBox(fill, radius: radius)))
        .accessibilityLabel(item.label)
        .accessibilityValue(item.badge?.spoken ?? "")
        .accessibilityAddTraits(isSelected ? .isSelected : [])
        .accessibilityShowsLargeContentViewer { Text(item.label) }
    }

    @ViewBuilder private func content(_ style: DSComponentStyle) -> some View {
        let icon = DSIcon(item.glyph, fill: isSelected ? style.option("selectedGlyph", as: DSIcon.Fill.self) : .outline)
        if isCompact {
            VStack(spacing: theme.space.xxs) {
                DSCornerBadge(icon: theme.size.iconMd * iconScale, above: theme.space.sm, beside: theme.space.xxs, gap: theme.space.xxs, isCount: item.badge?.isCount != false) {
                    icon
                    badge
                }
                Text(item.label).dsTextStyle(theme.type.labelSmall).lineLimit(2).multilineTextAlignment(.center)
            }
            .padding(.vertical, theme.space.sm)
            .padding(.horizontal, theme.space.xxs)
            .frame(maxWidth: .infinity, minHeight: theme.size.row)
        } else {
            HStack(spacing: theme.space.md) {
                icon
                DSWords(item.label, style.text("text")).multilineTextAlignment(.leading).frame(maxWidth: .infinity, alignment: .leading)
                badge
            }
            .padding(.vertical, theme.space.xs)
            .padding(.horizontal, theme.space.md)
            .frame(minHeight: style.size("itemHeight"))
        }
    }

    @ViewBuilder private var badge: some View {
        if let badge = item.badge {
            let tone = theme.component("navigationRail").option("badgeTone", as: DSBadge.Tone.self)
            Group {
                switch badge {
                case let .count(count, _): DSBadge(kind: .count, tone: tone, count: count)
                case .dot: DSBadge(tone: tone)
                }
            }
            .fixedSize()
            .accessibilityHidden(true)
        }
    }
}

/// An icon, and a badge on its top trailing corner. The icon moves down for one that is taller than the room over it, and
/// one that is much larger stands beside the icon.
struct DSCornerBadge: Layout {
    /// The side of the icon, the room of its item over it and at its sides, and what is between it and a large badge.
    let icon, above, beside, gap: CGFloat
    var isCount = true

    /// How far down the icon the badge's lower edge is.
    private var low: CGFloat { icon * (1 - DSBadgeFit.lift(isCount: isCount)) }

    /// How far the icon moves down for a badge, and where the badge starts, from the start of the icon.
    func place(_ badge: CGSize, in width: CGFloat) -> (down: CGFloat, start: CGFloat) {
        let start = badge.height > icon * 1.5 ? icon + gap : icon * 0.75
        // It stays in its item.
        return (max(0, badge.height - low - above), min(start, (width + beside * 2 + icon) / 2 - badge.width))
    }

    private func badge(_ subviews: Subviews) -> CGSize { subviews.count > 1 ? subviews[1].sizeThatFits(.unspecified) : .zero }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? icon
        return CGSize(width: width, height: icon + place(badge(subviews), in: width).down)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let badge = badge(subviews), place = place(badge, in: bounds.width), start = bounds.midX - icon / 2, top = bounds.minY + place.down
        subviews[0].place(at: CGPoint(x: start, y: top), proposal: ProposedViewSize(width: icon, height: icon))
        guard subviews.count > 1 else { return }
        subviews[1].place(at: CGPoint(x: start + place.start, y: top + low - badge.height), proposal: .unspecified)
    }
}
