import SwiftUI
import Testing
@testable import DesignSystemKit

/// Banner, Segmented Control and Progress Ring where their words need more room than they have.
@MainActor
struct LargeTextTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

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
            ), width: width, theme: theme).height
        }
        #expect(try height(in: 400) == Int(theme.component("segmentedControl").size("height")))
        #expect(try height(in: 200) >= 3 * Int(theme.size.touch))
    }

    @Test func aRingGrowsOnlyForItsLabel() throws {
        func side(_ label: String) throws -> Int { try picture(DSProgressRing(value: 0.4, label: label, size: .large), theme: theme).width }
        #expect(try side("40%") == Int(theme.size.controlLg * 2))
        #expect(try side("Forty percent done") > Int(theme.size.controlLg * 2))
    }
}
