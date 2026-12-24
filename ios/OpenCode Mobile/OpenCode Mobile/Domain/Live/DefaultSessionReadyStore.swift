import Foundation

@MainActor
final class DefaultSessionReadyStore: SessionReadyStore {
    static let readyTTLMs: Double = 24 * 60 * 60 * 1000
    private static let maxPendingReadMarks = 512

    private final class DirectoryHandle {
        var continuations: [UUID: AsyncStream<Set<String>>.Continuation] = [:]
        var statusTask: Task<Void, Never>?
        var previousTypes: [String: String?] = [:]
    }

    private struct ReadyRecord {
        var directory: String
        var readyAtEpochMs: Double
    }

    private struct WatchRecord {
        var directory: String
        var watchedAtEpochMs: Double
        /// focused-status-event watches are speculative; do not idle-catch-up from them.
        var allowIdleCatchUp: Bool
    }

    private let sessionStatusLiveStore: any SessionStatusLiveStore
    private let eventStream: any ForegroundEventStream
    private let persistence: any SessionReadyPersistence
    private let clock: any SessionReadyClock

    private var watched: [String: WatchRecord] = [:]
    private var ready: [String: ReadyRecord] = [:]
    private var currentProfileID = ""
    private var focusedSessionID: String?
    private var focusedDirectory: String?
    private var handles: [String: DirectoryHandle] = [:]
    private var eventTask: Task<Void, Never>?
    /// Sessions a Home Mark as read cleared, by the mark that cleared them, until Session Chat
    /// opens them. Undo restores only marks still listed here, so opening a session and leaving
    /// it again keeps it read. Bounded; the oldest marks drop first and their Undo does nothing.
    private var pendingReadMarks: [String: UInt64] = [:]
    private var readMarkGeneration: UInt64 = 0

    init(
        sessionStatusLiveStore: any SessionStatusLiveStore,
        eventStream: any ForegroundEventStream,
        persistence: any SessionReadyPersistence = InMemorySessionReadyPersistence(),
        clock: any SessionReadyClock = SystemSessionReadyClock()
    ) {
        self.sessionStatusLiveStore = sessionStatusLiveStore
        self.eventStream = eventStream
        self.persistence = persistence
        self.clock = clock
        loadPersisted()
        for directory in Set(watched.values.map(\.directory)) {
            let handle = handles[directory] ?? DirectoryHandle()
            handles[directory] = handle
            ensureStatusObservation(directory: directory, handle: handle)
        }
        eventTask = Task.detached { [weak self, eventStream] in
            let store = self
            for await event in eventStream.events() {
                // Filter off-main; only control events hop to the Ready store.
                switch event.type {
                case "session.status", "session.idle", "stream.reconnected", "server.connected":
                    break
                default:
                    continue
                }
                await MainActor.run {
                    store?.onEvent(type: event.type, sessionID: event.sessionID)
                }
            }
        }
    }

    func observeReadyIds(directory: String) -> AsyncStream<Set<String>> {
        let pruned = pruneExpired()
        for dir in pruned {
            publishReady(directory: dir, prune: false)
        }
        let handle = handles[directory] ?? DirectoryHandle()
        handles[directory] = handle
        ensureStatusObservation(directory: directory, handle: handle)

        return AsyncStream { [weak self] continuation in
            guard let self else {
                continuation.finish()
                return
            }
            let id = UUID()
            handle.continuations[id] = continuation
            continuation.yield(self.readyIds(for: directory))
            continuation.onTermination = { @Sendable _ in
                Task { @MainActor [weak self] in
                    self?.handles[directory]?.continuations.removeValue(forKey: id)
                }
            }
        }
    }

    func notifyPromptSent(sessionID: String, directory: String) {
        startWatch(sessionID: sessionID, directory: directory, reason: "prompt")
        let handle = handles[directory] ?? DirectoryHandle()
        handles[directory] = handle
        ensureStatusObservation(directory: directory, handle: handle)
    }

