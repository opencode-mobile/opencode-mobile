import SwiftUI

/// One row of a tree. With `items` it is a branch, which a tap opens and closes; without them it is a leaf.
public struct DSTreeItem: Identifiable {
    public let id: String
    let glyph: DSGlyph?
    let tone: DSTone?
    let leading: AnyView?
    let leadingColor: Color?
    public let title: String
    let titleMaxLines: Int?
    let titleCut: DSCut
    let subtitle: String?
    let subtitleMaxLines: Int?
    let subtitleCut: DSCut
    let tag: AnyView?
    let trailing: AnyView?
    let isSelected, isDimmed, isLoading: Bool
    let loadingLabel, accessibilityLabel: String?
    let startsOpen: Bool
    var items: [DSTreeItem]?

    /// - Parameters:
    ///   - id: Told apart from its neighbours under the same branch. The title when it is nil.
    ///   - tone: Colours the glyph and makes it solid where it can be.
    ///   - isOpen: Whether a branch starts open. From then on the tree keeps that itself.
    ///   - titleMaxLines, subtitleMaxLines: After so many lines the words are cut. Without them they wrap.
    ///   - titleCut, subtitleCut: Where words of one line are cut, so that the end of a name or of a path stays.
    ///   - tag: A small Tag after the words. `tagContent` takes its place.
    ///   - isDimmed: Draws the picture and the words weaker. The row can still be tapped, and nobody hears it: say in the tag why.
    ///   - isLoading: What is under the branch is on its way. VoiceOver reads `loadingLabel` in place of expanded or collapsed.
    ///   - accessibilityLabel: In place of title, subtitle and tag.
    ///   - leading: A picture of the caller's in place of the glyph, such as one for each kind of file.
    ///   - leadingColor: For a `leading` of one colour, which then draws in the colour around it. A dimmed row mixes its strength into that colour, as it
    ///     does for a glyph. Without it `leading` is a picture with colours of its own, and fades as a whole.
    ///   - trailing: Something that only shows something, such as a Badge.
    public init(
        id: String? = nil, glyph: DSGlyph? = nil, tone: DSTone? = nil, title: String, titleMaxLines: Int? = nil, titleCut: DSCut = .end,
        subtitle: String? = nil, subtitleMaxLines: Int? = nil, subtitleCut: DSCut = .end, tag: String? = nil,
        isSelected: Bool = false, isDimmed: Bool = false, isLoading: Bool = false, loadingLabel: String? = nil, accessibilityLabel: String? = nil,
        isOpen: Bool = false, items: [DSTreeItem]? = nil, leadingColor: Color? = nil,
        @ViewBuilder leading: () -> some View = { EmptyView() }, @ViewBuilder tagContent: () -> some View = { EmptyView() },
        @ViewBuilder trailing: () -> some View = { EmptyView() }
    ) {
        self.id = id ?? title
        self.glyph = glyph
        self.tone = tone
        self.title = title
        self.titleMaxLines = titleMaxLines
        self.titleCut = titleCut
        self.subtitle = subtitle
        self.subtitleMaxLines = subtitleMaxLines
        self.subtitleCut = subtitleCut
        self.isSelected = isSelected
        self.isDimmed = isDimmed
        self.isLoading = isLoading
        self.loadingLabel = loadingLabel
        self.accessibilityLabel = accessibilityLabel
        self.leadingColor = leadingColor
        startsOpen = isOpen
        self.items = items
        func slot(_ view: some View) -> AnyView? { view is EmptyView ? nil : AnyView(view) }
        self.leading = slot(leading())
        self.tag = slot(tagContent()) ?? tag.map { AnyView(DSTag($0, size: .small)) }
        self.trailing = slot(trailing())
    }
}

/// Where words of one line that are too long for it are cut.
public enum DSCut: String, CaseIterable, Sendable {
    case start, middle, end

    var mode: Text.TruncationMode {
        switch self {
        case .start: .head
        case .middle: .middle
        case .end: .tail
        }
    }
}

