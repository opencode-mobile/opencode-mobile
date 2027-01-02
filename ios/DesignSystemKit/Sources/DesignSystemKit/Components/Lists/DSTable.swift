import SwiftUI

public enum DSTableDensity: String, CaseIterable, Sendable { case regular, compact }

/// A column of a Table.
public struct DSTableColumn {
    /// `number` stands at the end of its cells, never wraps and has digits of one width.
    public enum Align: String, CaseIterable, Sendable { case text, number }

    let header: DSTableCell
    let align: Align
    let isSortable: Bool

    public init(_ label: String, align: Align = .text, isSortable: Bool = false) { self.init(DSTableCell(label), align: align, isSortable: isSortable) }

    public init(_ header: DSTableCell, align: Align = .text, isSortable: Bool = false) {
        self.header = header
        self.align = align
        self.isSortable = isSortable
    }
}

/// What a cell of a Table shows.
public struct DSTableCell {
    /// What the cell says. The table measures its longest word and VoiceOver reads it.
    let words: String
    /// Drawn in place of the words.
    let content: AnyView?
    let reading: Reading

    /// How VoiceOver gets from the cell's words to what is drawn.
    enum Reading {
        /// The words stand for all of it.
        case words
        /// It is one text, and takes them in place of its own.
        case plain
        /// It is one text with links. A label would take them away, so it reads its place itself, from `dsCellPlace`.
        case text
        /// The words come first, and then what is drawn, which has controls.
        case controls
    }

    public init(_ words: String) {
        self.words = words
        content = nil
        reading = .plain
    }

    /// `content` takes the table's text style. `words` is the same as plain text, and what VoiceOver reads for it, with the
    /// row and the column. Set `hasControls` when there is something to press in it, or VoiceOver does not find it.
    public init(_ words: String, hasControls: Bool = false, @ViewBuilder content: () -> some View) {
        self.words = words
        self.content = AnyView(content())
        reading = hasControls ? .controls : .words
    }

    init(_ words: String, hasLinks: Bool, text: some View) {
        self.words = words
        content = AnyView(text)
        reading = hasLinks ? .text : .plain
    }

    /// What VoiceOver reads for a value: the name of its row, the header of its column and its own words. The first column
    /// names the row itself. SwiftUI has no table of its own for VoiceOver to walk, so each value carries its place.
    static func spoken(row: [DSTableCell], column: Int, header: String) -> String {
        let own = row.indices.contains(column) ? row[column].words : ""
        return [place(row: row, column: column, header: header), own].filter { !$0.isEmpty }.joined(separator: ", ")
    }

    /// The part of it before the value's own words.
    static func place(row: [DSTableCell], column: Int, header: String) -> String {
        ((column == 0 ? [] : [row.first?.words ?? ""]) + [header]).filter { !$0.isEmpty }.joined(separator: ", ")
    }
}

/// The column a Table is sorted by.
public struct DSTableSort: Equatable, Sendable {
    public enum Direction: String, CaseIterable, Sendable { case ascending, descending }

    public let column: Int
    public let direction: Direction

    public init(column: Int, _ direction: Direction = .ascending) {
        self.column = column
        self.direction = direction
    }

    /// What a tap on the header of `column` asks for.
    func tapping(_ column: Int) -> DSTableSort {
        DSTableSort(column: column, column == self.column && direction == .ascending ? .descending : .ascending)
    }
}

/// Rows and columns of values. Words wrap first; a table that is still too wide scrolls sideways under its first column.
/// The header stays at the top of the page's scroll area while the rows pass under it.
///
/// It lays out all its rows at once, so it is for some dozens of them.
public struct DSTable: View {
    public typealias Density = DSTableDensity

