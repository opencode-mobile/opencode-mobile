import Foundation
import UIKit

/// System time to keep the foreground stream through the stop grace after the app leaves the
/// screen. `onExpire` runs when the system takes the time back first.
nonisolated protocol BackgroundExecution: Sendable {
    /// Returns an id for ``end(_:)``, or nil when no time was granted.
    func begin(name: String, onExpire: @escaping @Sendable () -> Void) async -> Int?
    func end(_ id: Int) async
}

/// No assertion (tests, previews): the grace runs as long as the process does.
nonisolated struct NoBackgroundExecution: BackgroundExecution {
    func begin(name _: String, onExpire _: @escaping @Sendable () -> Void) async -> Int? { nil }
    func end(_: Int) async {}
}

/// `UIApplication` background task assertions.
nonisolated struct UIKitBackgroundExecution: BackgroundExecution {
    func begin(name: String, onExpire: @escaping @Sendable () -> Void) async -> Int? {
        await MainActor.run {
            let id = UIApplication.shared.beginBackgroundTask(withName: name) { onExpire() }
            return id == .invalid ? nil : id.rawValue
        }
    }

    func end(_ id: Int) async {
        await MainActor.run {
            UIApplication.shared.endBackgroundTask(UIBackgroundTaskIdentifier(rawValue: id))
        }
    }
}

/// Ends one assertion exactly once, from whichever path gets there first.
nonisolated final class BackgroundAssertion: @unchecked Sendable {
    private let lock = NSLock()
    private let execution: any BackgroundExecution
    private var id: Int?
    private var ended = false

    init(execution: any BackgroundExecution) {
        self.execution = execution
    }

    func set(_ id: Int?) {
        let endNow = lock.withLock { () -> Bool in
            self.id = id
            return ended
        }
        if endNow, let id {
            // Unowned on purpose: `end()` already ran (the grace finished before the system
            // granted the time), so nothing is left to wait on or cancel this. Ending the
            // assertion must happen even if the caller goes away, and `end(_:)` is a short
            // main-actor call that cannot hang.
            Task { await execution.end(id) }
        }
    }

    func end() async {
        let id = lock.withLock { () -> Int? in
            guard !ended else { return nil }
            ended = true
            return self.id
        }
        if let id {
            await execution.end(id)
        }
    }
}
