import Foundation
import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// The incremental highlighted-code build must give exactly the attributed text a full
/// repaint gives, whatever was built before it.
@MainActor
struct HighlightedCodeBuilderTests {
    nonisolated private struct Key: Hashable, Sendable {
        let code: String
        let spans: [NativeCodeSpan]
    }

    private static let font = Font.system(size: 14).monospaced()
    private static let plain = Color.primary
    private static let palette: [NativeCodeTokenRole: Color] = Dictionary(
        uniqueKeysWithValues: NativeCodeTokenRole.allCases.enumerated().map { index, role in
            (role, Color(red: Double(index) / 20, green: 0.5, blue: 1 - Double(index) / 20))
        }
    )
    private static let style = HighlightedCodeBuilder.Style(font: font, plain: plain, color: { palette[$0]! })

    /// The full repaint the incremental build replaced: every span painted over the whole text.
    private static func reference(_ code: String, _ spans: [NativeCodeSpan]) -> AttributedString {
        var output = AttributedString(code)
        output.font = font
        output.foregroundColor = plain
        for span in spans.sortedForPainting() {
            let start = max(0, min(span.start, code.utf16.count))
            let end = max(start, min(span.end, code.utf16.count))
            guard start < end,
                  let stringStart = String.Index(code.utf16.index(code.utf16.startIndex, offsetBy: start), within: code),
                  let stringEnd = String.Index(code.utf16.index(code.utf16.startIndex, offsetBy: end), within: code)
            else { continue }
            let startIndex = output.index(
                output.startIndex,
                offsetByCharacters: code.distance(from: code.startIndex, to: stringStart)
            )
            let endIndex = output.index(
                output.startIndex,
                offsetByCharacters: code.distance(from: code.startIndex, to: stringEnd)
            )
            output[startIndex..<endIndex].foregroundColor = palette[span.role]!
        }
        return output
    }

    private static func build(
        _ code: String,
        _ spans: [NativeCodeSpan],
        reusing previous: HighlightedCodeBuilder.Built? = nil
    ) -> HighlightedCodeBuilder.Built {
        HighlightedCodeBuilder.build(HighlightedCodeLayout(code: code, spans: spans), reusing: previous, style: style)
    }

    /// One span per word, roles cycling, over `lines` lines of code.
    private static func sample(lines: Int, marker: String = "") -> (code: String, spans: [NativeCodeSpan]) {
        let templates = [
            "    let value = try await repository.fetch(limit: 42)\(marker)",
            "    // caf\u{E9} \u{2192} na\u{EF}ve \u{1F600} e\u{301}",
            "func makeRow(from body: Body) -> Row {",
            "}",
        ]
        let roles = NativeCodeTokenRole.allCases
        var code = ""
        var spans: [NativeCodeSpan] = []
        var offset = 0
        for line in 0..<lines {
            let units = Array(templates[line % templates.count].utf16)
            var column = 0
            while column < units.count {
                if units[column] == 0x20 {
                    column += 1
                    continue
                }
                var end = column
                while end < units.count, units[end] != 0x20 {
                    end += 1
                }
                spans.append(
                    NativeCodeSpan(start: offset + column, end: offset + end, role: roles[(column + line) % roles.count])
                )
                column = end
            }
            code += templates[line % templates.count] + "\n"
            offset += units.count + 1
        }
        return (code, spans)
    }

    @Test func fullBuildMatchesFullRepaint() {
        let (code, spans) = Self.sample(lines: 40)

        #expect(Self.build(code, spans).text == Self.reference(code, spans))
        #expect(Self.build("", []).text == Self.reference("", []))
        #expect(Self.build("plain", []).text == Self.reference("plain", []))
    }

    @Test func overlappingSpansPaintInPriorityOrder() {
        let code = "HttpClient.shared"
        let spans = [
            NativeCodeSpan(start: 3, end: 4, role: .property),
            NativeCodeSpan(start: 0, end: 10, role: .type),
            NativeCodeSpan(start: 0, end: 17, role: .plain),
            NativeCodeSpan(start: 9, end: 12, role: .punctuation),
        ]

        #expect(Self.build(code, spans).text == Self.reference(code, spans))
    }

