import Foundation

/// Deep Session Cache module used by Live Store, MessageSync, Settings, Clear All
/// Data, and remove-project. Persistence details stay behind ``SessionCacheStore``.
nonisolated protocol SessionCache: AnyObject, Sendable {
    func seedSessions(worktree: String) async -> [Session]?
    /// Cached list for `worktree` under `connectionID` (a Connection Profile id), bound or not.
    func seedSessions(worktree: String, connectionID: String) async -> [Session]?
    func rememberSessions(worktree: String, sessions: [Session]) async
    func seedActivity(directory: String) async -> [SessionActivityCacheEntry]?
    /// Cached activity of `directory` under `connectionID` (a Connection Profile id), bound or not.
    func seedActivity(directory: String, connectionID: String) async -> [SessionActivityCacheEntry]?
    func rememberActivity(directory: String, entries: [SessionActivityCacheEntry]) async
    /// Root of each busy sub-session `worktree` last showed, so a cached paint marks the root
    /// running without looking its children up again.
    func seedBusyRoots(worktree: String, connectionID: String?) async -> [String: String]?
    /// Queued like ``rememberProjectResolution(worktree:resolution:)``.
    func rememberBusyRoots(worktree: String, roots: [String: String])
    /// The server project `worktree` last resolved to, so a cold Home groups it as the live one will.
    func seedProjectResolution(worktree: String, connectionID: String?) async -> HomeProjectResolution?
    /// Queues the write under the connection active now and returns; writes land in call order,
    /// and a purge of the worktree or connection drops one still queued.
    func rememberProjectResolution(worktree: String, resolution: HomeProjectResolution)
    /// The worktrees and branches `worktree` last listed, so a cold Home labels rows as the live one will.
    func seedWorktreeLayout(worktree: String, connectionID: String?) async -> HomeWorktreeLayout?
    /// Queued like ``rememberProjectResolution(worktree:resolution:)``.
    func rememberWorktreeLayout(worktree: String, layout: HomeWorktreeLayout)
    /// The v2 list scope `worktree` last resolved to under the bound connection (#1263).
    func seedListScope(worktree: String) async -> V2LocationCache.Scope?
    /// Queued like ``rememberProjectResolution(worktree:resolution:)``.
    func rememberListScope(worktree: String, scope: V2LocationCache.Scope)
    /// The session `updatedAt` its transcript was last fetched against, also for an empty one.
    func seedTranscriptFreshness(sessionID: String, worktree: String) async -> Int64?
    func rememberTranscriptFreshness(sessionID: String, worktree: String, updatedAtEpochMs: Int64) async
    func openMessages(sessionID: String, worktree: String) -> SessionMessageCacheHandle
    func purgeWorktree(serverBaseURL: String, worktree: String) async
    /// Everything cached for one removed Connection Profile, under its id and under its URL.
    func purgeConnection(profileID: String, serverBaseURL: String) async
    func clearAll() async
    func estimatedSizeBytes() async -> Int64
    /// Launch upkeep of tool-image thumbnails: drop folders with no cached timeline, then evict
    /// least recently viewed files over the size cap.
    func maintainThumbnails() async
}

extension SessionCache {
    func seedSessions(worktree: String, connectionID: String) async -> [Session]? { nil }
    func seedActivity(directory: String) async -> [SessionActivityCacheEntry]? { nil }
    func seedActivity(directory: String, connectionID: String) async -> [SessionActivityCacheEntry]? { nil }
    func seedBusyRoots(worktree: String, connectionID: String?) async -> [String: String]? { nil }
    func rememberBusyRoots(worktree: String, roots: [String: String]) {}
    func rememberActivity(directory: String, entries: [SessionActivityCacheEntry]) async {}
    func seedProjectResolution(worktree: String, connectionID: String?) async -> HomeProjectResolution? { nil }
    func rememberProjectResolution(worktree: String, resolution: HomeProjectResolution) {}
    func seedWorktreeLayout(worktree: String, connectionID: String?) async -> HomeWorktreeLayout? { nil }
    func rememberWorktreeLayout(worktree: String, layout: HomeWorktreeLayout) {}
    func seedListScope(worktree: String) async -> V2LocationCache.Scope? { nil }
    func rememberListScope(worktree: String, scope: V2LocationCache.Scope) {}
    func seedTranscriptFreshness(sessionID _: String, worktree _: String) async -> Int64? { nil }
    func rememberTranscriptFreshness(sessionID _: String, worktree _: String, updatedAtEpochMs _: Int64) async {}
    func purgeConnection(profileID: String, serverBaseURL: String) async {}
    func maintainThumbnails() async {}
}

nonisolated protocol SessionMessageCacheHandle: AnyObject, Sendable {
    func seed() async -> [Message]?
    func note(messages: [Message])
    func flush() async
    func close()
}
