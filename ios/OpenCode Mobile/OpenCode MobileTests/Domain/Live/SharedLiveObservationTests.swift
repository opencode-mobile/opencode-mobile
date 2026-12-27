import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite(.serialized)
struct SharedLiveObservationTests {
    @Test func finish_resumesEveryParkedUpstreamWaiterAndAllowsReplacement() async {
        let park = ContinuationPark()
        let first = SharedLiveObservation<Int> { yield in
            Task {
                yield(1)
                await park.holdUntilCancelled()
            }
        }
        var values: [Int] = []
        let subscriber = Task {
            for await value in first.stream() {
                values.append(value)
            }
        }
        let sawFirst = await waitUntil { values == [1] }
        #expect(sawFirst)

        first.finish()
        let resumed = await waitUntil { park.resumedCount == 1 }
        #expect(resumed)
        subscriber.cancel()

        let replacement = SharedLiveObservation<Int> { yield in
            Task {
                yield(2)
                await park.holdUntilCancelled()
            }
        }
        var replaced: [Int] = []
        let second = Task {
            for await value in replacement.stream() {
                replaced.append(value)
            }
        }
        let sawSecond = await waitUntil { replaced == [2] }
        #expect(sawSecond)
        replacement.finish()
        let resumedReplacement = await waitUntil { park.resumedCount == 2 }
        second.cancel()
        #expect(resumedReplacement)
    }

    @Test func currentValue_isOnlyWhatTheRunningUpstreamPublished() async {
        let park = ContinuationPark()
        let publish = PublishBox()
        let observation = SharedLiveObservation<Int>(stopTimeoutMs: 0) { yield in
            publish.yield = yield
            return Task { await park.holdUntilCancelled() }
        }
        #expect(observation.currentValue == nil)

        let first = Task { for await _ in observation.stream() {} }
        #expect(await waitUntil { publish.yield != nil })
        #expect(observation.currentValue == nil)
        publish.yield?(1)
        #expect(observation.currentValue == 1)

        // Nobody observes any more: the value can go stale, so it is no longer offered.
        publish.yield = nil
        first.cancel()
        #expect(await waitUntil { observation.currentValue == nil })

        // A restarted upstream offers nothing until it has published itself.
        let second = Task { for await _ in observation.stream() {} }
        #expect(await waitUntil { publish.yield != nil })
        #expect(observation.currentValue == nil)
        publish.yield?(2)
        #expect(observation.currentValue == 2)

        observation.finish()
        #expect(observation.currentValue == nil)
        second.cancel()
    }
}

private final class PublishBox: @unchecked Sendable {
    private let lock = NSLock()
    private var _yield: (@Sendable (Int) -> Void)?

    var yield: (@Sendable (Int) -> Void)? {
        get { lock.withLock { _yield } }
        set { lock.withLock { _yield = newValue } }
    }
}

private final class ContinuationPark: @unchecked Sendable {
    private let lock = NSLock()
    private var waiters: [UUID: CheckedContinuation<Void, Never>] = [:]
    private var shutdown = false
    private var _resumedCount = 0

    var resumedCount: Int {
        lock.lock()
        defer { lock.unlock() }
        return _resumedCount
    }

    func holdUntilCancelled() async {
        let ticket = UUID()
        await withTaskCancellationHandler {
            await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
                lock.lock()
                if shutdown {
                    _resumedCount += 1
                    lock.unlock()
                    continuation.resume()
                    return
                }
                waiters[ticket] = continuation
                if Task.isCancelled, let pending = waiters.removeValue(forKey: ticket) {
                    _resumedCount += 1
                    lock.unlock()
                    pending.resume()
                    return
                }
                lock.unlock()
            }
        } onCancel: {
            resume(ticket)
        }
    }

    func finish() {
        lock.lock()
        shutdown = true
        let pending = Array(waiters.values)
        _resumedCount += pending.count
        waiters.removeAll()
        lock.unlock()
        pending.forEach { $0.resume() }
    }

    private func resume(_ ticket: UUID) {
        lock.lock()
        let pending = waiters.removeValue(forKey: ticket)
        if pending != nil { _resumedCount += 1 }
        lock.unlock()
        pending?.resume()
    }
}