    @Test func spanEdgesInsideACharacterMatchFullRepaint() {
        // UTF-16 offsets that fall inside an emoji, a ZWJ family, CR LF and a combining sequence.
        let code = "a\u{1F600}b\r\nc\u{1F468}\u{200D}\u{1F469}\u{200D}\u{1F467}d e\u{301}\u{308}f\n"
        let count = code.utf16.count
        for start in -1...count {
            for end in start...(count + 1) {
                let spans = [
                    NativeCodeSpan(start: start, end: end, role: .keyword),
                    NativeCodeSpan(start: 0, end: count, role: .plain),
                ]
                #expect(
                    Self.build(code, spans).text == Self.reference(code, spans),
                    "span \(start)..<\(end)"
                )
            }
        }
    }

    @Test func streamingGrowthReusesEarlierLinesAndMatchesFullRepaint() {
        var previous: HighlightedCodeBuilder.Built?
        for lines in stride(from: 3, through: 90, by: 3) {
            let (code, spans) = Self.sample(lines: lines)
            let layout = HighlightedCodeLayout(code: code, spans: spans)
            if let previous {
                // Everything already built is kept: only the new lines are made.
                #expect(HighlightedCodeBuilder.reusableUnits(layout, from: previous) == previous.layout.units.count)
            }
            let built = HighlightedCodeBuilder.build(layout, reusing: previous, style: Self.style)
            #expect(built.text == Self.reference(code, spans), "lines \(lines)")
            previous = built
        }
    }

    @Test func growthMidLineRebuildsFromThatLineStart() {
        let (base, baseSpans) = Self.sample(lines: 8)
        let partial = base + "    let unfinished"
        let grown = base + "    let unfinished = 1\n}\n"
        let partialSpans = baseSpans + [NativeCodeSpan(start: base.utf16.count + 4, end: base.utf16.count + 7, role: .keyword)]
        let grownSpans = partialSpans + [
            NativeCodeSpan(start: base.utf16.count + 21, end: base.utf16.count + 22, role: .number),
        ]

        let first = Self.build(partial, partialSpans)
        let layout = HighlightedCodeLayout(code: grown, spans: grownSpans)

        #expect(HighlightedCodeBuilder.reusableUnits(layout, from: first) == base.utf16.count)
        #expect(
            HighlightedCodeBuilder.build(layout, reusing: first, style: Self.style).text
                == Self.reference(grown, grownSpans)
        )
    }

    @Test func recoloredEarlierLineIsRepainted() {
        // The streaming highlighter recolors text it already sent once a fence parses further.
        let (code, spans) = Self.sample(lines: 30)
        var recolored = spans
        let target = spans.count / 3
        recolored[target] = NativeCodeSpan(start: spans[target].start, end: spans[target].end, role: .critical)

        let first = Self.build(code, spans)
        let layout = HighlightedCodeLayout(code: code, spans: recolored)
        let reused = HighlightedCodeBuilder.reusableUnits(layout, from: first)

        #expect(reused > 0)
        #expect(reused <= spans[target].start)
        #expect(
            HighlightedCodeBuilder.build(layout, reusing: first, style: Self.style).text
                == Self.reference(code, recolored)
        )
    }

    @Test func shorterAndUnrelatedTextMatchFullRepaint() {
        let (long, longSpans) = Self.sample(lines: 30)
        let (short, shortSpans) = Self.sample(lines: 12)
        let (other, otherSpans) = Self.sample(lines: 12, marker: " // other")
        let built = Self.build(long, longSpans)

        // Truncated (a retried stream) keeps its shared lines and drops the rest.
        #expect(Self.build(short, shortSpans, reusing: built).text == Self.reference(short, shortSpans))
        #expect(Self.build("", [], reusing: built).text == Self.reference("", []))
        // Different from the first line on: nothing is reused.
        let unrelated = "struct Other {}\n" + other
        let unrelatedSpans = otherSpans.map {
            NativeCodeSpan(start: $0.start + 16, end: $0.end + 16, role: $0.role)
        }
        let layout = HighlightedCodeLayout(code: unrelated, spans: unrelatedSpans)
        #expect(HighlightedCodeBuilder.reusableUnits(layout, from: built) == 0)
        #expect(
            HighlightedCodeBuilder.build(layout, reusing: built, style: Self.style).text
                == Self.reference(unrelated, unrelatedSpans)
        )
    }

    @Test func randomEditChainsMatchFullRepaint() {
        var generator = SeededGenerator(state: 0x5EED)
        let atoms = [
            "let ", "x", " = ", "42", "\n", "\r\n", "\r", "e\u{301}", "\u{1F600}",
            "\u{1F468}\u{200D}\u{1F469}\u{200D}\u{1F467}", "\u{1F1FA}\u{1F1F8}", "\u{2192}", "\t", "func ", "{", "}",
            "\"s\"", "// c", "\u{D55C}", "\u{200D}", "a\u{308}\u{301}",
        ]
        func text(_ count: Int) -> String {
            (0..<count).map { _ in atoms.randomElement(using: &generator)! }.joined()
        }
        func spans(_ length: Int) -> [NativeCodeSpan] {
            (0..<Int.random(in: 0...30, using: &generator)).map { _ in
                let start = Int.random(in: -2...(length + 2), using: &generator)
                return NativeCodeSpan(
                    start: start,
                    end: start + Int.random(in: -1...12, using: &generator),
                    role: NativeCodeTokenRole.allCases.randomElement(using: &generator)!
                )
            }
        }

        for chain in 0..<150 {
            var code = text(Int.random(in: 0...40, using: &generator))
            var previous: HighlightedCodeBuilder.Built?
            for step in 0..<10 {
                switch Int.random(in: 0..<6, using: &generator) {
                case 0, 1, 2:
                    code += text(Int.random(in: 1...20, using: &generator))
                case 3:
                    code = String(code.prefix(Int.random(in: 0...code.count, using: &generator)))
                case 4:
                    code = text(5) + code
                default:
                    break
                }
                let stepSpans = spans(code.utf16.count)
                let built = Self.build(code, stepSpans, reusing: previous)
                guard built.text == Self.reference(code, stepSpans) else {
                    Issue.record("chain \(chain) step \(step) differs from a full repaint")
                    return
                }
                previous = built
            }
        }
    }

    @Test func cacheKeepsEveryBlockOfAMessage() {
        let cache = HighlightedCodeCache<Key>()
        let blocks = (0..<6).map { Self.sample(lines: 20, marker: " // block \($0)") }
        for block in blocks {
            let layout = HighlightedCodeLayout(code: block.code, spans: block.spans)
            // Blocks that differ from their first line share no history.
            #expect(cache.predecessor(of: layout, scope: 1) == nil)
            cache.store(Self.build(block.code, block.spans), for: Key(code: block.code, spans: block.spans), scope: 1)
        }

        #expect(cache.count == blocks.count)
        for block in blocks {
            #expect(cache.text(for: Key(code: block.code, spans: block.spans)) == Self.reference(block.code, block.spans))
        }
    }

    @Test func cacheReplacesAStreamingBlockWithItsNextVersion() {
        let cache = HighlightedCodeCache<Key>()
        for lines in stride(from: 10, through: 60, by: 5) {
            let (code, spans) = Self.sample(lines: lines)
            let key = Key(code: code, spans: spans)
            #expect(cache.text(for: key) == nil)
            let layout = HighlightedCodeLayout(code: code, spans: spans)
            let previous = cache.predecessor(of: layout, scope: 1)
            #expect((previous != nil) == (lines > 10))
            let built = HighlightedCodeBuilder.build(layout, reusing: previous?.built, style: Self.style)
            cache.store(built, for: key, scope: 1, replacing: previous?.key)
            #expect(cache.text(for: key) == Self.reference(code, spans))
        }

        #expect(cache.count == 1)
    }

    @Test func cacheDoesNotReuseAcrossPalettesOrShortLines() {
        let cache = HighlightedCodeCache<Key>()
        let (code, spans) = Self.sample(lines: 20)
        cache.store(Self.build(code, spans), for: Key(code: code, spans: spans), scope: 1)
        let (grown, grownSpans) = Self.sample(lines: 25)
        let grownLayout = HighlightedCodeLayout(code: grown, spans: grownSpans)

        #expect(cache.predecessor(of: grownLayout, scope: 1) != nil)
        // Another palette revision has other colors: its builds are not a starting point.
        #expect(cache.predecessor(of: grownLayout, scope: 2) == nil)
        // Diff and file lines are single short lines; each is its own entry.
        let line = "    let value = 1"
        cache.store(Self.build(line, []), for: Key(code: line, spans: []), scope: 1)
        #expect(cache.predecessor(of: HighlightedCodeLayout(code: line + "0", spans: []), scope: 1) == nil)
    }

    @Test func cacheIsBoundedByEntriesAndSize() {
        let byCount = HighlightedCodeCache<Key>(maxEntries: 3, maxUnits: 1_000_000)
        let lines = (0..<5).map { "let line\($0) = \($0)" }
        for line in lines {
            byCount.store(Self.build(line, []), for: Key(code: line, spans: []), scope: 1)
        }
        #expect(byCount.count == 3)
        #expect(byCount.text(for: Key(code: lines[0], spans: [])) == nil)
        #expect(byCount.text(for: Key(code: lines[4], spans: [])) != nil)

        // Reading an entry keeps it over one stored later.
        #expect(byCount.text(for: Key(code: lines[2], spans: [])) != nil)
        byCount.store(Self.build("newer", []), for: Key(code: "newer", spans: []), scope: 1)
        byCount.store(Self.build("newest", []), for: Key(code: "newest", spans: []), scope: 1)
        #expect(byCount.text(for: Key(code: lines[2], spans: [])) != nil)
        #expect(byCount.text(for: Key(code: lines[3], spans: [])) == nil)

        let bySize = HighlightedCodeCache<Key>(maxEntries: 100, maxUnits: 50)
        for line in lines {
            bySize.store(Self.build(line, []), for: Key(code: line, spans: []), scope: 1)
        }
        #expect(bySize.count == 3)
        // An oversized block cannot evict the entire working set.
        let (big, bigSpans) = Self.sample(lines: 10)
        bySize.store(Self.build(big, bigSpans), for: Key(code: big, spans: bigSpans), scope: 1)
        #expect(bySize.count == 3)
        #expect(bySize.text(for: Key(code: big, spans: bigSpans)) == nil)
    }

    @Test func renderedCodeStaysExactWhileABlockStreams() {
        // The app entry point, through its shared cache and theme colors: every frame shows
        // the text and colors a from-scratch build of that frame shows.
        let appStyle = HighlightedCodeBuilder.Style(
            font: OpenCodeTypography.code,
            plain: OpenCodeColors.codeText,
            color: { OpenCodeColors.code($0) }
        )
        for lines in stride(from: 4, through: 80, by: 4) {
            let (code, spans) = Self.sample(lines: lines, marker: " // rendered-stream")
            let rendered = NativeMarkdownAttributedString.code(code, spans: spans)
            let scratch = HighlightedCodeBuilder.build(
                HighlightedCodeLayout(code: code, spans: spans),
                style: appStyle
            ).text

            #expect(String(rendered.characters) == code)
            #expect(Self.coloredText(rendered) == Self.coloredText(scratch), "lines \(lines)")
            // Asking again for the same frame returns the stored build.
            #expect(Self.coloredText(NativeMarkdownAttributedString.code(code, spans: spans)) == Self.coloredText(rendered))
        }
    }

    /// Text split wherever the resolved color changes, so two builds compare by what is drawn.
    private static func coloredText(_ text: AttributedString) -> [String] {
        let traits = UITraitCollection(userInterfaceStyle: .dark)
        var pieces: [(color: String, text: String)] = []
        for run in text.runs {
            var red: CGFloat = 0
            var green: CGFloat = 0
            var blue: CGFloat = 0
            var alpha: CGFloat = 0
            if let color = run.foregroundColor {
                UIColor(color).resolvedColor(with: traits).getRed(&red, green: &green, blue: &blue, alpha: &alpha)
            }
            let color = run.foregroundColor == nil
                ? "none"
                : String(format: "%.3f/%.3f/%.3f/%.3f", red, green, blue, alpha)
            let piece = String(text[run.range].characters)
            if let last = pieces.last, last.color == color {
                pieces[pieces.count - 1].text = last.text + piece
            } else {
                pieces.append((color, piece))
            }
        }
        return pieces.map { "\($0.color) \($0.text)" }
    }
}

private struct SeededGenerator: RandomNumberGenerator {
    var state: UInt64

    mutating func next() -> UInt64 {
        state = state &* 6_364_136_223_846_793_005 &+ 1_442_695_040_888_963_407
        var mixed = state
        mixed ^= mixed >> 33
        mixed = mixed &* 0xFF51_AFD7_ED55_8CCD
        mixed ^= mixed >> 33
        return mixed
    }
}
