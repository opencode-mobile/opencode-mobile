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

    private func glide(
        from current: CGFloat,
        to target: CGFloat,
        velocity: CGFloat = 0,
        dt: CFTimeInterval
    ) -> MessageListTimelineMotion.GlideStep {
        MessageListTimelineMotion.followGlideStep(from: current, to: target, velocity: velocity, dt: dt)
    }

    @Test func glideMatchesTheCriticallyDampedSpring() {
        // From rest: x(t) = target - gap * (1 + ωt) * e^(-ωt).
        let omega = MessageListTimelineMotion.followGlideAngularFrequency
        let t: CGFloat = 1.0 / 60
        let step = glide(from: 0, to: 100, dt: Double(t))
        #expect(abs(step.offset - (100 - 100 * (1 + omega * t) * exp(-omega * t))) < 0.001)
        #expect(abs(step.velocity - 100 * omega * omega * t * exp(-omega * t)) < 0.001)
    }

    @Test func glideStartsFromRest() {
        // A tall insert ramps up: the first 60 Hz frame moves under 5% of the gap, where the
        // old exponential glide moved 20% (a 200 pt tool row jumped 40 pt in one frame).
        let step = glide(from: 0, to: 200, dt: 1.0 / 60)
        #expect(step.offset > 0)
        #expect(step.offset < 200 * 0.05)
        #expect(step.velocity > 0)
    }

    @Test func glideIsFrameRateIndependent() {
        // Two 120 Hz frames land where one 60 Hz frame does.
        let first = glide(from: 0, to: 100, dt: 1.0 / 120)
        let second = glide(from: first.offset, to: 100, velocity: first.velocity, dt: 1.0 / 120)
        let once = glide(from: 0, to: 100, dt: 1.0 / 60)
        #expect(abs(second.offset - once.offset) < 0.001)
        #expect(abs(second.velocity - once.velocity) < 0.001)
    }

    @Test func glideSimulatesAtMostOneFrameAfterAStall() {
        // A 300 ms main-thread stall moves the list one 60 Hz frame on, not 300 ms on.
        let stalled = glide(from: 0, to: 200, velocity: 400, dt: 0.3)
        let oneFrame = glide(from: 0, to: 200, velocity: 400, dt: 1.0 / 60)
        #expect(stalled == oneFrame)
    }

    @Test func glideKeepsItsVelocityWhenTheTargetMoves() {
        // A new batch mid-glide moves the target; the motion carries on at the same speed.
        let moving = glide(from: 50, to: 100, velocity: 300, dt: 1.0 / 60)
        let retargeted = glide(from: 50, to: 130, velocity: 300, dt: 1.0 / 60)
        #expect(retargeted.offset > moving.offset)
        #expect(retargeted.velocity > moving.velocity)
        #expect(moving.offset - 50 > 300.0 / 60 * 0.5)
    }

    @Test func glideNeverPassesTheEnd() {
        // Fast enough to cross the end in one frame: it stops on the end instead.
        let step = glide(from: 95, to: 100, velocity: 2_000, dt: 1.0 / 60)
        #expect(step == .init(offset: 100, velocity: 0))
    }

    @Test func glideLandsOnTheLastHalfPoint() {
        #expect(glide(from: 99.8, to: 100, dt: 1.0 / 120) == .init(offset: 100, velocity: 0))
    }

    @Test func glideIgnoresNegativeTime() {
        #expect(glide(from: 10, to: 100, velocity: 50, dt: -1) == .init(offset: 10, velocity: 50))
    }

    @Test func glideSettlesOnTheEnd() {
        var step = MessageListTimelineMotion.GlideStep(offset: 0, velocity: 0)
        var frames = 0
        while step.offset != 300, frames < 120 {
            step = glide(from: step.offset, to: 300, velocity: step.velocity, dt: 1.0 / 60)
            frames += 1
        }
        #expect(step.offset == 300)
        // Under half a second for a 300 pt gap.
        #expect(frames <= 30)
    }

    // MARK: Inset re-pin

    @Test func insetRepinGoesStraightToTheNewEnd() {
        #expect(MessageListTimelineMotion.insetRepinOffset(end: 500, followGlideGap: 0) == 500)
    }

    @Test func insetRepinKeepsAFollowGlidesGap() {
        // The inset glide animates the inset; the follow glide still closes its own 40 pt.
        #expect(MessageListTimelineMotion.insetRepinOffset(end: 500, followGlideGap: 40) == 460)
    }

    @Test func insetRepinIgnoresANegativeGap() {
        #expect(MessageListTimelineMotion.insetRepinOffset(end: 500, followGlideGap: -12) == 500)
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