    func setFocusedSession(sessionID: String?, directory: String?) {
        if sessionID == nil {
            armLeaveWhileBusy()
            let priorID = focusedSessionID
            focusedSessionID = nil
            focusedDirectory = nil
            if let priorID {
                DiagnosticLog.info(.session, "focus cleared session=\(priorID)")
            }
            return
        }

        guard let sessionID else { return }
        if focusedSessionID != sessionID {
            // Moving straight to another session (child, parent, fork) leaves the prior one
            // just like navigating away from it.
            armLeaveWhileBusy()
        }
        focusedSessionID = sessionID
        focusedDirectory = directory
        pendingReadMarks.removeValue(forKey: sessionID)
        // Opening Session Chat acknowledges Ready. Drop Ready and any leftover watch so
        // idle catch-up cannot immediately re-stamp Ready after a focused session.status
        // arms a speculative watch.
        let readyRecord = ready.removeValue(forKey: sessionID)
        let watchRecord = watched.removeValue(forKey: sessionID)
        if readyRecord != nil || watchRecord != nil {
            if readyRecord != nil {
                DiagnosticLog.info(.session, "ready cleared on focus session=\(sessionID)")
            }
            if watchRecord != nil {
                DiagnosticLog.info(.session, "watch cleared on focus session=\(sessionID)")
            }
            persistState()
            publishReady(directory: readyRecord?.directory ?? watchRecord?.directory)
        }
        if let directory {
            let handle = handles[directory] ?? DirectoryHandle()
            handles[directory] = handle
            let previous = handle.previousTypes[sessionID] ?? nil
            if !previous.isBusyOrRetry {
                handle.previousTypes[sessionID] = "idle"
            }
            ensureStatusObservation(directory: directory, handle: handle)
        }
    }

    func releaseFocusedSession(sessionID: String) {
        guard focusedSessionID == sessionID else {
            if let focusedSessionID {
                DiagnosticLog.info(.session, "focus release ignored session=\(sessionID) focused=\(focusedSessionID)")
            }
            return
        }
        setFocusedSession(sessionID: nil, directory: nil)
    }

    func markRead(sessionIDs: [String]) -> SessionReadyMarks {
        readMarkGeneration += 1
        let generation = readMarkGeneration
        var seen: Set<String> = []
        var records: [SessionReadyMarks.Record] = []
        for sessionID in sessionIDs where seen.insert(sessionID).inserted {
            guard let record = ready.removeValue(forKey: sessionID) else { continue }
            records.append(SessionReadyMarks.Record(sessionID: sessionID, directory: record.directory, readyAtEpochMs: record.readyAtEpochMs))
            pendingReadMarks[sessionID] = generation
        }
        trimPendingReadMarks()
        if !records.isEmpty {
            persistState()
            for directory in Set(records.map(\.directory)) {
                publishReady(directory: directory)
            }
        }
        DiagnosticLog.info(.session, "ready marked read requested=\(sessionIDs.count) cleared=\(records.count)")
        return SessionReadyMarks(profileID: currentProfileID, records: records, generation: generation)
    }

    /// Generations only grow, so the smallest ones are the oldest marks.
    private func trimPendingReadMarks() {
        let excess = pendingReadMarks.count - Self.maxPendingReadMarks
        guard excess > 0 else { return }
        for (sessionID, _) in pendingReadMarks.sorted(by: { $0.value < $1.value }).prefix(excess) {
            pendingReadMarks.removeValue(forKey: sessionID)
        }
    }

    @discardableResult
    func restoreRead(_ marks: SessionReadyMarks) -> Int {
        guard !marks.records.isEmpty else { return 0 }
        guard marks.profileID == currentProfileID else {
            DiagnosticLog.info(.session, "ready restore skipped count=\(marks.records.count) reason=other-profile")
            return 0
        }
        let now = clock.nowEpochMs()
        // Opened since (even if closed again), marked again, watching a new run, or expired:
        // the read stands.
        let restored = marks.records.filter { mark in
            pendingReadMarks[mark.sessionID] == marks.generation
                && mark.sessionID != focusedSessionID
                && ready[mark.sessionID] == nil
                && watched[mark.sessionID] == nil
                && now - mark.readyAtEpochMs < Self.readyTTLMs
        }
        for mark in marks.records where pendingReadMarks[mark.sessionID] == marks.generation {
            pendingReadMarks.removeValue(forKey: mark.sessionID)
        }
        for mark in restored {
            ready[mark.sessionID] = ReadyRecord(directory: mark.directory, readyAtEpochMs: mark.readyAtEpochMs)
        }
        if !restored.isEmpty {
            persistState()
            for directory in Set(restored.map(\.directory)) {
                publishReady(directory: directory)
            }
        }
        DiagnosticLog.info(.session, "ready restored requested=\(marks.records.count) restored=\(restored.count)")
        return restored.count
    }

