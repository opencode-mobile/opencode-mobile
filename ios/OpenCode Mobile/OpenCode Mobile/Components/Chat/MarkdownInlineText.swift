import SwiftUI
import UIKit

/// One paragraph or heading of a message.
struct MarkdownProseText: View {
    let inlines: [NativeMarkdownInline]
    let prose: OpenCodeProseStyle
    let color: Color
    @Environment(\.openCodeTextScale) private var textScale

    var body: some View {
        MarkdownInlineText(inlines: inlines, font: prose.font(scale: textScale), size: prose.size * textScale, color: color)
            .openCodeProse(prose)
    }
}

/// Styled runs, links, and inline code in chips. `size` is the point size of `font`.
struct MarkdownInlineText: View {
    let inlines: [NativeMarkdownInline]
    let font: Font
    let size: CGFloat
    let color: Color

    var body: some View {
        text.fixedSize(horizontal: false, vertical: true)
    }

    @ViewBuilder
    private var text: some View {
        let codeSize = size * MarkdownCodeChip.fontScale
        let codeFont = Font.system(size: codeSize, design: .monospaced)
        if #available(iOS 18, *) {
            let attributed = NativeMarkdownAttributedString.inline(inlines, font: font, color: color, codeFont: codeFont, chips: true)
            if attributed.runs.contains(where: { $0[MarkdownCodeRun.self] != nil }) {
                MarkdownCodeChip.text(attributed)
                    .textRenderer(MarkdownCodeChip.Renderer(codeSize: codeSize, fill: OpenCodeColors.markdownCodeBackground))
            } else {
                Text(attributed)
            }
        } else {
            Text(NativeMarkdownAttributedString.inline(inlines, font: font, color: color, codeFont: codeFont, chips: false))
        }
    }
}

/// Marks one inline code run in an attributed string; each run has its own value.
nonisolated enum MarkdownCodeRun: AttributedStringKey {
    typealias Value = UUID
    static let name = "opencode.markdown-code"
}

/// The rounded box behind inline code. A run that wraps gets a whole box on each line.
enum MarkdownCodeChip {
    /// Inline code next to the text around it: 14pt in 16pt prose.
    static let fontScale: CGFloat = 0.875
    /// Room for the box's padding, in the font of the text around it. The line never breaks at it.
    static let space = "\u{202F}\u{202F}"

    /// Marks the code runs of a `Text` for the renderer.
    @available(iOS 18, *)
    private struct Run: TextAttribute {
        let id: UUID
    }

    /// `attributed` as text whose code runs `Renderer` can find.
    @available(iOS 18, *)
    static func text(_ attributed: AttributedString) -> Text {
        attributed.runs[MarkdownCodeRun.self].reduce(Text(verbatim: "")) { text, run in
            let part = Text(AttributedString(attributed[run.1]))
            return text + (run.0.map { part.customAttribute(Run(id: $0)) } ?? part)
        }
    }

    @available(iOS 18, *)
    struct Renderer: TextRenderer {
        /// The code's point size; the box's height follows it.
        let codeSize: CGFloat
        let fill: Color

        private static let padding: CGFloat = 4
        private static let radius: CGFloat = 5

        /// A box at the start or end of a line hangs into the margin by its padding.
        var displayPadding: EdgeInsets {
            EdgeInsets(top: 0, leading: Self.padding, bottom: 0, trailing: Self.padding)
        }

        func draw(layout: Text.Layout, in context: inout GraphicsContext) {
            for line in layout {
                for box in boxes(in: line) {
                    context.fill(Path(roundedRect: box, cornerRadius: Self.radius), with: .color(fill))
                }
                context.draw(line)
            }
        }

        /// One box per code run in `line`; the layout may split a run, as where its font changes.
        private func boxes(in line: Text.Layout.Line) -> [CGRect] {
            var ids: [UUID] = []
            var boxes: [CGRect] = []
            for run in line {
                guard let id = run[Run.self]?.id else { continue }
                let bounds = run.typographicBounds
                let box = CGRect(
                    x: bounds.rect.minX - Self.padding,
                    y: bounds.origin.y - codeSize * 1.08,
                    width: bounds.width + Self.padding * 2,
                    height: codeSize * 1.44
                )
                if ids.last == id {
                    boxes[boxes.count - 1] = boxes[boxes.count - 1].union(box)
                } else {
                    ids.append(id)
                    boxes.append(box)
                }
            }
            return boxes
        }
    }
}

