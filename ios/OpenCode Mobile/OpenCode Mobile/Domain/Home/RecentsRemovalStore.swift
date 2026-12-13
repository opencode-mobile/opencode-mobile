import Foundation

nonisolated protocol RecentsRemovalPersistence: AnyObject, Sendable {
    func load(profileKey: String) -> [RecentsRemoval]
    func save(_ removals: [RecentsRemoval], profileKey: String)
    /// Forgets one profile's removals, when the Connection Profile is deleted.
    func clear(profileKey: String)
}

nonisolated final class InMemoryRecentsRemovalPersistence: RecentsRemovalPersistence, @unchecked Sendable {
    private let lock = NSLock()
    private var byProfile: [String: [RecentsRemoval]] = [:]

    func load(profileKey: String) -> [RecentsRemoval] {
        lock.withLock { byProfile[profileKey] ?? [] }
    }

    func save(_ removals: [RecentsRemoval], profileKey: String) {
        lock.withLock { byProfile[profileKey] = removals }
    }

    func clear(profileKey: String) {
        lock.withLock { byProfile[profileKey] = nil }
    }
}

/// One JSON array per Connection Profile, next to the Ready store's state.
nonisolated final class UserDefaultsRecentsRemovalPersistence: RecentsRemovalPersistence, @unchecked Sendable {
    private let defaults: UserDefaults
    private static let keyPrefix = "recents_removals."

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
    }

    func load(profileKey: String) -> [RecentsRemoval] {
        guard let data = defaults.data(forKey: Self.keyPrefix + profileKey) else { return [] }
        do {
            return try JSONDecoder().decode([RecentsRemoval].self, from: data)
        } catch {
            // Unreadable state only loses removals; the sessions show in Recent again.
            DiagnosticLog.warning(.session, "recents removals unreadable error=\(String(describing: type(of: error)))")
            return []
        }
    }

    func save(_ removals: [RecentsRemoval], profileKey: String) {
        let key = Self.keyPrefix + profileKey
        if removals.isEmpty {
            defaults.removeObject(forKey: key)
            return
        }
        do {
            defaults.set(try JSONEncoder().encode(removals), forKey: key)
        } catch {
            // The removals still hold in memory until the app quits.
            DiagnosticLog.warning(.session, "recents removals not saved error=\(String(describing: type(of: error)))")
        }
    }

    func clear(profileKey: String) {
        defaults.removeObject(forKey: Self.keyPrefix + profileKey)
    }
}

/// What brought a removed session back outside the return rules; `rawValue` is its log token.
enum RecentsRestoreTrigger: String {
    /// The user opened the session.
    case open
    /// Show in Recents from the session sheet.
    case show
    /// Archived or deleted: the removal is not needed any more.
    case gone
}

/// Why a removed session came back to Recent; `rawValue` is its log token.
enum RecentsReturnReason: String {
    case running
    case needsInput = "needs-input"
    case runEnded = "run-ended"
    case updated
    case finished
}

/// Sessions removed from Recents on this device, per Connection Profile (#1217). No server call.
///
/// A removed session comes back when its `time.updated` moves past the stored value, it runs
/// (Running or Retrying) or needs input, it finishes unseen after the removal, or the user opens
/// it. Only an idle session can be removed, so running or needing input since is a change after
/// the removal. Archive and delete drop the entry too.
///
/// Nothing is dropped for age or for being missing from Home's rows (#1275). Those rows are not
/// the whole truth: a server switch paints cached rows before the Done state loads, and for a
/// moment they can be another server's. Pruning on them brought removed sessions back. The store
/// keeps at most ``capacity`` per profile instead. Every change goes to the diagnostic log with
/// session ids only.
@MainActor
final class RecentsRemovalStore {
    static let capacity = 500

    /// Removals of the bound profile, by session id.
    private(set) var removals: [String: RecentsRemoval] = [:]

    private let persistence: any RecentsRemovalPersistence
    private let log: (String) -> Void
    private var profileKey: String?
    /// What each removed session looked like when last seen: a run ending, or (without a finish
    /// time) becoming unseen after this brings it back. In memory only; after a relaunch the
    /// first sighting is the baseline.
    private var lastSeen: [String: Sighting] = [:]

    private struct Sighting: Equatable {
        let isBusy: Bool
        let isUnseen: Bool

        init(_ candidate: RecentsCandidate) {
            isBusy = candidate.isBusy
            isUnseen = candidate.isUnseen
        }
    }

    init(
        persistence: any RecentsRemovalPersistence = UserDefaultsRecentsRemovalPersistence(),
        log: @escaping (String) -> Void = { DiagnosticLog.info(.session, $0) }
    ) {
        self.persistence = persistence
        self.log = log
    }

    /// The storage key of `profile`'s removals. Nil for a profile without an id, whose removals
    /// stay in memory only; the server address is never a key.
    nonisolated static func profileKey(for profile: ConnectionProfile?) -> String? {
        guard let id = profile?.id, !id.isEmpty else { return nil }
        return id
    }

    /// Drops a deleted Connection Profile's saved removals.
    nonisolated static func forget(
        profile: ConnectionProfile,
        persistence: any RecentsRemovalPersistence = UserDefaultsRecentsRemovalPersistence()
    ) {
        guard let key = profileKey(for: profile) else { return }
        persistence.clear(profileKey: key)
    }

