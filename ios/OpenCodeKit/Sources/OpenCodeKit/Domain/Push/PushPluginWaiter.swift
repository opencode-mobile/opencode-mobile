import Foundation

/// Waits for the notifications plugin to load after the setup prompt: asks `info` every
/// `interval` until it answers or `timeout` has passed. The clock and the sleep are injected so a
/// test runs the whole minute instantly.
public nonisolated struct PushPluginWaiter: Sendable {
    public var timeout: TimeInterval
    public var interval: TimeInterval
    private let now: @Sendable () -> Date
    private let sleep: @Sendable (TimeInterval) async throws -> Void

    public init(
        timeout: TimeInterval = PushPlugin.setupTimeout,
        interval: TimeInterval = PushPlugin.setupPollInterval,
        now: @escaping @Sendable () -> Date = { Date() },
        sleep: @escaping @Sendable (TimeInterval) async throws -> Void = { try await Task.sleep(for: .seconds($0)) }
    ) {
        self.timeout = timeout
        self.interval = interval
        self.now = now
        self.sleep = sleep
    }

    /// True as soon as `pluginAnswers` returns true; false after the timeout or on cancellation.
    /// A nil answer (the server couldn't be asked) counts as not yet.
    public func wait(pluginAnswers: @Sendable () async -> Bool?) async -> Bool {
        let deadline = now().addingTimeInterval(timeout)
        while true {
            if Task.isCancelled { return false }
            if await pluginAnswers() == true { return true }
            let remaining = deadline.timeIntervalSince(now())
            guard remaining > 0 else { return false }
            do {
                try await sleep(min(interval, remaining))
            } catch {
                return false
            }
        }
    }
}
