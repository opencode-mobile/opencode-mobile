import SwiftUI

/// A parsed Markdown text. The names are those of `shared/markdown-core`, whose output an app maps to these types: the
/// library reads no Markdown itself.
public struct DSMarkdownDocument: Equatable, Sendable {
    public enum Direction: String, CaseIterable, Sendable { case ltr, rtl }

    public let blocks: [DSMarkdownBlock]
    /// The reading direction of the text. Nil is that of the page.
    public let direction: Direction?

    public init(_ blocks: [DSMarkdownBlock], direction: Direction? = nil) {
        self.blocks = blocks
        self.direction = direction
    }
}

public enum DSMarkdownBlock: Equatable, Sendable {
    public enum DiffLine: Equatable, Sendable { case header(String), context(String), added(String), deleted(String) }

    case heading(level: Int, [DSMarkdownInline])
    case paragraph([DSMarkdownInline])
    /// The words of each item.
    case bulletList([[DSMarkdownInline]])
    case orderedList(start: Int, [[DSMarkdownInline]])
    case blockquote([DSMarkdownInline])
    case codeBlock(String)
    case diffBlock([DiffLine])
    /// The cells of the header and of each row.
    case table(header: [[DSMarkdownInline]], rows: [[[DSMarkdownInline]]])
    case thematicBreak
}

public indirect enum DSMarkdownInline: Equatable, Sendable {
    case text(String)
    case emphasis([DSMarkdownInline])
    case strong([DSMarkdownInline])
    case code(String)
    case link(destination: String, [DSMarkdownInline])
    case imageAlt(String)
    case softBreak, hardBreak

    /// The words alone.
    public var plain: String {
        switch self {
        case let .text(text), let .code(text), let .imageAlt(text): text
        case let .emphasis(children), let .strong(children): children.plain
        case let .link(destination, children): children.isEmpty ? destination : children.plain
        case .softBreak: " "
        case .hardBreak: "\n"
        }
    }
}

public extension [DSMarkdownInline] {
    /// The words alone.
    var plain: String { map(\.plain).joined() }
}

/// What VoiceOver reads for the parts of a text, and what a code block shows once it is copied.
public struct DSMarkdownWords {
    let list: (Int) -> String
    let quote, table, copy, copied: String

    /// `list` gets the number of items, such as "List, 4 items".
    public init(list: @escaping (Int) -> String, quote: String, table: String, copy: String, copied: String) {
        self.list = list
        self.quote = quote
        self.table = table
        self.copy = copy
        self.copied = copied
    }
}

/// A parsed Markdown text with its headings, lists, quotes, links, tables and code. It never fetches anything: a picture is
/// its alternative text.
public struct DSRenderedMarkdown: View {
    private enum Marker: String, CaseIterable { case dot, dash }
    private enum Quote: String, CaseIterable { case bar, block }

    var document: DSMarkdownDocument
    private let imageLabel: String
    private let words: DSMarkdownWords
    private let onLink: (String) -> Void
    /// As wide as its words, for a bubble. Otherwise it fills the width it is given.
    var hugs = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection

    /// - Parameters:
    ///   - imageLabel: What a picture is called before its alternative text, and shown when it has none.
    ///   - onLink: Gets the address of a link that was tapped, as it was written. The component opens nothing: check the
    ///     address before you do.
    public init(_ document: DSMarkdownDocument, imageLabel: String, words: DSMarkdownWords, onLink: @escaping (_ destination: String) -> Void) {
        self.document = document
        self.imageLabel = imageLabel
        self.words = words
        self.onLink = onLink
    }