    private let table: DSTableContent
    private let label: String
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsFillsCell) private var isInGrid
    @Environment(\.dsContentColor) private var contentColor

    /// - Parameters:
    ///   - columns: The first one names the rows.
    ///   - rows: The cells of each row in the order of the columns.
    ///   - sort: The column the rows are sorted by. `onSort` asks for another; sort the rows and pass both.
    ///   - ascendingLabel: What VoiceOver reads for the sorted column, such as "Sorted, lowest first".
    ///   - unsortedLabel: What it reads for one that can be sorted by and is not, such as "Not sorted".
    public init(
        columns: [DSTableColumn], rows: [[DSTableCell]], sort: DSTableSort? = nil, density: Density = .regular, accessibilityLabel: String,
        ascendingLabel: String = "", descendingLabel: String = "", unsortedLabel: String = "", onSort: @escaping (DSTableSort) -> Void = { _ in }
    ) {
        table = DSTableContent(
            columns: columns, rows: rows, sort: sort, density: density, sortLabels: [.ascending: ascendingLabel, .descending: descendingLabel],
            unsortedLabel: unsortedLabel, onSort: onSort
        )
        label = accessibilityLabel
    }

    public init(
        columns: [DSTableColumn], rows: [[String]], sort: DSTableSort? = nil, density: Density = .regular, accessibilityLabel: String,
        ascendingLabel: String = "", descendingLabel: String = "", unsortedLabel: String = "", onSort: @escaping (DSTableSort) -> Void = { _ in }
    ) {
        self.init(
            columns: columns, rows: rows.map { $0.map { DSTableCell($0) } }, sort: sort, density: density, accessibilityLabel: accessibilityLabel,
            ascendingLabel: ascendingLabel, descendingLabel: descendingLabel, unsortedLabel: unsortedLabel, onSort: onSort
        )
    }

    public var body: some View {
        let style = theme.component("table"), isCard = style.option("container", as: DSTableContent.Container.self) == .card
        let stroke = style.stroke("stroke")
        // The first one that fits.
        ViewThatFits(in: .horizontal) {
            table
            DSScrollingTable(table: table, label: label)
        }
        // The others scroll.
        .dsNamesLeast(isInGrid) { table.firstWords(style) }
        .padding(isCard ? stroke : 0)
        // Always a box, so another style finds the table at the same place across.
        .dsBox(isCard ? DSBox(theme.grounds.fill(.surface, stroke: stroke), radius: style.radius("radius"), clipsContent: true) : DSBox(.plain(contentColor ?? theme.colors.text), radius: 0))
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }
}

/// A table that is wider than its place.
private struct DSScrollingTable: View {
    let table: DSTableContent
    let label: String
    /// The size of the first header.
    @State private var corner = CGSize.zero
    @State private var width: CGFloat = 0
    @State private var content: CGFloat = 0
    /// The width of the first column while it stays, and the size of the text.
    @State private var first: CGFloat = 0
    @State private var textSize: CGFloat = 0
    /// How many steps a key has moved it.
    @State private var step = 0
    @FocusState private var hasFocus: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Environment(\.accessibilityVoiceOverEnabled) private var hasVoiceOver

    /// Of the width: the most the first column takes.
    private static let share: CGFloat = 0.45

    var body: some View {
        let stride = theme.size.touch * 2
        let stays = DSTableWidths.firstStays(first, in: width, textSize: textSize), pinned = stays ? corner.width : 0
        ScrollViewReader { reader in
            ScrollView(.horizontal, showsIndicators: false) {
                table.scrolling(DSTableRoom(
                    width: width, share: Self.share, stays: stays, onFirst: { first = $0 }, onTextSize: { textSize = $0 }, onHeader: { corner = $0 }
                ))
                    .background(alignment: .leading) {
                        // Places for the keys to go to.
                        GeometryReader { area in
                            let places = DSTableWidths.places(content: area.size.width, width: width, stride: stride)
                            HStack(spacing: 0) { ForEach(places.indices, id: \.self) { Color.clear.frame(width: places[$0]).id($0) } }
                        }
                        .accessibilityHidden(true)
                    }
                    .background(alignment: .leading) { if DSFullKeyboardAccess.isOn { stops(stride, pinned: pinned) } }
                    .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { content = $0 }
            }
            .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
            .dsKeyStop($hasFocus) { press in
                guard [.leftArrow, .rightArrow].contains(press.key) else { return .ignored }
                move(press.key == .rightArrow, reader, stride)
                return .handled
            }
            .overlay {
                if hasFocus {
                    dsShape(theme.shape.xs).strokeBorder(theme.component("focusRing").color("color"), lineWidth: theme.state.focusWidth)
                        .allowsHitTesting(false).accessibilityHidden(true)
                }
            }
        }
    }

