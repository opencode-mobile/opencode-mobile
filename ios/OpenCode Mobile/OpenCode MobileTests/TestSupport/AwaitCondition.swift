import Foundation
import Observation
import Testing

/// Waits that wake on a state change instead of polling against a wall-clock deadline, so a
/// loaded CI runner makes a test slower, never flaky. The backstop only ends a wait that would
/// otherwise hang on a real bug; a passing test never comes near it.
enum AwaitCondition {
    static let backstop: Duration = .seconds(120)
}

/// The deadline for polling waits (`waitUntil`, `eventually`, `awaitEmission`, ...). Tests run
/// in parallel share the CPU and the main actor, so a condition that holds within milliseconds
/// alone can take seconds, and a stalled runner has held them all for over 30; a poll still
/// returns as soon as its condition holds, so a passing test never waits this long. Never use
/// it for a wait that asserts something does NOT happen: those keep their own short window.
enum TestWait {
    static let backstop: Duration = .seconds(120)
    static let backstopMs = 120_000
    static let backstopNanoseconds: UInt64 = 120_000_000_000
}

/// A test fake calls `notify()` whenever state a test may wait on changes; the test waits with
/// `wait(until:)`, which re-checks its condition after each change.
nonisolated final class TestStateSignal: @unchecked Sendable {
    private let lock = NSLock()
    private var version: UInt64 = 0
    private var waiters: [UUID: CheckedContinuation<Void, Never>] = [:]
    private var expired: Set<UUID> = []

    init() {}

    func notify() {
        lock.lock()
        version &+= 1
        let ready = Array(waiters.values)
        waiters.removeAll()
        lock.unlock()
        for continuation in ready {
            continuation.resume()
        }
    }

    /// true once `condition` holds; false, with a recorded issue, only if the backstop ran out.
    @MainActor
    @discardableResult
    func wait(
        until condition: @MainActor () -> Bool,
        backstop: Duration = AwaitCondition.backstop,
        sourceLocation: SourceLocation = #_sourceLocation
    ) async -> Bool {
        await waitLoop(check: condition, backstop: backstop, sourceLocation: sourceLocation)
    }

    /// Calls `check` after each `notify()` until it returns true. `check` runs after the
    /// version is read, so a change it causes or races with still wakes the next wait.
    @MainActor
    fileprivate func waitLoop(
        check: @MainActor () -> Bool,
        backstop: Duration,
        sourceLocation: SourceLocation
    ) async -> Bool {
        let id = UUID()
        let timer = Task { [weak self] in
            try? await Task.sleep(for: backstop)
            guard !Task.isCancelled else { return }
            self?.expire(id)
        }
        defer {
            timer.cancel()
            lock.lock()
            expired.remove(id)
            lock.unlock()
        }
        while true {
            let seen = currentVersion
            if check() { return true }
            guard await changed(after: seen, id: id) else {
                if check() { return true }
                Issue.record("condition not met within the \(backstop) backstop", sourceLocation: sourceLocation)
                return false
            }
        }
    }

    private var currentVersion: UInt64 {
        lock.lock()
        defer { lock.unlock() }
        return version
    }

    /// true after a `notify()` later than `seen`; false when the backstop ran out.
    private func changed(after seen: UInt64, id: UUID) async -> Bool {
        await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
            lock.lock()
            if version != seen || expired.contains(id) {
                lock.unlock()
                continuation.resume()
                return
            }
            waiters[id] = continuation
            lock.unlock()
        }
        lock.lock()
        defer { lock.unlock() }
        return !expired.contains(id)
    }

    private func expire(_ id: UUID) {
        lock.lock()
        expired.insert(id)
        let continuation = waiters.removeValue(forKey: id)
        lock.unlock()
        continuation?.resume()
    }
}

/// Waits until `condition` holds, re-checking it each time an `@Observable` property it read
/// changes. Everything the condition depends on must be observable, or the wait sleeps until
/// the backstop. true once it holds; false, with a recorded issue, if the backstop ran out.
@MainActor
@discardableResult
func waitUntilObserved(
    backstop: Duration = AwaitCondition.backstop,
    sourceLocation: SourceLocation = #_sourceLocation,
    _ condition: @escaping @MainActor () -> Bool
) async -> Bool {
    let signal = TestStateSignal()
    return await signal.waitLoop(
        check: {
            withObservationTracking(condition, onChange: { signal.notify() })
        },
        backstop: backstop,
        sourceLocation: sourceLocation
    )
}