    public var body: some View {
        let style = theme.component("renderedMarkdown"), blocks = document.blocks
        VStack(alignment: .leading, spacing: 0) {
            ForEach(blocks.indices, id: \.self) { index in
                block(blocks[index], style)
                    .frame(maxWidth: hugs ? nil : .infinity, alignment: .leading)
                    .padding(.top, index == 0 ? 0 : gap(blocks[index - 1], blocks[index], style))
            }
        }
        .environment(\.dsDocumentDirection, document.direction.map { $0 == .rtl ? .rightToLeft : .leftToRight })
        .environment(\.layoutDirection, document.direction.map { $0 == .rtl ? .rightToLeft : .leftToRight } ?? layoutDirection)
        .accessibilityElement(children: .contain)
    }

    private func gap(_ last: DSMarkdownBlock, _ next: DSMarkdownBlock, _ style: DSComponentStyle) -> CGFloat {
        switch (last, next) {
        case (_, .heading), (_, .thematicBreak), (.thematicBreak, _): style.space("headingGap")
        // What stands under a heading belongs to it.
        case (.heading, _): min(theme.space.sm, style.space("gap"))
        default: style.space("gap")
        }
    }

    @ViewBuilder private func block(_ block: DSMarkdownBlock, _ style: DSComponentStyle) -> some View {
        let text = style.text("text")
        switch block {
        case let .heading(level, inlines):
            line(inlines, style.text(level <= 1 ? "h1Text" : level == 2 ? "h2Text" : "h3Text"), isHeading: true)
                .accessibilityAddTraits(.isHeader)
                .accessibilityHeading(AccessibilityHeadingLevel(rawValue: UInt(min(6, max(1, level)))) ?? .unspecified)
        case let .paragraph(inlines): line(inlines, text)
        case let .bulletList(items):
            list(items, style) { _ in
                switch style.option("marker", as: Marker.self) {
                case .dash: Text(verbatim: "–").accessibilityHidden(true)
                case .dot:
                    // In the middle of the first line.
                    let side = theme.space.xxs * 3
                    Text(verbatim: " ").hidden().frame(width: side).overlay { Circle().frame(width: side, height: side) }.accessibilityHidden(true)
                }
            }
        case let .orderedList(start, items):
            list(items, style) { Text(verbatim: "\((start + $0).formatted(.number.grouping(.never))).").monospacedDigit() }
        case let .blockquote(inlines): quote(inlines, style)
        case let .codeBlock(code): snippet(code).modifier(DSOwnGround())
        case let .diffBlock(lines): snippet(lines.map(\.text).joined(separator: "\n"), tones: lines.map(\.tone)).modifier(DSOwnGround())
        case let .table(header, rows):
            DSTable(columns: header.map { DSTableColumn(cell($0, "headerText")) }, rows: rows.map { $0.map { cell($0, "text") } }, accessibilityLabel: words.table)
                .modifier(DSOwnGround())
        case .thematicBreak: DSDivider()
        }
    }

    private func line(_ inlines: [DSMarkdownInline], _ text: DSTextStyle, isHeading: Bool = false) -> DSMarkdownLine {
        DSMarkdownLine(inlines: inlines, style: text, isHeading: isHeading, imageLabel: imageLabel, onLink: onLink)
    }