    /// Full Keyboard Access keeps the arrow keys to move focus with. So the rows have places for it, a step apart beside the
    /// first column that stays, and the table scrolls to the one with focus. The headers that sort are stops of their own.
    private func stops(_ stride: CGFloat, pinned: CGFloat) -> some View {
        GeometryReader { area in
            // How far the header has moved down over the rows, or it would not be above the places for the Up arrow.
            let down = min(max(0, area.size.height - corner.height * 2), max(0, area.bounds(of: .scrollView(axis: .vertical))?.minY ?? 0))
            let room = max(0, area.size.width - pinned), count = max(1, Int((room / stride).rounded(.up)))
            HStack(spacing: 0) {
                ForEach(0 ..< count, id: \.self) { _ in
                    Color.clear
                        .accessibilityElement()
                        .accessibilityLabel(label)
                        .accessibilityRespondsToUserInteraction(true)
                        .frame(width: room / CGFloat(count))
                }
            }
            .padding(.top, corner.height + down)
            .padding(.leading, pinned)
        }
        .accessibilityHidden(hasVoiceOver)
    }

    private func move(_ isRight: Bool, _ reader: ScrollViewProxy, _ stride: CGFloat) {
        let last = DSTableWidths.places(content: content, width: width, stride: stride).count - 1
        step = min(last, max(0, step + (isRight == (layoutDirection == .leftToRight) ? 1 : -1)))
        withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) { reader.scrollTo(step, anchor: step == last ? .trailing : .leading) }
    }
}

/// What a table knows of the scroll area it lies in, and what it tells it.
private struct DSTableRoom {
    let width: CGFloat
    /// Of the width: the most the first column takes while it stays.
    let share: CGFloat
    let stays: Bool
    let onFirst, onTextSize: (CGFloat) -> Void
    let onHeader: (CGSize) -> Void
}

/// The header and the rows.
private struct DSTableContent: View {
    enum Container: String, CaseIterable { case plain, card }
    private enum Stripes: String, CaseIterable { case none, rows }
    private enum HeaderFill: String, CaseIterable { case none, sunken }

