import QuartzCore
import Testing

@testable import OpenCode_Mobile

struct MessageListTimelineMotionTests {
    // MARK: Arrivals

    @Test func firstLoadArrivesNothing() {
        #expect(MessageListTimelineMotion.arrivalIDs(previous: [], next: ["a", "b", "c"]).isEmpty)
    }

    @Test func appendAtNewestEdgeArrives() {
        #expect(MessageListTimelineMotion.arrivalIDs(previous: ["a", "b"], next: ["a", "b", "c"]) == ["c"])
    }

    @Test func messageAndIndicatorBothArrive() {
        let ids = MessageListTimelineMotion.arrivalIDs(previous: ["a", "b"], next: ["a", "b", "c", "indicator"])
        #expect(ids == ["c", "indicator"])
    }

    @Test func onlyNewestEdgeArrives() {
        let ids = MessageListTimelineMotion.arrivalIDs(previous: ["a"], next: ["a", "b", "c", "d", "e"])
        #expect(ids == ["d", "e"])
    }

    @Test func olderPrependArrivesNothing() {
        #expect(MessageListTimelineMotion.arrivalIDs(previous: ["c", "d"], next: ["a", "b", "c", "d"]).isEmpty)
    }

    @Test func olderPrependWithAppendArrivesOnlyTheNewRow() {
        let ids = MessageListTimelineMotion.arrivalIDs(previous: ["c", "d"], next: ["a", "b", "c", "d", "e"])
        #expect(ids == ["e"])
    }

    @Test func replacedIDArrivesNothing() {
        // A server echo under a new ID replaces the optimistic row: same message, no second fade.
        #expect(MessageListTimelineMotion.arrivalIDs(previous: ["a", "pending-1"], next: ["a", "msg-1"]).isEmpty)
    }

    // MARK: Follow glide

    @Test func glideStepClosesOneTimeConstantFraction() {
        let next = MessageListTimelineMotion.followGlideStep(from: 0, to: 100, dt: 0.075, timeConstant: 0.075)
        #expect(abs(next - 100 * (1 - exp(-1))) < 0.001)
    }

    @Test func glideStepIsFrameRateIndependent() {
        // Two 60 Hz frames land where one 30 Hz frame does.
        let half = MessageListTimelineMotion.followGlideStep(from: 0, to: 100, dt: 1.0 / 60)
        let twoFrames = MessageListTimelineMotion.followGlideStep(from: half, to: 100, dt: 1.0 / 60)
        let oneFrame = MessageListTimelineMotion.followGlideStep(from: 0, to: 100, dt: 1.0 / 30)
        #expect(abs(twoFrames - oneFrame) < 0.001)
    }

    @Test func glideStepSnapsTheLastHalfPoint() {
        #expect(MessageListTimelineMotion.followGlideStep(from: 99.8, to: 100, dt: 1.0 / 120) == 100)
    }

    @Test func glideStepIgnoresNegativeTime() {
        #expect(MessageListTimelineMotion.followGlideStep(from: 10, to: 100, dt: -1) == 10)
    }

    // MARK: Display link

    @MainActor
    @Test func displayLinkProxyDoesNotRetainItsOwner() {
        final class Owner {}
        var owner: Owner? = Owner()
        weak var weakOwner = owner
        let proxy = MessageListTimelineDisplayLinkProxy(owner: owner!) { _, _ in }
        owner = nil
        #expect(weakOwner == nil)
        _ = proxy
    }
}
