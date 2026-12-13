import Foundation
import Testing
@testable import OpenCode_Mobile

/// The favorite swipe (#1278) only opens the Remove button; releasing never removes.
struct SwipeRevealActionTests {
    @Test func release_opensPastHalfTheButtonOrOnAFling() {
        let width = OpenCodeSwipeRevealAction.revealWidth
        #expect(!OpenCodeSwipeRevealAction.opensOnRelease(travel: width / 2 - 1, projected: width / 2 - 1))
        #expect(OpenCodeSwipeRevealAction.opensOnRelease(travel: width / 2, projected: 0))
        #expect(OpenCodeSwipeRevealAction.opensOnRelease(travel: 10, projected: width * 1.5))
        #expect(!OpenCodeSwipeRevealAction.opensOnRelease(travel: 0, projected: 0))
    }
}