    /// Loads `profileKey`'s removals; switching to nil (no server) clears them.
    func bind(profileKey: String?) {
        guard profileKey != self.profileKey else { return }
        self.profileKey = profileKey
        lastSeen = [:]
        removals = profileKey.map { key in
            Dictionary(persistence.load(profileKey: key).map { ($0.sessionId, $0) }, uniquingKeysWith: { _, latest in latest })
        } ?? [:]
        log("recents load profile=\(profileKey ?? "none") count=\(removals.count)")
    }

    func isRemoved(_ sessionId: String) -> Bool {
        removals[sessionId] != nil
    }

    /// Removes the session from Recents now and returns the removal it replaced, for Undo. The
    /// screen model offers this only for an idle session (``RecentsCandidate/activeReason``).
    /// Without a bound profile the removal is kept in memory only, until a profile is bound.
    @discardableResult
    func remove(_ candidate: RecentsCandidate, nowEpochMs: Int64) -> RecentsRemoval? {
        let replaced = removals[candidate.id]
        log("recents remove session=\(candidate.id) replaced=\(replaced == nil ? 0 : 1)")
        removals[candidate.id] = RecentsRemoval(
            sessionId: candidate.id,
            updatedAtMs: candidate.updatedAtEpochMs,
            removedAtMs: nowEpochMs
        )
        lastSeen[candidate.id] = Sighting(candidate)
        trimToCapacity()
        save()
        return replaced
    }

    /// Undo of ``remove(_:nowEpochMs:)``: puts back the removal it `replaced`, or brings the
    /// session back when there was none.
    func undoRemove(_ sessionId: String, replaced: RecentsRemoval?) {
        log("recents undo session=\(sessionId) replaced=\(replaced == nil ? 0 : 1)")
        guard let replaced else {
            if removals.removeValue(forKey: sessionId) != nil {
                lastSeen[sessionId] = nil
                save()
            }
            return
        }
        removals[sessionId] = replaced
        trimToCapacity()
        save()
    }

    /// Show in Recents, the user opened the session, or it was archived or deleted. False when it
    /// was not removed.
    @discardableResult
    func restore(_ sessionId: String, trigger: RecentsRestoreTrigger) -> Bool {
        guard removals.removeValue(forKey: sessionId) != nil else { return false }
        log("recents restore session=\(sessionId) trigger=\(trigger.rawValue)")
        lastSeen[sessionId] = nil
        save()
        return true
    }

    /// Applies the return rules to the sessions Home lists now. A session Home does not list keeps
    /// its removal. Returns true when an entry changed.
    @discardableResult
    func reconcile(_ candidates: [RecentsCandidate]) -> Bool {
        guard !removals.isEmpty else { return false }
        let byId = Dictionary(candidates.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        var next: [String: RecentsRemoval] = [:]
        for (id, removal) in removals {
            guard let current = byId[id] else {
                next[id] = removal
                continue
            }
            if let reason = Self.returnReason(removal, current: current, lastSeen: lastSeen[id]) {
                log("recents return session=\(id) reason=\(reason.rawValue)")
            } else {
                next[id] = removal
            }
            lastSeen[id] = Sighting(current)
        }
        lastSeen = lastSeen.filter { next[$0.key] != nil }
        guard next != removals else { return false }
        removals = next
        save()
        return true
    }

    /// Why `current` brings `removal`'s session back to Recent, or nil when it stays removed.
    private static func returnReason(
        _ removal: RecentsRemoval,
        current: RecentsCandidate,
        lastSeen: Sighting?
    ) -> RecentsReturnReason? {
        // An active session cannot be removed, so running or needing input now started after
        // the removal: it comes back, also on the first sighting after a relaunch.
        if current.isBusy { return .running }
        if current.needsInput { return .needsInput }
        let previous = lastSeen ?? Sighting(current)
        // Without a finish time (v1), only a finish seen happening counts. With one, the finish
        // time decides (``RecentsMembership/hasReturned(_:removal:)``).
        if current.finishedAtEpochMs == nil, current.isUnseen, !previous.isUnseen { return .finished }
        // A run seen ending brings it back whether or not the finish moved `time.updated` or left
        // it unseen (v2 may mark it seen elsewhere). Also covers a removal saved while the session
        // ran, before active sessions could no longer be removed.
        if previous.isBusy { return .runEnded }
        if RecentsMembership.hasReturned(current, removal: removal) {
            let movedPast = (current.updatedAtEpochMs ?? Int64.min) > (removal.updatedAtMs ?? Int64.min)
            return movedPast ? .updated : .finished
        }
        return nil
    }

    private func trimToCapacity() {
        guard removals.count > Self.capacity else { return }
        let newest = removals.values
            .sorted { $0.removedAtMs > $1.removedAtMs }
            .prefix(Self.capacity)
        removals = Dictionary(newest.map { ($0.sessionId, $0) }, uniquingKeysWith: { _, latest in latest })
    }

    private func save() {
        guard let profileKey else { return }
        persistence.save(removals.values.sorted { $0.removedAtMs < $1.removedAtMs }, profileKey: profileKey)
    }
}
