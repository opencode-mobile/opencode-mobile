import CoreGraphics
import Foundation
import Testing
@testable import OpenCode_Mobile

struct SessionListRecentsLinkTests {
    @Test func hiddenWhileTheRowFitsAboveTheDock() {
        #expect(!SessionListRecentsLink.showsHeaderLink(endRowMaxY: 500, viewportHeight: 800, dockHeight: 200))
        #expect(!SessionListRecentsLink.showsHeaderLink(endRowMaxY: 600, viewportHeight: 800, dockHeight: 200))
    }

    @Test func shownWhenTheRowWouldSitBehindTheDock() {
        #expect(SessionListRecentsLink.showsHeaderLink(endRowMaxY: 601, viewportHeight: 800, dockHeight: 200))
    }

    @Test func shownWhenTheRowIsNotLaidOut() {
        #expect(SessionListRecentsLink.showsHeaderLink(endRowMaxY: nil, viewportHeight: 800, dockHeight: 200))
    }

    @Test func hiddenUntilTheListHasAHeight() {
        #expect(!SessionListRecentsLink.showsHeaderLink(endRowMaxY: nil, viewportHeight: 0, dockHeight: 200))
    }

    @Test func theOldRowLeavingAfterACrossfadeKeepsTheNewRowsMeasure() {
        let old = UUID()
        let new = UUID()
        var measure = SessionListRecentsEndRowMeasure()
        measure.report(240, from: old)
        measure.report(240, from: new)
        measure.clear(from: old)
        #expect(measure.maxY == 240)
    }

    @Test func theMeasuringRowLeavingClearsTheMeasure() {
        let row = UUID()
        var measure = SessionListRecentsEndRowMeasure()
        measure.report(240, from: row)
        measure.clear(from: row)
        #expect(measure.maxY == nil)
    }

    @Test func recentWindowShortLabel() {
        let en = Locale(identifier: "en_US")
        #expect(RecentWindowLabel.short(4, locale: en) == "4h")
        #expect(RecentWindowLabel.short(24, locale: en) == "24h")
        #expect(RecentWindowLabel.short(72, locale: en) == "3d")
    }
}
