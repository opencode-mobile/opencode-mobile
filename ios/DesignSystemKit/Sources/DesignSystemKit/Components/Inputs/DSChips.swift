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

    /// Chips that start an action. One in `selected` is drawn as chosen, for a menu whose value is not the usual one.
    public init(
        _ items: [DSInputOption<Value>], layout: Layout = .scroll, size: Size = .regular, look: DSChipsLook? = nil, accessibilityLabel: String, selected: Set<Value> = [], action: @escaping (Value) -> Void,
        @ViewBuilder leading: () -> some View = { EmptyView() }
    ) {
        self.init(items, .none, selected, layout, size, look, accessibilityLabel, leading(), action)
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
        if let units = style.between("glyph") { return units }
        return style.size("glyphSize", or: "between") ?? (theme.size.iconSm + theme.size.iconMd) / 2
    }

    private func tap(_ item: DSInputOption<Value>, isSelected: Bool) {
        // An action is a button, and a chosen one of a set stays chosen.
        if selection == .multiple || selection == .single && !isSelected { changes += 1 }
        onTap(item.value)
    }

    private func lettering(_ letter: DSLeadingLetter, _ style: DSComponentStyle, _ strength: CGFloat) -> some View {
        let side = style.between("letter") ?? theme.size.iconMd, size = style.between("letterText") ?? 10
        let face: Font = letter.isEmoji ? .system(size: style.emojiSize) : .system(
            size: size, weight: style.option("letterWeight") == "bold" ? .bold : .semibold, design: style.option("letterFace") == "rounded" ? .rounded : style.text("text").design
        )
        return Text(verbatim: letter.letter).font(face).foregroundStyle(letter.color)
            .lineLimit(1).fixedSize().opacity(strength)
            .frame(width: side, height: side).background(letter.ground.opacity(strength), in: Circle()).accessibilityHidden(true)
    }

    private func chips(_ style: DSComponentStyle, show: @escaping () -> Void = {}) -> some View {
        ForEach(items) { item in
            let isSelected = selected.contains(item.value), isPlain = !isEnabled && style.option("disabledLook") == "plain"
            let isFaint = !isEnabled && style.option("disabledLook") == "faint", isSystem = style.option("press") == "system"
            // Every part is weaker by itself, so that the words let the chip through. The platform's button leaves that to the parts.
            let faded = isFaint ? style.between("disabled") ?? 1 : nil, strength = isSystem ? faded ?? 1 : 1
            let box = isFaint ? theme.chipBox(style, isSelected: isSelected).faint(theme.colors.textFaint, strength) : isPlain ? theme.plainChipBox(style) : theme.chipBox(style, isSelected: isSelected)
            let wraps = style.option("overflow") == "wrap"
            Button { tap(item, isSelected: isSelected) } label: {
                HStack(spacing: size == .mini ? theme.space.xs : style.between("glyphGap") ?? style.space("glyphGap")) {
                    if let letter = item.letter { lettering(letter, style, strength) } else if let dot = item.dot { DSDot(color: dot) } else if let icon = item.icon { DSIcon(icon, size: .small).sized(glyphSide(style)) }
                    // A row that scrolls has room for all of the words. Beside an icon a rounded width would cut them.
                    Text(item.label).dsTextStyle(size == .mini ? theme.type.labelSmall : style.text("text", weight: "weight")).lineLimit(wraps ? nil : 1).fixedSize(horizontal: layout == .scroll && style.labelWidth == nil, vertical: false)
                        .modifier(DSWidest(width: style.labelWidth))
                    if item.opensMenu { DSIcon(.chevronDown, size: .small).sized(glyphSide(style)).accessibilityHidden(true) }
                }
                .dsChipPadding(style, size, opensMenu: item.opensMenu)
                .modifier(DSChipFrame(box: isSystem ? box : nil))
            }
            .modifier(DSChipButton(box: isSystem ? nil : box, move: style.animation("press", or: nil), faded: faded))
            .modifier(DSKeepsStrength(isOn: isPlain || isSystem))
            .environment(\.dsIsChosenOnGlass, isSelected && theme.isOnGlass && style.option("selectedFill") == "outline")
            // A state shown in the playground belongs to the first chip.
            .environment(\.dsPreviewState, item.isMenuOpen ? .pressed : item.value == items.first?.value ? previewState : nil)
            .accessibilityLabel(item.spoken)
            .accessibilityIdentifier(item.identifier ?? "")
            .accessibilityAddTraits(isSelected ? .isSelected : [])
            .accessibilityAddTraits(selection == .multiple || item.isSwitch ? .isToggle : [])
            .dsHooksFocus(radius: box.radius) { tap(item, isSelected: isSelected) }
            .modifier(DSStaysInView(id: item.id, isChosen: isSelected && layout == .scroll, away: away, mayStartAway: selection == .multiple, show: show))
        }
    }
}