/// What VoiceOver reads for the rows of a tree.
public struct DSTreeWords {
    let expanded, collapsed: String
    let place: (_ level: Int, _ position: Int, _ count: Int) -> String

    /// `place` says where a row is, such as "Level 2, 1 of 4". All its numbers start at one.
    public init(expanded: String, collapsed: String, place: @escaping (_ level: Int, _ position: Int, _ count: Int) -> String) {
        self.expanded = expanded
        self.collapsed = collapsed
        self.place = place
    }
}

/// The rows of a tree. A branch opens to show the rows under it; a tap on a leaf is the caller's.
public struct DSTreeRow: View {
    public enum Kind: String, CaseIterable, Sendable { case branch, leaf }

    private let items: [DSTreeItem]
    /// The level of the first rows.
    private let depth: Int
    private let label: String
    private let words: DSTreeWords
    private let onTap: (DSTreeItem) -> Void
    /// Set for one row whose caller opens and closes it.
    private var isExpanded: Binding<Bool>?
    /// The open branches of a tree that opens and closes them itself, by the ids on the way to them.
    @State private var opened: Set<[String]>
    /// The row the keyboard is on.
    @State private var cursor: [String]?
    @State private var typed = ""
    @FocusState private var hasFocus: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Environment(\.dsFocusHook) private var hook

    /// A whole tree. `onTap` gets the leaf that was tapped.
    public init(items: [DSTreeItem], accessibilityLabel: String, words: DSTreeWords, onTap: @escaping (DSTreeItem) -> Void) {
        self.init(items: items, depth: 0, label: accessibilityLabel, words: words, onTap: onTap)
    }

    /// One row by itself, `depth` levels in.
    public init(
        _ title: String, kind: Kind = .branch, glyph: DSGlyph? = nil, tone: DSTone? = nil, depth: Int = 0, isExpanded: Bool = false, isSelected: Bool = false,
        words: DSTreeWords, onTap: @escaping () -> Void = {}, @ViewBuilder trailing: () -> some View = { EmptyView() }
    ) {
        let item = DSTreeItem(
            glyph: glyph, tone: tone, title: title, isSelected: isSelected, isOpen: isExpanded, items: kind == .branch ? [] : nil, trailing: trailing
        )
        self.init(items: [item], depth: depth, label: title, words: words) { _ in onTap() }
    }

    /// One row of a tree that its caller lays out, `depth` levels in. A tap on a branch, which has `items`, sets `isExpanded`; one on a leaf
    /// is `onTap`. The rows under it are the caller's, so the item's own `items` and `isOpen` say only that it is a branch.
    public init(_ item: DSTreeItem, depth: Int, isExpanded: Binding<Bool>, words: DSTreeWords, onTap: @escaping () -> Void = {}) {
        self.init(items: [item], depth: depth, label: item.title, words: words) { _ in onTap() }
        self.isExpanded = isExpanded
    }

    private init(items: [DSTreeItem], depth: Int, label: String, words: DSTreeWords, onTap: @escaping (DSTreeItem) -> Void) {
        self.items = items
        self.depth = depth
        self.label = label
        self.words = words
        self.onTap = onTap
        _opened = State(initialValue: DSTree.open(items))
    }

    public var body: some View {
        let isAlone = isExpanded != nil
        let rows = DSTreeLevel(
            items: isAlone ? items.map { $0.withoutItems } : items, path: [], depth: depth, open: open, cursor: hasFocus ? cursor ?? start : nil, words: words,
            isAlone: isAlone, tap: tap
        )
        if !isAlone {
            rows.dsKeyStop($hasFocus, action: press).accessibilityElement(children: .contain).accessibilityLabel(label)
        } else if hook != nil {
            // The row is a stop of its own, and the host's.
            rows
        } else {
            rows.dsKeyStop($hasFocus, action: press)
        }
    }

