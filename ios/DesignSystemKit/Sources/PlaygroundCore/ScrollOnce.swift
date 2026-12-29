import CoreGraphics

/// Moves a page once after a new layout, however many of its parts ask for it.
///
/// A scroll for every part, from inside the layout that moved them, can keep SwiftUI at work for ever on a page with rows that
/// scroll by themselves.
@MainActor
public final class ScrollOnce {
    private var next: Task<Void, Never>?

    public init() {}

    /// `place` is read when all parts have said where they are. Without one, or when the page is there already, nothing moves.
    public func ask(place: @escaping @MainActor () -> (now: CGFloat, wanted: CGFloat)?, scroll: @escaping @MainActor (CGFloat) -> Void) {
        guard next == nil else { return }
        next = Task {
            next = nil
            guard let place = place(), abs(place.wanted - place.now) > 0.5 else { return }
            scroll(place.wanted)
        }
    }
}