    private func list(_ items: [[DSMarkdownInline]], _ style: DSComponentStyle, @ViewBuilder marker: @escaping (Int) -> some View) -> some View {
        let text = style.text("text"), color = style.color("markerColor")
        return DSMarkedLines(indent: style.space("indent"), gap: style.space("itemGap"), hugs: hugs) {
            ForEach(items.indices, id: \.self) { index in
                marker(index).dsTextStyle(text).foregroundStyle(color).fixedSize().padding(.trailing, theme.space.xs)
                line(items[index], text)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(words.list(items.count))
    }

    private func quote(_ inlines: [DSMarkdownInline], _ style: DSComponentStyle) -> some View {
        let words = line(inlines, style.text("text")), color = style.color("quoteColor")
        return Group {
            // A block has a ground, which has no place on a coloured one.
            switch theme.ink == nil ? style.option("quote", as: Quote.self) : .bar {
            case .bar:
                words.padding(.leading, theme.space.md + theme.stroke.thin * 3)
                    .foregroundStyle(color)
                    .overlay(alignment: .leading) { Rectangle().fill(theme.colors.borderStrong).frame(width: theme.stroke.thin * 3).accessibilityHidden(true) }
            case .block:
                words.foregroundStyle(color)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.vertical, theme.space.md)
                    .padding(.horizontal, theme.space.lg)
                    .dsBox(DSBox(theme.grounds.fill(.sunken), radius: theme.shape.sm))
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(self.words.quote)
    }

    private func snippet(_ code: String, tones: [DSCodeSnippet.LineTone?] = []) -> DSCodeSnippet {
        DSCodeSnippet(code, kind: .block, tones: tones, copyLabel: words.copy, copiedLabel: words.copied)
    }

    private func cell(_ inlines: [DSMarkdownInline], _ role: String) -> DSTableCell {
        let style = theme.component("table").text(role)
        return DSTableCell(inlines.plain, hasLinks: inlines.hasLink, text: line(inlines, style))
    }
}

extension DSMarkdownDocument {
    /// Whether a part of it scrolls sideways or fills its line, so that it takes all the width it may have.
    var isWide: Bool {
        blocks.contains {
            switch $0 {
            case .codeBlock, .diffBlock, .table, .thematicBreak: true
            default: false
            }
        }
    }

    /// The words outside code blocks and tables, which break nowhere else than between two of them.
    var words: String {
        blocks.map {
            switch $0 {
            case let .heading(_, inlines), let .paragraph(inlines), let .blockquote(inlines): inlines.plain
            case let .bulletList(items), let .orderedList(_, items): items.map(\.plain).joined(separator: " ")
            case .codeBlock, .diffBlock, .table, .thematicBreak: ""
            }
        }.joined(separator: " ")
    }
}

/// On a coloured ground a code block and a table have one of their own, in the page's colours.
private struct DSOwnGround: ViewModifier {
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor

    func body(content: Content) -> some View {
        let isOn = theme.ink != nil
        content
            .environment(\.dsContentColor, isOn ? nil : contentColor)
            .environment(\.dsTheme, isOn ? theme.offInk.overriding("codeSnippet", ["fill": "surface"]).overriding("table", ["container": "card"]) : theme)
    }
}

private extension DSMarkdownBlock.DiffLine {
    var text: String {
        switch self {
        case let .header(text), let .context(text), let .added(text), let .deleted(text): text
        }
    }

    var tone: DSCodeSnippet.LineTone? {
        switch self {
        case .header: .muted
        case .context: nil
        case .added: .success
        case .deleted: .danger
        }
    }
}

/// Markers with a line beside each. The column of the markers is as wide as the widest needs.
private struct DSMarkedLines: Layout {
    let indent, gap: CGFloat
    var hugs = false

    private func column(_ subviews: Subviews) -> CGFloat {
        stride(from: 0, to: subviews.count, by: 2).map { subviews[$0].sizeThatFits(.unspecified).width }.reduce(indent, max)
    }

    private func line(_ width: CGFloat?, _ column: CGFloat) -> ProposedViewSize { ProposedViewSize(width: width.map { max(0, $0 - column) }, height: nil) }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let column = column(subviews), line = line(proposal.width, column)
        let sizes = stride(from: 1, to: subviews.count, by: 2).map { subviews[$0].sizeThatFits(line) }
        let height = sizes.map(\.height).reduce(0, +) + gap * CGFloat(max(0, sizes.count - 1))
        let own = column + (sizes.map(\.width).max() ?? 0)
        return CGSize(width: hugs ? min(own, proposal.width ?? own) : proposal.width ?? own, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let column = column(subviews), line = line(bounds.width, column)
        var y = bounds.minY
        for index in stride(from: 1, to: subviews.count, by: 2) {
            subviews[index - 1].place(at: CGPoint(x: bounds.minX, y: y), proposal: .unspecified)
            subviews[index].place(at: CGPoint(x: bounds.minX + column, y: y), proposal: line)
            y += subviews[index].sizeThatFits(line).height + gap
        }
    }
}

/// The inlines of one block as one text, so it wraps and reads as one.
private struct DSMarkdownLine: View {
    let inlines: [DSMarkdownInline]
    let style: DSTextStyle
    let isHeading: Bool
    let imageLabel: String
    let onLink: (String) -> Void
    @DSScaledMetric private var size: CGFloat
    @DSIconScale private var iconScale
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsCellPlace) private var cellPlace
    @Environment(\.dsDocumentDirection) private var direction
    @Environment(\.layoutDirection) private var layoutDirection

    private enum CodeLook: String, CaseIterable { case tonal, outline, plain }

    init(inlines: [DSMarkdownInline], style: DSTextStyle, isHeading: Bool, imageLabel: String, onLink: @escaping (String) -> Void) {
        self.inlines = inlines
        self.style = style
        self.isHeading = isHeading
        self.imageLabel = imageLabel
        self.onLink = onLink
        _size = DSScaledMetric(wrappedValue: style.size, relativeTo: style.reference)
    }

    var body: some View {
        DSNumberFit(runs(inlines, Look()), in: style) { keep in text(keep) }
    }

    private typealias Keep = (String, DSTextStyle) -> String

    private func text(_ keep: @escaping Keep) -> some View {
        var links: [String] = []
        var words = join(inlines, Look(keep: keep), &links)
        let addresses = links
        if let direction, direction.turns(inlines.plain) { words = Text("\(Text(verbatim: direction.mark))\(words)") }
        // Too small to see or to take room, and read before the words. The system leaves out a label on a part of a text, and
        // one on all of it takes the links away.
        let text = cellPlace.map { Text("\(Text(verbatim: "\($0), ").font(.system(size: 0.01)).foregroundStyle(.clear))\(words)") } ?? words
        return text
            .dsTextStyle(style)
            .environment(\.dsWordBox, inlines.hasCode ? wordBox : nil)
            .multilineTextAlignment(.leading)
            .textSelection(.enabled)
            .tint(DSInlineLinkLook(theme).color)
            .environment(\.openURL, OpenURLAction { url in
                if let index = Int(url.lastPathComponent), addresses.indices.contains(index) { onLink(addresses[index]) }
                return .handled
            })
    }

    private var codeLook: CodeLook { theme.ink != nil ? .plain : theme.component("renderedMarkdown").option("inlineCode", as: CodeLook.self) }

    private var wordBox: DSWordBox? {
        switch codeLook {
        case .plain: nil
        case .tonal: DSWordBox(fill: theme.colors.surfaceSunken, border: nil, borderWidth: 0, radius: theme.shape.xs, reach: theme.space.xxs)
        case .outline: DSWordBox(fill: nil, border: theme.colors.border, borderWidth: theme.stroke.hairline, radius: theme.shape.xs, reach: 0)
        }
    }

    private struct Look {
        var isItalic = false
        var isStrong = false
        /// The place of the link's address, since an address may be anything and not only a URL.
        var link: Int?
        var keep: Keep = { text, _ in text }
    }

    /// The words with the font of each, to measure the numbers in them.
    private func runs(_ inlines: [DSMarkdownInline], _ look: Look) -> [(text: String, style: DSTextStyle)] {
        inlines.flatMap { inline -> [(text: String, style: DSTextStyle)] in
            var look = look
            switch inline {
            case let .text(text), let .imageAlt(text): return [(text, font(look))]
            case let .emphasis(children): return runs(children, look)
            case let .strong(children):
                look.isStrong = true
                return runs(children, look)
            case let .code(code): return [(code, codeFont(look))]
            case let .link(destination, children):
                look.link = 0
                return children.isEmpty ? [(destination, font(look))] : runs(children, look)
            case .softBreak, .hardBreak: return []
            }
        }
    }

    /// The heavier of what asks for a weight.
    private func font(_ look: Look) -> DSTextStyle {
        style.weighing([style.weight, look.isStrong && !isHeading ? theme.type.bodyStrong.weight : 0, look.link == nil ? 0 : DSInlineLinkLook(theme).weight].max() ?? style.weight)
    }

    /// The code role's font, as large beside the words as that role is beside `body`.
    private func codeFont(_ look: Look) -> DSTextStyle {
        let code = theme.type.code
        return DSTextStyle(
            family: code.family, size: style.size * code.size / theme.type[.body].size, weight: font(look).weight, lineHeight: style.lineHeight, tracking: style.tracking,
            case: style.case
        )
    }

    private func join(_ inlines: [DSMarkdownInline], _ look: Look, _ links: inout [String]) -> Text {
        inlines.reduce(Text(verbatim: "")) { text, inline in Text("\(text)\(draw(inline, look, &links))") }
    }

    private func draw(_ inline: DSMarkdownInline, _ look: Look, _ links: inout [String]) -> Text {
        var look = look
        switch inline {
        case let .text(text): return words(text, look)
        case let .emphasis(children):
            look.isItalic = true
            return join(children, look, &links)
        case let .strong(children):
            look.isStrong = true
            return join(children, look, &links)
        case let .code(code): return self.code(code, look)
        case let .link(destination, children):
            look.link = links.count
            links.append(destination)
            return children.isEmpty ? words(destination, look) : join(children, look, &links)
        case let .imageAlt(alt):
            let side = theme.size.iconSm * iconScale, color = theme.colors.textMuted
            let glyph = Text(theme.glyphImage(.image, side: side, color: color, label: alt.isEmpty ? "" : imageLabel)).baselineOffset(-side * 0.15)
            return Text("\(glyph)\u{A0}\(words(alt.isEmpty ? imageLabel : alt, look).foregroundStyle(color))")
        case .softBreak: return Text(verbatim: " ")
        case .hardBreak: return Text(verbatim: "\n" + (direction?.mark ?? ""))
        }
    }

    private func words(_ text: String, _ look: Look) -> Text { draw(text, look, font(look)) }

    private func draw(_ text: String, _ look: Look, _ font: DSTextStyle) -> Text {
        var string = AttributedString(look.keep(text, font))
        let link = DSInlineLinkLook(theme)
        if let index = look.link {
            string.link = URL(string: "ds-link:/\(index)")
            string.foregroundColor = link.color
            if link.isUnderlined { string.underlineStyle = .single }
        }
        string.font = font.font(size: size * font.size / style.size)
        if look.isItalic { string.font = string.font?.italic() }
        return Text(string)
    }

    private func code(_ code: String, _ look: Look) -> Text {
        // It reads left to right in any text.
        let isolated = layoutDirection == .rightToLeft ? "\u{2066}\(code)\u{2069}" : code, words = draw(isolated, look, codeFont(look))
        guard codeLook != .plain else { return words }
        // Narrow spaces that do not break are the room between the letters and the box, each made as wide as the rule asks. Where the
        // system breaks a line inside the code there is none: a text has no room at the ends of a line.
        let bare = (style.width(of: "\u{202F}") - style.tracking * style.size) * size / style.size
        let room = Text(verbatim: "\u{202F}").font(style.font(size: size)).tracking(theme.space.xs - bare)
        return Text("\(room)\(words)\(room)").dsInWordBox()
    }
}

private extension [DSMarkdownInline] {
    var hasLink: Bool {
        contains {
            switch $0 {
            case .link: true
            case let .emphasis(children), let .strong(children): children.hasLink
            default: false
            }
        }
    }

    var hasCode: Bool {
        contains {
            switch $0 {
            case .code: true
            case let .emphasis(children), let .strong(children), let .link(_, children): children.hasCode
            default: false
            }
        }
    }
}
