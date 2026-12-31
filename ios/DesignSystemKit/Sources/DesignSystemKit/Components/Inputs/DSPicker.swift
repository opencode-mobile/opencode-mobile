import SwiftUI

/// One choice of a Picker. Its leading content is decoration, such as an Avatar without a label.
public struct DSPickerOption<Value: Hashable> {
    let value: Value
    let label: String
    let detail: String?
    let isEnabled: Bool
    let leading: AnyView?

    public init<Leading: View>(
        _ value: Value, label: String, detail: String? = nil, isEnabled: Bool = true, @ViewBuilder leading: () -> Leading = { EmptyView() }
    ) {
        self.value = value
        self.label = label
        self.detail = detail
        self.isEnabled = isEnabled
        self.leading = Leading.self == EmptyView.self ? nil : AnyView(leading())
    }
}

public extension DSPickerOption where Value == String {
    /// An option whose label is its value.
    init(_ label: String, detail: String? = nil) { self.init(label, label: label, detail: detail) }
}

/// Options of a Picker under a header of their own.
public struct DSPickerSection<Value: Hashable> {
    let title: String?
    let options: [DSPickerOption<Value>]

    public init(_ title: String? = nil, options: [DSPickerOption<Value>]) {
        self.title = title
        self.options = options
    }
}

public enum DSPickerKind: String, CaseIterable, Sendable { case list, wheel }

/// One choice from a list shown in place, as rows or as a wheel. Behind a button it is a Select.
public struct DSPicker<Value: Hashable>: View {
    public typealias Kind = DSPickerKind

    private let sections: [DSPickerSection<Value>]
    @Binding private var selection: Value?
    private let kind: Kind
    private let label: String

    /// A nil selection is a choice nobody has made yet.
    public init(options: [DSPickerOption<Value>], selection: Binding<Value?>, kind: Kind = .list, accessibilityLabel: String) {
        self.init(sections: [DSPickerSection(options: options)], selection: selection, kind: kind, accessibilityLabel: accessibilityLabel)
    }

    /// A `wheel` has no headers and turns through the options of all sections.
    public init(sections: [DSPickerSection<Value>], selection: Binding<Value?>, kind: Kind = .list, accessibilityLabel: String) {
        self.sections = sections
        _selection = selection
        self.kind = kind
        label = accessibilityLabel
    }

    public var body: some View {
        switch kind {
        case .list: DSPickerList(sections: sections, selection: $selection, label: label)
        case .wheel: DSPickerWheel(options: sections.flatMap(\.options), selection: $selection, label: label)
        }
    }
}

private enum DSPickerSelection: String, CaseIterable { case check, fill, outline }

// MARK: List

private struct DSPickerList<Value: Hashable>: View {
    private enum Container: String, CaseIterable { case plain, card }
    private enum Separator: String, CaseIterable { case none, divider }

    let sections: [DSPickerSection<Value>]
    @Binding var selection: Value?
    let label: String
    @State private var typed = ""
    @FocusState private var hasFocus: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState

    var body: some View {
        let style = theme.component("picker"), cursor = hasFocus ? cursor.map { options[$0].value } : nil
        VStack(alignment: .leading, spacing: theme.space.lg) {
            ForEach(sections.indices, id: \.self) { index in
                VStack(alignment: .leading, spacing: theme.space.sm) {
                    if let title = sections[index].title { DSSectionHeader(title) }
                    rows(sections[index].options, isFirst: index == 0, cursor: cursor, style)
                }
                .accessibilityElement(children: .contain)
                .accessibilityLabel(sections[index].title ?? "")
            }
        }
        // A radio group: one stop, and the arrows choose.
        .dsKeyStop($hasFocus, action: press)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }

    private var options: [DSPickerOption<Value>] { sections.flatMap(\.options) }
    /// The option the keyboard is on: the chosen one, or the first while nobody has chosen.
    private var cursor: Int? { options.firstIndex { $0.value == selection } ?? options.firstIndex(where: \.isEnabled) }

