import SwiftUI

/// One row of a tree. With `items` it is a branch, which a tap opens and closes; without them it is a leaf.
public struct DSTreeItem: Identifiable {
    public let id: String
    let glyph: DSGlyph?
    let tone: DSTone?
    public let title: String
    let trailing: AnyView?
    let isSelected: Bool
    let startsOpen: Bool
    let items: [DSTreeItem]?

    /// - Parameters:
    ///   - id: Told apart from its neighbours under the same branch. The title when it is nil.
    ///   - tone: Colours the glyph and makes it solid where it can be.
    ///   - isOpen: Whether a branch starts open. From then on the tree keeps that itself.
    ///   - trailing: Something that only shows something, such as a Badge.
    public init(
        id: String? = nil, glyph: DSGlyph? = nil, tone: DSTone? = nil, title: String, isSelected: Bool = false, isOpen: Bool = false,
        items: [DSTreeItem]? = nil, @ViewBuilder trailing: () -> some View = { EmptyView() }
    ) {
        self.id = id ?? title
        self.glyph = glyph
        self.tone = tone
        self.title = title
        self.isSelected = isSelected
        startsOpen = isOpen
        self.items = items
        let trailing = trailing()
        self.trailing = trailing is EmptyView ? nil : AnyView(trailing)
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
    /// The open branches, by the ids on the way to them.
    @State private var open: Set<[String]>
    /// The row the keyboard is on.
    @State private var cursor: [String]?
    @State private var typed = ""
    @FocusState private var hasFocus: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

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

    private init(items: [DSTreeItem], depth: Int, label: String, words: DSTreeWords, onTap: @escaping (DSTreeItem) -> Void) {
        self.items = items
        self.depth = depth
        self.label = label
        self.words = words
        self.onTap = onTap
        _open = State(initialValue: DSTree.open(items))
    }

    public var body: some View {
        DSTreeLevel(items: items, path: [], depth: depth, open: open, cursor: hasFocus ? cursor ?? start : nil, words: words, tap: tap)
            .dsKeyStop($hasFocus, action: press)
            .accessibilityElement(children: .contain)
            .accessibilityLabel(label)
    }

    private var rows: [DSTree.Row] { DSTree.rows(items, open: open) }
    /// Where the keyboard comes in.
    private var start: [String]? { (rows.first { $0.item.isSelected } ?? rows.first)?.path }

    private func tap(_ row: DSTree.Row) {
        if row.item.items != nil { setOpen(row.path, !open.contains(row.path)) } else { onTap(row.item) }
    }

    private func setOpen(_ path: [String], _ isOpen: Bool) {
        withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) { if isOpen { open.insert(path) } else { open.remove(path) } }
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
                    item: item, depth: depth, isOpen: isOpen, isAtCursor: path == cursor,
                    place: words.place(depth + 1, index + 1, items.count), state: item.items == nil ? nil : isOpen ? words.expanded : words.collapsed
                ) { tap(DSTree.Row(item: item, path: path)) }
                if let under = item.items, !under.isEmpty {
                    // The clipped stack grows and shrinks, so the rows are uncovered. They reach a step past the edge.
                    VStack(spacing: 0) {
                        if isOpen {
                            AnyView(DSTreeLevel(items: under, path: path, depth: depth + 1, open: open, cursor: cursor, words: words, tap: tap))
                                .overlay {
                                    if style.option("guide", as: Guide.self) == .line {
                                        DSTreeGuide(indent: CGFloat(depth) * look.step, mark: look.mark, line: theme.stroke.hairline) {
                                            Rectangle().fill(theme.colors.borderStrong).allowsHitTesting(false).accessibilityHidden(true)
                                        }
                                    }
                                }
                                .padding(.horizontal, theme.space.sm)
                                .transition(.opacity)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .clipped()
                    .padding(.horizontal, -theme.space.sm)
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
    /// What the guide starts from the middle of: the chevron, or the glyph when no chevron is before it.
    let mark: CGFloat

    init(_ theme: DSTheme, _ iconScale: CGFloat) {
        let style = theme.component("treeRow")
        indicator = style.option("indicator", as: Indicator.self)
        step = style.option("indent", as: Indent.self) == .tight ? theme.space.lg : theme.size.iconMd * iconScale + style.space("gap")
        mark = (indicator == .start ? theme.size.iconSm : theme.size.iconMd) * iconScale
    }
}

private struct DSTreeRowButton: View {
    let item: DSTreeItem
    let depth: Int
    let isOpen: Bool
    let isAtCursor: Bool
    let place: String
    let state: String?
    let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection
    @DSIconScale private var iconScale

    private enum Selection: String, CaseIterable { case tonal, text }

    var body: some View {
        let style = theme.component("treeRow"), look = DSTreeLook(theme, iconScale), gap = style.space("gap")
        let selection = item.isSelected ? style.option("selected", as: Selection.self) : nil
        let ghost = theme.fill(.ghost), fill = selection == .tonal ? theme.fill(.soft) : selection == .text ? theme.selectedByInk(ghost) : ghost, radius = style.radius("radius")
        let quiet = selection == .tonal ? fill.content : theme.colors.textMuted
        Button(action: action) {
            DSTreeIndent(indent: CGFloat(depth) * look.step) {
                HStack(spacing: gap) {
                    if look.indicator == .start { chevron(quiet).opacity(state == nil ? 0 : 1).padding(.trailing, theme.space.xs - gap) }
                    if let glyph = item.glyph {
                        DSIcon(glyph, fill: item.tone == nil ? .outline : .solid)
                            .environment(\.dsContentColor, selection == .tonal ? fill.content : item.tone.map { theme.content($0.textRole, .glyph) } ?? theme.colors.textMuted)
                            .environment(\.dsIsChosenOnGlass, theme.isOnGlass && selection == .text)
                    }
                    Text(item.title)
                        .dsTextStyle(style.text("text"))
                        .foregroundStyle(selection == .text ? theme.colors.accentText : fill.content)
                        .multilineTextAlignment(.leading)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    if let trailing = item.trailing { trailing.fixedSize() }
                    if look.indicator == .end, state != nil { chevron(quiet) }
                }
            }
            .padding(theme.space.sm)
            .frame(maxWidth: .infinity, minHeight: max(style.size("minHeight"), theme.size.touch), alignment: .leading)
        }
        .buttonStyle(DSInsetPressableStyle(box: DSBox(fill, radius: radius)))
        .overlay {
            if isAtCursor {
                dsShape(radius).strokeBorder(theme.component("focusRing").color("color"), lineWidth: theme.state.focusWidth)
                    .allowsHitTesting(false).accessibilityHidden(true)
            }
        }
        .dsShowsItself(isAtCursor)
        // The fill, the press and the ring reach a small step past the text edge.
        .padding(.horizontal, -theme.space.sm)
        .accessibilityValue([state, place].compactMap(\.self).filter { !$0.isEmpty }.joined(separator: ", "))
        .accessibilityAddTraits(item.isSelected ? .isSelected : [])
    }

    private func chevron(_ color: Color) -> some View {
        DSIcon(.chevronRight, size: .small)
            .environment(\.dsContentColor, color)
            .rotationEffect(.degrees(isOpen ? layoutDirection == .rightToLeft ? -90 : 90 : 0))
    }
}

/// Moves a row in, by no more than a share of its width, so a deep one keeps room for its title.
private struct DSTreeIndent: Layout {
    static let most: CGFloat = 0.4

    let indent: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let room = proposal.width.map { min(indent, $0 * Self.most) } ?? indent
        let size = subviews[0].sizeThatFits(ProposedViewSize(width: proposal.width.map { $0 - room }, height: proposal.height))
        return CGSize(width: size.width + room, height: size.height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let room = min(indent, bounds.width * Self.most)
        subviews[0].place(at: CGPoint(x: bounds.minX + room, y: bounds.minY), proposal: ProposedViewSize(width: bounds.width - room, height: bounds.height))
    }
}

/// A line down from the middle of a branch's mark, beside what is under it.
private struct DSTreeGuide: Layout {
    let indent, mark, line: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize { proposal.replacingUnspecifiedDimensions() }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(
            at: CGPoint(x: bounds.minX + min(indent, bounds.width * DSTreeIndent.most) + mark / 2, y: bounds.minY),
            proposal: ProposedViewSize(width: line, height: bounds.height)
        )
    }
}
