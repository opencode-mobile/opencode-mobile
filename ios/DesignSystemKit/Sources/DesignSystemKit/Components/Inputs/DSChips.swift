import SwiftUI

/// Small pills for filters and choices, one or many selected.
public struct DSChips<Value: Hashable>: View {
    public typealias Selection = DSChipsSelection
    public typealias Layout = DSChipsLayout
    public typealias Size = DSChipsSize

    private let items: [DSInputOption<Value>]
    private let selection: Selection
    private let selected: Set<Value>
    private let layout: Layout
    private let size: Size
    private let look: DSChipsLook?
    private let label: String
    private let leading: AnyView?
    private let onTap: (Value) -> Void
    /// Counts what the person changed.
    @State private var changes = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.isEnabled) private var isEnabled
    @State private var away = DSChosenAway()

    /// Exactly one chip selected, or none yet. `leading` is one component before the first chip, such as a small Avatar.
    /// It scrolls and wraps with the chips and is not one of the choices.
    public init(
        _ items: [DSInputOption<Value>], selection: Binding<Value?>, layout: Layout = .scroll, size: Size = .regular, look: DSChipsLook? = nil, accessibilityLabel: String,
        @ViewBuilder leading: () -> some View = { EmptyView() }
    ) {
        self.init(items, .single, selection.wrappedValue.map { [$0] } ?? [], layout, size, look, accessibilityLabel, leading()) { selection.wrappedValue = $0 }
    }

    /// Any number of chips selected.
    public init(
        _ items: [DSInputOption<Value>], selection: Binding<Set<Value>>, layout: Layout = .scroll, size: Size = .regular, look: DSChipsLook? = nil, accessibilityLabel: String,
        @ViewBuilder leading: () -> some View = { EmptyView() }
    ) {
        self.init(items, .multiple, selection.wrappedValue, layout, size, look, accessibilityLabel, leading()) {
            selection.wrappedValue.formSymmetricDifference([$0])
        }
    }

    /// Chips that start an action.
    public init(
        _ items: [DSInputOption<Value>], layout: Layout = .scroll, size: Size = .regular, look: DSChipsLook? = nil, accessibilityLabel: String, action: @escaping (Value) -> Void,
        @ViewBuilder leading: () -> some View = { EmptyView() }
    ) {
        self.init(items, .none, [], layout, size, look, accessibilityLabel, leading(), action)
    }

    private init(
        _ items: [DSInputOption<Value>], _ selection: Selection, _ selected: Set<Value>,
        _ layout: Layout, _ size: Size, _ look: DSChipsLook?, _ label: String, _ leading: some View, _ onTap: @escaping (Value) -> Void
    ) {
        self.items = items
        self.selection = selection
        self.selected = selected
        self.layout = layout
        self.size = size
        self.look = look
        self.label = label
        self.leading = leading is EmptyView ? nil : AnyView(leading)
        self.onTap = onTap
    }

    public var body: some View {
        let style = theme.component("chips", look: look)
        let gap = size == .mini ? theme.space.xs : style.space("gap")
        Group {
            switch layout {
            case .wrap: flow(style, gap: gap)
            case .scroll:
                // Room for the focus ring and the touch area, which the scroll view would cut off.
                let room = max(theme.state.focusWidth + theme.state.focusOffset, (theme.size.touch - style.size(size == .mini ? "heightMini" : "height")) / 2)
                DSSideways { reach in ScrollViewReader { scroll in
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: style.space("leadingGap")) {
                            leading?.dsTouchGap(horizontal: style.space("leadingGap"))
                            group(HStack(spacing: gap) { chips(style) { showHeld(in: scroll) } })
                        }
                        .padding(room).padding(.leading, reach.leading).padding(.trailing, reach.trailing).id(Self.row)
                    }
                    .padding(-room)
                    // The chosen chip is in view at the start, and in a style with wider chips.
                    .onChange(of: theme.style.id, initial: true) { showSelected(in: scroll) }
                } }
            }
        }
        .dsTouchGap(horizontal: gap, vertical: layout == .wrap ? lineGap(gap) : .infinity)
        .accessibilityElement(children: .contain)
        .dsTicks("chips", changes)
        .layoutValue(key: DSScrollsSideways.self, value: layout == .scroll)
    }

    /// What a screen reader calls by the label: the choices, without what stands before them.
    private func group(_ chips: some View) -> some View { chips.accessibilityElement(children: .contain).accessibilityLabel(label) }

    @ViewBuilder private func flow(_ style: DSComponentStyle, gap: CGFloat) -> some View {
        if let leading {
            // The flow keeps a place for the leading part, which is drawn over it and so stays out of the group.
            group(DSInputFlow(spacing: gap, lineSpacing: lineGap(gap), isCentered: true) {
                leading.hidden().disabled(true).accessibilityHidden(true)
                    .layoutValue(key: DSInputFlowGap.self, value: style.space("leadingGap"))
                    .anchorPreference(key: DSChipsLeadingPlace.self, value: .bounds) { $0 }
                chips(style)
            })
            .overlayPreferenceValue(DSChipsLeadingPlace.self) { place in
                GeometryReader { area in
                    if let place {
                        let frame = area[place]
                        leading.dsTouchGap(horizontal: style.space("leadingGap"), vertical: lineGap(gap))
                            .frame(width: frame.width, height: frame.height)
                            // Always first on the first line, so it starts where the line does, also from right to left.
                            .padding(.top, frame.minY)
                    }
                }
                .accessibilitySortPriority(1)
            }
        } else {
            group(DSInputFlow(spacing: gap, lineSpacing: lineGap(gap)) { chips(style) })
        }
    }

    private func lineGap(_ gap: CGFloat) -> CGFloat { size == .mini ? theme.space.sm : gap }

    private static var row: String { "dsChipsRow" }

    private func showSelected(in scroll: ScrollViewProxy) {
        guard selection == .single, let chosen = items.last(where: { selected.contains($0.value) }) else { return }
        show(chosen, in: scroll)
    }

    /// The first chosen one that nobody has scrolled away from.
    private func showHeld(in scroll: ScrollViewProxy) {
        guard let held = items.first(where: { selected.contains($0.value) && !away.ids.contains($0.id) }) else { return }
        show(held, in: scroll)
    }

    private func show(_ chosen: DSInputOption<Value>, in scroll: ScrollViewProxy) {
        // The last one brings the margin after it along.
        if chosen.value == items.last?.value { scroll.scrollTo(Self.row, anchor: .trailing) } else { scroll.scrollTo(chosen.id) }
    }

    private func glyphSide(_ style: DSComponentStyle) -> CGFloat {
        if size == .mini { return DSIcon.miniSide }
        return style.size("glyphSize", or: "between") ?? (theme.size.iconSm + theme.size.iconMd) / 2
    }

    private func tap(_ item: DSInputOption<Value>, isSelected: Bool) {
        // An action is a button, and a chosen one of a set stays chosen.
        if selection == .multiple || selection == .single && !isSelected { changes += 1 }
        onTap(item.value)
    }

    private func chips(_ style: DSComponentStyle, show: @escaping () -> Void = {}) -> some View {
        ForEach(items) { item in
            let isSelected = selected.contains(item.value), isPlain = !isEnabled && style.option("disabledLook") == "plain"
            let box = isPlain ? theme.plainChipBox(style) : theme.chipBox(style, isSelected: isSelected)
            let isSystem = style.option("press") == "system", wraps = style.option("overflow") == "wrap"
            Button { tap(item, isSelected: isSelected) } label: {
                HStack(spacing: size == .mini ? theme.space.xs : style.space("glyphGap")) {
                    if let dot = item.dot { DSDot(color: dot) } else if let icon = item.icon { DSIcon(icon, size: .small).sized(glyphSide(style)) }
                    // A row that scrolls has room for all of the words. Beside an icon a rounded width would cut them.
                    Text(item.label).dsTextStyle(size == .mini ? theme.type.labelSmall : style.text("text")).lineLimit(wraps ? nil : 1).fixedSize(horizontal: layout == .scroll, vertical: false)
                }
                .dsChipPadding(style, size)
                .modifier(DSChipFrame(box: isSystem ? box : nil))
            }
            .modifier(DSChipButton(box: isSystem ? nil : box))
            .modifier(DSKeepsStrength(isOn: isPlain || isSystem))
            .environment(\.dsIsChosenOnGlass, isSelected && theme.isOnGlass && style.option("selectedFill") == "outline")
            // A state shown in the playground belongs to the first chip.
            .environment(\.dsPreviewState, item.value == items.first?.value ? previewState : nil)
            .accessibilityLabel(item.spoken)
            .accessibilityIdentifier(item.identifier ?? "")
            .accessibilityAddTraits(isSelected ? .isSelected : [])
            .accessibilityAddTraits(selection == .multiple ? .isToggle : [])
            .dsHooksFocus(radius: box.radius) { tap(item, isSelected: isSelected) }
            .modifier(DSStaysInView(id: item.id, isChosen: isSelected && layout == .scroll, away: away, mayStartAway: selection == .multiple, show: show))
        }
    }
}