    let columns: [DSTableColumn]
    let rows: [[DSTableCell]]
    let sort: DSTableSort?
    let density: DSTableDensity
    let sortLabels: [DSTableSort.Direction: String]
    let unsortedLabel: String
    let onSort: (DSTableSort) -> Void
    /// The scroll area of its own. Nil for a table that fits.
    private var room: DSTableRoom?
    @State private var firstWidth: CGFloat = 0
    @State private var height: CGFloat = 0
    @State private var headerHeight: CGFloat = 0
    @State private var lastHeight: CGFloat = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsRowGround) private var rowGround
    @Environment(\.dsScreenColor) private var screenColor
    @Environment(\.dsCardGround) private var cardGround
    @Environment(\.layoutDirection) private var layoutDirection

    init(
        columns: [DSTableColumn], rows: [[DSTableCell]], sort: DSTableSort?, density: DSTableDensity, sortLabels: [DSTableSort.Direction: String],
        unsortedLabel: String, onSort: @escaping (DSTableSort) -> Void
    ) {
        self.columns = columns
        self.rows = rows
        self.sort = sort
        self.density = density
        self.sortLabels = sortLabels
        self.unsortedLabel = unsortedLabel
        self.onSort = onSort
    }

    func scrolling(_ room: DSTableRoom) -> DSTableContent {
        var copy = self
        copy.room = room
        return copy
    }

    /// Whether the first column stays at the start edge.
    private var firstStays: Bool { room?.stays ?? false }

    var body: some View {
        let style = theme.component("table"), look = look(style)
        DSTableLayout(
            isNumber: columns.map { $0.align == .number }, rowCount: rows.count + 1, pads: columns.indices.map(look.pad), roomy: room != nil,
            // One that stays leaves room for the others, and one that scrolls away has all of the width.
            firstAtMost: room.flatMap { $0.width > 0 ? $0.width * ($0.stays ? $0.share : 1) : nil }, pinnedAtMost: room.flatMap { $0.width > 0 ? $0.width * $0.share : nil }
        ) {
            ForEach(columns.indices, id: \.self) { column in header(column, look) }
            ForEach(rows.indices, id: \.self) { row in
                ForEach(columns.indices, id: \.self) { column in cell(row, column, look) }
            }
            ForEach(columns.indices, id: \.self) { column in measure(column, style) }
            // As wide as the text is tall, for the least widths.
            Color.clear.modifier(DSTextWidth(style: style.text("text")))
                .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { room?.onTextSize($0) }
                .layoutValue(key: DSTablePart.self, value: .textSize)
            // As wide as the first column would be if it stayed.
            Color.clear.frame(height: 0).accessibilityHidden(true)
                .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { room?.onFirst($0) }
                .layoutValue(key: DSTablePart.self, value: .pinned)
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
        .dsFocusMark(.covered(top: headerHeight, leading: firstStays ? firstWidth : 0))
    }

    private struct Look {
        let ground: Color
        let line: CGFloat
        let padY: CGFloat
        let padX: CGFloat
        /// Whether the text keeps to the page's edge.
        let isFlush: Bool
        let hasStripes: Bool
        let hasHeaderFill: Bool
        let header, text: DSTextStyle
        let count: Int

        func pad(_ column: Int) -> (leading: CGFloat, trailing: CGFloat) {
            (isFlush && column == 0 ? 0 : padX, isFlush && column == count - 1 ? 0 : padX)
        }
    }

    private func look(_ style: DSComponentStyle) -> Look {
        let isCard = style.option("container", as: Container.self) == .card
        let hasStripes = style.option("stripes", as: Stripes.self) == .rows, hasHeaderFill = style.option("headerFill", as: HeaderFill.self) == .sunken
        return Look(
            ground: theme.isOnGlass ? (firstStays ? theme.solidGround : .clear) : isCard ? theme.grounds.colors.surface : cardGround ?? rowGround ?? screenColor ?? theme.colors.bg, line: style.stroke("stroke"),
            padY: density == .compact ? theme.space.xs : theme.space.md, padX: theme.space.md, isFlush: !isCard && !hasStripes && !hasHeaderFill,
            hasStripes: hasStripes, hasHeaderFill: hasHeaderFill, header: style.text("headerText"), text: style.text("text"), count: columns.count
        )
    }

    // MARK: Cells

    @ViewBuilder private func words(_ cell: DSTableCell, _ column: Int) -> some View {
        Group { if let content = cell.content { content } else { Text(cell.words) } }
            .lineLimit(columns[column].align == .number ? 1 : nil)
            .multilineTextAlignment(columns[column].align == .number ? .trailing : .leading)
            .monospacedDigit()
    }

    private func header(_ column: Int, _ look: Look) -> some View {
        let item = columns[column], isNumber = item.align == .number, sorted = sort?.column == column ? sort?.direction : nil, pad = look.pad(column)
        return Group {
            if item.isSortable {
                Button { onSort(sort?.tapping(column) ?? DSTableSort(column: column)) } label: {
                    HStack(spacing: theme.space.xs) {
                        if isNumber { sortIcon(sorted) }
                        words(item.header, column)
                        if !isNumber { sortIcon(sorted) }
                    }
                    .frame(minHeight: theme.size.touch)
                }
                .buttonStyle(DSInsetPressableStyle(box: DSBox(.plain(sorted == nil ? theme.colors.textMuted : theme.colors.text), radius: theme.shape.xs)))
                .accessibilityLabel(item.header.words)
                .accessibilityValue((sorted.map { sortLabels[$0] } ?? unsortedLabel) ?? "")
            } else {
                words(item.header, column).padding(.vertical, look.padY).accessibilityLabel(item.header.words)
            }
        }
        .dsTextStyle(look.header)
        .foregroundStyle(sorted == nil ? theme.colors.textMuted : theme.colors.text)
        .accessibilityAddTraits(.isHeader)
        .padding(.leading, pad.leading)
        .padding(.trailing, pad.trailing)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: isNumber ? .bottomTrailing : .bottomLeading)
        .background { if look.hasHeaderFill { theme.grounds.colors.surfaceSunken } }
        .background(look.ground)
        .overlay(alignment: .bottom) { line(look) }
        .overlay(alignment: .trailing) { if column == 0, firstStays { edge } }
        .onGeometryChange(for: CGSize.self) { $0.size } action: { size in
            guard column == 0 else { return }
            headerHeight = size.height
            firstWidth = size.width
            room?.onHeader(size)
        }
        .dsFocusMark(.header(isFirst: column == 0 && firstStays))
        .modifier(DSTablePlace(staysAtStart: firstStays && column == 0, headerRoom: max(0, height - headerHeight - lastHeight), isRightToLeft: layoutDirection == .rightToLeft))
        .accessibilitySortPriority(readingOrder(0, column))
        .zIndex(column == 0 ? 3 : 2)
        .layoutValue(key: DSTablePart.self, value: .cell(row: 0, column: column))
    }

    /// Row by row from the header, whatever lies over what and however far it has scrolled.
    private func readingOrder(_ row: Int, _ column: Int) -> Double { -Double(row * columns.count + column) }

    private func sortIcon(_ direction: DSTableSort.Direction?) -> some View {
        DSIcon(direction == nil ? .chevronsUpDown : direction == .ascending ? .chevronUp : .chevronDown, size: .small)
    }

    private func cell(_ row: Int, _ column: Int, _ look: Look) -> some View {
        let isNumber = columns[column].align == .number, pad = look.pad(column), isLast = row == rows.count - 1
        let item = rows[row].indices.contains(column) ? rows[row][column] : DSTableCell("")
        return words(item, column)
            .modifier(DSTableWords(
                reading: item.reading, spoken: DSTableCell.spoken(row: rows[row], column: column, header: columns[column].header.words),
                place: DSTableCell.place(row: rows[row], column: column, header: columns[column].header.words)
            ))
            .dsTextStyle(look.text)
            .padding(.vertical, look.padY)
            .padding(.leading, pad.leading)
            .padding(.trailing, pad.trailing)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: isNumber ? .topTrailing : .topLeading)
            .background { if look.hasStripes, !row.isMultiple(of: 2) { theme.grounds.colors.surfaceSunken } }
            .background(look.ground)
            .overlay(alignment: .bottom) { if !isLast { line(look) } }
            .overlay(alignment: .trailing) { if column == 0, firstStays { edge } }
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { if column == 0, isLast { lastHeight = $0 } }
            .modifier(DSTablePlace(staysAtStart: firstStays && column == 0, headerRoom: nil, isRightToLeft: layoutDirection == .rightToLeft))
            .accessibilitySortPriority(readingOrder(row + 1, column))
            .zIndex(column == 0 ? 1 : 0)
            .layoutValue(key: DSTablePart.self, value: .cell(row: row + 1, column: column))
    }

    private func line(_ look: Look) -> some View { Rectangle().fill(theme.colors.border).frame(height: look.line).accessibilityHidden(true) }

    /// The line beside the first column, once something is under it.
    private var edge: some View {
        let isRightToLeft = layoutDirection == .rightToLeft
        return Rectangle().fill(theme.colors.border).frame(width: theme.stroke.hairline).accessibilityHidden(true)
            .frame(maxWidth: .infinity, alignment: .trailing)
            .visualEffect { content, place in content.opacity(DSTablePlace.shift(place, isRightToLeft) == 0 ? 0 : 1) }
    }

    /// As wide as the longest word of the first column with the room round it.
    func firstWords(_ style: DSComponentStyle) -> some View {
        let isSortable = columns.first?.isSortable == true, pad = look(style).pad(0)
        return VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: theme.space.xs) {
                DSLongestWord(columns.first?.header.words ?? "", style.text("headerText"))
                if isSortable { DSIcon(.chevronsUpDown, size: .small) }
            }
            DSLongestWord(rows.compactMap { $0.first.map { ($0.words, style.text("text")) } })
        }
        .padding(.leading, pad.leading).padding(.trailing, pad.trailing)
    }

    /// The longest word of a column that wraps.
    @ViewBuilder private func measure(_ column: Int, _ style: DSComponentStyle) -> some View {
        if columns[column].align == .text {
            DSLongestWord(rows.compactMap { $0.indices.contains(column) ? ($0[column].words, style.text("text")) : nil })
                .layoutValue(key: DSTablePart.self, value: .word(column: column))
        }
    }
}

