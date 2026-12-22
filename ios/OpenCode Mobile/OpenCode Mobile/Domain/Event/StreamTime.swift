import Foundation

/// The foreground stream's time source: what time it is, and how it waits. Retry backoff, the
/// auth retry, the protocol recheck window, the first-frame timeout, and the idle timeout all go
/// through it. Production uses the continuous clock; tests pass a faster one.
nonisolated struct StreamTime: Sendable {
    let now: @Sendable () -> ContinuousClock.Instant
    let sleep: @Sendable (Duration) async throws -> Void

    static let live = StreamTime(
        now: { ContinuousClock.now },
        sleep: { try await Task.sleep(for: $0) }
    )
}