    private func armLeaveWhileBusy() {
        guard let priorID = focusedSessionID, let priorDirectory = focusedDirectory else { return }
        let type = handles[priorDirectory]?.previousTypes[priorID] ?? nil
        if type.isBusyOrRetry {
            startWatch(sessionID: priorID, directory: priorDirectory, reason: "leave-while-busy")
        }
    }

    func bindProfile(profileID: String?) {
        let next = profileID ?? ""
        if next == currentProfileID { return }
        let migrateUnscoped = currentProfileID.isEmpty && !next.isEmpty && (!ready.isEmpty || !watched.isEmpty)
        if migrateUnscoped {
            currentProfileID = next
            persistState()
            focusedSessionID = nil
            focusedDirectory = nil
            for handle in handles.values {
                handle.previousTypes.removeAll()
            }
            DiagnosticLog.info(.session, "bindProfile migrated unscoped profile=\(next)")
            return
        }
        persistState()
        watched.removeAll()
        ready.removeAll()
        pendingReadMarks.removeAll()
        focusedSessionID = nil
        focusedDirectory = nil
        currentProfileID = next
        loadPersisted()
        for (directory, handle) in handles {
            handle.previousTypes.removeAll()
            cancelStatusObservation(handle: handle)
            publishReady(directory: directory, handle: handle, prune: false)
        }
        var directoriesToObserve = Set(watched.values.map(\.directory))
        directoriesToObserve.formUnion(handles.filter { !$0.value.continuations.isEmpty }.keys)
        for directory in directoriesToObserve {
            let handle = handles[directory] ?? DirectoryHandle()
            handles[directory] = handle
            ensureStatusObservation(directory: directory, handle: handle)
        }
        DiagnosticLog.info(.session, 
            "bindProfile profile=\(next) ready=\(self.ready.count) watched=\(self.watched.count)"
        )
    }

    /// Drops a removed profile's Ready and watch records. When it is the bound profile the
    /// memory goes too, or the next bind would write them back.
    func forgetProfile(profileID: String) {
        if profileID == currentProfileID {
            watched.removeAll()
            ready.removeAll()
            pendingReadMarks.removeAll()
            focusedSessionID = nil
            focusedDirectory = nil
            for (directory, handle) in handles {
                handle.previousTypes.removeAll()
                publishReady(directory: directory, handle: handle, prune: false)
            }
        }
        let stored = persistence.load()
        persistence.save(SessionReadyPersistedState(
            ready: stored.ready.filter { $0.profileID != profileID },
            watched: stored.watched.filter { $0.profileID != profileID }
        ))
    }

    func clearCache() {
        watched.removeAll()
        ready.removeAll()
        pendingReadMarks.removeAll()
        focusedSessionID = nil
        focusedDirectory = nil
        persistence.save(SessionReadyPersistedState())
        for (directory, handle) in handles {
            handle.previousTypes.removeAll()
            cancelStatusObservation(handle: handle)
            publishReady(directory: directory, handle: handle, prune: false)
        }
        for (directory, handle) in handles where !handle.continuations.isEmpty {
            ensureStatusObservation(directory: directory, handle: handle)
        }
        DiagnosticLog.info(.session, "clearCache")
    }

    private func onEvent(type: String, sessionID: String?) {
        guard let sessionID else { return }
        switch type {
        case "session.status":
            guard sessionID == focusedSessionID, let directory = focusedDirectory else { return }
            startWatch(sessionID: sessionID, directory: directory, reason: "focused-status-event")
            let handle = handles[directory] ?? DirectoryHandle()
            handles[directory] = handle
            ensureStatusObservation(directory: directory, handle: handle)
        case "session.idle":
            guard let directory = watched[sessionID]?.directory else { return }
            _ = handleIdle(sessionID: sessionID, directory: directory, markPreviousIdle: true)
        default:
            break
        }
    }

