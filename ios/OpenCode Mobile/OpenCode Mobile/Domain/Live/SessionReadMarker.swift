import Foundation

/// A finished, unread session to mark read, with the run end it acknowledges on v2.
struct SessionReadTarget: Equatable, Sendable {
    let sessionID: String
    /// v2 `time.idle` of the unread run; nil on v1, where the local Ready store owns read state.
    let idleAtEpochMs: Int64?
}

/// What a Mark as read did.
struct SessionReadResult: Equatable, Sendable {
    /// Sessions now read.
    var markedIDs: [String]
    /// Sessions the server did not accept; they stay unread.
    var failedIDs: [String] = []
    /// What Undo puts back; nil where read state cannot go back. v2 servers keep the newest view
    /// only (`time.viewed` never moves back), so only v1's local read state has Undo.
    var undo: SessionReadyMarks?
}

/// Mark as read on Home: clears the unread status of finished sessions without opening them,
/// through the same read paths as opening Session Chat. v2 servers own read state, so it posts
/// the view (`POST /api/session/{id}/view`) and applies it to the lists at once; v1 drops the
/// local Ready record of this device. A session outside the Recent window then leaves Recent;
/// one inside it stays, read. Matches Android.
@MainActor
final class SessionReadMarker {
    private let sessionRepository: any SessionRepository
    private let sessionLiveStore: any SessionLiveStore
    private let sessionReadyStore: any SessionReadyStore
    private let capabilities: () -> ServerCapabilities

    init(
        sessionRepository: any SessionRepository,
        sessionLiveStore: any SessionLiveStore,
        sessionReadyStore: any SessionReadyStore,
        capabilities: @escaping () -> ServerCapabilities
    ) {
        self.sessionRepository = sessionRepository
        self.sessionLiveStore = sessionLiveStore
        self.sessionReadyStore = sessionReadyStore
        self.capabilities = capabilities
    }

    /// Marks `targets` read. `isCurrent` says whether the profile the caller listed them for is
    /// still the bound one; once it is not, the rest is skipped and nothing local changes, so a
    /// request that returns after a switch cannot mark the next server's lists.
    func markRead(
        _ targets: [SessionReadTarget],
        isCurrent: () -> Bool = { true }
    ) async throws -> SessionReadResult {
        guard !targets.isEmpty else { return SessionReadResult(markedIDs: []) }
        try Task.checkCancellation()
        guard isCurrent() else {
            DiagnosticLog.info(.session, "sessionRead markRead skipped count=\(targets.count) reason=other-profile")
            return SessionReadResult(markedIDs: [])
        }
        guard capabilities().supportsSessionViewed else {
            let marks = sessionReadyStore.markRead(sessionIDs: targets.map(\.sessionID))
            return SessionReadResult(markedIDs: marks.sessionIDs, undo: marks)
        }
        var result = SessionReadResult(markedIDs: [])
        for target in targets {
            try Task.checkCancellation()
            guard let idle = target.idleAtEpochMs else {
                // Server unread needs a run end; a row without one has nothing to acknowledge.
                DiagnosticLog.info(.session, "sessionRead markRead skipped session=\(target.sessionID) reason=no-idle")
                continue
            }
            do {
                try await sessionRepository.markSessionViewed(sessionId: target.sessionID, idleAtEpochMs: idle)
            } catch let cancel as CancellationError {
                throw cancel
            } catch let error as URLError where error.code == .cancelled {
                throw CancellationError()
            } catch {
                try Task.checkCancellation()
                guard isCurrent() else { break }
                DiagnosticLog.info(
                    .session,
                    "sessionRead markRead failed session=\(target.sessionID) error=\(String(describing: type(of: error)))"
                )
                result.failedIDs.append(target.sessionID)
                continue
            }
            try Task.checkCancellation()
            guard isCurrent() else {
                DiagnosticLog.info(.session, "sessionRead markRead stopped session=\(target.sessionID) reason=other-profile")
                break
            }
            sessionLiveStore.applySessionViewed(sessionId: target.sessionID, idleAtEpochMs: idle)
            result.markedIDs.append(target.sessionID)
        }
        return result
    }

    /// Undo of a v1 Mark as read; returns how many sessions are unread again.
    @discardableResult
    func undo(_ marks: SessionReadyMarks) -> Int {
        sessionReadyStore.restoreRead(marks)
    }
}
