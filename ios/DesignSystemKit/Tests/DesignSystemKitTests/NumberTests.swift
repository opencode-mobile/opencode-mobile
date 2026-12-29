import SwiftUI
import Testing
@testable import DesignSystemKit

/// README, "A number never breaks in the middle".
@MainActor
struct NumberTests {
    private struct Samples: Decodable {
        struct Case: Decodable {
            struct Number: Decodable, Equatable { let whole, digits: String }

            let text: String
            let numbers: [Number]
        }

        let pattern: String
        let cases: [Case]
    }

    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)
    private let style = DSTheme(style: DSLibrary.shared.defaultStyle).type.body

    private func samples() throws -> Samples { try JSONDecoder().decode(Samples.self, from: DSLibrary.sample("numbers")) }

    // MARK: What a number is

    @Test func thePatternIsTheOneOfTheSpec() throws {
        // As the engine reads both: this side writes some characters as they are.
        let written = try samples().pattern
        #expect(plain(written) == plain(DSNumbers.pattern))
    }

    private func plain(_ pattern: String) -> String {
        var text = pattern
        for (name, sign) in [("\\u0020", " "), ("\\u00A0", "\u{A0}"), ("\\u2009", "\u{2009}"), ("\\u202F", "\u{202F}")] { text = text.replacingOccurrences(of: name, with: sign) }
        return text
    }

    @Test func everyCaseOfTheSpecIsRead() throws {
        let cases = try samples().cases
        #expect(cases.count == 30)
        for sample in cases {
            let text = sample.text as NSString
            let found = DSNumbers.found(in: sample.text).map { Samples.Case.Number(whole: text.substring(with: $0.whole), digits: text.substring(with: $0.digits)) }
            #expect(found == sample.numbers, "\(sample.text)")
        }
    }

    // MARK: The three steps

    /// Text does not grow with the text size on a Mac. This does the same.
    private func drawn(_ text: String, _ width: CGFloat?, grown: CGFloat = 2) throws -> CGSize {
        let image = try picture(DSText(text).environment(\.dsTextFit, grown), width: width, theme: theme)
        return CGSize(width: image.width, height: image.height)
    }

    @Test func aNumberStaysWithItsUnitAndItsTextGetsSmaller() throws {
        let number = "312.50 EUR", own = style.width(of: number), full = try drawn(number, nil)
        #expect(try drawn(number, full.width) == full, "it fits")
        let less = try drawn(number, (full.width + own) / 2)
        #expect(less.height < full.height && less.height > full.height / 2, "one line, as large as it fits: \(less)")
        let least = try drawn(number, own.rounded(.up))
        #expect(abs(least.height - full.height / 2) <= 1, "one line, as at 100% text: \(least)")
    }

    @Test func aNumberWithoutRoomForItsUnitIsKeptAlone() throws {
        let number = "312.50 EUR", own = style.width(of: number), digits = style.width(of: "312.50"), line = try drawn(number, nil).height
        let two = try drawn(number, own.rounded(.down) - 4)
        #expect(two.height > line && two.height <= 2 * line, "the unit on a second line: \(two)")
        let least = try drawn(number, digits.rounded(.up))
        #expect(abs(least.height - line) <= 1, "two lines, as at 100% text: \(least)")
    }

    @Test func aNumberWithoutRoomForItselfBreaksAndItsTextStaysAsLarge() throws {
        let number = "1,234,567,890.55", line = try drawn(number, nil).height
        let broken = try drawn(number, style.width(of: number).rounded(.down) - 4)
        #expect(broken.height >= 2 * line, "\(broken)")
        #expect(abs(broken.height / line - (broken.height / line).rounded()) < 0.05, "lines of the usual height: \(broken)")
    }

    /// Each number by itself: the wide one breaks, and the small one still fits its line.
    @Test func allWordsThatWrapTogetherGetSmallerAndNoOthers() throws {
        let width = (style.width(of: "312.50 EUR") * 1.4).rounded(), line = try drawn("Paid", nil).height
        let together = try drawn("Paid 312.50 EUR", width)
        #expect(together.height < 2 * line && together.height > line, "both lines are smaller: \(together)")
        #expect(try drawn("Paid", width).height == line)
        let beside = try picture(VStack(spacing: 0) { DSText("Paid"); DSText("312.50 EUR") }.environment(\.dsTextFit, 2), width: width, theme: theme)
        #expect(CGFloat(beside.height) > together.height, "a text of its own keeps its size")
    }

    @Test func theWidestOfManyNumbersStillFits() throws {
        let many = "1 min, 22 min, 333 min, 4444 min, 55,555 min, 666,666 min and 7,777,777.77 min", widest = "7,777,777.77 min"
        let width = (style.width(of: widest) * 1.5).rounded(), usual = try drawn("Paid", nil).height
        #expect(try drawn(many, width).height.truncatingRemainder(dividingBy: usual) > 1, "its lines are smaller")
        #expect("90 km/h".dsKeepingNumbers() == "90\u{A0}km/\u{2060}h")
    }

    @Test func aWordWithDigitsBreaksAsBefore() throws {
        let word = "RR1234567890-12", line = try drawn(word, nil)
        #expect(try drawn(word, line.width * 0.8).height == 2 * line.height)
    }

    @Test func atUsualTextNothingGetsSmaller() throws {
        let number = "312.50 EUR", line = try drawn(number, nil, grown: 1).height
        #expect(try drawn(number, style.width(of: number).rounded(.down) - 4, grown: 1).height == 2 * line)
    }

    /// A bold number is wider than a plain one, and a block of Rendered Markdown knows it.
    @Test func aNumberInMarkdownIsMeasuredInItsOwnFont() throws {
        func height(_ inlines: [DSMarkdownInline], _ width: CGFloat?) throws -> CGFloat {
            let view = DSRenderedMarkdown(
                DSMarkdownDocument([.paragraph(inlines)]), imageLabel: "", words: DSMarkdownWords(list: { "\($0)" }, quote: "", table: "", copy: "", copied: "")
            ) { _ in }
            return try CGFloat(picture(view, width: width, theme: theme).height)
        }
        let bold = style.weighing(theme.type.bodyStrong.weight), line = try height([.text("Paid")], nil), own = bold.width(of: "88,888,888.88 EUR")
        #expect(own > style.width(of: "88,888,888.88 EUR"))
        #expect(try height([.strong([.text("88,888,888.88 EUR")])], own.rounded(.up) + 1) == line)
        #expect(try height([.strong([.text("88,888,888.88 EUR")])], own.rounded(.down) - 4) == 2 * line)
    }

    /// It goes under the title before it gets smaller. A `Text` of the screen's own breaks in the same room.
    @Test func aValueAtTheEndOfARowKeepsItsNumber() throws {
        func height(_ value: some View) throws -> Int {
            try picture(DSListItem("Fare", trailing: .value, trailingContent: { value }).environment(\.dsTextFit, 2).dynamicTypeSize(.accessibility1), width: 260, theme: theme).height
        }
        #expect(try height(Text(verbatim: "88,888,888.88")) > height(DSRowValue("8")))
        let line = try picture(DSWords("8", theme.component("listItem").text("subtitleText")).environment(\.dsTextFit, 2), theme: theme).height, row = try height(DSRowValue("8"))
        #expect(try height(DSRowValue("88,888,888.88")) >= row + line, "a line of its own, at the full size")
    }

    /// The value goes under the title before a word of it breaks. Only one wider than the whole row does.
    @Test func aWordOfAValueBreaksOnlyWhenTheRowCannotHoldIt() throws {
        func height(_ value: String, _ width: CGFloat) throws -> Int {
            try picture(DSListItem("Units", trailing: .value, trailingContent: { DSRowValue(value) }).environment(\.dsTextFit, 2).dynamicTypeSize(.accessibility1), width: width, theme: theme).height
        }
        let words = DSWords("Kilometres", theme.component("listItem").text("subtitleText")).environment(\.dsTextFit, 2)
        let line = try picture(words, theme: theme), word = CGFloat(line.width), one = try height("Mi", 400)
        #expect(try height("Kilometres", 400) == one)
        let below = try height("Kilometres", word + 60)
        #expect(below >= one + line.height && below < one + 2 * line.height)
        #expect(try height("Kilometres", word) >= one + 2 * line.height)
    }

    @Test func theLongestWordOfATextIsANumberWithItsUnit() {
        #expect("Paid 312.50 EUR now".dsWholeParts == ["Paid", "312.50\u{A0}EUR", "now"])
        #expect("Open 10:30–11:45".dsWholeParts.count == 2)
    }
}