/// The box of a chip in the platform's own button, which has to hold it to fade it.
private struct DSChipFrame: ViewModifier {
    let box: DSBox?

    func body(content: Content) -> some View { if let box { content.dsBox(box).dsInSystemButton(radius: box.radius) } else { content } }
}

private struct DSChipButton: ViewModifier {
    /// Nil for the platform's own button.
    let box: DSBox?

    func body(content: Content) -> some View { if let box { content.buttonStyle(.dsPressable(box)) } else { content.buttonStyle(.plain) } }
}

/// For what is disabled and says so with its colours.
private struct DSKeepsStrength: ViewModifier {
    let isOn: Bool
    @Environment(\.dsSkipsDimming) private var skips

    func body(content: Content) -> some View { content.environment(\.dsSkipsDimming, skips || isOn) }
}

private struct DSChipsLeadingPlace: PreferenceKey {
    static var defaultValue: Anchor<CGRect>? { nil }
    static func reduce(value: inout Anchor<CGRect>?, nextValue: () -> Anchor<CGRect>?) { value = value ?? nextValue() }
}

public enum DSChipsSelection: String, CaseIterable, Sendable { case single, multiple, none }
public enum DSChipsLayout: String, CaseIterable, Sendable { case scroll, wrap }
/// `mini` is for a line of small text. One row has one size.
public enum DSChipsSize: String, CaseIterable, Sendable { case regular, mini }

