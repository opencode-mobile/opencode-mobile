import Foundation

/// Which sessions below the open one count as running subagents, as the official desktop app
/// (`running_subagents`) and TUI (`busyCounts`) count them: a descendant whose own run is
/// active, or that owns, itself or through a session below it, a running background job.
public nonisolated struct RunningSubagentTree: Equatable, Sendable {
    /// Parent levels walked, as in the official desktop app.
    public static let maxDepth = 32

    /// The running subagents. The open session itself is never one.
    public let running: Set<String>
    /// Sessions whose parent must be read before `running` can be complete.
    public let unknown: Set<String>
    /// The given parents, plus the ones subagent jobs name: those need no session read.
    public let parents: [String: String?]

    /// `parents` holds a parent per session the app knows; a nil value is a session without one.
    public init(openSessionID: String, jobs: [RunningJob], busySessionIDs: Set<String>, parents known: [String: String?]) {
        var parents: [String: String?] = [:]
        for job in jobs {
            if let child = job.childSessionID { parents.updateValue(job.sessionID, forKey: child) }
        }
        parents.merge(known) { _, read in read }

        /// The session and its known parents, stopping below the open session.
        func walk(_ sessionID: String) -> [String] {
            var path: [String] = []
            var current: String? = sessionID
            while let id = current, id != openSessionID, path.count < Self.maxDepth, !path.contains(id) {
                path.append(id)
                current = parents[id] ?? nil
            }
            return path
        }
        /// The walk, or nothing when it does not lead to the open session (as far as known).
        func pathBelowOpenSession(_ sessionID: String) -> [String] {
            let path = walk(sessionID)
            guard let top = path.last, (parents[top] ?? nil) == openSessionID else { return [] }
            return path
        }

        var running: Set<String> = []
        for job in jobs { running.formUnion(pathBelowOpenSession(job.workSessionID)) }
        for id in busySessionIDs where !pathBelowOpenSession(id).isEmpty { running.insert(id) }
        let sources = busySessionIDs.union(jobs.map(\.workSessionID))
        self.running = running
        self.unknown = Set(sources.compactMap { source in
            walk(source).last.flatMap { parents.index(forKey: $0) == nil ? $0 : nil }
        })
        self.parents = parents
    }
}
