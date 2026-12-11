import CoreGraphics
import Testing
@testable import OpenCode_Mobile

struct OpenCodeSwipeActionTests {
    private let cap = OpenCodeSwipeAction.blockedTravel

    @Test func blockedTravelIsZeroAtRestAndForADragTowardTheEnd() {
        #expect(OpenCodeSwipeAction.blockedSwipeTravel(drag: 0) == 0)
        #expect(OpenCodeSwipeAction.blockedSwipeTravel(drag: -40) == 0)
    }

    @Test func blockedTravelFollowsTheFingerAtFirstThenResists() {
        let small = OpenCodeSwipeAction.blockedSwipeTravel(drag: 4)
        #expect(small > 3.8 && small <= 4)
        #expect(OpenCodeSwipeAction.blockedSwipeTravel(drag: cap) < cap * 0.7)
    }

    @Test func blockedReasonScaleShrinksOnlyALongWordToAFloor() {
        #expect(OpenCodeSwipeAction.blockedReasonScale(widestWord: 60, available: 68) == 1)
        #expect(abs(OpenCodeSwipeAction.blockedReasonScale(widestWord: 80, available: 68) - 0.85) < 0.001)
        #expect(OpenCodeSwipeAction.blockedReasonScale(widestWord: 200, available: 68) == 0.75)
    }

    @Test func blockedTravelNeverReachesTheCapOrTheArmThreshold() {
        var last: CGFloat = 0
        for drag in stride(from: CGFloat(1), through: 2_000, by: 7) {
            let travel = OpenCodeSwipeAction.blockedSwipeTravel(drag: drag)
            #expect(travel >= last)
            #expect(travel <= cap)
            last = travel
        }
        #expect(cap < OpenCodeSwipeAction.threshold)
        #expect(last < OpenCodeSwipeAction.threshold)
    }
}