/// Select's `chip` shape uses these too.
extension DSTheme {
    func chipBox(_ style: DSComponentStyle, isSelected: Bool) -> DSBox {
        // The line lies over the edge, so a chosen chip does not grow by it.
        let stroke = isSelected ? max(style.stroke("stroke"), style.stroke("selectedStroke")) : style.stroke("stroke")
        let look: DSFillStyle = if isSelected {
            switch style.option("selectedFill") {
            case "neutral": selected(fill(.sunken))
            // The line may be round every chip.
            case "surface": fill(.surface, stroke: stroke)
            case "outline": selectedByInk(fill(.outline, tone: .accent, stroke: stroke))
            default: fill(style.fill("selectedFill"), tone: .selection, stroke: stroke)
            }
        } else {
            style.option("fill") == "ghost" ? .plain(colors.textMuted) : fill(style.fill("fill"), stroke: stroke)
        }
        return DSBox(isSelected ? look : softened(look, style), radius: style.radius("radius")).filledExactly
    }

    /// `disabledLook: plain`, chosen or not.
    func plainChipBox(_ style: DSComponentStyle) -> DSBox {
        var look = fill(.surface, stroke: style.stroke("stroke"))
        (look.border, look.content) = (look.border.map { _ in colors[.borderSoft] }, colors.textMuted)
        return DSBox(look, radius: style.radius("radius")).filledExactly
    }

    private func softened(_ look: DSFillStyle, _ style: DSComponentStyle) -> DSFillStyle {
        guard look.border != nil, style.option("lineColor") == "borderSoft" else { return look }
        var look = look
        look.border = colors[.borderSoft]
        return look
    }
}

extension View {
    func dsChipPadding(_ style: DSComponentStyle, _ size: DSChipsSize = .regular) -> some View {
        modifier(DSChipPadding(height: style.size(size == .mini ? "heightMini" : "height"), padY: size == .mini ? nil : style.space("padY"), isMini: size == .mini))
    }
}

private struct DSChipPadding: ViewModifier {
    let height: CGFloat
    let padY: CGFloat?
    let isMini: Bool
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        content
            .padding(.horizontal, isMini ? theme.space.sm : theme.space.md)
            .padding(.vertical, padY ?? theme.space.xxs)
            .frame(minHeight: height)
    }
}