enum NativeMarkdownAttributedString {
    nonisolated private struct CodeCacheKey: Hashable, Sendable {
        let code: String
        let spans: [NativeCodeSpan]
        let paletteRevision: UInt64

        static func == (lhs: Self, rhs: Self) -> Bool {
            // Canonically equivalent strings can have different UTF-16 span offsets.
            lhs.paletteRevision == rhs.paletteRevision && lhs.spans == rhs.spans && lhs.code.utf8.elementsEqual(rhs.code.utf8)
        }
    }

    /// The SwiftUI and UIKit builds carry different attributes, so each has its own store.
    nonisolated private static let codeCache = HighlightedCodeCache<CodeCacheKey>()
    nonisolated private static let uiKitCodeCache = HighlightedCodeCache<CodeCacheKey>()

    static func plainText(from inlines: [NativeMarkdownInline]) -> String {
        var output = ""
        appendPlain(inlines, into: &output)
        return output
    }

    /// Styled text for `inlines`. With `chips`, code runs carry `MarkdownCodeRun` for the chip
    /// drawn behind them; without, a plain background color.
    static func inline(
        _ inlines: [NativeMarkdownInline],
        font: Font,
        color: Color,
        codeFont: Font,
        chips: Bool
    ) -> AttributedString {
        var output = AttributedString()
        append(inlines, into: &output, style: InlineStyle(font: font, color: color, codeFont: codeFont, chips: chips))
        return output
    }

    /// Prepared code text drawn at `scale`. The prepared string carries the base code font,
    /// so a scaled region swaps it for the scaled one.
    static func scaledCode(_ code: AttributedString, scale: CGFloat) -> AttributedString {
        guard scale != 1 else { return code }
        var scaled = code
        scaled.uiKit.font = nil
        scaled.font = OpenCodeTypography.Style.code.font(scale: scale)
        return scaled
    }

    /// Highlighted code for a SwiftUI `Text`. A block that grew or changed since its last
    /// build (a streaming reply) only rebuilds from the first changed line.
    static func code(
        _ code: String,
        spans: [NativeCodeSpan]
    ) -> AttributedString {
        let paletteRevision = ThemeManager.shared.revision
        let cacheKey = CodeCacheKey(code: code, spans: spans, paletteRevision: paletteRevision)
        if let cached = codeCache.text(for: cacheKey) {
            return cached
        }

        let layout = HighlightedCodeLayout(code: code, spans: spans)
        let previous = codeCache.predecessor(of: layout, scope: paletteRevision)
        let built = HighlightedCodeBuilder.build(
            layout,
            reusing: previous?.built,
            style: HighlightedCodeBuilder.Style(
                font: OpenCodeTypography.code,
                plain: OpenCodeColors.codeText,
                color: { color(for: $0) }
            )
        )
        codeCache.store(built, for: cacheKey, scope: paletteRevision, replacing: previous?.key)
        return built.text
    }

    /// Builds via UIKit colors so highlighting can leave the main actor.
    nonisolated static func code(
        _ code: String,
        spans: [NativeCodeSpan],
        palette: NativeCodeColorPalette
    ) -> AttributedString {
        let cacheKey = CodeCacheKey(
            code: code,
            spans: spans,
            paletteRevision: palette.cacheRevision
        )
        if let cached = uiKitCodeCache.text(for: cacheKey) {
            return cached
        }

        let output = codeUsingUIKit(code, spans: spans, palette: palette)
        uiKitCodeCache.store(
            HighlightedCodeBuilder.Built(layout: HighlightedCodeLayout(code: code, spans: []), text: output),
            for: cacheKey,
            scope: palette.cacheRevision
        )
        return output
    }

    nonisolated private static func codeUsingUIKit(
        _ code: String,
        spans: [NativeCodeSpan],
        palette: NativeCodeColorPalette
    ) -> AttributedString {
        let font = UIFont.monospacedSystemFont(ofSize: 14, weight: .regular)
        let attributed = NSMutableAttributedString(
            string: code,
            attributes: [
                .font: font,
                .foregroundColor: palette.color(for: .plain),
            ]
        )
        let utf16Count = (code as NSString).length
        for span in spans.sortedForPainting() {
            let start = max(0, min(span.start, utf16Count))
            let end = max(start, min(span.end, utf16Count))
            guard start < end else { continue }
            attributed.addAttribute(
                .foregroundColor,
                value: palette.color(for: span.role),
                range: NSRange(location: start, length: end - start)
            )
        }
        return AttributedString(attributed)
    }

