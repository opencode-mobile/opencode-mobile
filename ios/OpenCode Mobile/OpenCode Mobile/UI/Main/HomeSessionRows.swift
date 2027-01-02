import Foundation

/// Everything one Home section's rows are built from. Plain values, so the build runs off the
/// main actor.
nonisolated struct HomeSessionRowsInput: Sendable {
    /// Added path the section lists.
    let worktree: String
    /// The loaded window. An older server can include children and archived rows; they are skipped.
    let sessions: [Session]
    /// Nil until the status store emitted for this directory.
    let activity: SessionActivitySnapshot?
    let readyIDs: Set<String>
    let ancestry: SessionAncestryMap
    /// Project whose every worktree the directory lists (v2 repositories). A busy root outside the
    /// window joins the section when it is in this project or in `worktree` itself.
    var projectID: String? = nil
    /// v2: unread Done / Failed / Stopped come from the server. v1 uses the local Ready ids.
    let readsServerUnread: Bool
    /// Sessions with a pending permission or question in this directory (#1217). A child's
    /// marks its root.
    var pendingInputSessionIDs: Set<String> = []
}

nonisolated struct HomeSessionRowsResult: Sendable, Equatable {
    let items: [SessionListItem]
    /// Busy sessions whose root is not known; resolving them may mark or add a row.
    let unresolvedBusyIDs: [String]
    /// Sessions with a pending permission or question whose root is not known; resolving them may
    /// mark or add a row (#1217).
    var unresolvedPendingInputIDs: [String] = []
    /// Root of each busy sub-session, remembered for the next cached paint.
    var busyRoots: [String: String] = [:]

    /// Every id whose root Home should look up.
    var unresolvedIDs: [String] {
        var seen: Set<String> = []
        return (unresolvedBusyIDs + unresolvedPendingInputIDs).filter { seen.insert($0).inserted }
    }
}

/// Home rows of one section: the window's roots, newest first, each showing its own activity or a
/// busier descendant's, plus busy roots that are outside the window. Costs O(window + busy × depth).
nonisolated enum HomeSessionRows {
    static func build(_ input: HomeSessionRowsInput) -> HomeSessionRowsResult {
        var roots = input.sessions.filter { $0.parentID == nil && !$0.isArchived }
        let rootIDs = Set(roots.map(\.id))
        let rollup = input.activity?.homeActivityRollup { id in
            input.ancestry.root(of: id, loadedRoots: rootIDs)
        } ?? HomeActivityRollup()
        // Pending requests mark their root; a root outside the window joins like a busy one, and
        // an id whose ancestry is not known yet goes to the same lookup as busy children.
        var needsInputRoots: Set<String> = []
        var unresolvedPendingInputIDs: [String] = []
        for id in input.pendingInputSessionIDs.sorted() {
            if let root = rootIDs.contains(id) ? id : input.ancestry.root(of: id, loadedRoots: rootIDs) {
                needsInputRoots.insert(root)
            } else if input.ancestry.firstUnknown(from: id, loadedRoots: rootIDs) != nil {
                unresolvedPendingInputIDs.append(id)
            }
        }
        let worktree = ServerPathPolicy.canonical(input.worktree)
        let joiningRootIDs = Set(rollup.sourceByRoot.keys).union(needsInputRoots).subtracting(rootIDs)
        for rootID in joiningRootIDs.sorted() {
            guard let root = input.ancestry.sessions[rootID], root.parentID == nil, !root.isArchived else { continue }
            let inDirectory = root.directory.map { ServerPathPolicy.canonical($0) == worktree } ?? false
            let inProject = input.projectID != nil && root.projectID == input.projectID
            if inDirectory || inProject {
                roots.append(root)
            }
        }
        roots.sort { ($0.updatedAtEpochMs ?? 0) > ($1.updatedAtEpochMs ?? 0) }
        let adapter = SessionDomainAdapter()
        let seeded = input.activity?.seeded == true
        let items = roots.map { session in
            let sourceID = rollup.sourceByRoot[session.id] ?? session.id
            let busyStatus = input.activity?.busyStatus(for: sourceID)
            let outcome = unreadOutcome(
                session,
                seeded: seeded,
                knownBusy: busyStatus != nil,
                readsServerUnread: input.readsServerUnread
            )
            var item = adapter.listItem(
                from: session,
                worktree: input.worktree,
                busyStatus: busyStatus,
                isReady: !input.readsServerUnread && seeded && input.readyIDs.contains(session.id),
                unreadOutcome: outcome,
                statusIsStale: input.activity?.statusIsStale(for: sourceID) ?? false
            )
            item.needsInput = needsInputRoots.contains(session.id)
            item.finishedAtEpochMs = outcome == nil ? nil : session.idleAtEpochMs
            return item
        }
        return HomeSessionRowsResult(
            items: items,
            unresolvedBusyIDs: rollup.unresolved,
            unresolvedPendingInputIDs: unresolvedPendingInputIDs,
            busyRoots: rollup.rootByDescendant
        )
    }

    /// The server's read state on the session decides Done/Failed, also before status is seeded,
    /// so Recent keeps its members from the first (cached) paint. Until then a session status
    /// already knows to be running again shows Running instead; either way it stays in Recent.
    /// A missing outcome (older v2 server) reads as succeeded.
    private static func unreadOutcome(
        _ session: Session,
        seeded: Bool,
        knownBusy: Bool,
        readsServerUnread: Bool
    ) -> SessionIdleOutcome? {
        guard readsServerUnread, session.isServerUnread, seeded || !knownBusy else { return nil }
        return session.idleOutcome ?? .succeeded
    }
}
