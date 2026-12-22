import Foundation

/// Opens a tapped push notification's server, then its session (#1171). Home asks it what to
/// do at each step; the switch itself and the navigation stay with Home.
@MainActor
final class PushOpenSequence {
    enum Result: String {
        /// The notification's server is already active.
        case active
        /// Another server was active; the notification's server is switching in.
        case switched
        /// The notification's server is no longer saved.
        case missing
    }

    /// A tap waiting for its server's switch to land before its session opens.
    private(set) var awaitingSwitch: PushOpenRequest?

    /// Decides how a tap starts. `.switched` holds it until `activeServerChanged` sees its server.
    func start(_ request: PushOpenRequest, activeProfileID: String?, savedProfileIDs: Set<String>) -> Result {
        let result: Result
        if activeProfileID == request.profileID {
            result = .active
        } else if savedProfileIDs.contains(request.profileID) {
            result = .switched
            awaitingSwitch = request
        } else {
            result = .missing
        }
        DiagnosticLog.info(.connection, "push open result=\(result.rawValue) session=\(request.sessionID ?? "none")")
        if result == .missing { Self.skipped("server-missing") }
        return result
    }

    /// Home's active server changed. Returns the tap waiting on that server, once.
    func activeServerChanged(to profileID: String?) -> PushOpenRequest? {
        guard let request = awaitingSwitch, request.profileID == profileID else { return nil }
        awaitingSwitch = nil
        return request
    }

    /// The session to open for `request`, or nil (logged) when there is none or it is open.
    static func session(for request: PushOpenRequest, openSessionIDs: Set<String>) -> SessionListItem? {
        guard let sessionID = request.sessionID else {
            skipped("no-session")
            return nil
        }
        guard let directory = request.directory, !directory.isEmpty else {
            skipped("no-directory")
            return nil
        }
        guard !openSessionIDs.contains(sessionID) else {
            skipped("already-open")
            return nil
        }
        DiagnosticLog.info(.connection, "push open session opened session=\(sessionID)")
        return SessionListItem(id: sessionID, title: request.title ?? "", worktree: directory, directory: directory)
    }

    private static func skipped(_ reason: String) {
        DiagnosticLog.info(.connection, "push open session skipped reason=\(reason)")
    }
}
