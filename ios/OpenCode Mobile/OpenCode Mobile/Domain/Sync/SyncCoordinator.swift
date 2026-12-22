import Foundation

/// The one foreground sync authority. REST runs as soon as it can (`canAttemptRest`); it never
/// waits for SSE liveness. A key loaded before the lease covering it went live is re-read once,
/// quietly, when that lease goes live (see ``LeaseCoverage``).
nonisolated protocol SyncCoordinator: AnyObject, Sendable {
    var profileGeneration: UInt64 { get }
    func beginProfileSwitch(generation: UInt64)
    func register(
        key: ProjectionKey,
        spec: LoadSpec,
        loader: @escaping @Sendable () async throws -> Void
    ) -> SyncRegistration
    func unregister(_ registration: SyncRegistration)
    func observe(_ key: ProjectionKey) -> AsyncStream<ProjectionState>
    /// Starts or joins a load of a stale key and waits for it. Never waits for SSE; returns at
    /// once when REST cannot be attempted.
    func ensureFresh(_ key: ProjectionKey) async
    /// Manual refresh: reads now at P0 (no head start, even while SSE is down) and returns the
    /// load's failure.
    func refresh(_ key: ProjectionKey) async -> Result<Void, any Error>
    func invalidate(_ key: ProjectionKey?)
    /// Promotes the session's transcript to P0; nil demotes it.
    func markFocused(_ sessionKey: ProjectionKey?)
    /// A frame for `key` is on screen (cache seed or load): it waits briefly for its lease.
    func markPainted(_ key: ProjectionKey)
    func visible(_ key: ProjectionKey, _ isVisible: Bool)
    /// Runs `work` as P3 background work (one slot at most, preempted by P0). Says whether it
    /// finished, was cancelled or preempted, or failed.
    func runBackground(_ work: @escaping @Sendable () async throws -> Void) async -> BackgroundOutcome
    /// Opens a `kind` timing window when none is open; it stays open until `key` (and every key
    /// visible meanwhile) is fresh, at most ``ResumeTiming/maxWindowMs``.
    func openTimingWindow(_ kind: ResumeTiming.Window, waitingFor key: ProjectionKey)
    /// Work at `priority` or more urgent is queued or running.
    func hasPendingWork(atOrAbove priority: SyncPriority) -> Bool
    /// Returns once no work at `priority` or more urgent is queued or running.
    func waitForIdle(atOrAbove priority: SyncPriority) async
}

extension SyncCoordinator {
    var profileGeneration: UInt64 { 0 }
    func beginProfileSwitch(generation _: UInt64) {}

    func register(
        key: ProjectionKey,
        loader: @escaping @Sendable () async throws -> Void
    ) -> SyncRegistration {
        register(key: key, spec: LoadSpec(), loader: loader)
    }

    func markPainted(_: ProjectionKey) {}

    func openTimingWindow(_: ResumeTiming.Window, waitingFor _: ProjectionKey) {}

    func hasPendingWork(atOrAbove _: SyncPriority) -> Bool { false }

    func waitForIdle(atOrAbove _: SyncPriority) async {}

    func refresh(_ key: ProjectionKey) async -> Result<Void, any Error> {
        invalidate(key)
        await ensureFresh(key)
        return .success(())
    }

    func runBackground(_ work: @escaping @Sendable () async throws -> Void) async -> BackgroundOutcome {
        do {
            try await work()
            return Task.isCancelled ? .preempted : .finished
        } catch {
            return BackgroundOutcome(error: error)
        }
    }
}

/// How a ``SyncCoordinator/runBackground(_:)`` work item ended.
nonisolated enum BackgroundOutcome: Sendable, Equatable {
    case finished
    /// Cancelled, or preempted by more urgent work: not a failure.
    case preempted
    /// The work threw. `errorType` is the error's type name, safe to log (no URL or path).
    case failed(errorType: String)

    /// The outcome of work that threw `error`: a cancellation is a preemption.
    init(error: any Error) {
        if error is CancellationError || (error as? URLError)?.code == .cancelled || Task.isCancelled {
            self = .preempted
        } else {
            // A URLError reaches here bridged as NSError: name it with its code instead.
            let label = (error as? URLError).map { "URLError(\($0.code.rawValue))" }
                ?? String(describing: type(of: error))
            self = .failed(errorType: label)
        }
    }
}
