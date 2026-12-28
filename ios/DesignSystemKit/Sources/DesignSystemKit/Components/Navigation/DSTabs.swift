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

    private let items: [Item]
    @Binding private var selection: ID
    private let width: Width
    private let look: DSTabsLook?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsBleed) private var bleed

    public init(_ items: [Item], selection: Binding<ID>, width: Width = .scroll, look: DSTabsLook? = nil) {
        self.items = items
        _selection = selection
        self.width = width
        self.look = look
    }

    public var body: some View {
        let style = theme.component("tabs", look: look)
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
                            // What a key chose has focus already, and is in place at once.
                            withAnimation(DSFullKeyboardAccess.hasFocus ? nil : theme.motion.animation(.standard)) { scroll.scrollTo(selection) }
                        }
                }
            }
        }
        .background(alignment: .bottom) {
            Rectangle().fill(theme.colors.border).frame(height: style.stroke("rule")).accessibilityHidden(true)
        }
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isTabBar)
    }

    private func row(_ style: DSComponentStyle, _ indicator: Indicator) -> some View {
        HStack(spacing: indicator == .pill ? style.space("gap") : 0) {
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
            HStack(spacing: indicator == .pill ? theme.space.sm * 2 : theme.space.sm) {
                Text(item.label).dsTextStyle(style.text("text")).lineLimit(1)
                if let icon = item.trailingIcon { DSIcon(icon, size: .small).anchorPreference(key: DSTabsMark.self, value: .bounds) { $0 } }
            }
                .padding(.horizontal, width == .fill ? theme.space.xs : style.space("padX"))
                .frame(maxWidth: width == .fill ? .infinity : nil, minHeight: indicator == .pill ? theme.size.controlMd : theme.size.touch)
                // Between label and icon.
                .overlayPreferenceValue(DSTabsMark.self) { icon in
                    if indicator == .pill, let icon { DSTabsMarkLine(icon: icon) }
                }
                .overlay(alignment: .bottom) {
                    if isSelected, indicator == .underline { Rectangle().fill(colors.bar).frame(height: theme.stroke.thick) }
                }
        }
        .buttonStyle(DSInsetPressableStyle(box: DSBox(fill, radius: indicator == .pill ? theme.shape.full : theme.shape.none)))
        .disabled(!item.isEnabled)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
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

private enum DSTabsIndicator: String, CaseIterable { case underline, pill, block }
