import Foundation

@MainActor
protocol SessionStatusLiveStore: AnyObject, Sendable {
    func observeActivity(directory: String) -> AsyncStream<SessionActivitySnapshot>
    /// The activity a live observation of `directory` already holds, readable before the first
    /// paint; nil when nothing observes it or nothing has loaded yet.
    func currentActivity(directory: String) -> SessionActivitySnapshot?
    func clearCache()
    func invalidate(directory: String?) async
    func setOptimistic(
        directory: String,
        sessionID: String,
        activity: SessionActivity,
        ttlMs: Int64
    )
}

extension SessionStatusLiveStore {
    func currentActivity(directory: String) -> SessionActivitySnapshot? { nil }

    func invalidate(directory: String?) async {}

    func setOptimistic(
        directory: String,
        sessionID: String,
        activity: SessionActivity,
        ttlMs: Int64
    ) {}

    func setOptimistic(
        directory: String,
        sessionID: String,
        activity: SessionActivity
    ) {
        setOptimistic(
            directory: directory,
            sessionID: sessionID,
            activity: activity,
            ttlMs: SessionActivityPolicy.optimisticTtlMs
        )
    }
}
