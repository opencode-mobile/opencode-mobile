import QuartzCore
import SwiftUI
import UIKit

/// Session Chat timeline motion while the list follows the end: growth glides instead of
/// jumping a line at a time, and rows that arrive at the newest edge fade and rise into place.
/// Reduce Motion turns both off. The Android twin is `MessageListTimelineMotion.kt`.
enum MessageListTimelineMotion {
    /// Natural frequency (1/s) of the follow glide: a critically damped spring toward the end.
    /// Matches Android's growth spring (`Spring.StiffnessMediumLow`, 400 = 20²). A spring keeps
    /// its velocity when a new batch moves the target, and it starts from rest, so a tall
    /// insert (a tool row, a burst after a stall) ramps up instead of jumping in the first frame.
    static let followGlideAngularFrequency: CGFloat = 20
    /// Longest frame the glide simulates: one 60 Hz frame. After a main-thread stall (a tall
    /// row laying out, a burst of batches) the glide moves on from the last drawn frame instead
    /// of catching up the whole stall in one jump.
    static let followGlideMaxFrameInterval: CFTimeInterval = 1.0 / 60
    /// Farther than this (in viewport heights) still snaps: a long jump is not worth animating.
    static let followGlideMaxViewports: CGFloat = 1.5

    static let arrivalDuration: TimeInterval = 0.26
    /// How long the rows above a growing row take to make room for it.
    static let rowEaseDuration: TimeInterval = 0.28
    /// How far an arriving row rises while it fades in. Android uses the same 12 dp.
    static let arrivalRise: CGFloat = 12
    /// Only the newest rows can arrive: the last message and the turn indicator below it.
    static let arrivalNewestEdge = 2

    /// One glide frame: offset and velocity (points per second).
    struct GlideStep: Equatable {
        var offset: CGFloat
        var velocity: CGFloat
    }

    /// Offset and velocity after one glide frame of `dt` seconds toward `target` on a critically
    /// damped spring (exact solution, so the step does not depend on the frame rate). `dt` is
    /// capped at `followGlideMaxFrameInterval`. The glide never passes the target and lands on it
    /// once within half a point.
    static func followGlideStep(
        from current: CGFloat,
        to target: CGFloat,
        velocity: CGFloat,
        dt: CFTimeInterval,
        angularFrequency omega: CGFloat = followGlideAngularFrequency,
        maxFrameInterval: CFTimeInterval = followGlideMaxFrameInterval
    ) -> GlideStep {
        let t = CGFloat(min(max(dt, 0), maxFrameInterval))
        let gap = current - target
        let decay = exp(-omega * t)
        let drive = velocity + omega * gap
        let nextGap = (gap + drive * t) * decay
        let nextVelocity = (velocity - omega * drive * t) * decay
        // Crossing the target would scroll past the end: stop on it instead.
        let crossed = gap != 0 && (nextGap * gap) < 0
        if crossed || abs(nextGap) < 0.5 {
            return GlideStep(offset: target, velocity: 0)
        }
        return GlideStep(offset: target + nextGap, velocity: nextVelocity)
    }

    /// Offset an end-following list takes when an overlay inset (pill row, composer, keyboard)
    /// moves the end to `end`. The inset glide animates that move, so the offset takes it in
    /// one step; a follow glide in flight stays `followGlideGap` short of the new end and keeps
    /// closing that gap on its own.
    static func insetRepinOffset(end: CGFloat, followGlideGap: CGFloat) -> CGFloat {
        end - max(0, followGlideGap)
    }

    /// IDs that arrive between two snapshots of the timeline (oldest first): new IDs among the
    /// newest `newestEdge` of `next`. Nothing arrives on the first load, on an older-page
    /// prepend (the newest rows are unchanged), or when an ID replaced another one (a server
    /// echo taking over an optimistic row is the same message, not a new one). Shared rule
    /// with Android `messageListArrivalKeys`.
    static func arrivalIDs(
        previous: [String],
        next: [String],
        newestEdge: Int = arrivalNewestEdge
    ) -> Set<String> {
        guard !previous.isEmpty else { return [] }
        let nextSet = Set(next)
        guard previous.allSatisfy(nextSet.contains) else { return [] }
        let previousSet = Set(previous)
        return Set(next.suffix(newestEdge).filter { !previousSet.contains($0) })
    }
}

/// Curve shared by SwiftUI chrome (composer, keyboard padding) and the UIKit rows that follow it.
/// The rows run it as layer animations, which a row that joins part way in can copy; UIKit
/// leaves none behind when it runs a SwiftUI `Animation`.
nonisolated enum MessageListTimelineInsetCurve: Equatable, Sendable {
    case easeInOut(duration: TimeInterval)
    case spring(mass: CGFloat, stiffness: CGFloat, damping: CGFloat)

    var animation: Animation {
        switch self {
        case .easeInOut(let duration):
            .easeInOut(duration: duration)
        case .spring(let mass, let stiffness, let damping):
            .interpolatingSpring(mass: mass, stiffness: stiffness, damping: damping, initialVelocity: 0)
        }
    }

    @MainActor
    func makeAnimator() -> UIViewPropertyAnimator {
        switch self {
        case .easeInOut(let duration):
            UIViewPropertyAnimator(duration: duration, curve: .easeInOut)
        case .spring(let mass, let stiffness, let damping):
            // The spring sets its own length; the duration is ignored.
            UIViewPropertyAnimator(
                duration: 0,
                timingParameters: UISpringTimingParameters(
                    mass: mass, stiffness: stiffness, damping: damping, initialVelocity: .zero
                )
            )
        }
    }
}

/// Display link target that holds its owner weakly. `CADisplayLink` retains its target, so a
/// direct target would keep the timeline alive until the link is invalidated. Once the owner
/// is gone the next tick invalidates the link.
@MainActor
final class MessageListTimelineDisplayLinkProxy: NSObject {
    private weak var owner: AnyObject?
    private let tick: @MainActor (AnyObject, CADisplayLink) -> Void

    init<Owner: AnyObject>(owner: Owner, tick: @escaping @MainActor (Owner, CADisplayLink) -> Void) {
        self.owner = owner
        self.tick = { owner, link in
            guard let owner = owner as? Owner else { return }
            tick(owner, link)
        }
    }

    @objc func step(_ link: CADisplayLink) {
        guard let owner else {
            link.invalidate()
            return
        }
        tick(owner, link)
    }
}
