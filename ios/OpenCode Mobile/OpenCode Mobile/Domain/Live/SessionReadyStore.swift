import Foundation

@MainActor
protocol SessionReadyStore: AnyObject, Sendable {
    func observeReadyIds(directory: String) -> AsyncStream<Set<String>>
    func notifyPromptSent(sessionID: String, directory: String)
    func setFocusedSession(sessionID: String?, directory: String?)
    /// Clears focus only while `sessionID` still owns it. A leaving Session Chat calls this
    /// after the next screen (child, parent, fork) may already have focused itself.
    func releaseFocusedSession(sessionID: String)
    /// Mark as read on Home (v1 local read state): drops the Ready records of `sessionIDs`, as
    /// opening Session Chat does. Returns what it dropped, so Undo can put it back.
    func markRead(sessionIDs: [String]) -> SessionReadyMarks
    /// Undo of ``markRead(sessionIDs:)``: puts the dropped Ready records back when the same
    /// profile is bound and the session has not been opened (even if closed again), marked
    /// again, watched, or expired since.
    /// Returns how many came back.
    @discardableResult
    func restoreRead(_ marks: SessionReadyMarks) -> Int
    func bindProfile(profileID: String?)
    /// Drops the parked records of a removed, unbound profile.
    func forgetProfile(profileID: String)
    func clearCache()
}

extension SessionReadyStore {
    func forgetProfile(profileID _: String) {}
    func markRead(sessionIDs _: [String]) -> SessionReadyMarks { SessionReadyMarks(profileID: "", records: []) }
    @discardableResult
    func restoreRead(_: SessionReadyMarks) -> Int { 0 }
}

/// Ready records a Mark as read dropped, kept for its Undo. Matches Android.
struct SessionReadyMarks: Equatable, Sendable {
    struct Record: Equatable, Sendable {
        let sessionID: String
        let directory: String
        let readyAtEpochMs: Double
    }

    let profileID: String
    let records: [Record]
    /// Which mark this is; Undo only restores sessions this mark is still the latest for.
    var generation: UInt64 = 0

    var sessionIDs: [String] { records.map(\.sessionID) }
}

@MainActor
final class EmptySessionReadyStore: SessionReadyStore {
    func observeReadyIds(directory: String) -> AsyncStream<Set<String>> {
        AsyncStream { continuation in
            continuation.yield([])
            continuation.finish()
        }
    }

    func notifyPromptSent(sessionID: String, directory: String) {}

    func setFocusedSession(sessionID: String?, directory: String?) {}

    func releaseFocusedSession(sessionID: String) {}

    func bindProfile(profileID: String?) {}

    func clearCache() {}
}