    private func ensureStatusObservation(directory: String, handle: DirectoryHandle) {
        guard handle.statusTask == nil else { return }
        handle.statusTask = Task { [weak self] in
            guard let self else { return }
            for await snapshot in self.sessionStatusLiveStore.observeActivity(directory: directory) {
                // A snapshot already on its way when the profile changed belongs to the old server.
                guard !Task.isCancelled else { return }
                self.onActivity(directory: directory, snapshot: snapshot)
            }
            guard !Task.isCancelled else { return }
            self.restartStatusObservation(directory: directory)
        }
    }

    private func cancelStatusObservation(handle: DirectoryHandle) {
        handle.statusTask?.cancel()
        handle.statusTask = nil
    }

    private func restartStatusObservation(directory: String) {
        guard let handle = handles[directory] else { return }
        handle.statusTask = nil
        handle.previousTypes.removeAll()
        ensureStatusObservation(directory: directory, handle: handle)
    }

    private func onActivity(directory: String, snapshot: SessionActivitySnapshot) {
        let pruned = pruneExpired()
        for dir in pruned where dir != directory {
            publishReady(directory: dir, prune: false)
        }
        guard let handle = handles[directory] else { return }
        let watchedIDs = Set(watched.compactMap { id, record in record.directory == directory ? id : nil })
        let sessionIDs = Set(handle.previousTypes.keys).union(snapshot.entries.keys).union(watchedIDs)
        var readyChanged = false

        for sessionID in sessionIDs {
            let isBusy = snapshot.entries[sessionID]?.activity.isBusy == true
            let isIdle = snapshot.seeded && !isBusy
            let prev = handle.previousTypes[sessionID] ?? nil
            let wasBusy = prev.isBusyOrRetry
            let firstSighting = watched[sessionID]?.directory == directory &&
                !handle.previousTypes.keys.contains(sessionID)

            if sessionID == focusedSessionID,
               directory == focusedDirectory,
               isBusy
            {
                startWatch(sessionID: sessionID, directory: directory, reason: "focused-busy")
            }

            if watched[sessionID]?.directory == directory {
                let watch = watched[sessionID]
                let becameIdle = wasBusy && isIdle
                let restoredAlreadyIdle = firstSighting && isIdle && (watch?.allowIdleCatchUp == true)
                if becameIdle || restoredAlreadyIdle {
                    if handleIdle(sessionID: sessionID, directory: directory, markPreviousIdle: false) {
                        readyChanged = true
                    }
                }
            }

            if let activity = snapshot.entries[sessionID]?.activity, activity.isBusy {
                handle.previousTypes[sessionID] = activity == .running ? "busy" : "retry"
            } else if snapshot.seeded {
                handle.previousTypes.removeValue(forKey: sessionID)
            }
        }

        if readyChanged {
            publishReady(directory: directory, handle: handle)
        }
    }

    @discardableResult
    private func startWatch(sessionID: String, directory: String, reason: String) -> Bool {
        if watched[sessionID]?.directory == directory { return false }
        // focused-status-event is speculative (type unknown before debounce). It must not
        // use restoredAlreadyIdle catch-up, or opening an idle Ready session can re-arm
        // Ready after leave when the status map still omits idle rows.
        let allowIdleCatchUp = reason != "focused-status-event"
        watched[sessionID] = WatchRecord(
            directory: directory,
            watchedAtEpochMs: clock.nowEpochMs(),
            allowIdleCatchUp: allowIdleCatchUp
        )
        DiagnosticLog.info(.session, 
            "watch started reason=\(reason) session=\(sessionID) directory=\(DiagnosticLogPath.token(directory))"
        )
        persistState()
        return true
    }

    @discardableResult
    private func handleIdle(sessionID: String, directory: String, markPreviousIdle: Bool) -> Bool {
        guard watched[sessionID]?.directory == directory else { return false }
        watched.removeValue(forKey: sessionID)
        if markPreviousIdle {
            let handle = handles[directory] ?? DirectoryHandle()
            handles[directory] = handle
            handle.previousTypes[sessionID] = "idle"
        }
        if sessionID == focusedSessionID {
            persistState()
            DiagnosticLog.info(.session, 
                "idle handled outcome=suppressed-open session=\(sessionID) directory=\(DiagnosticLogPath.token(directory))"
            )
            return false
        }
        ready[sessionID] = ReadyRecord(directory: directory, readyAtEpochMs: clock.nowEpochMs())
        DiagnosticLog.info(.session, 
            "idle handled outcome=ready session=\(sessionID) directory=\(DiagnosticLogPath.token(directory))"
        )
        persistState()
        publishReady(directory: directory)
        return true
    }