extension EnvironmentValues {
    /// The row and the column of the table cell that a text with links is in, for VoiceOver.
    @Entry var dsCellPlace: String?
}

/// Gives a cell what VoiceOver reads for it.
private struct DSTableWords: ViewModifier {
    let reading: DSTableCell.Reading
    let spoken, place: String

    func body(content: Content) -> some View {
        switch reading {
        case .words: content.accessibilityElement(children: .ignore).accessibilityAddTraits(.isStaticText).accessibilityLabel(spoken)
        case .plain: content.accessibilityLabel(spoken)
        case .text: content.environment(\.dsCellPlace, place)
        case .controls:
            content.accessibilityElement(children: .contain)
                .background { Color.clear.accessibilityElement().accessibilityAddTraits(.isStaticText).accessibilityLabel(spoken).accessibilitySortPriority(1) }
        }
    }
}

/// Keeps the header at the top of the page's scroll area and the first column at the start of the table's own.
private struct DSTablePlace: ViewModifier {
    let staysAtStart: Bool
    /// How far a header can move down. Nil for the rows.
    let headerRoom: CGFloat?
    let isRightToLeft: Bool

    func body(content: Content) -> some View {
        if staysAtStart || headerRoom != nil {
            content.visualEffect { [staysAtStart, headerRoom, isRightToLeft] content, place in
                let down = headerRoom.map { min($0, max(0, place.bounds(of: .scrollView(axis: .vertical))?.minY ?? 0)) } ?? 0
                return content.offset(x: staysAtStart ? Self.shift(place, isRightToLeft) : 0, y: down)
            }
        } else {
            content
        }
    }