    private static func appendPlain(_ inlines: [NativeMarkdownInline], into output: inout String) {
        for inline in inlines {
            switch inline {
            case .text(let value), .code(let value):
                output.append(value)
            case .emphasis(let children), .strong(let children), .strikethrough(let children):
                appendPlain(children, into: &output)
            case .link(_, let children):
                appendPlain(children, into: &output)
            case .imageAlt(let alt):
                output.append("[image: \(alt)]")
            case .softBreak, .hardBreak:
                output.append("\n")
            }
        }
    }

    private struct InlineStyle {
        var font: Font
        var color: Color
        let codeFont: Font
        let chips: Bool

        func with(font: Font, color: Color) -> InlineStyle {
            var copy = self
            copy.font = font
            copy.color = color
            return copy
        }
    }

    private static func append(
        _ inlines: [NativeMarkdownInline],
        into output: inout AttributedString,
        style: InlineStyle
    ) {
        for inline in inlines {
            switch inline {
            case .text(let value):
                output.append(styled(value, font: style.font, color: style.color))
            case .code(let value):
                output.append(code(value, style: style))
            case .emphasis(let children):
                append(children, into: &output, style: style.with(font: style.font.italic(), color: OpenCodeColors.markdownEm))
            case .strong(let children):
                append(
                    children,
                    into: &output,
                    style: style.with(font: style.font.weight(.semibold), color: OpenCodeColors.markdownStrong)
                )
            case .strikethrough(let children):
                var struck = AttributedString()
                append(children, into: &struck, style: style)
                struck.strikethroughStyle = .single
                output.append(struck)
            case .link(let destination, let children):
                var linkText = AttributedString()
                append(children, into: &linkText, style: style.with(font: style.font, color: OpenCodeColors.markdownLinkText))
                let underline = Text.LineStyle(pattern: .solid, color: OpenCodeColors.markdownLinkUnderline)
                linkText.underlineStyle = underline
                if let url = URL(string: destination),
                   url.scheme == "http" || url.scheme == "https" {
                    linkText.link = url
                    // Re-assert chrome after `.link`; SwiftUI may otherwise tint accent.
                    linkText.foregroundColor = OpenCodeColors.markdownLinkText
                    linkText.underlineStyle = underline
                }
                output.append(linkText)
            case .imageAlt(let alt):
                output.append(styled("[image: \(alt)]", font: style.font.italic(), color: OpenCodeColors.markdownImage))
            case .softBreak, .hardBreak:
                output.append(styled("\n", font: style.font, color: style.color))
            }
        }
    }

    private static func code(_ value: String, style: InlineStyle) -> AttributedString {
        let space = styled(MarkdownCodeChip.space, font: style.font, color: style.color)
        var code = styled(value, font: style.codeFont, color: OpenCodeColors.markdownCodeText)
        if style.chips { code[MarkdownCodeRun.self] = UUID() }
        var output = space + code + space
        if !style.chips { output.backgroundColor = OpenCodeColors.markdownCodeBackground }
        return output
    }

    private static func styled(
        _ value: String,
        font: Font,
        color: Color
    ) -> AttributedString {
        var text = AttributedString(value)
        text.font = font
        text.foregroundColor = color
        return text
    }

    /// Every highlighted surface colors roles through `OpenCodeCodeColors`.
    private static func color(for role: NativeCodeTokenRole) -> Color {
        OpenCodeColors.code(role)
    }
}

/// UIKit colors captured on the main actor for off-main code highlighting.
struct NativeCodeColorPalette: Sendable {
    private let colors: [NativeCodeTokenRole: UIColor]
    private let plain: UIColor
    let cacheRevision: UInt64

    init(
        colors: [NativeCodeTokenRole: UIColor],
        plain: UIColor,
        cacheRevision: UInt64
    ) {
        self.colors = colors
        self.plain = plain
        self.cacheRevision = cacheRevision
    }

    @MainActor
    static func current() -> NativeCodeColorPalette {
        NativeCodeColorPalette(
            colors: Dictionary(
                uniqueKeysWithValues: NativeCodeTokenRole.allCases.map { ($0, UIColor(OpenCodeColors.code($0))) }
            ),
            plain: UIColor(OpenCodeColors.codeText),
            cacheRevision: ThemeManager.shared.revision
        )
    }

    nonisolated func color(for role: NativeCodeTokenRole) -> UIColor {
        colors[role] ?? plain
    }
}
