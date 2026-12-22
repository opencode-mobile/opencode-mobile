import UIKit

/// Home across a server switch: a still of the screen as it was when the user picked the next
/// server stays on top until that server's Home paints, then fades out over it. Title, status,
/// rows and dock change together, and nothing of the previous server re-renders with the next
/// one's state on the way out.
///
/// The still sits in the root view controller's view, so a presented sheet stays above it, and it
/// ignores touches, so taps reach the next server's Home at once.
@MainActor
final class ServerSwitchSnapshot {
    static let shared = ServerSwitchSnapshot()

    /// How long the still takes to fade out.
    static let fadeDuration: TimeInterval = 0.22
    /// A switch that never paints (it failed) still lets go of the still.
    static let releaseTimeout: Duration = .milliseconds(1500)

    private var still: UIView?
    private var timeout: Task<Void, Never>?

    /// Takes the still; a newer switch replaces an older one.
    func capture() {
        release(animated: false)
        guard let root = Self.rootView(), let still = root.snapshotView(afterScreenUpdates: false) else { return }
        still.frame = root.bounds
        still.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        still.isUserInteractionEnabled = false
        root.addSubview(still)
        self.still = still
        timeout = Task { @MainActor [weak self] in
            try? await Task.sleep(for: Self.releaseTimeout)
            guard !Task.isCancelled else { return }
            self?.release(animated: true)
        }
    }

    /// Fades the still out (removes it at once under Reduce Motion); a no-op without one.
    func release(animated: Bool) {
        timeout?.cancel()
        timeout = nil
        guard let still else { return }
        self.still = nil
        guard animated, !UIAccessibility.isReduceMotionEnabled else {
            still.removeFromSuperview()
            return
        }
        UIView.animate(
            withDuration: Self.fadeDuration,
            delay: 0,
            options: [.curveEaseOut, .allowUserInteraction, .beginFromCurrentState],
            animations: { still.alpha = 0 },
            completion: { _ in still.removeFromSuperview() }
        )
    }

    private static func rootView() -> UIView? {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap(\.windows)
            .first(where: \.isKeyWindow)?
            .rootViewController?
            .view
    }
}
