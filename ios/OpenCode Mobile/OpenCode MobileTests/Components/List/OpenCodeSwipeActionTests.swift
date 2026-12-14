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

    @Test func stageWithoutAShortActionArmsTheMainActionAtTheThreshold() {
        #expect(OpenCodeSwipeAction.stage(offset: -95, threshold: 96, fullAt: nil) == .idle)
        #expect(OpenCodeSwipeAction.stage(offset: -96, threshold: 96, fullAt: nil) == .main)
        #expect(OpenCodeSwipeAction.stage(offset: -400, threshold: 96, fullAt: nil) == .main)
    }

    @Test func stageWithAShortActionArmsItFirstThenTheMainActionPastHalfTheRow() {
        let fullAt = OpenCodeSwipeAction.fullAt(rowWidth: 400, threshold: 96, minSpan: 48)
        #expect(fullAt == 200)
        #expect(OpenCodeSwipeAction.stage(offset: -60, threshold: 96, fullAt: fullAt) == .idle)
        #expect(OpenCodeSwipeAction.stage(offset: -96, threshold: 96, fullAt: fullAt) == .short)
        #expect(OpenCodeSwipeAction.stage(offset: -199, threshold: 96, fullAt: fullAt) == .short)
        #expect(OpenCodeSwipeAction.stage(offset: -200, threshold: 96, fullAt: fullAt) == .main)
        // Pulling back under the threshold cancels.
        #expect(OpenCodeSwipeAction.stage(offset: -95, threshold: 96, fullAt: fullAt) == .idle)
    }

    @Test func fullAtKeepsRoomForTheShortActionOnANarrowRow() {
        #expect(OpenCodeSwipeAction.fullAt(rowWidth: 200, threshold: 96, minSpan: 48) == 144)
        #expect(OpenCodeSwipeAction.fullAt(rowWidth: 0, threshold: 96, minSpan: 48) == 144)
    }
}
