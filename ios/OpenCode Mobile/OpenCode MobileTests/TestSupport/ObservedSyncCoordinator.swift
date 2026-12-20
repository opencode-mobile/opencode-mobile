import Foundation
@testable import OpenCode_Mobile

/// A real coordinator that also tells which state each key's observer has handled.
///
/// MessageSync turns the coordinator's states into sync health and catch-up chrome on a task of
/// its own, which can run behind the load: the first frame can be out while the Syncing state
/// is still to be handled. A test that checks health or chrome waits for `handledState` first.
/// The observer asks for its next state only once it has handled the last, which is the signal.
/// Only the newest observer of a key reports, so a replaced observation cannot answer for it.
final class ObservedSyncCoordinator: SyncCoordinator, @unchecked Sendable {
    let base: DefaultSyncCoordinator
    private let lock = NSLock()
    private var handled: [ProjectionKey: ProjectionState] = [:]
    private var newestObserver: [ProjectionKey: UUID] = [:]

    init(base: DefaultSyncCoordinator) {
        self.base = base
    }

    convenience init(eventStream: FakeForegroundEventStream, worldSignals: any WorldSignals) {
        self.init(base: DefaultSyncCoordinator(
            connection: eventStream.asLiveConnection(),
            worldSignals: worldSignals,
            eventStream: eventStream
        ))
    }

    func handledState(of key: ProjectionKey) -> ProjectionState? {
        lock.withLock { handled[key] }
    }

    func observe(_ key: ProjectionKey) -> AsyncStream<ProjectionState> {
        let id = UUID()
        lock.withLock {
            newestObserver[key] = id
            handled[key] = nil
        }
        let source = StateIteratorBox(base.observe(key).makeAsyncIterator())
        return AsyncStream(unfolding: { [weak self] in
            if let last = source.last, let self {
                self.lock.withLock {
                    if self.newestObserver[key] == id {
                        self.handled[key] = last
                    }
                }
            }
            source.last = await source.next()
            return source.last
        })
    }

    var profileGeneration: UInt64 { base.profileGeneration }
    func beginProfileSwitch(generation: UInt64) { base.beginProfileSwitch(generation: generation) }
    func register(
        key: ProjectionKey,
        spec: LoadSpec,
        loader: @escaping @Sendable () async throws -> Void
    ) -> SyncRegistration {
        base.register(key: key, spec: spec, loader: loader)
    }
    func unregister(_ registration: SyncRegistration) { base.unregister(registration) }
    func ensureFresh(_ key: ProjectionKey) async { await base.ensureFresh(key) }
    func refresh(_ key: ProjectionKey) async -> Result<Void, any Error> { await base.refresh(key) }
    func invalidate(_ key: ProjectionKey?) { base.invalidate(key) }
    func markFocused(_ sessionKey: ProjectionKey?) { base.markFocused(sessionKey) }
    func markPainted(_ key: ProjectionKey) { base.markPainted(key) }
    func visible(_ key: ProjectionKey, _ isVisible: Bool) { base.visible(key, isVisible) }
    func runBackground(_ work: @escaping @Sendable () async throws -> Void) async -> BackgroundOutcome {
        await base.runBackground(work)
    }
    func openTimingWindow(_ kind: ResumeTiming.Window, waitingFor key: ProjectionKey) {
        base.openTimingWindow(kind, waitingFor: key)
    }
    func hasPendingWork(atOrAbove priority: SyncPriority) -> Bool { base.hasPendingWork(atOrAbove: priority) }
    func waitForIdle(atOrAbove priority: SyncPriority) async { await base.waitForIdle(atOrAbove: priority) }
}

/// One observer's iterator; only that observer's task touches it.
private final class StateIteratorBox: @unchecked Sendable {
    private var iterator: AsyncStream<ProjectionState>.Iterator
    var last: ProjectionState?

    init(_ iterator: AsyncStream<ProjectionState>.Iterator) {
        self.iterator = iterator
    }

    func next() async -> ProjectionState? {
        await iterator.next()
    }
}
