import SwiftUI

/// One view of a set of Tabs.
public struct DSTabsItem<ID: Hashable>: Identifiable {
    public let id: ID
    let label: String
    let trailingIcon: DSGlyph?
    let isEnabled: Bool

    /// `trailingIcon` belongs to the tab and is not a button of its own.
    public init(id: ID, label: String, trailingIcon: DSGlyph? = nil, isEnabled: Bool = true) {
        self.id = id
        self.label = label
        self.trailingIcon = trailingIcon
        self.isEnabled = isEnabled
    }
}

public enum DSTabsWidth: String, CaseIterable, Sendable { case scroll, fill }

/// Switches between views inside one screen.
public struct DSTabs<ID: Hashable>: View {
    public typealias Item = DSTabsItem<ID>
    public typealias Width = DSTabsWidth
    private typealias Indicator = DSTabsIndicator
    private enum LineWidth: String, CaseIterable { case item, label }
    private enum EdgeOf: String, CaseIterable { case item, label }
    private enum Height: String, CaseIterable { case auto, controlSm, controlMd }
    private enum PillFill: String, CaseIterable { case auto, subtle }

    private let items: [Item]
    @Binding private var selection: ID
    private let width: Width
    private let look: DSTabsLook?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsBleed) private var bleed
    @State private var away = DSChosenAway()

    public init(_ items: [Item], selection: Binding<ID>, width: Width = .scroll, look: DSTabsLook? = nil) {
        self.items = items
        _selection = selection
        self.width = width
        self.look = look
    }

    public var body: some View {
        let style = theme.component("tabs", look: look)
        let indicator = style.option("indicator", as: Indicator.self)
        // A lower item keeps its touch area: the row has the room for it and gives it back outside.
        let reach = height(style).map { max(0, theme.size.touch - $0) / 2 } ?? 0
        Group {
            switch width {
            case .fill:
                ViewThatFits(in: .horizontal) {
                    row(style, indicator, layout: .fill)
                    scrolling(style, indicator, layout: .overflowing, reach: reach)
                }
            case .scroll: scrolling(style, indicator, layout: .scroll, reach: reach)
            }
        }
        .background(alignment: .bottom) {
            Rectangle().fill(theme.colors.border).frame(height: style.stroke("rule")).accessibilityHidden(true)
        }
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isTabBar)
    }

    private func scrolling(_ style: DSComponentStyle, _ indicator: Indicator, layout: RowLayout, reach: CGFloat) -> some View {
        ScrollViewReader { scroll in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 0) {
                    margin(.start)
                    row(style, indicator, layout: layout) { show(in: scroll) }
                    margin(.end)
                }
                .padding(.vertical, reach)
            }
                .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
                .onAppear { show(in: scroll) }
                .onChange(of: selection) {
                    // What a key chose has focus already, and is in place at once.
                    withAnimation(DSFullKeyboardAccess.hasFocus ? nil : theme.motion.animation(.standard)) { show(in: scroll) }
                }
        }
        .padding(.vertical, -reach)
    }

    /// The room of an Edge to Edge before the first item and after the last.
    private func margin(_ end: RowEnd) -> some View { Color.clear.frame(width: bleed, height: 0).id(end).accessibilityHidden(true) }

    /// The first and the last item bring the margin beside them along, so that they stand on the page's text edge.
    private func show(in scroll: ScrollViewProxy) {
        scroll.scrollTo(selection)
        guard bleed > 0 else { return }
        if selection == items.last?.id { scroll.scrollTo(RowEnd.end) } else if selection == items.first?.id { scroll.scrollTo(RowEnd.start) }
    }

    private func height(_ style: DSComponentStyle) -> CGFloat? {
        switch style.option("itemHeight", as: Height.self) {
        case .auto: nil
        case .controlSm: theme.size.controlSm
        case .controlMd: theme.size.controlMd
        }
    }

    private func row(_ style: DSComponentStyle, _ indicator: Indicator, layout: RowLayout, show: @escaping () -> Void = {}) -> some View {
        let gap = indicator == .pill || indicator == .none ? style.space("gap") : 0
        return (layout == .fill ? AnyLayout(DSEqualShares(gap: gap)) : AnyLayout(HStackLayout(spacing: gap))) {
            ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                button(item, style, indicator, layout: layout).dsPreviewState(previewState, onItem: index).id(item.id)
                    .modifier(DSStaysInView(id: item.id, isChosen: item.id == selection && layout != .fill, away: away, show: show))
            }
        }
        .padding(.vertical, indicator == .pill && height(style) == nil ? theme.space.xs : 0)
        .animation(theme.motion.animation(.quick), value: selection)
    }

    private func pill(_ style: DSComponentStyle, _ colors: DSSelectionColors) -> DSFillStyle {
        var fill = colors.pill
        let isText = style.option("selectedColor", as: DSSelectionColors.Word.self) == .text
        if isText, !theme.isOnGlass, style.option("pillFill", as: PillFill.self) == .subtle { fill.background = theme.colors.bgSubtle }
        return fill
    }

    private func button(_ item: Item, _ style: DSComponentStyle, _ indicator: Indicator, layout: RowLayout) -> some View {
        let isSelected = item.id == selection
        let colors = DSSelectionColors(style.option("selectedColor", as: DSSelectionColors.Word.self), theme: theme)
        let fill: DSFillStyle = switch indicator {
        case _ where !isSelected: .plain(theme.colors.textMuted)
        case .underline, .none: .plain(colors.line)
        case .pill: pill(style, colors)
        case .block: colors.block
        }
        let pads = layout == .scroll && style.option("edge", as: EdgeOf.self) == .label && (indicator == .underline || indicator == .none)
        let padX = layout == .fill ? theme.space.xs : style.space("padX")
        let lineIsLabel = style.option("indicatorWidth", as: LineWidth.self) == .label
        return Button { selection = item.id } label: {
            HStack(spacing: indicator == .pill ? theme.space.sm * 2 : theme.space.sm) {
                Text(item.label).dsTextStyle(style.text("text")).lineLimit(1).anchorPreference(key: DSTabsWords.self, value: .bounds) { $0 }
                if let icon = item.trailingIcon { DSIcon(icon, size: .small).anchorPreference(key: DSTabsMark.self, value: .bounds) { $0 } }
            }
                .padding(.leading, pads && item.id == items.first?.id ? 0 : padX)
                .padding(.trailing, pads && item.id == items.last?.id ? 0 : padX)
                .frame(maxWidth: layout == .fill ? .infinity : nil, minHeight: height(style) ?? (indicator == .pill ? theme.size.controlMd : theme.size.touch))
                // Between label and icon.
                .overlayPreferenceValue(DSTabsMark.self) { icon in
                    if indicator == .pill, let icon { DSTabsMarkLine(icon: icon) }
                }
                .overlayPreferenceValue(DSTabsWords.self) { words in
                    if isSelected, indicator == .underline { DSTabsLine(words: lineIsLabel ? words : nil, color: colors.bar) }
                }
        }
        .buttonStyle(DSInsetPressableStyle(box: DSBox(fill, radius: indicator == .pill ? style.radius("pillRadius") : theme.shape.none)))
        .disabled(!item.isEnabled)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

/// The margins at the two ends of a row that scrolls.
private enum RowEnd { case start, end }

/// How the items stand: each with a share of the width, as wide as they are, or that because a word did not fit its share. The
/// ends of that last one keep the room of an item.
private enum RowLayout { case fill, scroll, overflowing }

/// Items that share the width. Without a width it is as wide as makes the widest of them fit its share.
private struct DSEqualShares: Layout {
    let gap: CGFloat

    private func share(_ width: CGFloat, _ count: Int) -> CGFloat { max(0, (width - gap * CGFloat(count - 1)) / CGFloat(max(1, count))) }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let ideal = subviews.map { $0.sizeThatFits(.unspecified) }
        let width = proposal.width ?? (ideal.map(\.width).max() ?? 0) * CGFloat(subviews.count) + gap * CGFloat(max(0, subviews.count - 1))
        return CGSize(width: width, height: ideal.map(\.height).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let share = share(bounds.width, subviews.count)
        for (index, view) in subviews.enumerated() {
            view.place(at: CGPoint(x: bounds.minX + (share + gap) * CGFloat(index), y: bounds.minY), proposal: ProposedViewSize(width: share, height: bounds.height))
        }
    }
}

private struct DSTabsWords: PreferenceKey {
    static var defaultValue: Anchor<CGRect>? { nil }
    static func reduce(value: inout Anchor<CGRect>?, nextValue: () -> Anchor<CGRect>?) { value = value ?? nextValue() }
}

/// The line at the foot of the chosen item: as wide as that, or as its words.
private struct DSTabsLine: View {
    let words: Anchor<CGRect>?
    let color: Color
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var direction

    var body: some View {
        GeometryReader { area in
            let place = words.map { area[$0] } ?? CGRect(origin: .zero, size: area.size)
            Rectangle().fill(color)
                .frame(width: place.width, height: theme.stroke.thick)
                .offset(x: direction == .rightToLeft ? area.size.width - place.maxX : place.minX, y: area.size.height - theme.stroke.thick)
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

private struct DSTabsMark: PreferenceKey {
    static var defaultValue: Anchor<CGRect>? { nil }
    static func reduce(value: inout Anchor<CGRect>?, nextValue: () -> Anchor<CGRect>?) { value = value ?? nextValue() }
}

private struct DSTabsMarkLine: View {
    let icon: Anchor<CGRect>
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var direction
    @DSIconScale private var iconScale

    var body: some View {
        GeometryReader { area in
            let place = area[icon], height = theme.size.iconMd * iconScale
            Rectangle()
                .fill(theme.colors.borderStrong)
                .frame(width: theme.stroke.hairline, height: height)
                .offset(x: (direction == .rightToLeft ? area.size.width - place.maxX : place.minX) - theme.space.sm, y: (area.size.height - height) / 2)
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

private enum DSTabsIndicator: String, CaseIterable { case underline, pill, block, none }