    private var open: Set<[String]> { isExpanded.map { $0.wrappedValue ? Set(items.map { [$0.id] }) : [] } ?? opened }

    private var rows: [DSTree.Row] { DSTree.rows(items, open: open) }
    /// Where the keyboard comes in.
    private var start: [String]? { (rows.first { $0.item.isSelected } ?? rows.first)?.path }

    private func tap(_ row: DSTree.Row) {
        if row.item.items != nil { setOpen(row.path, !open.contains(row.path)) } else { onTap(row.item) }
    }

    private func setOpen(_ path: [String], _ isOpen: Bool) {
        // The caller says how the rows under it come and go.
        if let isExpanded { return isExpanded.wrappedValue = isOpen }
        withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) { if isOpen { opened.insert(path) } else { opened.remove(path) } }
        // What the keyboard was on is gone.
        if !isOpen, let cursor, cursor.count > path.count, cursor.starts(with: path) { self.cursor = path }
    }

    // MARK: Keys

    private func press(_ press: KeyPress) -> KeyPress.Result {
        let rows = rows
        guard press.modifiers.isDisjoint(with: [.command, .control, .option]), let at = rows.firstIndex(where: { $0.path == cursor ?? start }) else { return .ignored }
        let row = rows[at], isOpen = open.contains(row.path), isBranch = row.item.items != nil
        let inward: KeyEquivalent = layoutDirection == .rightToLeft ? .leftArrow : .rightArrow, outward: KeyEquivalent = layoutDirection == .rightToLeft ? .rightArrow : .leftArrow
        var to: Int?
        switch press.key {
        // Past the ends focus goes on to what is over or under the tree.
        case .downArrow: if at == rows.count - 1 { return .ignored } else { to = at + 1 }
        case .upArrow: if at == 0 { return .ignored } else { to = at - 1 }
        case .home: to = 0
        case .end: to = rows.count - 1
        case .return, .space: tap(row)
        case inward: if isBranch, !isOpen { setOpen(row.path, true) } else if isBranch, row.item.items?.isEmpty == false { to = at + 1 }
        case outward: if isOpen { setOpen(row.path, false) } else { to = rows.firstIndex { $0.path == Array(row.path.dropLast()) } }
        default:
            guard let letters = press.characters.first, letters.isLetter || letters.isNumber else { return .ignored }
            to = find(press.characters, from: at, in: rows)
        }
        if let to, rows.indices.contains(to) { cursor = rows[to].path } else { cursor = row.path }
        return .handled
    }

    private func find(_ characters: String, from at: Int, in rows: [DSTree.Row]) -> Int? {
        typed += characters.lowercased()
        let word = typed
        Task {
            try? await Task.sleep(for: .milliseconds(700))
            if typed == word { typed = "" }
        }
        return DSTree.find(word, from: at, in: rows)
    }
}

/// What a tree shows.
enum DSTree {
    struct Row {
        let item: DSTreeItem
        /// The ids from the first level down to this row.
        let path: [String]
    }

    static func open(_ items: [DSTreeItem], under path: [String] = []) -> Set<[String]> {
        items.reduce(into: []) { open, item in
            let path = path + [item.id]
            if item.startsOpen { open.insert(path) }
            open.formUnion(self.open(item.items ?? [], under: path))
        }
    }

    /// The rows that can be seen, from top to bottom.
    static func rows(_ items: [DSTreeItem], open: Set<[String]>, under path: [String] = []) -> [Row] {
        items.flatMap { item in
            let path = path + [item.id]
            return [Row(item: item, path: path)] + (open.contains(path) ? rows(item.items ?? [], open: open, under: path) : [])
        }
    }

    /// The next row whose title starts with `word`. While more letters come, the row itself can be it.
    static func find(_ word: String, from at: Int, in rows: [Row]) -> Int? {
        let next = at + (word.count > 1 ? 0 : 1)
        return (Array(next ..< max(next, rows.count)) + Array(rows.indices)).first { rows[$0].item.title.lowercased().hasPrefix(word) }
    }
}

