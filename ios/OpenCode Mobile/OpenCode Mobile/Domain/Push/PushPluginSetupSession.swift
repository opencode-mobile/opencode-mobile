import Foundation

/// The session that installs the notifications plugin (#1171): a new session on the profile's
/// server whose first prompt asks the agent to run `opencode plugin add`. The user approves the
/// shell permission in Session Chat like any other. Uses the kit's session and prompt clients
/// with the profile's own connection, so it works whichever server is active.
enum PushPluginSetupSession {
    /// Creates the session (in `directory`, or the server's default location) and sends the
    /// prompt. Returns the session as created.
    static func start(
        connection: ServerConnection,
        directory: String?,
        urlSession: URLSession? = nil
    ) async throws -> SessionInfoV2 {
        let sessions = SessionsAPIClient(connectionProvider: { connection }, urlSession: urlSession)
        let session = try await sessions.createSessionV2(SessionInfoV2.self, directory: directory)
        _ = try await SessionStateAPIClient(fixedConnection: connection, urlSession: urlSession)
            .prompt(sessionID: session.id, text: PushPlugin.setupPrompt, delivery: .steer)
        return session
    }
}
