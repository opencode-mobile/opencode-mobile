import Foundation

/// v2 `GET /api/location` answers per connection and directory, shared by session lists (their
/// ``scope(connection:directory:fetch:)``) and project resolution
/// (``location(connection:directory:fetch:)``), so the app sends one location call per
/// directory and TTL. Same rules as Android's `V2LocationCache`:
///
/// - Single-flight per directory; an answer stays fresh for ``ttlMs``.
/// - A persisted scope (`seed`, the Session Cache) answers the list at once on a cold start, also
///   when project resolution seeded the entry first. It carries no location answer, so the first
///   location read loads one; that read doubles as the revalidation.
/// - On a cold start on a persisted scope, location reads (project resolution and the
///   background revalidation) wait for that directory's first list (``noteListed(directory:)``),
///   at most ``firstListWaitMs``, so no location call goes out before the first list.
/// - Only a scope derived from the location response is persisted, never a session's project.
/// - ``invalidate(directory:)`` forgets answers: connection change (the key includes the
///   connection), `worktree.updated`, manual refresh. The persisted scope stays and is revalidated.
/// - A transport failure uses the answer still known; with none it fails, so the read retries.
///   Any other failure (an older server without the route) lists the directory alone.
nonisolated final class V2LocationCache: @unchecked Sendable {
    /// Location cache TTL (10 min). Same on Android.
    static let ttlMs: Int64 = 10 * 60 * 1_000
    /// Answers kept in memory (oldest dropped first). Same on Android.
    static let maxEntries = 64
    /// `FIRST_LIST_WAIT_MS`: a location read waits at most this long for the directory's first list.
    static let firstListWaitMs = 5_000

    enum Scope: Equatable, Sendable {
        case project(String)
        case directory

        /// The persisted form: the project id, or nil for "list the directory alone".
        var projectID: String? {
            if case let .project(id) = self { return id }
            return nil
        }

        init(projectID: String?) {
            self = projectID.map { .project($0) } ?? .directory
        }
    }

    /// Reads `GET /api/location` for the directory.
    typealias Fetch = @Sendable () async throws -> V2LocationInfoDTO

    /// The server answered without a location (an older server without the route).
    struct LocationUnavailable: Error, Equatable {}

    /// The project to list for a location: nil when it has no project id or its root
    /// (canonical, else directory) is empty or "/" (non-git folders resolve to the global "/"
    /// project, which is not this folder's sessions). Same rule as Android's `listableProjectId`.
    static func listableProjectID(_ location: V2LocationInfoDTO) -> String? {
        guard let id = location.project?.id, !id.isEmpty else { return nil }
        let root = location.project?.canonical ?? location.project?.directory
        if root == nil || root?.isEmpty == true || root == "/" { return nil }
        return id
    }

    /// No answer came back: the network, a timeout, no bound connection, or cancellation.
    static func isTransport(_ error: Error) -> Bool {
        if error is URLError || error is CancellationError { return true }
        if case SessionsAPIError.noActiveConnection = error { return true }
        if case ProjectsAPIError.noActiveConnection = error { return true }
        return (error as NSError).domain == NSURLErrorDomain
    }

    private struct Key: Hashable {
        let connection: String
        let directory: String
    }

    private struct Entry {
        var scope: Scope
        /// The location answer this scope came from; nil when seeded or for a non-transport failure.
        var location: V2LocationInfoDTO?
        /// Nil for a persisted answer not yet revalidated: known, never fresh.
        var fetchedAtMs: Int64?
    }

    private let lock = NSLock()
    private let nowMs: @Sendable () -> Int64
    private let seed: @Sendable (String) async -> Scope?
    private let persist: @Sendable (String, Scope) -> Void
    private let revalidateInBackground: @Sendable (@escaping @Sendable () async -> Void) -> Void
    /// Whether the server found the directory, for each answer: connection, directory, missing.
    private let reportMissing: @Sendable (String, String, Bool) -> Void
    private let sleep: @Sendable (Int) async -> Void
    private let ttlMs: Int64
    private let maxEntries: Int
    private let firstListWaitMs: Int
    private var entries: [Key: Entry] = [:]
    /// Insertion order of `entries`, oldest first, for the bound.
    private var order: [Key] = []
    private var inFlight: [Key: Task<Entry, any Error>] = [:]
    private var revalidating: Set<Key> = []
    private var firstListGates: [Key: FirstListGate] = [:]

    init(
        nowMs: @escaping @Sendable () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1_000) },
        seed: @escaping @Sendable (String) async -> Scope? = { _ in nil },
        persist: @escaping @Sendable (String, Scope) -> Void = { _, _ in },
        revalidateInBackground: @escaping @Sendable (@escaping @Sendable () async -> Void) -> Void = { _ in },
        reportMissing: @escaping @Sendable (String, String, Bool) -> Void = { _, _, _ in },
        sleep: @escaping @Sendable (Int) async -> Void = { ms in try? await Task.sleep(for: .milliseconds(ms)) },
        ttlMs: Int64 = V2LocationCache.ttlMs,
        maxEntries: Int = V2LocationCache.maxEntries,
        firstListWaitMs: Int = V2LocationCache.firstListWaitMs
    ) {
        self.nowMs = nowMs
        self.seed = seed
        self.persist = persist
        self.revalidateInBackground = revalidateInBackground
        self.reportMissing = reportMissing
        self.sleep = sleep
        self.ttlMs = ttlMs
        self.maxEntries = maxEntries
        self.firstListWaitMs = firstListWaitMs
    }

    /// The list scope of `directory`, calling `fetch` only when no fresh answer is known.
    func scope(connection: String, directory: String, fetch: @escaping Fetch) async throws -> Scope {
        let key = Key(connection: connection, directory: directory)
        let known = lock.withLock { entries[key] }
        if let known, isFresh(known) { return known.scope }
        // A persisted scope not yet revalidated (seeded here or by project resolution) answers
        // the list; the revalidation runs after it.
        let persisted: Entry? = if let known {
            known.fetchedAtMs == nil ? known : nil
        } else {
            await seedEntry(key, directory: directory)
        }
        if let persisted {
            scheduleRevalidation(key, fetch: fetch)
            return persisted.scope
        }
        return try await load(key, fetch: fetch).scope
    }

    /// The directory's first list read (after a cold start on a persisted scope) has answered
    /// or failed: location reads held for it may go.
    func noteListed(directory: String) {
        let gates = lock.withLock { firstListGates.filter { $0.key.directory == directory }.map(\.value) }
        gates.forEach { $0.open() }
    }

    /// The whole location answer for `directory` (project resolution: Home, worktrees, Session
    /// Chat header), from the same entries as ``scope(connection:directory:fetch:)``. A seeded
    /// scope carries no answer, so this reads once, after the directory's first list.
    func location(connection: String, directory: String, fetch: @escaping Fetch) async throws -> V2LocationInfoDTO {
        let key = Key(connection: connection, directory: directory)
        let known = lock.withLock { entries[key] }
        if let known, let location = known.location, isFresh(known) { return location }
        // Cold start on a persisted scope: the directory's first list goes out first.
        if known == nil { _ = await seedEntry(key, directory: directory) }
        await awaitFirstList(key)
        guard let location = try await load(key, fetch: fetch, serves: { $0.location != nil }).location
        else { throw LocationUnavailable() }
        return location
    }

    /// Forgets `directory`'s answers, or every answer when nil. The persisted one stays and is
    /// revalidated on the next read.
    func invalidate(directory: String? = nil) {
        lock.withLock {
            if let directory {
                entries = entries.filter { $0.key.directory != directory }
            } else {
                entries.removeAll()
            }
            order.removeAll { entries[$0] == nil }
        }
    }

    private func isFresh(_ entry: Entry) -> Bool {
        guard let fetchedAt = entry.fetchedAtMs else { return false }
        return nowMs() - fetchedAt < ttlMs
    }

    /// The persisted scope as an unrevalidated entry, with a gate for the first list read.
    private func seedEntry(_ key: Key, directory: String) async -> Entry? {
        guard let persisted = await seed(directory) else { return nil }
        return lock.withLock {
            if firstListGates[key] == nil { firstListGates[key] = FirstListGate() }
            if let existing = entries[key] { return existing }
            let entry = Entry(scope: persisted, location: nil, fetchedAtMs: nil)
            rememberLocked(key, entry)
            return entry
        }
    }

    private func awaitFirstList(_ key: Key) async {
        guard let gate = lock.withLock({ firstListGates[key] }) else { return }
        await gate.wait(maxMs: firstListWaitMs, sleep: sleep)
    }

    /// Reads the location unless a fresh entry `serves` (one may have landed while the caller
    /// was suspended, e.g. seeding); a read in flight is shared.
    private func load(
        _ key: Key,
        fetch: @escaping Fetch,
        serves: (Entry) -> Bool = { _ in true }
    ) async throws -> Entry {
        let pick: (known: Entry?, task: Task<Entry, any Error>?) = lock.withLock {
            if let known = entries[key], isFresh(known), serves(known) { return (known, nil) }
            if let running = inFlight[key] { return (nil, running) }
            let running = Task { try await self.resolve(key, fetch: fetch) }
            inFlight[key] = running
            return (nil, running)
        }
        if let known = pick.known { return known }
        guard let task = pick.task else { preconditionFailure("a known entry or a read") }
        defer { lock.withLock { if inFlight[key] == task { inFlight[key] = nil } } }
        return try await task.value
    }

    private func resolve(_ key: Key, fetch: Fetch) async throws -> Entry {
        let entry: Entry
        do {
            let location = try await fetch()
            reportMissing(key.connection, key.directory, false)
            entry = Entry(scope: Scope(projectID: Self.listableProjectID(location)), location: location, fetchedAtMs: nowMs())
        } catch {
            if Self.isTransport(error) {
                if error is CancellationError { throw error }
                if let known = lock.withLock({ entries[key] }) { return known }
                throw error
            }
            if MissingFolderError.matches(error) { reportMissing(key.connection, key.directory, true) }
            // Any other answer (an older server without the route): list the directory alone.
            entry = Entry(scope: .directory, location: nil, fetchedAtMs: nowMs())
        }
        lock.withLock { rememberLocked(key, entry) }
        persist(key.directory, entry.scope)
        return entry
    }

    private func scheduleRevalidation(_ key: Key, fetch: @escaping Fetch) {
        guard lock.withLock({ revalidating.insert(key).inserted }) else { return }
        revalidateInBackground { [weak self] in
            guard let self else { return }
            await self.awaitFirstList(key)
            // Already read meanwhile (project resolution): nothing to revalidate. A failure keeps
            // the persisted answer; the next read after the TTL tries again.
            let fresh = self.lock.withLock { self.entries[key].map(self.isFresh) ?? false }
            if !fresh { _ = try? await self.load(key, fetch: fetch) }
            self.lock.withLock { _ = self.revalidating.remove(key) }
        }
    }

    private func rememberLocked(_ key: Key, _ entry: Entry) {
        if entries[key] == nil { order.append(key) }
        entries[key] = entry
        while order.count > maxEntries {
            entries.removeValue(forKey: order.removeFirst())
        }
    }
}