    private func press(_ press: KeyPress) -> KeyPress.Result {
        guard press.modifiers.isDisjoint(with: [.command, .control, .option]), let cursor else { return .ignored }
        let options = options
        let to: Int?
        switch press.key {
        // Past the ends focus goes on to what is over or under the list.
        case .downArrow, .upArrow, .home, .end, .space, .return: to = DSPickerTurn.choice(press.key, from: cursor, in: options.map(\.isEnabled))
        default:
            guard let letter = press.characters.first, letter.isLetter || letter.isNumber else { return .ignored }
            typed += press.characters.lowercased()
            let word = typed
            Task {
                try? await Task.sleep(for: .milliseconds(700))
                if typed == word { typed = "" }
            }
            to = options.firstIndex { $0.isEnabled && $0.label.lowercased().hasPrefix(word) }
        }
        guard let to else { return .ignored }
        selection = options[to].value
        return .handled
    }

    private func rows(_ options: [DSPickerOption<Value>], isFirst: Bool, cursor: Value?, _ style: DSComponentStyle) -> some View {
        let isCard = style.option("container", as: Container.self) == .card
        let isDivided = style.option("separator", as: Separator.self) == .divider
        let line = isCard ? theme.component("listGroup").stroke("stroke") : 0
        let radius = style.radius("radius")
        return VStack(spacing: 0) {
            ForEach(options.indices, id: \.self) { index in
                if isDivided, index > 0 { DSDivider(color: style.separatorColor) }
                row(options[index], corners: isCard ? corners(index, of: options.count) : [], radius: max(0, radius - line), isCard: isCard, style)
                    // A state shown in the playground belongs to the first option.
                    .environment(\.dsPreviewState, options[index].value == cursor ? .focused : isFirst && index == 0 ? previewState : nil)
                    .dsShowsItself(options[index].value == cursor)
            }
        }
        .dsTouchGap(vertical: 0)
        .modifier(DSGroupBox(box: isCard ? DSBox(theme.grounds.fill(style.fill("fill"), stroke: line), radius: radius) : nil))
    }

    /// The edges of a card's row that are square, where it meets the next one.
    private func corners(_ index: Int, of count: Int) -> Edge.Set {
        switch (index == 0, index == count - 1) {
        case (true, true): []
        case (true, false): .bottom
        case (false, true): .top
        case (false, false): .all
        }
    }