/// The rows under one branch, or the first ones.
private struct DSTreeLevel: View {
    let items: [DSTreeItem]
    let path: [String]
    let depth: Int
    let open: Set<[String]>
    let cursor: [String]?
    let words: DSTreeWords
    var isAlone = false
    let tap: (DSTree.Row) -> Void
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var iconScale

    private enum Guide: String, CaseIterable { case none, line }

    var body: some View {
        let style = theme.component("treeRow"), look = DSTreeLook(theme, iconScale)
        VStack(alignment: .leading, spacing: 0) {
            ForEach(items.indices, id: \.self) { index in
                let item = items[index], path = path + [item.id], isOpen = open.contains(path)
                DSTreeRowButton(
                    item: item, depth: depth, isOpen: isOpen, isAtCursor: path == cursor, isAlone: isAlone,
                    place: words.place(depth + 1, index + 1, items.count), state: item.items == nil ? nil : isOpen ? words.expanded : words.collapsed
                ) { tap(DSTree.Row(item: item, path: path)) }
                if let under = item.items, !under.isEmpty {
                    // The clipped stack grows and shrinks, so the rows are uncovered. They reach a step past the edge.
                    VStack(spacing: 0) {
                        if isOpen {
                            AnyView(DSTreeLevel(items: under, path: path, depth: depth + 1, open: open, cursor: cursor, words: words, tap: tap))
                                .overlay {
                                    if style.option("guide", as: Guide.self) == .line {
                                        DSTreeGuide(indent: CGFloat(depth) * look.step, most: look.most, mark: look.mark, line: theme.stroke.hairline) {
                                            Rectangle().fill(theme.colors.borderStrong).allowsHitTesting(false).accessibilityHidden(true)
                                        }
                                    }
                                }
                                .padding(.leading, look.padStart).padding(.trailing, look.padEnd)
                                .transition(.opacity)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .clipped()
                    .padding(.leading, -look.padStart).padding(.trailing, -look.padEnd)
                }
            }
        }
        .dsTouchGap(vertical: 0)
    }
}

/// The measures the rows and their guides share.
private struct DSTreeLook {
    enum Indicator: String, CaseIterable { case start, end, none }
    enum Indent: String, CaseIterable { case glyph, tight }

    let indicator: Indicator
    /// How far each level moves in.
    let step: CGFloat
    /// How much of the row all the levels together may take.
    let most: CGFloat?
    /// What the guide starts from the middle of: the chevron, or the glyph when no chevron is before it.
    let mark: CGFloat
    /// The padding of a row, which is also how far its shape reaches past the text edge.
    let padStart, padEnd, padY: CGFloat
    let gap: CGFloat
    /// The side of a glyph before it grows with the text.
    let icon: CGFloat

    init(_ theme: DSTheme, _ iconScale: CGFloat) {
        let style = theme.component("treeRow")
        indicator = style.option("indicator", as: Indicator.self)
        gap = style.between("gap") ?? style.space("gap")
        icon = style.between("icon") ?? theme.size.iconMd
        step = style.option("indent", as: Indent.self) == .tight ? theme.space.lg : icon * iconScale + gap
        mark = (indicator == .start ? theme.size.iconSm : icon) * iconScale
        most = style.option("indentLimit") == "none" ? nil : 0.4
        padStart = style.between("padStart") ?? theme.space.sm
        padEnd = style.between("padEnd") ?? theme.space.sm
        padY = style.between("padY") ?? theme.space.sm
    }
}

private struct DSTreeRowButton: View {
    let item: DSTreeItem
    let depth: Int
    let isOpen: Bool
    let isAtCursor: Bool
    let isAlone: Bool
    let place: String
    let state: String?
    let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var iconScale

    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    private enum Selection: String, CaseIterable { case tonal, text, surface }

    var body: some View {
        let style = theme.component("treeRow"), look = DSTreeLook(theme, iconScale)
        let selection = item.isSelected ? style.option("selected", as: Selection.self) : nil
        let box = DSBox(fill(selection), radius: style.between("radius") ?? style.radius("radius")), isSystem = style.option("press") == "system"
        let button = Button(action: action) {
            row(style, look, selection, box.fill)
                .padding(EdgeInsets(top: look.padY, leading: look.padStart, bottom: look.padY, trailing: look.padEnd))
                .frame(maxWidth: .infinity, minHeight: minHeight(style), alignment: .leading)
                .modifier(DSTreeRowFrame(box: isSystem ? box : nil))
        }
        .modifier(DSTreeRowPress(box: isSystem ? nil : box))
        .overlay {
            if isAtCursor {
                dsShape(box.radius).strokeBorder(theme.component("focusRing").color("color"), lineWidth: theme.state.focusWidth)
                    .allowsHitTesting(false).accessibilityHidden(true)
            }
        }
        .dsShowsItself(isAtCursor)
        .accessibilityValue(spokenState)
        .modifier(DSTreeRowLabel(label: item.accessibilityLabel))
        .accessibilityAddTraits(item.isSelected ? .isSelected : [])
        Group { if isAlone { button.dsHooksFocus(radius: box.radius, activate: action) } else { button } }
            // The fill, the press and the ring reach a small step past the text edge.
            .padding(.leading, -look.padStart).padding(.trailing, -look.padEnd)
    }

    private func fill(_ selection: Selection?) -> DSFillStyle {
        let ghost = theme.fill(.ghost)
        switch selection {
        case .tonal: return theme.fill(.soft)
        case .text: return theme.selectedByInk(ghost)
        case .surface: return theme.fill(.surface)
        case nil: return ghost
        }
    }

    private func minHeight(_ style: DSComponentStyle) -> CGFloat {
        let one = style.between("height") ?? max(style.size("minHeight"), theme.size.touch)
        return item.subtitle == nil ? one : style.between("heightTwo") ?? one
    }

    private var spokenState: String {
        [item.isLoading ? item.loadingLabel ?? state : state, place].compactMap(\.self).filter { !$0.isEmpty }.joined(separator: ", ")
    }

    private func row(_ style: DSComponentStyle, _ look: DSTreeLook, _ selection: Selection?, _ fill: DSFillStyle) -> some View {
        let chevronColor = selection == .tonal ? fill.content : style.color("chevronColor")
        let strength = item.isDimmed ? Double(style.between("dimmed") ?? theme.state.disabledOpacity) : 1
        return DSTreeIndent(indent: CGFloat(depth) * look.step, most: look.most) {
            HStack(spacing: look.gap) {
                if look.indicator == .start {
                    chevron(chevronColor).opacity(state == nil ? 0 : 1).padding(.trailing, (style.between("chevronGap") ?? theme.space.xs) - look.gap)
                }
                if let leading = item.leading {
                    if let color = item.leadingColor {
                        leading.fixedSize().foregroundStyle(color.opacity(strength))
                    } else {
                        leading.fixedSize().opacity(strength)
                    }
                } else if let glyph = item.glyph {
                    DSIcon(glyph, fill: item.tone == nil ? .outline : .solid).sized(look.icon)
                        .environment(\.dsContentColor, (selection == .tonal ? fill.content : item.tone.map { theme.content($0.textRole, .glyph) } ?? style.color("glyphColor")).opacity(strength))
                        .environment(\.dsIsChosenOnGlass, theme.isOnGlass && selection == .text)
                }
                words(style)
                    .foregroundStyle(selection == .text ? theme.colors.accentText : fill.content)
                    .multilineTextAlignment(.leading)
                    .opacity(strength)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if let tag = item.tag { tag.fixedSize() }
                if let trailing = item.trailing { trailing.fixedSize() }
                if item.isLoading { spinner(style) }
                if look.indicator == .end, state != nil { chevron(chevronColor) }
            }
        }
    }

    @ViewBuilder private func words(_ style: DSComponentStyle) -> some View {
        let title = DSWords(item.title, style.text("text")).lineLimit(item.titleMaxLines).truncationMode(item.titleCut.mode)
        if let subtitle = item.subtitle {
            VStack(alignment: .leading, spacing: style.between("wordsGap") ?? 0) {
                title
                DSWords(subtitle, style.text("subtitleText")).lineLimit(item.subtitleMaxLines).truncationMode(item.subtitleCut.mode)
                    .foregroundStyle(style.color("subtitleColor"))
            }
        } else {
            title
        }
    }

    /// The platform's own spinner has a size and a colour of its own.
    @ViewBuilder private func spinner(_ style: DSComponentStyle) -> some View {
        if theme.component("spinner").option("kind") == "system" {
            ProgressView().controlSize(.small).accessibilityHidden(true)
        } else {
            DSSpinner(size: .small, tone: .muted).sized(style.between("spinner") ?? theme.size.iconSm)
        }
    }

    private func chevron(_ color: Color) -> some View {
        DSIcon(.chevronRight, size: .small)
            .environment(\.dsContentColor, color)
            // Right-to-left turns the angle round with the glyph.
            .rotationEffect(.degrees(isOpen ? 90 : 0))
            .animation(reducesMotion ? nil : theme.component("treeRow").animation("chevron", or: theme.motion.animation(.standard)), value: isOpen)
    }
}

/// The box of a row in the platform's own button, which has to hold it to fade it. The ring lies inside, since rows touch.
private struct DSTreeRowFrame: ViewModifier {
    let box: DSBox?

    func body(content: Content) -> some View {
        if let box { content.dsBox(box).dsInSystemButton(radius: box.radius).environment(\.dsRingIsInside, true) } else { content }
    }
}

private struct DSTreeRowPress: ViewModifier {
    /// Nil for the platform's own button.
    let box: DSBox?

    func body(content: Content) -> some View {
        if let box { content.buttonStyle(DSInsetPressableStyle(box: box)) } else { content.buttonStyle(.plain) }
    }
}

private struct DSTreeRowLabel: ViewModifier {
    let label: String?

    func body(content: Content) -> some View { if let label { content.accessibilityLabel(label) } else { content } }
}

private extension DSTreeItem {
    /// For a row whose caller draws what is under it.
    var withoutItems: DSTreeItem {
        guard items?.isEmpty == false else { return self }
        var copy = self
        copy.items = []
        return copy
    }
}

/// Moves a row in, by no more than a share of its width, so a deep one keeps room for its title.
private struct DSTreeIndent: Layout {
    let indent: CGFloat
    /// The share of the width it stops at.
    let most: CGFloat?

    static func room(_ indent: CGFloat, _ most: CGFloat?, in width: CGFloat) -> CGFloat { min(indent, width * (most ?? 1)) }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let room = proposal.width.map { Self.room(indent, most, in: $0) } ?? indent
        let size = subviews[0].sizeThatFits(ProposedViewSize(width: proposal.width.map { $0 - room }, height: proposal.height))
        return CGSize(width: size.width + room, height: size.height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let room = Self.room(indent, most, in: bounds.width)
        subviews[0].place(at: CGPoint(x: bounds.minX + room, y: bounds.minY), proposal: ProposedViewSize(width: bounds.width - room, height: bounds.height))
    }
}

/// A line down from the middle of a branch's mark, beside what is under it.
private struct DSTreeGuide: Layout {
    let indent: CGFloat
    let most: CGFloat?
    let mark, line: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize { proposal.replacingUnspecifiedDimensions() }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(
            at: CGPoint(x: bounds.minX + DSTreeIndent.room(indent, most, in: bounds.width) + mark / 2, y: bounds.minY),
            proposal: ProposedViewSize(width: line, height: bounds.height)
        )
    }
}