    private func loadPersisted() {
        let now = clock.nowEpochMs()
        let state = persistence.load()
        var pruned = false
        for entry in state.ready {
            if entry.profileID != currentProfileID { continue }
            if now - entry.atEpochMs >= Self.readyTTLMs {
                pruned = true
                continue
            }
            ready[entry.sessionID] = ReadyRecord(
                directory: entry.directory,
                readyAtEpochMs: entry.atEpochMs
            )
        }
        for entry in state.watched {
            if entry.profileID != currentProfileID { continue }
            if now - entry.atEpochMs >= Self.readyTTLMs {
                pruned = true
                continue
            }
            if ready[entry.sessionID] != nil { continue }
            watched[entry.sessionID] = WatchRecord(
                directory: entry.directory,
                watchedAtEpochMs: entry.atEpochMs,
                allowIdleCatchUp: true
            )
        }
        if pruned || !ready.isEmpty || !watched.isEmpty {
            persistState()
        }
        if !ready.isEmpty {
            DiagnosticLog.info(.session, "loaded persisted ready count=\(self.ready.count)")
        }
        if !watched.isEmpty {
            DiagnosticLog.info(.session, "loaded persisted watched count=\(self.watched.count)")
        }
    }

    @discardableResult
    private func pruneExpired() -> Set<String> {
        let now = clock.nowEpochMs()
        let expiredReady = ready.filter { now - $0.value.readyAtEpochMs >= Self.readyTTLMs }.map(\.key)
        let expiredWatched = watched.filter { now - $0.value.watchedAtEpochMs >= Self.readyTTLMs }.map(\.key)
        guard !expiredReady.isEmpty || !expiredWatched.isEmpty else { return [] }
        var directories = Set<String>()
        for sessionID in expiredReady {
            if let record = ready.removeValue(forKey: sessionID) {
                directories.insert(record.directory)
                DiagnosticLog.info(.session, "ready expired session=\(sessionID)")
            }
        }
        for sessionID in expiredWatched {
            if let record = watched.removeValue(forKey: sessionID) {
                directories.insert(record.directory)
                DiagnosticLog.info(.session, "watch expired session=\(sessionID)")
            }
        }
        persistState()
        return directories
    }

    private func persistState() {
        let now = clock.nowEpochMs()
        let stored = persistence.load()
        let otherReady = stored.ready.filter {
            $0.profileID != currentProfileID && now - $0.atEpochMs < Self.readyTTLMs
        }
        let otherWatched = stored.watched.filter {
            $0.profileID != currentProfileID && now - $0.atEpochMs < Self.readyTTLMs
        }
        let state = SessionReadyPersistedState(
            ready: otherReady + ready.map { sessionID, record in
                SessionReadyPersistedEntry(
                    sessionID: sessionID,
                    directory: record.directory,
                    atEpochMs: record.readyAtEpochMs,
                    profileID: currentProfileID
                )
            },
            watched: otherWatched + watched.map { sessionID, record in
                SessionReadyPersistedEntry(
                    sessionID: sessionID,
                    directory: record.directory,
                    atEpochMs: record.watchedAtEpochMs,
                    profileID: currentProfileID
                )
            }
        )
        persistence.save(state)
    }

    private func readyIds(for directory: String) -> Set<String> {
        Set(ready.compactMap { id, record in record.directory == directory ? id : nil })
    }

    private func publishReady(directory: String?, handle: DirectoryHandle? = nil, prune: Bool = true) {
        if prune {
            let pruned = pruneExpired()
            for dir in pruned where dir != directory {
                publishReady(directory: dir, prune: false)
            }
        }
        if let directory {
            let target = handle ?? handles[directory]
            let ids = readyIds(for: directory)
            target?.continuations.values.forEach { $0.yield(ids) }
            return
        }
        for (dir, dirHandle) in handles {
            let ids = readyIds(for: dir)
            dirHandle.continuations.values.forEach { $0.yield(ids) }
        }
    }
}

private extension Optional where Wrapped == String {
    var isBusyOrRetry: Bool {
        self == "busy" || self == "retry"
    }
}