/// Opens once; waiters return when it opens or after their own cap, or when cancelled.
nonisolated final class FirstListGate: @unchecked Sendable {
    private let lock = NSLock()
    private var opened = false
    private var waiters: [UUID: CheckedContinuation<Void, Never>] = [:]

    var isOpen: Bool { lock.withLock { opened } }

    func open() {
        let pending = lock.withLock { () -> [CheckedContinuation<Void, Never>] in
            opened = true
            defer { waiters.removeAll() }
            return Array(waiters.values)
        }
        pending.forEach { $0.resume() }
    }

    func wait(maxMs: Int, sleep: @escaping @Sendable (Int) async -> Void) async {
        guard !isOpen else { return }
        await withTaskGroup(of: Void.self) { group in
            group.addTask { await self.waitOpen() }
            group.addTask { await sleep(maxMs) }
            await group.next()
            group.cancelAll()
        }
    }

    private func waitOpen() async {
        let id = UUID()
        await withTaskCancellationHandler {
            await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
                let resumeNow = lock.withLock { () -> Bool in
                    if opened || Task.isCancelled { return true }
                    waiters[id] = continuation
                    return false
                }
                if resumeNow { continuation.resume() }
            }
        } onCancel: {
            let waiter = lock.withLock { waiters.removeValue(forKey: id) }
            waiter?.resume()
        }
    }
}

