import Foundation

/// A clock a test moves by hand. `sleep` waits until `advance(by:)` reaches its deadline, so a
/// timer under test fires exactly when the test says, however busy the machine running it is.
nonisolated final class ManualTestClock: @unchecked Sendable {
    private struct Sleeper {
        let deadline: Duration
        let continuation: CheckedContinuation<Void, Error>
    }

    private let lock = NSLock()
    private let origin: ContinuousClock.Instant
    private let originEpochMs: Int64
    private var elapsed: Duration = .zero
    private var sleepers: [UUID: Sleeper] = [:]
    private var requests: [Duration] = []

    init(epochMs: Int64 = 1_800_000_000_000) {
        origin = ContinuousClock.now
        originEpochMs = epochMs
    }

    /// The current time as a continuous-clock instant.
    var instant: ContinuousClock.Instant {
        lock.withLock { origin + elapsed }
    }

    /// The current time in epoch milliseconds.
    var epochMs: Int64 {
        lock.withLock { originEpochMs + Self.milliseconds(elapsed) }
    }

    /// Sleeps still waiting for their deadline.
    var pendingSleeps: Int {
        lock.withLock { sleepers.count }
    }

    /// Every duration passed to `sleep`, in call order.
    var requestedSleeps: [Duration] {
        lock.withLock { requests }
    }

    func sleep(_ duration: Duration) async throws {
        let id = UUID()
        try await withTaskCancellationHandler {
            try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
                lock.lock()
                requests.append(duration)
                if Task.isCancelled {
                    lock.unlock()
                    continuation.resume(throwing: CancellationError())
                    return
                }
                if duration <= .zero {
                    lock.unlock()
                    continuation.resume()
                    return
                }
                sleepers[id] = Sleeper(deadline: elapsed + duration, continuation: continuation)
                lock.unlock()
            }
        } onCancel: {
            lock.lock()
            let sleeper = sleepers.removeValue(forKey: id)
            lock.unlock()
            sleeper?.continuation.resume(throwing: CancellationError())
        }
    }

    /// Moves time forward and wakes every sleep whose deadline it reaches.
    func advance(by duration: Duration) {
        lock.lock()
        elapsed += duration
        let now = elapsed
        let due = sleepers.filter { $0.value.deadline <= now }
        due.keys.forEach { sleepers.removeValue(forKey: $0) }
        lock.unlock()
        due.values.forEach { $0.continuation.resume() }
    }

    private static func milliseconds(_ duration: Duration) -> Int64 {
        let (seconds, attoseconds) = duration.components
        return seconds * 1_000 + attoseconds / 1_000_000_000_000_000
    }
}
