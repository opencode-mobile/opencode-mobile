import Foundation
import os

/// Agent-run shells of the open session, whatever the server protocol. See `AgentShellRemote`.
nonisolated protocol AgentShellRepository: AgentShellRemote {
    /// The session's shells last seen running since the app launched, so a reopened session
    /// starts with them while the server's list loads.
    func lastSeenRunning(sessionID: String) -> [AgentShell]
    func noteSeen(_ shells: [AgentShell], sessionID: String)
}

nonisolated extension AgentShellRepository {
    func lastSeenRunning(sessionID _: String) -> [AgentShell] { [] }
    func noteSeen(_: [AgentShell], sessionID _: String) {}
}

/// Running shells per session, in memory only, for the sessions seen most recently.
nonisolated final class RunningShellMemory: Sendable {
    static let maxSessions = 32

    /// Oldest first.
    private let entries = OSAllocatedUnfairLock(initialState: [(sessionID: String, shells: [AgentShell])]())

    func running(sessionID: String) -> [AgentShell] {
        entries.withLock { $0.first { $0.sessionID == sessionID }?.shells ?? [] }
    }

    func note(_ shells: [AgentShell], sessionID: String) {
        let running = shells.filter(\.status.isRunning)
        entries.withLock { entries in
            entries.removeAll { $0.sessionID == sessionID }
            guard !running.isEmpty else { return }
            entries.append((sessionID, running))
            entries.removeFirst(max(0, entries.count - Self.maxSessions))
        }
    }
}

nonisolated struct DefaultAgentShellRepository: AgentShellRepository {
    private let remote: ProtocolSelectedAgentShellRemote
    private let memory = RunningShellMemory()

    init(
        api: ShellAPIClient,
        eventStream: any ForegroundEventStream,
        activeConnectionManager: ActiveConnectionManager?
    ) {
        self.init(
            v1: V1AgentShellRemote(),
            v2: V2AgentShellRemote(api: api, eventStream: eventStream),
            activeConnectionManager: activeConnectionManager,
            eventStream: eventStream
        )
    }

    init(
        v1: any AgentShellRemote,
        v2: any AgentShellRemote,
        activeConnectionManager: ActiveConnectionManager?,
        eventStream: (any ForegroundEventStream)? = nil
    ) {
        self.remote = ProtocolSelectedAgentShellRemote(
            v1: v1,
            v2: v2,
            activeConnectionManager: activeConnectionManager,
            eventStream: eventStream
        )
    }

    func lastSeenRunning(sessionID: String) -> [AgentShell] {
        memory.running(sessionID: sessionID)
    }

    func noteSeen(_ shells: [AgentShell], sessionID: String) {
        memory.note(shells, sessionID: sessionID)
    }

    func shells(sessionID: String, directory: String, transcript: @escaping AgentShellTranscript) -> AsyncStream<[AgentShell]> {
        remote.shells(sessionID: sessionID, directory: directory, transcript: transcript)
    }

    func output(shell: AgentShell, directory: String, transcript: @escaping AgentShellTranscript) -> AsyncStream<AgentShellOutput> {
        remote.output(shell: shell, directory: directory, transcript: transcript)
    }

    func stop(shell: AgentShell, directory: String) async throws {
        try await remote.stop(shell: shell, directory: directory)
    }
}

/// No shells: previews, the playground, and tests that do not exercise them.
nonisolated struct UnavailableAgentShellRepository: AgentShellRepository {
    private let remote = UnavailableAgentShellRemote()

    func shells(sessionID: String, directory: String, transcript: @escaping AgentShellTranscript) -> AsyncStream<[AgentShell]> {
        remote.shells(sessionID: sessionID, directory: directory, transcript: transcript)
    }

    func output(shell: AgentShell, directory: String, transcript: @escaping AgentShellTranscript) -> AsyncStream<AgentShellOutput> {
        remote.output(shell: shell, directory: directory, transcript: transcript)
    }

    func stop(shell: AgentShell, directory: String) async throws {
        try await remote.stop(shell: shell, directory: directory)
    }
}
