import SwiftUI

/// One view of a set of Tabs.
public struct DSTabsItem<ID: Hashable>: Identifiable {
    public let id: ID
    let label: String
    let isEnabled: Bool

    public init(id: ID, label: String, isEnabled: Bool = true) {
        self.id = id
        self.label = label
        self.isEnabled = isEnabled
    }
}

public enum DSTabsWidth: String, CaseIterable, Sendable { case scroll, fill }

/// Switches between views inside one screen.
public struct DSTabs<ID: Hashable>: View {
    public typealias Item = DSTabsItem<ID>
    public typealias Width = DSTabsWidth
    private typealias Indicator = DSTabsIndicator

    private let items: [Item]
    @Binding private var selection: ID
    private let width: Width
    @FocusState private var focused: ID?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.dsBleed) private var bleed

    public init(_ items: [Item], selection: Binding<ID>, width: Width = .scroll) {
        self.items = items
        _selection = selection
        self.width = width
    }

    public var body: some View {
        let style = theme.component("tabs")
        let indicator = style.option("indicator", as: Indicator.self)
        Group {
            switch width {
            case .fill: row(style, indicator)
            case .scroll:
                ScrollViewReader { scroll in
                    ScrollView(.horizontal, showsIndicators: false) { row(style, indicator).padding(.horizontal, bleed) }
                        .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
                        .onAppear { scroll.scrollTo(selection) }
                        .onChange(of: selection) {
                            withAnimation(theme.motion.animation(.standard)) { scroll.scrollTo(selection) }
                        }
                }
            }
        }
        .background(alignment: .bottom) {
            Rectangle().fill(theme.colors.border).frame(height: style.stroke("rule")).accessibilityHidden(true)
        }
        .onKeyPress(.leftArrow) { move(layoutDirection == .leftToRight ? -1 : 1) }
        .onKeyPress(.rightArrow) { move(layoutDirection == .leftToRight ? 1 : -1) }
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isTabBar)
    }

    private func row(_ style: DSComponentStyle, _ indicator: Indicator) -> some View {
        HStack(spacing: indicator == .pill ? theme.space.xs : 0) {
            ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                button(item, style, indicator).dsPreviewState(previewState, onItem: index).id(item.id)
            }
        }
        .padding(.vertical, indicator == .pill ? theme.space.xs : 0)
        .animation(theme.motion.animation(.quick), value: selection)
    }

    private func button(_ item: Item, _ style: DSComponentStyle, _ indicator: Indicator) -> some View {
        let isSelected = item.id == selection
        let colors = DSSelectionColors(style.option("selectedColor", as: DSSelectionColors.Word.self), theme: theme)
        let fill: DSFillStyle = switch indicator {
        case _ where !isSelected: .plain(theme.colors.textMuted)
        case .underline: .plain(colors.line)
        case .pill: colors.pill
        case .block: colors.block
        }
        return Button { selection = item.id } label: {
            Text(item.label)
                .dsTextStyle(style.text("text"))
                .lineLimit(1)
                .padding(.horizontal, width == .fill ? theme.space.xs : theme.space.lg)
                .frame(maxWidth: width == .fill ? .infinity : nil, minHeight: indicator == .pill ? theme.size.controlMd : theme.size.touch)
                .overlay(alignment: .bottom) {
                    if isSelected, indicator == .underline { Rectangle().fill(colors.line).frame(height: theme.stroke.thick) }
                }
        }
        .buttonStyle(DSInsetPressableStyle(box: DSBox(fill, radius: indicator == .pill ? theme.shape.full : theme.shape.none)))
        .disabled(!item.isEnabled)
        .focused($focused, equals: item.id)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    /// Arrow keys select the next tab that can be selected, and go around at the ends.
    private func move(_ step: Int) -> KeyPress.Result {
        let enabled = items.filter(\.isEnabled)
        guard let index = enabled.firstIndex(where: { $0.id == focused ?? selection }) else { return .ignored }
        let next = enabled[(index + step + enabled.count) % enabled.count].id
        selection = next
        focused = next
        return .handled
    }
}

private enum DSTabsIndicator: String, CaseIterable { case underline, pill, block }
