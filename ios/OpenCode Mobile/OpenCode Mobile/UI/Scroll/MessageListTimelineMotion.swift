import QuartzCore

/// Session Chat timeline motion while the list follows the end: growth glides instead of
/// jumping a line at a time, and rows that arrive at the newest edge fade and rise into place.
/// Reduce Motion turns both off. The Android twin is `MessageListTimelineMotion.kt`.
enum MessageListTimelineMotion {
    /// Time constant of the follow glide. Each frame closes `1 - e^(-dt/τ)` of the remaining
    /// distance, so a new batch mid-glide just moves the target and the motion stays continuous.
    static let followGlideTimeConstant: CFTimeInterval = 0.075
    /// Farther than this (in viewport heights) still snaps: a long jump is not worth animating.
    static let followGlideMaxViewports: CGFloat = 1.5

    static let arrivalDuration: TimeInterval = 0.26
    /// How far an arriving row rises while it fades in. Android uses the same 12 dp.
    static let arrivalRise: CGFloat = 12
    /// Only the newest rows can arrive: the last message and the turn indicator below it.
    static let arrivalNewestEdge = 2

    /// Offset after one glide frame of `dt` seconds toward `target`, or `target` itself once
    /// the remaining gap is under half a point.
    static func followGlideStep(
        from current: CGFloat,
        to target: CGFloat,
        dt: CFTimeInterval,
        timeConstant: CFTimeInterval = followGlideTimeConstant
    ) -> CGFloat {
        let fraction = 1 - exp(-max(dt, 0) / timeConstant)
        let next = current + (target - current) * fraction
        return abs(target - next) < 0.5 ? target : next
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
