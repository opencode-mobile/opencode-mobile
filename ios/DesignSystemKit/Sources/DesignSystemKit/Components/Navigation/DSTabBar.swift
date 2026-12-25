import SwiftUI

/// One place of a Tab Bar. `badge` is a count of new things there.
public struct DSTabBarItem<ID: Hashable>: Identifiable {
    public let id: ID
    let glyph: DSGlyph
    let label: String
    let badge: Int?

    public init(id: ID, glyph: DSGlyph, label: String, badge: Int? = nil) {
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

    public init(_ items: [Item], selection: Binding<ID>, labels: Labels = .always) {
        self.items = items
        _selection = selection
        self.labels = labels
    }

    public var body: some View {
        let style = theme.component("tabBar")
        let stroke = style.stroke("stroke")
        let isPadded = style.option("indicator", as: DSTabBarIndicator.self) == .pill
        switch style.option("container", as: DSTabBarContainer.self) {
        case .floating:
            row(style, spacing: theme.space.xxs)
                .padding(theme.space.xs + stroke)
                .dsBox(DSBox(theme.fill(.surface, stroke: stroke), radius: style.radius("radius"), elevation: style.elevation("elevation")))
        case .docked:
            row(style, spacing: 0)
                .padding(isPadded ? theme.space.xs : 0)
                .padding(.top, stroke)
                .overlay(alignment: .top) {
                    Rectangle().fill(theme.colors.border).frame(height: stroke).accessibilityHidden(true)
                }
                .dsBox(DSBox(theme.fill(.surface), radius: theme.shape.none, elevation: style.elevation("elevation")))
                .background(theme.colors.surface, ignoresSafeAreaEdges: .bottom)
        }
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
    }
}

private enum DSTabBarIndicator: String, CaseIterable { case none, pill, bar, block }
private enum DSTabBarContainer: String, CaseIterable { case docked, floating }

private struct DSTabBarButton<ID: Hashable>: View {
    let item: DSTabBarItem<ID>
    let isSelected: Bool
    let labels: DSTabBarLabels
    let style: DSComponentStyle
    let action: () -> Void
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let colors = DSSelectionColors(style.option("selectedColor", as: DSSelectionColors.Word.self), theme: theme)
        let indicator = style.option("indicator", as: DSTabBarIndicator.self)
        let radius = style.radius("radius")
        Button(action: action) {
            VStack(spacing: theme.space.xxs) {
                DSIcon(item.glyph)
                    .overlay(alignment: .bottomLeading) {
                        if let badge = item.badge { DSTabBarBadge(count: badge, iconSize: theme.size.iconMd) }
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
        .buttonStyle(DSInsetPressableStyle(box: DSBox(fill(indicator, colors), radius: radius)))
        .accessibilityLabel(item.label)
        .accessibilityValue(item.badge?.formatted() ?? "")
        .accessibilityAddTraits(isSelected ? .isSelected : [])
        .accessibilityShowsLargeContentViewer { Text(item.label) }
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

/// The count over a tab's icon, drawn from Badge's settings. A stand-in until the bar can use `DSBadge`.
private struct DSTabBarBadge: View {
    let count: Int
    let iconSize: CGFloat
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("badge")
        Text(count.formatted())
            .dsTextStyle(style.text("text"))
            .padding(.horizontal, theme.space.xs)
            .frame(minWidth: theme.size.iconSm)
            .dsBox(DSBox(theme.fill(.solid, tone: .danger, stroke: style.stroke("stroke")), radius: style.radius("radius")))
            .fixedSize()
            // Hangs off the icon's top trailing corner without covering the middle of the glyph.
            .padding(.leading, iconSize * 0.65)
            .padding(.bottom, iconSize * 0.3)
            .accessibilityHidden(true)
    }
}
