import OpenCodeMarkdownCore
import SwiftUI
import UIKit

/// What a tap on assistant text landed on.
enum OpenCodeMessageTapTarget: Equatable {
    case text
    case codeBlock(String)
}

struct OpenCodeRenderedMarkdown: View {
    let document: NativeMarkdownDocument
    let variant: OpenCodeRenderedMarkdownVariant
    let isStreaming: Bool
    let initialHeight: CGFloat
    let measuresHeight: Bool
    let onHeightChange: (CGFloat) -> Void
    /// Nil opens the link through the app's opener.
    let onLinkTap: ((URL) -> Void)?
    /// Whether the document sits on the app background, where code blocks need the raised fill.
    let onAppBackground: Bool

    @State private var measuredHeight: CGFloat
    @Environment(\.layoutDirection) private var appLayoutDirection
    @Environment(\.externalOpener) private var externalOpener

    init(
        document: NativeMarkdownDocument,
        variant: OpenCodeRenderedMarkdownVariant,
        isStreaming: Bool = false,
        initialHeight: CGFloat = 1,
        measuresHeight: Bool = false,
        onHeightChange: @escaping (CGFloat) -> Void = { _ in },
        onLinkTap: ((URL) -> Void)? = nil,
        onAppBackground: Bool? = nil
    ) {
        self.document = document
        self.variant = variant
        self.isStreaming = isStreaming
        self.initialHeight = max(1, initialHeight)
        self.measuresHeight = measuresHeight
        self.onHeightChange = onHeightChange
        self.onLinkTap = onLinkTap
        self.onAppBackground = onAppBackground ?? (variant == .standalone)
        _measuredHeight = State(initialValue: max(1, initialHeight))
    }

    /// The layout direction the message's own text asks for, else the app's.
    private var messageLayoutDirection: LayoutDirection {
        switch document.direction {
        case "rtl": .rightToLeft
        case "ltr": .leftToRight
        default: appLayoutDirection
        }
    }

    var body: some View {
        MarkdownBlocksView(
            blocks: document.blocks,
            style: MarkdownStyle(
                textColor: OpenCodeColors.textStrong,
                codeSurface: onAppBackground ? OpenCodeColors.surfaceRaisedBase : OpenCodeColors.backgroundBase,
                isStreaming: isStreaming
            )
        )
        .frame(maxWidth: .infinity, alignment: .leading)
        // A message reads in its own direction: an English reply left to right in a
        // right-to-left app, an Arabic one right to left in a left-to-right app.
        .environment(\.layoutDirection, messageLayoutDirection)
        .modifier(RenderedMarkdownHeightReporter(isEnabled: measuresHeight) { size in
            let nextHeight = max(1, size.height)
            guard abs(measuredHeight - nextHeight) > 1 else { return }
            measuredHeight = nextHeight
            onHeightChange(nextHeight)
        })
        .environment(\.openURL, OpenURLAction { url in
            guard ExternalLinkPolicy.isOpenable(url) else {
                return .discarded
            }
            if let onLinkTap {
                onLinkTap(url)
            } else {
                externalOpener.request(.web(url))
            }
            return .handled
        })
        // Keep link chrome on markdown-link tokens instead of the system accent tint.
        .tint(OpenCodeColors.markdownLinkText)
    }
}

/// What every block of one document is drawn with.
struct MarkdownStyle {
    var textColor: Color
    /// The fill of code blocks when the syntax preset has none of its own.
    let codeSurface: Color
    let isStreaming: Bool
}

/// The space between blocks, as Android's `markdownBlockGap`.
enum MarkdownBlockGap {
    static let item: CGFloat = 6
    static let heading: CGFloat = 8

    /// The space above `block`: more before a heading than after it, so a heading joins its text.
    static func above(_ block: NativeMarkdownBlock, after previous: NativeMarkdownBlock?) -> CGFloat {
        guard let previous else { return 0 }
        if previous.isThematicBreak || block.isThematicBreak { return 20 }
        if previous.opensSection { return heading }
        return block.opensSection ? 22 : 12
    }
}

private extension NativeMarkdownBlock {
    var isThematicBreak: Bool {
        if case .thematicBreak = self { true } else { false }
    }

    var isList: Bool {
        switch self {
        case .bulletList, .orderedList: true
        default: false
        }
    }

    /// A heading, or a paragraph that is all bold: agents often write headings that way.
    var opensSection: Bool {
        switch self {
        case .heading:
            true
        case .paragraph(let inlines):
            if case .strong = inlines.first {
                inlines.dropFirst().allSatisfy {
                    if case .text(let text) = $0 { ["", ":"].contains(text.trimmingCharacters(in: .whitespaces)) } else { false }
                }
            } else {
                false
            }
        default:
            false
        }
    }
}