    private func row(_ option: DSPickerOption<Value>, corners: Edge.Set, radius: CGFloat, isCard: Bool, _ style: DSComponentStyle) -> some View {
        let isSelected = option.value == selection
        let mark = style.option("selection", as: DSPickerSelection.self)
        let fill = isSelected && mark == .fill ? theme.fill(.soft) : theme.fill(.ghost)
        var box = DSBox(fill, radius: radius)
        box.squareEdges = corners
        return Button { selection = option.value } label: {
            DSPickerRowLayout(gap: theme.space.lg, lineGap: theme.space.sm) {
                option.leading?.accessibilityHidden(true).layoutValue(key: DSPickerRowLayout.Part.self, value: .leading)
                VStack(alignment: .leading, spacing: 0) {
                    DSWords(option.label, style.text("titleText"))
                    if let detail = option.detail {
                        DSWords(detail, theme.type.caption).foregroundStyle(isSelected && mark == .fill ? fill.content : theme.colors.textMuted)
                    }
                }
                .multilineTextAlignment(.leading)
                .frame(maxWidth: .infinity, alignment: .leading)
                if mark == .check { DSIcon(.check, tone: .accent).opacity(isSelected ? 1 : 0).layoutValue(key: DSPickerRowLayout.Part.self, value: .mark) }
                if option.leading != nil {
                    DSLongestWord([(option.label, style.text("titleText"))] + (option.detail.map { [($0, theme.type.caption)] } ?? []))
                        .layoutValue(key: DSPickerRowLayout.Part.self, value: .longestWord)
                }
            }
            .padding(.vertical, style.space("padY"))
            .padding(.horizontal, isCard ? theme.space.lg : theme.space.sm)
            .frame(minHeight: max(style.size("rowHeight"), theme.size.touch))
            .overlay {
                if isSelected, mark == .outline {
                    DSBoxShape(radius: radius, squareEdges: corners).strokeBorder(theme.marks.accentText, lineWidth: theme.stroke.thick)
                }
            }
        }
        .buttonStyle(DSInsetPressableStyle(box: box))
        // The content stays on the page's text edge and the fill reaches past it.
        .padding(.horizontal, isCard ? 0 : -theme.space.sm)
        .disabled(!option.isEnabled)
        .accessibilityLabel([option.label, option.detail].compactMap(\.self).joined(separator: ", "))
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

/// The leading slot, the text and the mark of an option. The leading slot goes above the text when the longest word would
/// have to break beside it.
struct DSPickerRowLayout: Layout {
    enum Part: LayoutValueKey {
        case leading, text, mark, longestWord
        static let defaultValue = Part.text
    }

    let gap: CGFloat
    /// Between the leading slot and the text under it.
    let lineGap: CGFloat

    private struct Plan {
        var leading, text, mark: (view: LayoutSubview, size: CGSize)?
        var isStacked = false
        var size = CGSize.zero
    }

    private func plan(_ subviews: Subviews, width: CGFloat?) -> Plan {
        func part(_ part: Part) -> LayoutSubview? { subviews.first { $0[Part.self] == part } }
        func whole(_ view: LayoutSubview?) -> (view: LayoutSubview, size: CGSize)? { view.map { ($0, $0.sizeThatFits(.unspecified)) } }
        var plan = Plan(leading: whole(part(.leading)), mark: whole(part(.mark)))
        let leading = plan.leading.map { $0.size.width + gap } ?? 0, mark = plan.mark.map { $0.size.width + gap } ?? 0
        let text = part(.text), word = part(.longestWord)?.sizeThatFits(.unspecified).width ?? 0
        let width = width.flatMap { $0.isFinite ? $0 : nil } ?? leading + (text?.sizeThatFits(.unspecified).width ?? 0) + mark
        plan.isStacked = plan.leading != nil && word > width - leading - mark + 0.01
        let room = max(0, width - mark - (plan.isStacked ? 0 : leading))
        plan.text = text.map { ($0, CGSize(width: room, height: $0.sizeThatFits(ProposedViewSize(width: room, height: nil)).height)) }
        let line = max(plan.text?.size.height ?? 0, plan.mark?.size.height ?? 0), top = plan.leading?.size.height ?? 0
        plan.size = CGSize(width: width, height: plan.isStacked ? top + lineGap + line : max(top, line))
        return plan
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        guard proposal.asksForLeast else { return plan(subviews, width: proposal.width).size }
        // The leading slot above the text.
        func least(_ parts: [Part]) -> CGFloat { subviews.filter { parts.contains($0[Part.self]) }.leastWidth }
        let mark = least([.mark])
        return plan(subviews, width: max(least([.leading]), least([.text, .longestWord]) + (mark > 0 ? mark + gap : 0))).size
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width), top = plan.leading?.size.height ?? 0
        let middle = plan.isStacked ? (bounds.minY + top + lineGap + bounds.maxY) / 2 : bounds.midY
        func place(_ part: (view: LayoutSubview, size: CGSize)?, x: CGFloat, middle: CGFloat) {
            part?.view.place(at: CGPoint(x: x, y: middle), anchor: .leading, proposal: ProposedViewSize(part?.size ?? .zero))
        }
        place(plan.leading, x: bounds.minX, middle: plan.isStacked ? bounds.minY + top / 2 : middle)
        place(plan.text, x: bounds.minX + (plan.isStacked ? 0 : plan.leading.map { $0.size.width + gap } ?? 0), middle: middle)
        place(plan.mark, x: bounds.maxX - (plan.mark?.size.width ?? 0), middle: middle)
        for view in subviews where view[Part.self] == .longestWord { view.place(at: bounds.origin, proposal: .zero) }
    }
}

// MARK: Wheel

/// How many rows a wheel shows.
enum DSWheelRoom {
    /// Nil where it does not turn and all its options stand under each other. Wheels side by side go on turning.
    static func rows(room: CGFloat, row: CGFloat, hasWheelBeside: Bool) -> Int? {
        [5, 3].first { CGFloat($0) * row <= room + 0.5 } ?? (hasWheelBeside ? 1 : nil)
    }
}

extension EnvironmentValues {
    @Entry var dsHasWheelBeside = false
}

private struct DSPickerWheel<Value: Hashable>: View {
    let options: [DSPickerOption<Value>]
    @Binding var selection: Value?
    let label: String
    @State private var line: CGFloat = 0
    @FocusState private var isFocused: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScrollRoom) private var scrollRoom
    @Environment(\.dsHasWheelBeside) private var hasWheelBeside
    @State private var window = CGFloat.infinity

