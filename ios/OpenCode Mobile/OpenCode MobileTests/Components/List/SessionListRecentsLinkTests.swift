import CoreGraphics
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
}
