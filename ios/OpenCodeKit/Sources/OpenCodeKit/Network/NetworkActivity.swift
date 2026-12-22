import Foundation

/// When a response or stream frame last arrived from the server, and a tap on request starts.
/// A slow SSE connect only means the REST pool is wedged when nothing else got through lately.
public nonisolated final class NetworkActivity: @unchecked Sendable {
    public static let shared = NetworkActivity()
    /// No response and no stream frame for this long: the pool may be wedged.
    public static let quietWindowMs: Int64 = 5_000

    private let lock = NSLock()
    private let nowMs: @Sendable () -> Int64
    private var lastActivityMs: Int64?
    private var requestObserver: (@Sendable (String) -> Void)?

    public init(nowMs: @escaping @Sendable () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1_000) }) {
        self.nowMs = nowMs
    }

    /// A REST response or an SSE frame arrived.
    public func noteActivity() {
        let now = nowMs()
        lock.withLock { lastActivityMs = now }
    }

    /// Nothing arrived within ``quietWindowMs``.
    public var isQuiet: Bool {
        let now = nowMs()
        return lock.withLock {
            guard let lastActivityMs else { return true }
            return now - lastActivityMs >= Self.quietWindowMs
        }
    }

    /// Hears the path of every REST request as it starts (counts by route class; no hosts,
    /// queries or bodies). One observer; a later call replaces it.
    public func observeRequests(_ observer: (@Sendable (String) -> Void)?) {
        lock.withLock { requestObserver = observer }
    }

    func requestStarted(path: String) {
        let observer = lock.withLock { requestObserver }
        observer?(path)
    }
}
