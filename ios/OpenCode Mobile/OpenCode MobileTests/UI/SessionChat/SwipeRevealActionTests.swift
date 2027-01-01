import Foundation
import Testing
@testable import OpenCode_Mobile

/// The favorite swipe (#1278) only opens the Remove button; releasing never removes.
struct SwipeRevealActionTests {
    @Test func release_opensPastHalfTheButtonOrOnAFling() {
        let width: CGFloat = 104
        #expect(!OpenCodeSwipeRevealAction.opensOnRelease(travel: width / 2 - 1, projected: width / 2 - 1, revealWidth: width))
        #expect(OpenCodeSwipeRevealAction.opensOnRelease(travel: width / 2, projected: 0, revealWidth: width))
        #expect(OpenCodeSwipeRevealAction.opensOnRelease(travel: 10, projected: width * 1.5, revealWidth: width))
        #expect(!OpenCodeSwipeRevealAction.opensOnRelease(travel: 0, projected: 0, revealWidth: width))
    }

    @Test func drag_followsByAnEighthPastTheButton() {
        let width: CGFloat = 104
        #expect(OpenCodeSwipeRevealAction.offset(proposed: -40, revealWidth: width) == -40)
        #expect(OpenCodeSwipeRevealAction.offset(proposed: -width - 80, revealWidth: width) == -width - 10)
        #expect(OpenCodeSwipeRevealAction.offset(proposed: 20, revealWidth: width) == 0)
    }
}