    var body: some View {
        let height = max(theme.size.touch, line + theme.space.sm)
        let rows = DSWheelRoom.rows(room: min(scrollRoom ?? window, window), row: height, hasWheelBeside: hasWheelBeside)
        DSPickerWheelForm(options: options, selection: $selection, label: label, rows: rows, height: height, isFocused: $isFocused)
            // Laid out anew on its choice: where the last one stood is no choice of the new one.
            .id(rows)
            .background {
                Text(verbatim: " ").dsTextStyle(theme.component("picker").text("titleText")).hidden().accessibilityHidden(true)
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { line = $0 }
            }
            .dsReadsWindowHeight { window = $0 }
            // The new one is another control, so it has to be given the focus.
            .onChange(of: rows) { if isFocused { Task { isFocused = true } } }
    }
}

/// A wheel with so many rows, or without them all options.
private struct DSPickerWheelForm<Value: Hashable>: View {
    let options: [DSPickerOption<Value>]
    @Binding var selection: Value?
    let label: String
    let rows: Int?
    let height: CGFloat
    @FocusState.Binding var isFocused: Bool
    /// The option in the middle, while the wheel turns too.
    @State private var middle: Int?
    /// Where the code has put the wheel, which nobody turned there.
    @State private var placed: Int?
    /// Counts the options that passed under the finger, or that were chosen in another way.
    @State private var steps = 0
    @State private var typed = ""
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    var body: some View {
        let style = theme.component("picker"), mark = style.option("selection", as: DSPickerSelection.self)
        Group {
            if let rows { wheel(rows, mark, style) } else { standing(mark, style) }
        }
        .dsHaptic(.changed, steps)
    }

