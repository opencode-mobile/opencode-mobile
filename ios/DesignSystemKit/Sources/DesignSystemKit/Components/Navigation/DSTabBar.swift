import SwiftUI

/// What marks something new in a place of a Tab Bar or a Navigation Rail: a count, which can be written as a plain number,
/// or a dot. The label is what VoiceOver reads for it, such as "3 new"; a count without one reads its number.
public enum DSTabBarBadge: ExpressibleByIntegerLiteral, Sendable {
    case count(Int, accessibilityLabel: String? = nil)
    case dot(accessibilityLabel: String)

    public init(integerLiteral value: Int) { self = .count(value) }
}

extension DSTabBarBadge {
    var spoken: String {
        switch self {
        case let .count(count, label): label ?? count.formatted()
        case let .dot(label): label
        }
    }
}

/// One place of a Tab Bar, a Navigation Rail or a Navigation Drawer.
public struct DSTabBarItem<ID: Hashable>: Identifiable {
    public let id: ID
    let glyph: DSGlyph
    let label: String
    let badge: DSTabBarBadge?

    public init(id: ID, glyph: DSGlyph, label: String, badge: DSTabBarBadge? = nil) {
        self.id = id
        self.glyph = glyph
        self.label = label
        self.badge = badge
    }
}

public enum DSTabBarLabels: String, CaseIterable, Sendable { case always, selected, none }

/// The bar at the bottom that switches between the main places of an app.
public struct DSTabBar<ID: Hashable>: View {
    public typealias Item = DSTabBarItem<ID>
    public typealias Labels = DSTabBarLabels

    private let items: [Item]
    @Binding private var selection: ID
    private let labels: Labels
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsBarPlacement) private var placement
    @Environment(\.dsHidesTabBar) private var isHidden

    public init(_ items: [Item], selection: Binding<ID>, labels: Labels = .always) {
        self.items = items
        _selection = selection
        self.labels = labels
    }

    public var body: some View {
        // A Navigation Rail beside the screen holds the same places.
        if !isHidden { bar.preference(key: DSStaysUnderKeyboard.self, value: true) }
    }

    /// The same views in every style, so an item keeps the keyboard's focus when the style changes.
    private var bar: some View {
        let style = theme.component("tabBar")
        let stroke = style.stroke("stroke")
        let isPadded = style.option("indicator", as: DSTabBarIndicator.self) == .pill
        let floats = style.option("container", as: DSTabBarContainer.self) == .floating
        let padding = isPadded ? theme.space.xs : 0, floating = DSBox(fill(style, stroke: stroke), radius: style.radius("radius"), elevation: style.elevation("elevation"))
        return row(style, spacing: floats ? theme.space.xxs : 0)
            .padding(floats ? theme.space.xs : padding)
            // A docked bar runs on under a button beside its items.
            .padding(.vertical, !floats && placement.trailing != nil && !isPadded ? theme.space.xs : 0)
            .padding(.trailing, floats ? 0 : placement.trailing.map { $0 - padding } ?? 0)
            .padding(.top, floats ? 0 : stroke)
            .modifier(DSGroupBox(box: floats ? floating : nil))
            .overlay(alignment: .top) {
                if !floats {
                    Rectangle().fill(theme.colors.border).frame(height: stroke).ignoresSafeArea(edges: .horizontal).accessibilityHidden(true)
                }
            }
            // One shape out to the edges of the screen, or its shadow would show under the items.
            .background {
                if !floats {
                    Color.clear.dsBox(DSBox(fill(style), radius: theme.shape.none, elevation: style.elevation("elevation")))
                        .ignoresSafeArea(edges: [.bottom, .horizontal])
                }
            }
            .padding(.leading, floats ? placement.margin : 0)
            .padding(.trailing, floats ? placement.trailing ?? placement.margin : 0)
            .padding(.bottom, floats ? placement.bottomGap : 0)
    }

    private func fill(_ style: DSComponentStyle, stroke: CGFloat = 0) -> DSFillStyle {
        var fill = theme.fill(.surface, stroke: stroke)
        fill.background = style.color("fill")
        return fill
    }

    private func row(_ style: DSComponentStyle, spacing: CGFloat) -> some View {
        HStack(spacing: spacing) {
            ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                DSTabBarButton(item: item, isSelected: item.id == selection, labels: labels, style: style) { selection = item.id }
                    .dsPreviewState(previewState, onItem: index)
            }
        }
        .fixedSize(horizontal: false, vertical: true)
        // The items share one width, so their labels stop growing before nothing of them is left.
        .dynamicTypeSize(...DynamicTypeSize.accessibility1)
        .animation(theme.motion.animation(.quick), value: selection)
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isTabBar)
        .dsFocusMark(.places)
    }
}

private enum DSTabBarIndicator: String, CaseIterable { case none, pill, bar, block }
enum DSTabBarContainer: String, CaseIterable { case docked, floating }

private struct DSTabBarButton<ID: Hashable>: View {
    let item: DSTabBarItem<ID>
    let isSelected: Bool
    let labels: DSTabBarLabels
    let style: DSComponentStyle
    let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var iconScale

    var body: some View {
        let colors = DSSelectionColors(style.option("selectedColor", as: DSSelectionColors.Word.self), theme: theme)
        let indicator = style.option("indicator", as: DSTabBarIndicator.self)
        let radius = style.radius("radius")
        // A block in a docked bar runs from edge to edge.
        let isRound = indicator == .pill || style.option("container", as: DSTabBarContainer.self) == .floating
        Button(action: action) {
            VStack(spacing: theme.space.xxs) {
                DSIcon(item.glyph, fill: isSelected ? style.option("selectedGlyph", as: DSIcon.Fill.self) : .outline)
                    .overlay(alignment: .bottomLeading) {
                        if let badge = item.badge { mark(badge) }
                    }
                if labels == .always || labels == .selected && isSelected {
                    Text(item.label).dsTextStyle(style.text("text")).lineLimit(1)
                }
            }
            .padding(theme.space.xs)
            .frame(maxWidth: .infinity, minHeight: theme.size.row, maxHeight: .infinity)
            .overlay(alignment: .top) {
                if isSelected, indicator == .bar {
                    dsShape(radius).fill(colors.line).frame(height: theme.stroke.thick).padding(.horizontal, theme.space.md)
                }
            }
        }
        .buttonStyle(DSInsetPressableStyle(box: DSBox(fill(indicator, colors), radius: isRound ? radius : theme.shape.none)))
        .accessibilityLabel(item.label)
        .accessibilityValue(item.badge?.spoken ?? "")
        .accessibilityAddTraits(isSelected ? .isSelected : [])
        .accessibilityShowsLargeContentViewer { Text(item.label) }
    }

    /// Hangs off the icon's top trailing corner without covering the middle of the glyph.
    private func mark(_ badge: DSTabBarBadge) -> some View {
        Group {
            switch badge {
            case let .count(count, _): DSBadge(kind: .count, count: count)
            case .dot: DSBadge()
            }
        }
        .fixedSize()
        .padding(.leading, theme.size.iconMd * iconScale * 0.75)
        .padding(.bottom, theme.size.iconMd * iconScale * 0.4)
        .accessibilityHidden(true)
    }

    private func fill(_ indicator: DSTabBarIndicator, _ colors: DSSelectionColors) -> DSFillStyle {
        guard isSelected else { return .plain(theme.colors.textMuted) }
        return switch indicator {
        case .none, .bar: .plain(colors.line)
        case .pill: colors.pill
        case .block: colors.block
        }
    }
}