    /// How far the start of what is seen is from the first column's own place. An offset counts towards the end in both directions.
    nonisolated static func shift(_ place: GeometryProxy, _ isRightToLeft: Bool) -> CGFloat {
        guard let seen = place.bounds(of: .scrollView(axis: .horizontal)) else { return 0 }
        return isRightToLeft ? max(0, place.size.width - seen.maxX) : max(0, seen.minX)
    }
}

/// As wide as the size of a text style.
private struct DSTextWidth: ViewModifier {
    @DSScaledMetric private var size: CGFloat

    init(style: DSTextStyle) { _size = DSScaledMetric(wrappedValue: style.size, relativeTo: style.reference) }

    func body(content: Content) -> some View { content.frame(width: size, height: 0).accessibilityHidden(true) }
}

private enum DSTablePart: LayoutValueKey {
    case cell(row: Int, column: Int), word(column: Int), textSize, pinned, none
    static let defaultValue = DSTablePart.none
}

private struct DSTableLayout: Layout {
    let isNumber: [Bool]
    let rowCount: Int
    let pads: [(leading: CGFloat, trailing: CGFloat)]
    /// Whether it scrolls anyway, so words get more room.
    let roomy: Bool
    let firstAtMost, pinnedAtMost: CGFloat?

    struct Cache {
        var natural: [CGFloat]?
        var pinned: CGFloat = 0
        var least: [CGFloat] = []
        var heights: [CGFloat: [CGFloat]] = [:]
    }

    func makeCache(subviews _: Subviews) -> Cache { Cache() }
    func updateCache(_ cache: inout Cache, subviews _: Subviews) { cache = Cache() }

    private func measure(_ subviews: Subviews, _ cache: inout Cache) {
        guard cache.natural == nil else { return }
        var natural = [CGFloat](repeating: 0, count: isNumber.count), words = natural, headers = natural, size: CGFloat = 0
        for view in subviews {
            switch view[DSTablePart.self] {
            case let .cell(row, column):
                let width = view.sizeThatFits(.unspecified).width
                natural[column] = max(natural[column], width)
                if row == 0 { headers[column] = width }
            case let .word(column): words[column] = view.sizeThatFits(.unspecified).width + pads[column].leading + pads[column].trailing
            case .textSize: size = view.sizeThatFits(.unspecified).width
            case .pinned, .none: break
            }
        }
        cache.natural = natural
        cache.least = natural.indices.map { column in
            guard !isNumber[column] else { return natural[column] }
            return DSTableWidths.least(
                natural: natural[column], longestWord: max(words[column], headers[column]), pads: pads[column].leading + pads[column].trailing, textSize: size,
                roomy: roomy && column > 0
            )
        }
        guard let first = cache.least.first else { return }
        cache.pinned = min(first, pinnedAtMost ?? first)
        // Away from the edge it is as wide as its words need.
        if let firstAtMost { cache.least[0] = min(firstAtMost == pinnedAtMost ? first : natural[0], firstAtMost) }
    }