    /// All options under each other, where there is no room to turn. The keys are those of the wheel.
    private func standing(_ mark: DSPickerSelection, _ style: DSComponentStyle) -> some View {
        VStack(spacing: 0) {
            ForEach(options.indices, id: \.self) { index in
                let isChosen = index == chosen
                Button { choose(index) } label: {
                    label(index, isChosen: isChosen, mark, style).frame(minHeight: height)
                        .overlay { if isChosen, mark == .outline { outline(style) } }
                }
                .buttonStyle(DSInsetPressableStyle(box: DSBox(isChosen ? bandFill(mark) : theme.fill(.ghost), radius: style.radius("radius"))))
                .disabled(!options[index].isEnabled)
                .accessibilityAddTraits(isChosen ? .isSelected : [])
                .environment(\.dsPreviewState, isChosen && isFocused ? .focused : isChosen ? previewState : nil)
                .dsShowsItself(isChosen && isFocused)
            }
        }
        .dsTouchGap(vertical: 0)
        .dsKeyStop($isFocused) { key in
            switch key.key {
            case .upArrow, .downArrow, .pageUp, .pageDown, .home, .end: press(key)
            default: key.characters.first.map { $0.isLetter || $0.isNumber } == true && key.modifiers.isDisjoint(with: [.command, .control, .option])
                ? find(key.characters) : .ignored
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }

    private func wheel(_ rows: Int, _ mark: DSPickerSelection, _ style: DSComponentStyle) -> some View {
        // The middle row is never faded.
        let shown = CGFloat(rows), faded = min(0.35, (1 - 1 / shown) / 2)
        return ScrollView(.vertical, showsIndicators: false) {
            VStack(spacing: 0) {
                ForEach(options.indices, id: \.self) { index in row(index, mark, style) }
            }
            .scrollTargetLayout()
            .dsFocusMark(.restsItself)
        }
        .contentMargins(.vertical, (shown - 1) / 2 * height, for: .scrollContent)
        .scrollTargetBehavior(.viewAligned)
        .scrollPosition(id: $middle, anchor: .center)
        .frame(height: height * shown)
        .mask {
            LinearGradient(stops: [
                .init(color: rows == 1 ? .black : .clear, location: 0), .init(color: .black, location: faded), .init(color: .black, location: 1 - faded),
                .init(color: rows == 1 ? .black : .clear, location: 1),
            ], startPoint: .top, endPoint: .bottom)
        }
        .background { band(mark, style).frame(height: height).dsFocusMark(.heart) }
        .dsDimsWhenDisabled()
        .onAppear { if middle == nil { put(at: chosen) } }
        .onChange(of: selection) { if middle != chosen { turn(to: chosen, isAtOnce: isFocused) } }
        // It moved because its rows have another height.
        .onChange(of: height) { Task { put(at: chosen) } }
        .onChange(of: middle) {
            if middle != placed { steps += 1 }
            placed = nil
        }
        .task(id: middle) {
            do { try await Task.sleep(for: .milliseconds(150)) } catch { return } // Still turning.
            settle()
        }
        .focusable(isEnabled)
        .focused($isFocused)
        .focusEffectDisabled()
        .onKeyPress(keys: [.upArrow, .downArrow, .pageUp, .pageDown, .home, .end], action: press)
        .onKeyPress(characters: .alphanumerics) { find($0.characters) }
        // VoiceOver's frame is the wheel, not all of its options.
        .contentShape(.accessibility, Rectangle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(label)
        .accessibilityValue(options.indices.contains(chosen) ? options[chosen].label : "")
        .accessibilityAdjustableAction { direction in
            choose(DSPickerTurn.next(from: chosen, by: direction == .increment ? 1 : -1, in: options.map(\.isEnabled)), isAtOnce: true)
        }
    }

    private var chosen: Int { options.firstIndex { $0.value == selection } ?? options.firstIndex(where: \.isEnabled) ?? 0 }

    private func row(_ index: Int, _ mark: DSPickerSelection, _ style: DSComponentStyle) -> some View {
        label(index, isChosen: index == middle ?? chosen, mark, style)
            .opacity(options[index].isEnabled ? 1 : theme.state.disabledOpacity)
            .frame(height: height)
            .contentShape(Rectangle())
            .onTapGesture { if options[index].isEnabled { choose(index) } }
    }

    private func label(_ index: Int, isChosen: Bool, _ mark: DSPickerSelection, _ style: DSComponentStyle) -> some View {
        Text(options[index].label)
            .dsTextStyle(style.text("titleText"))
            .lineLimit(1)
            .foregroundStyle(!isChosen ? theme.colors.textMuted : mark == .fill ? theme.colors.onAccentSoft : theme.colors.text)
            .padding(.horizontal, theme.space.lg)
            .frame(maxWidth: .infinity)
    }

    private func bandFill(_ mark: DSPickerSelection) -> DSFillStyle {
        mark == .check ? theme.selected(theme.fill(.sunken)) : theme.fill(mark == .fill ? .soft : .ghost)
    }

    private func outline(_ style: DSComponentStyle) -> some View {
        dsShape(style.radius("radius")).strokeBorder(theme.marks.accentText, lineWidth: theme.stroke.thick)
    }

    private func band(_ mark: DSPickerSelection, _ style: DSComponentStyle) -> some View {
        let shape = dsShape(style.radius("radius"))
        return Color.clear
            .modifier(DSBoxModifier(box: DSBox(bandFill(mark), radius: style.radius("radius")), isPressed: previewState == .pressed, scales: false, hovers: false))
            .overlay { if mark == .outline { outline(style) } }
            .overlay { if isFocused || previewState == .focused { shape.strokeBorder(theme.colors.focus, lineWidth: theme.state.focusWidth) } }
            .accessibilityHidden(true)
    }

    // MARK: Turning

    /// The wheel turns for a finger. A key puts it in place.
    private func turn(to index: Int, isAtOnce: Bool = false) {
        withAnimation(reducesMotion || isAtOnce ? nil : theme.motion.animation(.standard)) { put(at: index) }
    }

    private func put(at index: Int) {
        guard middle != index else { return }
        placed = index
        middle = index
    }

    private func choose(_ index: Int, isAtOnce: Bool = false) {
        guard options.indices.contains(index) else { return }
        // One that the wheel was turned to has been felt already.
        if index != chosen, rows == nil || index != middle { steps += 1 }
        selection = options[index].value
        // The caller can hold on to another choice.
        turn(to: selection == options[index].value ? index : chosen, isAtOnce: isAtOnce)
    }

    /// Chooses what the wheel has come to rest on, or the nearest option in the direction it turned.
    private func settle() {
        guard let middle, options.indices.contains(middle), middle != chosen else { return }
        if options[middle].isEnabled {
            choose(middle)
        } else {
            choose(DSPickerTurn.next(from: middle, by: middle >= chosen ? 1 : -1, in: options.map(\.isEnabled), otherwise: chosen))
        }
    }

    private func press(_ press: KeyPress) -> KeyPress.Result {
        let isArrow = press.key == .upArrow || press.key == .downArrow
        // At an end the arrow goes on to the next control, as in the list. One that is held down stops there.
        if isArrow, press.phase != .repeat, DSPickerTurn.choice(press.key, from: chosen, in: options.map(\.isEnabled)) == nil { return .ignored }
        step(press.key)
        return .handled
    }

    private func step(_ key: KeyEquivalent) {
        let enabled = options.map(\.isEnabled), last = options.count - 1
        switch key {
        case .downArrow: choose(DSPickerTurn.next(from: chosen, by: 1, in: enabled), isAtOnce: true)
        case .upArrow: choose(DSPickerTurn.next(from: chosen, by: -1, in: enabled), isAtOnce: true)
        case .pageDown: choose(DSPickerTurn.page(from: chosen, by: 1, in: enabled, keepsArrows: !DSFullKeyboardAccess.isOn), isAtOnce: true)
        case .pageUp: choose(DSPickerTurn.page(from: chosen, by: -1, in: enabled, keepsArrows: !DSFullKeyboardAccess.isOn), isAtOnce: true)
        case .home: choose(DSPickerTurn.nearest(to: 0, by: 1, in: enabled) ?? chosen, isAtOnce: true)
        case .end: choose(DSPickerTurn.nearest(to: last, by: -1, in: enabled) ?? chosen, isAtOnce: true)
        default: break
        }
    }

    private func find(_ characters: String) -> KeyPress.Result {
        typed += characters.lowercased()
        let word = typed
        Task {
            try? await Task.sleep(for: .milliseconds(700))
            if typed == word { typed = "" }
        }
        guard let index = options.firstIndex(where: { $0.isEnabled && $0.label.lowercased().hasPrefix(word) }) else { return .ignored }
        choose(index, isAtOnce: true)
        return .handled
    }
}

/// Which option comes next in a list or on a wheel that passes over those that cannot be chosen.
enum DSPickerTurn {
    /// What a key chooses in a list. Nil when there is nothing further that way.
    static func choice(_ key: KeyEquivalent, from index: Int, in enabled: [Bool]) -> Int? {
        switch key {
        case .downArrow: nearest(to: index + 1, by: 1, in: enabled)
        case .upArrow: nearest(to: index - 1, by: -1, in: enabled)
        case .home: nearest(to: 0, by: 1, in: enabled)
        case .end: nearest(to: enabled.count - 1, by: -1, in: enabled)
        default: enabled[index] ? index : nil
        }
    }

    static func next(from index: Int, by step: Int, in enabled: [Bool], otherwise: Int? = nil) -> Int {
        nearest(to: index + step, by: step, in: enabled) ?? otherwise ?? index
    }

    /// Three further, or one where the wheel does not get the arrow keys, so that every option can be reached.
    static func page(from index: Int, by step: Int, in enabled: [Bool], keepsArrows: Bool) -> Int {
        guard keepsArrows else { return next(from: index, by: step, in: enabled) }
        return nearest(to: min(enabled.count - 1, max(0, index + 3 * step)), by: -step, in: enabled) ?? index
    }

    static func nearest(to index: Int, by step: Int, in enabled: [Bool]) -> Int? {
        sequence(first: index) { $0 + step }.prefix { enabled.indices.contains($0) }.first { enabled[$0] }
    }
}