/// One shared read for callers that arrive close together (`SHARED_READ_COLLECT_MS` window).
/// Callers that arrive while a read is in flight share ONE follow-up read, which starts when the
/// in-flight read ends; so every caller gets an answer from a read that started after its call
/// (the sync coordinator's confirm rule holds), with at most two reads per burst. Same as Android.
nonisolated final class CoalescedRead<Value: Sendable>: @unchecked Sendable {
    private final class Batch: @unchecked Sendable {
        var continuations: [CheckedContinuation<Result<Value, any Error>, Never>] = []
    }

    private let lock = NSLock()
    private let collectMs: Int
    private let sleep: @Sendable (Int) async -> Void
    /// Callers waiting for a read that has not started (the collect window or the follow-up).
    private var waiting: Batch?
    private var inFlight = false
    private var calls = 0

    init(
        /// `SHARED_READ_COLLECT_MS` (10): how long a request waits for more callers before it starts.
        collectMs: Int = 10,
        sleep: @escaping @Sendable (Int) async -> Void = { ms in try? await Task.sleep(for: .milliseconds(ms)) }
    ) {
        self.collectMs = collectMs
        self.sleep = sleep
    }

    /// Calls so far (tests wait on it).
    var callCount: Int { lock.withLock { calls } }

    func read(_ fetch: @escaping @Sendable () async throws -> Value) async throws -> Value {
        let result = await withCheckedContinuation { (continuation: CheckedContinuation<Result<Value, any Error>, Never>) in
            let (batch, startCollect) = lock.withLock { () -> (Batch, Bool) in
                calls += 1
                if let waiting {
                    waiting.continuations.append(continuation)
                    return (waiting, false)
                }
                let created = Batch()
                created.continuations.append(continuation)
                waiting = created
                // In flight: this becomes the follow-up, started when the read ends.
                return (created, !inFlight)
            }
            if startCollect {
                let collect = collectMs
                let sleep = sleep
                Task { [weak self] in
                    await sleep(collect)
                    await self?.start(batch, fetch: fetch)
                }
            }
        }
        return try result.get()
    }

    private func start(_ batch: Batch, fetch: @escaping @Sendable () async throws -> Value) async {
        lock.withLock {
            if waiting === batch { waiting = nil }
            inFlight = true
        }
        let result: Result<Value, any Error>
        do {
            result = .success(try await fetch())
        } catch {
            result = .failure(error)
        }
        let (continuations, followUp) = lock.withLock { () -> ([CheckedContinuation<Result<Value, any Error>, Never>], Batch?) in
            inFlight = false
            return (batch.continuations, waiting)
        }
        continuations.forEach { $0.resume(returning: result) }
        // Callers that came during the read share one more, which starts after all of them.
        if let followUp {
            Task { [weak self] in await self?.start(followUp, fetch: fetch) }
        }
    }
}
