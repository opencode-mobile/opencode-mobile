import Foundation

/// A stream a fake feeds by hand that knows when its consumer has caught up. The consumer asks
/// for the next element only after it handled the last one, so a test can wait for "handled"
/// instead of sleeping and hoping. One consumer per stream.
nonisolated final class ConsumedStream<Element: Sendable>: @unchecked Sendable {
    private let lock = NSLock()
    private let onChange: @Sendable () -> Void
    private var queue: [Element] = []
    private var waiter: CheckedContinuation<Element?, Never>?
    private var finished = false
    private var cancelled = false

    /// `onChange` runs whenever `isCaughtUp` or `isLive` may have changed.
    init(onChange: @escaping @Sendable () -> Void) {
        self.onChange = onChange
    }

    /// The consumer handled every element and waits for the next one.
    var isCaughtUp: Bool {
        lock.withLock { waiter != nil }
    }

    /// Neither finished by the fake nor cancelled by its consumer.
    var isLive: Bool {
        lock.withLock { !finished && !cancelled }
    }

    var stream: AsyncStream<Element> {
        AsyncStream(unfolding: { await self.next() }, onCancel: { self.end { self.cancelled = true } })
    }

    func yield(_ element: Element) {
        let waiting: CheckedContinuation<Element?, Never>? = lock.withLock {
            guard !finished, !cancelled else { return nil }
            guard let waiter else {
                queue.append(element)
                return nil
            }
            self.waiter = nil
            return waiter
        }
        waiting?.resume(returning: element)
    }

    /// Elements already queued still arrive before the end.
    func finish() {
        end { self.finished = true }
    }

    private func end(_ mark: () -> Void) {
        let waiting: CheckedContinuation<Element?, Never>? = lock.withLock {
            mark()
            defer { waiter = nil }
            return waiter
        }
        waiting?.resume(returning: nil)
        onChange()
    }

    private func next() async -> Element? {
        await withCheckedContinuation { continuation in
            lock.lock()
            if !queue.isEmpty {
                let element = queue.removeFirst()
                lock.unlock()
                continuation.resume(returning: element)
            } else if finished || cancelled {
                lock.unlock()
                continuation.resume(returning: nil)
            } else {
                waiter = continuation
                lock.unlock()
                onChange()
            }
        }
    }
}
