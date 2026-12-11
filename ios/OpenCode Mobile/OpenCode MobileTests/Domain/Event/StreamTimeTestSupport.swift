import Foundation
@testable import OpenCode_Mobile

extension StreamTime {
    /// Stream time running `factor` times faster than the wall clock. The stream's waits keep
    /// their order and ratios, so backoff and recheck tests assert the same things in less time.
    nonisolated static func compressed(_ factor: Int) -> StreamTime {
        let start = ContinuousClock.now
        return StreamTime(
            now: { start + (ContinuousClock.now - start) * factor },
            sleep: { try await Task.sleep(for: $0 / factor) }
        )
    }

    /// Polls `predicate` until it holds or `timeout` of this stream time passes.
    @MainActor
    func waitUntil(
        timeout: Duration,
        predicate: @MainActor () -> Bool
    ) async -> Bool {
        let deadline = now() + timeout
        while now() < deadline {
            if predicate() { return true }
            try? await Task.sleep(for: .milliseconds(5))
        }
        return predicate()
    }
}