/// Blocks top to bottom, `MarkdownBlockGap` apart.
private struct MarkdownBlocksView: View {
    let blocks: [NativeMarkdownBlock]
    let style: MarkdownStyle

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(blocks.entriesWithStableIdentities) { entry in
                MarkdownBlockView(block: entry.block, style: style)
                    .padding(.top, entry.gap)
            }
        }
    }
}

private struct MarkdownBlockView: View {
    let block: NativeMarkdownBlock
    let style: MarkdownStyle

    var body: some View {
        switch block {
        case .paragraph(let inlines):
            MarkdownProseText(inlines: inlines, prose: .body, color: style.textColor)
        case .heading(let level, let inlines):
            MarkdownProseText(inlines: inlines, prose: .heading(level), color: headingColor(level))
                .accessibilityAddTraits(.isHeader)
        case .blockquote(let blocks):
            quote(blocks)
        case .bulletList(let items):
            MarkdownListView(items: items, start: nil, style: style)
        case .orderedList(let start, let items):
            MarkdownListView(items: items, start: start, style: style)
        case .codeBlock(let language, let code, let spans):
            MarkdownCodeBlockView(language: language, code: code, spans: spans, style: style)
        case .diffBlock(let lines):
            MarkdownDiffBlockView(lines: lines, style: style)
        case .table(let header, let rows, let alignments):
            MarkdownTableView(header: header, rows: rows, alignments: alignments, textColor: style.textColor)
        case .thematicBreak:
            Rectangle()
                .fill(OpenCodeColors.markdownHr)
                .frame(height: 1)
        }
    }

    private func quote(_ blocks: [NativeMarkdownBlock]) -> some View {
        var quoteStyle = style
        quoteStyle.textColor = OpenCodeColors.markdownQuoteText
        return MarkdownBlocksView(blocks: blocks, style: quoteStyle)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.leading, 15)
            .overlay(alignment: .leading) {
                RoundedRectangle(cornerRadius: 1.5)
                    .fill(OpenCodeColors.markdownQuoteBar)
                    .frame(width: 3)
            }
    }

    private func headingColor(_ level: Int) -> Color {
        switch level {
        case 1: OpenCodeColors.markdownH1
        case 2: OpenCodeColors.markdownH2
        default: OpenCodeColors.markdownH3
        }
    }
}

/// A bullet list, or an ordered one counting from `start`.
private struct MarkdownListView: View {
    let items: [NativeMarkdownListItem]
    let start: Int?
    let style: MarkdownStyle

    var body: some View {
        VStack(alignment: .leading, spacing: MarkdownBlockGap.item) {
            ForEach(items.indices, id: \.self) { index in
                HStack(alignment: .top, spacing: 8) {
                    marker(index)
                    content(items[index])
                }
            }
        }
    }

    /// The widest marker holds the column open, so the items' text lines up.
    private func marker(_ index: Int) -> some View {
        Text(verbatim: widestMarker)
            .monospacedDigit()
            .hidden()
            .frame(minWidth: 18, alignment: .trailing)
            .overlay(alignment: .trailing) {
                if let checked = items[index].checked {
                    MarkdownTaskMark(checked: checked)
                } else {
                    Text(verbatim: label(index))
                        .monospacedDigit()
                        .foregroundStyle(OpenCodeColors.markdownListMarker)
                        .accessibilityHidden(true)
                }
            }
            .openCodeProse(.body)
            .fixedSize()
    }

    private func label(_ index: Int) -> String {
        start.map { "\($0 + index)." } ?? "•"
    }

    private var widestMarker: String {
        guard start != nil, let last = items.indices.last else { return "•" }
        return label(last)
    }