/// No wider than this, and cut there.
private struct DSWidest: ViewModifier {
    let width: CGFloat?

    func body(content: Content) -> some View { if let width { content.frame(maxWidth: width).fixedSize(horizontal: true, vertical: false) } else { content } }
}

private extension DSComponentStyle {
    var labelWidth: CGFloat? { between("labelWidth") }
}

extension DSComponentStyle {
    /// An emoji fills less of its box than a letter does, so in the usual badge of 20 it is 13 where a letter is 10. It grows with the badge.
    var emojiSize: CGFloat { between("emojiText") ?? 13 * (between("letter") ?? 20) / 20 }
}

/// The box of a chip in the platform's own button, which has to hold it to fade it.
private struct DSChipFrame: ViewModifier {
    let box: DSBox?

    func body(content: Content) -> some View { if let box { content.dsBox(box).dsInSystemButton(radius: box.radius) } else { content } }
}

private struct DSChipButton: ViewModifier {
    /// Nil for the platform's own button.
    let box: DSBox?
    let move: Animation?
    /// How strong each part is while disabled, where the chip has a strength of its own.
    let faded: CGFloat?

    func body(content: Content) -> some View { if let box { content.buttonStyle(DSPressableStyle(box: box, look: DSPressLook(move: move), disabledOpacity: faded, fadesInParts: faded != nil)) } else { content.buttonStyle(.plain) } }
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
            case "wash": DSFillStyle(
                    background: colors.accent.opacity(style.between("selectedWash") ?? 0.12), content: colors.accentText,
                    border: colors.accent.opacity(style.between("selectedLine") ?? 0.3), borderWidth: max(stroke, self.stroke.thin)
                )
            case "outline": selectedByInk(fill(.outline, tone: .accent, stroke: stroke))
            default: fill(style.fill("selectedFill"), tone: .selection, stroke: stroke)
            }
        } else {
            style.option("fill") == "ghost" ? .plain(colors.textMuted) : style.option("fill") == "wash"
                ? DSFillStyle(background: colors.text.opacity(style.between("wash") ?? 0.08), content: colors.text, border: nil, borderWidth: 0) : fill(style.fill("fill"), stroke: stroke)
        }
        return DSBox(isSelected ? look : inked(softened(look, style), style), radius: style.radius("radius")).filledExactly
    }

    /// `disabledLook: plain`, chosen or not.
    func plainChipBox(_ style: DSComponentStyle) -> DSBox {
        var look = fill(.surface, stroke: style.stroke("stroke"))
        (look.border, look.content) = (look.border.map { _ in colors[.borderSoft] }, colors.textMuted)
        return DSBox(look, radius: style.radius("radius")).filledExactly
    }

    private func inked(_ look: DSFillStyle, _ style: DSComponentStyle) -> DSFillStyle {
        style.option("labelColor") == "textMuted" && !isOnGlass ? look.withContent(colors.textMuted) : look
    }

    private func softened(_ look: DSFillStyle, _ style: DSComponentStyle) -> DSFillStyle {
        guard look.border != nil, style.option("lineColor") == "borderSoft" else { return look }
        var look = look
        look.border = colors[.borderSoft]
        return look
    }
}

extension View {
    func dsChipPadding(_ style: DSComponentStyle, _ size: DSChipsSize = .regular, opensMenu: Bool = false) -> some View {
        modifier(DSChipPadding(height: style.size(size == .mini ? "heightMini" : "height"), padY: size == .mini ? nil : style.space("padY"), isMini: size == .mini, start: style.between("padStart"), end: opensMenu ? style.between("padMenu") : style.between("padEnd")))
    }
}

private struct DSChipPadding: ViewModifier {
    let height: CGFloat
    let padY: CGFloat?
    let isMini: Bool
    let start, end: CGFloat?
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        content
            .padding(.leading, isMini ? theme.space.sm : start ?? theme.space.md)
            .padding(.trailing, isMini ? theme.space.sm : end ?? theme.space.md)
            .padding(.vertical, padY ?? theme.space.xxs)
            .frame(minHeight: height)
    }
}
