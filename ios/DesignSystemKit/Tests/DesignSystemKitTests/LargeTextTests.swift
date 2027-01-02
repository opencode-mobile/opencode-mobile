import SwiftUI
import Testing
@testable import DesignSystemKit

/// Banner, Snackbar, List Item, Segmented Control and Progress Ring where their words need more room than they have.
@MainActor
struct LargeTextTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    // MARK: Nothing is cut

    /// Icons do not grow on a Mac, so this asks for the size alone.
    @Test func aRoundButtonGrowsBeforeItsGlyphLeavesIt() {
        #expect(DSFloatingActionButton.side(56, glyph: 24, scale: 1, pad: 8) == 56)
        #expect(DSFloatingActionButton.side(30, glyph: 24, scale: 1, pad: 8) == 30, "at usual text the style decides")
        #expect(DSFloatingActionButton.side(56, glyph: 24, scale: 1.5, pad: 8) == 56)
        #expect(DSFloatingActionButton.side(56, glyph: 24, scale: 2, pad: 8) == 64)
    }

    /// A picture gives way to the words over it, whatever height both are offered.
    @Test func aPictureInACardTakesNoLineOfItsTitle() throws {
        func card(_ title: String) -> some View { DSCard(title, content: { Color.red.aspectRatio(1, contentMode: .fit) }).environment(\.dsTextFit, 2) }
        func top(_ title: String) throws -> CGFloat { try red(picture(VStack(spacing: 0) { card(title); Spacer(minLength: 0) }.frame(height: 210), width: 150)).minY }
        #expect(try top("Slow reads") > top("Slow") + 20)
    }

    private final class Offered: @unchecked Sendable { var height: CGFloat? = -1 }

    private struct Noting: Layout {
        let offered: Offered
        func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize { CGSize(width: proposal.width ?? 50, height: 40) }
        func placeSubviews(in _: CGRect, proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) { offered.height = proposal.height }
    }

    /// Held to the height it asked for, a label loses its last line when that was rounded.
    @Test func aLabelIsNotHeldToARoundedHeight() throws {
        let offered = Offered()
        _ = try picture(DSWholeWords { Noting(offered: offered) { Color.clear }; Text("more") }, width: 100)
        #expect(offered.height == nil)
    }

    @Test func aBannersButtonGoesBelowWordsWithoutRoomBesideIt() throws {
        func button(in width: CGFloat, words: CGFloat) throws -> CGRect {
            try red(picture(DSBannerWords(gap: 12, lineGap: 8) {
                Color.blue.frame(height: 20)
                Color.clear.frame(width: words, height: 0)
                Color.red.frame(width: 100, height: 30)
            }, width: width))
        }
        #expect(try button(in: 300, words: 60) == CGRect(x: 200, y: 0, width: 100, height: 30))
        // The longest word, or the least width of words beside a button.
        #expect(try button(in: 300, words: 200) == CGRect(x: 0, y: 28, width: 100, height: 30))
        #expect(try button(in: 207, words: 60).minY == 28)
        #expect(try button(in: 208, words: 60).minY == 0)
    }

    @Test func aSnackbarsButtonStaysBesideAShortMessage() throws {
        func button(in width: CGFloat, message: CGFloat, word: CGFloat) throws -> CGRect {
            try red(picture(DSBannerWords(gap: 12, lineGap: 8, least: 88, hugs: true) {
                Color.blue.frame(minWidth: word, idealWidth: message, maxWidth: message, minHeight: 20, maxHeight: 20)
                Color.clear.frame(width: word, height: 0)
                Color.red.frame(width: 100, height: 30)
            }, width: width))
        }
        #expect(try button(in: 200, message: 300, word: 60).minY == 0)
        #expect(try button(in: 199, message: 300, word: 60).minY == 28)
        // A message shorter than that needs no more than it has.
        #expect(try button(in: 172, message: 60, word: 60).minY == 0)
        #expect(try button(in: 240, message: 300, word: 130).minY == 28)
    }

    @Test func aRowMakesRoomSoThatNoWordOfItsTitleBreaks() throws {
        func row(_ width: CGFloat, word: CGFloat = 100, _ red: DSRowPart.Part) throws -> CGRect {
            func colour(_ part: DSRowPart.Part) -> Color { part == red ? .red : .blue }
            return try DesignSystemKitTests.red(picture(DSRowParts(space: theme.space, isTop: false) {
                colour(.leading).frame(width: 40, height: 40).layoutValue(key: DSRowPart.self, value: .leading)
                colour(.text).frame(height: 20).layoutValue(key: DSRowPart.self, value: .text)
                Color.clear.frame(width: word, height: 0).layoutValue(key: DSRowPart.self, value: .word)
                colour(.trailing).frame(width: 30, height: 10).layoutValue(key: DSRowPart.self, value: .trailing)
            }, width: width))
        }
        let gap = theme.space.md, all = 40 + gap + 100 + gap + 30
        #expect(try row(all, .text) == CGRect(x: 40 + gap, y: 10, width: 100, height: 20))
        // First the leading content goes above the text, then what follows goes below it.
        #expect(try row(all - 1, .leading) == CGRect(x: 0, y: 0, width: 40, height: 40))
        #expect(try row(all - 1, .text).origin == CGPoint(x: 0, y: 40 + theme.space.sm))
        #expect(try row(120, .trailing) == CGRect(x: 90, y: 40 + theme.space.sm + 20 + theme.space.sm, width: 30, height: 10))
        // Without a word to keep whole, as in a title of one line, all stays beside each other.
        #expect(try row(120, word: 0, .leading) == CGRect(x: 0, y: 0, width: 40, height: 40))
        #expect(try row(120, word: 0, .text).minX == 40 + gap)
    }

    @Test func aControlGoesBelowATitleAtTheEndAndALinkAtTheStart() throws {
        func control(_ width: CGFloat, isLink: Bool) throws -> CGRect {
            try red(picture(DSRowParts(space: theme.space, least: 0) {
                Color.blue.frame(height: 20).layoutValue(key: DSRowPart.self, value: .text)
                Color.clear.frame(width: 100, height: 0).layoutValue(key: DSRowPart.self, value: .word)
                Color.red.frame(width: 50, height: 30).layoutValue(key: DSHasLabel.self, value: isLink).layoutValue(key: DSRowPart.self, value: .control)
            }, width: width))
        }
        let all = 100 + theme.space.md + 50
        for isLink in [true, false] {
            #expect(try control(all, isLink: isLink) == CGRect(x: 100 + theme.space.md, y: 0, width: 50, height: 30))
            #expect(try control(all - 1, isLink: isLink) == CGRect(x: isLink ? 0 : all - 51, y: 20 + theme.space.sm, width: 50, height: 30))
        }
    }

    @Test(arguments: [DSRowPart.Part.trailing, .control]) func aRowIsMirroredFromRightToLeft(after part: DSRowPart.Part) throws {
        func text(_ direction: LayoutDirection) throws -> CGRect {
            try red(picture(DSRowParts(space: theme.space) {
                Color.blue.frame(width: 40, height: 20).layoutValue(key: DSRowPart.self, value: .leading)
                Color.red.frame(maxWidth: .infinity).frame(height: 20).layoutValue(key: DSRowPart.self, value: .text)
                Color.green.frame(width: 30, height: 20).layoutValue(key: DSRowPart.self, value: part)
            }.environment(\.layoutDirection, direction), width: 300))
        }
        let before = 40 + theme.space.md, after = 30 + theme.space.md
        #expect(try text(.leftToRight) == CGRect(x: before, y: 0, width: 300 - before - after, height: 20))
        #expect(try text(.rightToLeft) == CGRect(x: after, y: 0, width: 300 - before - after, height: 20))
    }

    @Test func aRowShowsAllItsWordsOver130PercentText() throws {
        #expect(!DynamicTypeSize.xxLarge.dsShowsAllWords)
        #expect(DynamicTypeSize.xxxLarge.dsShowsAllWords)
        func height(_ size: DynamicTypeSize) throws -> Int {
            try picture(DSListItem("Quieter alerts on group walks in the evening", subtitle: "robin@example.com", lines: .two).environment(\.dynamicTypeSize, size), width: 160, theme: theme).height
        }
        #expect(try height(.xxxLarge) > height(.xxLarge))
    }

    @Test func anAddressMayBreakAfterItsMarksBeforeALetter() {
        #expect("robin@example.com".dsBreakingAddresses.dsUnbrokenParts.map { $0.filter { $0 != "\u{200B}" } } == ["robin@", "example.", "com"])
        #expect("2.9 km, 35 min.".dsBreakingAddresses == "2.9 km, 35 min.")
        #expect("docs/read_me".dsBreakingAddresses == "docs/\u{200B}read_\u{200B}me")
    }

    @Test func aLongLabelTakesItsWidthFromTheOtherSegments() {
        #expect(DSSegmentColumns.widths(least: [40, 40, 40], in: 300) == [100, 100, 100])
        #expect(DSSegmentColumns.widths(least: [140, 40, 40], in: 300) == [140, 80, 80])
        #expect(DSSegmentColumns.widths(least: [140, 90, 40], in: 300) == [140, 90, 70])
        #expect(DSSegmentColumns.widths(least: [140, 100, 80], in: 300) == nil)
    }

    @Test func segmentsWithoutRoomForTheirWordsAreAColumn() throws {
        func height(in width: CGFloat) throws -> Int {
            try picture(DSSegmentedControl(
                [DSInputOption("Everything"), DSInputOption("Notifications"), DSInputOption("Conversations")],
                selection: .constant("Everything"), width: .fill, accessibilityLabel: "Show"
            ), width: width, theme: theme.overriding("segmentedControl", ["overflow": "stack"])).height
        }
        let style = theme.component("segmentedControl")
        #expect(try height(in: 400) == Int(style.between("height") ?? style.size("height")))
        #expect(try height(in: 200) >= 3 * Int(theme.size.touch))
    }

    @Test func aRingGrowsOnlyForItsLabel() throws {
        func side(_ label: String) throws -> Int { try picture(DSProgressRing(value: 0.4, label: label, size: .large), theme: theme).width }
        #expect(try side("40%") == Int(theme.size.controlLg * 2))
        #expect(try side("Forty percent done") > Int(theme.size.controlLg * 2))
    }

    /// README, Grid: a column less where a word is wider than its column. The label under a round button is such a word.
    @Test func aGridOfLabelledButtonsHasAColumnLessForALongWord() throws {
        func height(_ last: String, _ width: CGFloat) throws -> Int {
            let grid = DSGrid(columns: .three) {
                ForEach(["Go", "Up", last], id: \.self) { DSIconButton(.grid, accessibilityLabel: $0, label: .below) {} }
            }
            return try picture(grid.environment(\.dsTextFit, 2), width: width, theme: DSTheme(style: DSLibrary.shared.defaultStyle)).height
        }
        let row = try height("On", 260)
        #expect(try height("Extraordinary", 700) == row)
        #expect(try height("Extraordinary", 260) >= 2 * row)
    }
}