    private func content(_ item: NativeMarkdownListItem) -> some View {
        let hasText = !item.inlines.isEmpty || item.blocks.isEmpty
        return VStack(alignment: .leading, spacing: 0) {
            if hasText {
                MarkdownProseText(inlines: item.inlines, prose: .body, color: style.textColor)
            }
            ForEach(item.blocks.indices, id: \.self) { index in
                let block = item.blocks[index]
                MarkdownBlockView(block: block, style: style)
                    .padding(.top, hasText || index > 0 ? (block.isList ? MarkdownBlockGap.item : MarkdownBlockGap.heading) : 0)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// The box of a task item. It shows a state; it is not a control.
private struct MarkdownTaskMark: View {
    let checked: Bool

    private static let size: CGFloat = 17

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 4)
        ZStack {
            if checked {
                shape.fill(OpenCodeColors.iconStrongBase)
                OpenCodeIconImage(icon: .check, size: 13)
                    .foregroundStyle(OpenCodeColors.iconInvertBase)
            } else {
                shape.strokeBorder(OpenCodeColors.markdownListMarker, lineWidth: 1.5)
            }
        }
        .frame(width: Self.size, height: Self.size)
        .accessibilityRepresentation {
            Toggle(isOn: .constant(checked)) { EmptyView() }
                .disabled(true)
        }
    }
}

private struct MarkdownTableView: View {
    let header: [[NativeMarkdownInline]]
    let rows: [[[NativeMarkdownInline]]]
    let alignments: [NativeMarkdownTableAlignment]
    let textColor: Color
    @Environment(\.openCodeTextScale) private var textScale

    var body: some View {
        let allRows = [header] + rows
        let columnCount = allRows.map(\.count).max() ?? 0
        let bounds = Self.tableColumnBounds(rows: allRows, columnCount: columnCount, scale: textScale)
        MarkdownTableLayout(bounds: bounds) { columnWidths in
            tableRow(header, columnWidths: columnWidths, isHeader: true)
            ForEach(rows.indices, id: \.self) { index in
                Rectangle()
                    .fill(OpenCodeColors.borderWeakBase)
                    .frame(width: columnWidths.reduce(0, +), height: 1)
                tableRow(rows[index], columnWidths: columnWidths, isHeader: false)
            }
        }
    }

    private func tableRow(
        _ row: [[NativeMarkdownInline]],
        columnWidths: [CGFloat],
        isHeader: Bool
    ) -> some View {
        HStack(alignment: .top, spacing: 0) {
            ForEach(columnWidths.indices, id: \.self) { index in
                let alignment = index < alignments.count ? alignments[index] : .start
                MarkdownInlineText(
                    inlines: index < row.count ? row[index] : [],
                    font: OpenCodeTypography.Style.bodySecondary.font(scale: textScale).weight(isHeader ? .medium : .regular),
                    size: OpenCodeTypography.Style.bodySecondary.size * textScale,
                    color: isHeader ? OpenCodeColors.textWeak : textColor
                )
                .lineSpacing(3 * textScale)
                .multilineTextAlignment(alignment.text)
                .frame(maxWidth: .infinity, alignment: alignment.frame)
                .padding(.leading, Self.tableCellHalfGutter + (index == 0 ? Self.tableEdgeInset : 0))
                .padding(.trailing, Self.tableCellHalfGutter + (index == columnWidths.count - 1 ? Self.tableEdgeInset : 0))
                .padding(.vertical, Self.tableCellVerticalPadding)
                .frame(width: columnWidths[index], alignment: .topLeading)
            }
        }
    }

    private static let tableCellHalfGutter = CGFloat(MarkdownTableColumnLayout.shared.CELL_GUTTER / 2)
    private static let tableEdgeInset = CGFloat(MarkdownTableColumnLayout.shared.EDGE_INSET)
    private static let tableCellVerticalPadding: CGFloat = 10

    /// Each column's widest word and widest one-line cell, padding included; the shared
    /// `MarkdownTableColumnLayout` turns them into column widths, as on Android.
    private static func tableColumnBounds(
        rows: [[[NativeMarkdownInline]]],
        columnCount: Int,
        scale: CGFloat
    ) -> MarkdownTableColumnBounds {
        let bodyFont = OpenCodeTypography.Style.bodySecondary.uiFont(scale: scale)
        let headerFont = OpenCodeTypography.Style.bodySecondary.uiFont(scale: scale, weight: .medium)
        let codeFont = UIFont.monospacedSystemFont(ofSize: bodyFont.pointSize * MarkdownCodeChip.fontScale, weight: .regular)
        var minWidths = [CGFloat](repeating: 0, count: columnCount)
        var maxWidths = [CGFloat](repeating: 0, count: columnCount)
        for (rowIndex, row) in rows.enumerated() {
            let font = rowIndex == 0 ? headerFont : bodyFont
            for (column, cell) in row.prefix(columnCount).enumerated() {
                let widths = measureTableCell(cell, font: font, codeFont: codeFont)
                maxWidths[column] = max(maxWidths[column], ceil(widths.line) + tableCellHalfGutter * 2)
                minWidths[column] = max(minWidths[column], ceil(widths.word) + tableCellHalfGutter * 2)
            }
        }
        return MarkdownTableColumnBounds(minWidths: minWidths, maxWidths: maxWidths)
    }

    /// A cell's one-line width and its widest word. The cell is built once with the fonts the
    /// renderer uses (semibold for strong, italic for emphasis, the code font with room for the
    /// chip's padding for inline code), and each word is measured in that styling.
    /// Words come from the shared `MarkdownTableColumnLayout.wordBoundaries`, as on Android.
    private static func measureTableCell(
        _ inlines: [NativeMarkdownInline],
        font: UIFont,
        codeFont: UIFont
    ) -> (line: CGFloat, word: CGFloat) {
        let text = NSMutableAttributedString()
        appendTableCell(inlines, font: font, codeFont: codeFont, into: text)
        let line = text.size().width
        let bounds = MarkdownTableColumnLayout.shared.wordBoundaries(text: text.string).map { $0.intValue }
        var word: CGFloat = 0
        for pair in stride(from: 0, to: bounds.count - 1, by: 2) {
            let range = NSRange(location: bounds[pair], length: bounds[pair + 1] - bounds[pair])
            word = max(word, text.attributedSubstring(from: range).size().width)
        }
        return (line, word)
    }

    private static func appendTableCell(
        _ inlines: [NativeMarkdownInline],
        font: UIFont,
        codeFont: UIFont,
        into output: NSMutableAttributedString
    ) {
        func append(_ value: String, _ font: UIFont) {
            output.append(NSAttributedString(string: value, attributes: [.font: font]))
        }
        for inline in inlines {
            switch inline {
            case .text(let value):
                append(value, font)
            case .imageAlt(let alt):
                append("[image: \(alt)]", font)
            case .code(let value):
                append(MarkdownCodeChip.space, font)
                append(value, codeFont)
                append(MarkdownCodeChip.space, font)
            case .emphasis(let children):
                let italic = font.fontDescriptor.withSymbolicTraits(font.fontDescriptor.symbolicTraits.union(.traitItalic))
                    .map { UIFont(descriptor: $0, size: font.pointSize) } ?? font
                appendTableCell(children, font: italic, codeFont: codeFont, into: output)
            case .strong(let children):
                appendTableCell(children, font: weighted(font, .semibold), codeFont: codeFont, into: output)
            case .link(_, let children), .strikethrough(let children):
                appendTableCell(children, font: font, codeFont: codeFont, into: output)
            case .softBreak, .hardBreak:
                append(" ", font)
            }
        }
    }

    /// [font] at [weight], keeping its size and any italic trait.
    private static func weighted(_ font: UIFont, _ weight: UIFont.Weight) -> UIFont {
        let base = UIFont.systemFont(ofSize: font.pointSize, weight: weight)
        guard font.fontDescriptor.symbolicTraits.contains(.traitItalic),
              let italic = base.fontDescriptor.withSymbolicTraits(.traitItalic)
        else { return base }
        return UIFont(descriptor: italic, size: font.pointSize)
    }
}

private extension NativeMarkdownTableAlignment {
    var text: TextAlignment {
        switch self {
        case .start: .leading
        case .center: .center
        case .end: .trailing
        }
    }

    var frame: Alignment {
        switch self {
        case .start: .topLeading
        case .center: .top
        case .end: .topTrailing
        }
    }
}

/// Each column's widest word and widest one-line cell, padding included.
private struct MarkdownTableColumnBounds: Equatable {
    let minWidths: [CGFloat]
    let maxWidths: [CGFloat]
}

/// Fits a table to the width it is given the way a browser does: long cells wrap before the
/// table scrolls sideways. Column widths come from the shared `MarkdownTableColumnLayout`.
private struct MarkdownTableLayout<Content: View>: View {
    let bounds: MarkdownTableColumnBounds
    @ViewBuilder let content: ([CGFloat]) -> Content

    @State private var containerWidth: CGFloat = 0

    private static var cornerRadius: CGFloat { 8 }

    private var columnWidths: [CGFloat] {
        MarkdownTableColumnLayout.shared.columnWidths(
            minWidths: bounds.minWidths.map { KotlinDouble(value: Double($0)) },
            maxWidths: bounds.maxWidths.map { KotlinDouble(value: Double($0)) },
            available: Double(containerWidth)
        )
        .map { CGFloat($0.doubleValue) }
    }

    var body: some View {
        let widths = columnWidths
        let needsHorizontalScroll = containerWidth > 0 && widths.reduce(0, +) > containerWidth + 1
        ScrollView(.horizontal, showsIndicators: needsHorizontalScroll) {
            VStack(alignment: .leading, spacing: 0) {
                content(widths)
            }
            .frame(minWidth: containerWidth > 0 ? containerWidth : nil, alignment: .leading)
        }
        .scrollDisabled(!needsHorizontalScroll)
        .clipShape(RoundedRectangle(cornerRadius: Self.cornerRadius))
        .overlay(
            // The outer border reads stronger than the row dividers inside it.
            RoundedRectangle(cornerRadius: Self.cornerRadius)
                .stroke(OpenCodeColors.markdownCodeBorder, lineWidth: 1)
        )
        .background {
            GeometryReader { geo in
                Color.clear
                    .onAppear { containerWidth = geo.size.width }
                    .onChange(of: geo.size.width) { _, width in
                        containerWidth = width
                    }
            }
        }
    }
}

private struct NativeMarkdownBlockIdentityEntry: Identifiable {
    let identity: String
    let block: NativeMarkdownBlock
    let gap: CGFloat

    var id: String { identity }
}

private extension [NativeMarkdownBlock] {
    var entriesWithStableIdentities: [NativeMarkdownBlockIdentityEntry] {
        var seenCounts: [String: Int] = [:]
        var previous: NativeMarkdownBlock?
        return map { block in
            let base = block.stableIdentity
            let count = seenCounts[base, default: 0]
            seenCounts[base] = count + 1
            let identity = count == 0 ? base : "\(base)-\(count)"
            defer { previous = block }
            return NativeMarkdownBlockIdentityEntry(
                identity: identity,
                block: block,
                gap: MarkdownBlockGap.above(block, after: previous)
            )
        }
    }
}

private extension NativeMarkdownBlock {
    var stableIdentity: String {
        switch self {
        case .paragraph(let inlines):
            return "p-\(inlines.stableCacheKey)"
        case .heading(let level, let inlines):
            return "h\(level)-\(inlines.stableCacheKey)"
        case .blockquote(let blocks):
            return "q-\(blocks.map(\.stableIdentity).joined(separator: "|"))"
        case .bulletList(let items):
            return "ul-\(items.map(\.stableCacheKey).joined(separator: "|"))"
        case .orderedList(let start, let items):
            return "ol-\(start)-\(items.map(\.stableCacheKey).joined(separator: "|"))"
        case .codeBlock(let language, _, _):
            // Do not key on full code content — streaming tokens would tear down the view every publish.
            return "code-\(language ?? "")"
        case .diffBlock(let lines):
            return "diff-\(lines.map(\.text).joined().hashValue)"
        case .table(let header, let rows, _):
            return "table-\(header.flatMap { $0 }.stableCacheKey)-\(rows.count)"
        case .thematicBreak:
            return "hr"
        }
    }
}

private extension NativeMarkdownListItem {
    var stableCacheKey: String {
        ([checked.map { "\($0)" } ?? "", inlines.stableCacheKey] + blocks.map(\.stableIdentity)).joined(separator: "\u{1e}")
    }
}

private extension Array where Element == NativeMarkdownInline {
    var stableCacheKey: String {
        map(\.stableCacheKey).joined(separator: "\u{1f}")
    }
}

private extension NativeMarkdownInline {
    var stableCacheKey: String {
        switch self {
        case .text(let value):
            return "t:\(value)"
        case .code(let value):
            return "c:\(value)"
        case .emphasis(let children):
            return "e:\(children.stableCacheKey)"
        case .strong(let children):
            return "s:\(children.stableCacheKey)"
        case .strikethrough(let children):
            return "x:\(children.stableCacheKey)"
        case .link(let destination, let children):
            return "l:\(destination):\(children.stableCacheKey)"
        case .imageAlt(let alt):
            return "i:\(alt)"
        case .softBreak:
            return "sb"
        case .hardBreak:
            return "hb"
        }
    }
}

private struct RenderedMarkdownSizePreferenceKey: PreferenceKey {
    static var defaultValue: CGSize = .zero

    static func reduce(value: inout CGSize, nextValue: () -> CGSize) {
        value = nextValue()
    }
}

private extension View {
    func readRenderedMarkdownSize(onChange: @escaping (CGSize) -> Void) -> some View {
        background(
            GeometryReader { geometry in
                Color.clear.preference(key: RenderedMarkdownSizePreferenceKey.self, value: geometry.size)
            }
        )
        .onPreferenceChange(RenderedMarkdownSizePreferenceKey.self, perform: onChange)
    }
}

private struct RenderedMarkdownHeightReporter: ViewModifier {
    let isEnabled: Bool
    let onChange: (CGSize) -> Void

    func body(content: Content) -> some View {
        if isEnabled {
            content.readRenderedMarkdownSize(onChange: onChange)
        } else {
            content
        }
    }
}

#Preview("Rendered Markdown") {
    OpenCodeRenderedMarkdown(
        document: RenderedMarkdownGalleryMocks.samples[0].document,
        variant: .standalone
    )
    .padding()
    .openCodeTheme()
}