    private func widths(_ width: CGFloat?, _ subviews: Subviews, _ cache: inout Cache) -> [CGFloat] {
        measure(subviews, &cache)
        return DSTableWidths.shared(natural: cache.natural ?? [], least: cache.least, width: width)
    }

    private func heights(_ widths: [CGFloat], _ subviews: Subviews, _ cache: inout Cache) -> [CGFloat] {
        let total = widths.reduce(0, +)
        if let known = cache.heights[total] { return known }
        var heights = [CGFloat](repeating: 0, count: rowCount)
        for view in subviews {
            guard case let .cell(row, column) = view[DSTablePart.self] else { continue }
            heights[row] = max(heights[row], view.sizeThatFits(ProposedViewSize(width: widths[column], height: nil)).height)
        }
        cache.heights[total] = heights
        return heights
    }

    /// Asked for its own width, it says the least it needs, so whoever asks knows whether it fits.
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout Cache) -> CGSize {
        let widths = widths(proposal.width.flatMap { $0.isFinite ? $0 : nil }, subviews, &cache)
        return CGSize(width: widths.reduce(0, +), height: heights(widths, subviews, &cache).reduce(0, +))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache: inout Cache) {
        let widths = widths(bounds.width, subviews, &cache), heights = heights(widths, subviews, &cache)
        func start(_ index: Int, _ lengths: [CGFloat]) -> CGFloat { lengths.prefix(index).reduce(0, +) }
        for view in subviews {
            if case .pinned = view[DSTablePart.self] { view.place(at: bounds.origin, proposal: ProposedViewSize(width: cache.pinned, height: 0)); continue }
            guard case let .cell(row, column) = view[DSTablePart.self] else { view.place(at: bounds.origin, proposal: .unspecified); continue }
            view.place(
                at: CGPoint(x: bounds.minX + start(column, widths), y: bounds.minY + start(row, heights)),
                proposal: ProposedViewSize(width: widths[column], height: heights[row])
            )
        }
    }
}

/// How wide the columns of a Table are.
enum DSTableWidths {
    /// Times the text size: what a column of words gets at least, and what it gets in a table that scrolls anyway.
    private static let words: CGFloat = 6, roomyWords: CGFloat = 10
    /// Times the text size: what a first column that stays has to leave beside it.
    private static let beside: CGFloat = 8

    /// The widths of the places a key goes to in a table that scrolls. The last one reaches to the end, where it is shown.
    static func places(content: CGFloat, width: CGFloat, stride: CGFloat) -> [CGFloat] {
        let steps = max(0, Int(((content - width) / stride).rounded(.up)))
        return Array(repeating: stride, count: steps) + [max(0, content - CGFloat(steps) * stride)]
    }

    static func firstStays(_ first: CGFloat, in width: CGFloat, textSize: CGFloat) -> Bool { width - first >= beside * textSize }

    /// Never narrower than a word, and no wider than its longest line.
    static func least(natural: CGFloat, longestWord: CGFloat, pads: CGFloat, textSize: CGFloat, roomy: Bool) -> CGFloat {
        min(natural, max(longestWord, (roomy ? roomyWords : words) * textSize + pads))
    }

    /// What there is more than the least goes to the columns that could use it, and what they cannot use to all.
    static func shared(natural: [CGFloat], least: [CGFloat], width: CGFloat?) -> [CGFloat] {
        let all = natural.reduce(0, +), low = least.reduce(0, +)
        guard let width, width > low else { return least }
        if width >= all { return natural.map { all > 0 ? $0 * width / all : width / CGFloat(natural.count) } }
        return zip(natural, least).map { $1 + (width - low) * ($0 - $1) / (all - low) }
    }
}

extension EnvironmentValues {
    /// The colour of the Card a view is in. Nil on the page itself.
    @Entry var dsCardGround: Color?
}
