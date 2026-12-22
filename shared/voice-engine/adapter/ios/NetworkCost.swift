import Foundation
import Network

/// Whether the phone's current network charges for data (cellular, a personal hotspot). Downloads are Wi-Fi-first:
/// on such a network they wait until Wi-Fi is back or the person allows mobile data.
public protocol NetworkCostWatching: Sendable {
    /// True while the only way out is a network that charges for data.
    var isExpensive: Bool { get }
    /// Returns once the network no longer charges for data, or when the calling task is cancelled.
    func waitUntilNotExpensive() async
}

/// `NWPathMonitor`, read on its own queue.
public final class NetworkCostMonitor: NetworkCostWatching, @unchecked Sendable {
    private let monitor = NWPathMonitor()
    private let lock = NSLock()
    private var expensive = false
    private var waiters: [UUID: CheckedContinuation<Void, Never>] = [:]

    public init() {
        monitor.pathUpdateHandler = { [weak self] path in
            self?.update(expensive: path.status == .satisfied && path.isExpensive)
        }
        monitor.start(queue: DispatchQueue(label: "VoiceEngineKit.NetworkCost"))
    }

    deinit {
        monitor.cancel()
    }

    public var isExpensive: Bool { lock.withLock { expensive } }

    public func waitUntilNotExpensive() async {
        let id = UUID()
        await withTaskCancellationHandler {
            await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
                let resumeNow = lock.withLock {
                    if !expensive || Task.isCancelled { return true }
                    waiters[id] = continuation
                    return false
                }
                if resumeNow { continuation.resume() }
            }
        } onCancel: {
            lock.withLock { waiters.removeValue(forKey: id) }?.resume()
        }
    }

    private func update(expensive: Bool) {
        let released: [CheckedContinuation<Void, Never>] = lock.withLock {
            self.expensive = expensive
            guard !expensive else { return [] }
            defer { waiters = [:] }
            return Array(waiters.values)
        }
        released.forEach { $0.resume() }
    }
}
