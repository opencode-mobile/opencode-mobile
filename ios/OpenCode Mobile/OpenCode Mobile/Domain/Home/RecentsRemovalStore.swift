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

/// Sessions removed from Recents on this device, per Connection Profile (#1217). No server call.
///
/// A removed session comes back when its `time.updated` moves past the stored value, it becomes
/// Running or Retrying, it newly needs input, it finishes unseen after the removal, or the user
/// opens it. A session removed while running stays out until that run ends or needs input; one
/// removed while it needs input stays out until a new need for input or a finish. Entries are
/// dropped once their session is outside the window and not attention, and the store keeps at
/// most ``capacity`` per profile.
@MainActor
final class RecentsRemovalStore {
    static let capacity = 500

    /// Removals of the bound profile, by session id.
    private(set) var removals: [String: RecentsRemoval] = [:]

    private let persistence: any RecentsRemovalPersistence
    private var profileKey: String?
    /// What each removed session looked like when last seen: becoming busy, unseen, or needing
    /// input after this brings it back. In memory only; after a relaunch the first sighting is
    /// the baseline.
    private var lastSeen: [String: Sighting] = [:]

    private struct Sighting: Equatable {
        let isBusy: Bool
        let isUnseen: Bool
        let needsInput: Bool

        init(_ candidate: RecentsCandidate) {
            isBusy = candidate.isBusy
            isUnseen = candidate.isUnseen
            needsInput = candidate.needsInput
        }
    }

    init(persistence: any RecentsRemovalPersistence = UserDefaultsRecentsRemovalPersistence()) {
        self.persistence = persistence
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
    }

    func isRemoved(_ sessionId: String) -> Bool {
        removals[sessionId] != nil
    }

    /// Removes the session from Recents now, even while it runs, and returns the removal it
    /// replaced, for Undo. Without a bound profile the removal is kept in memory only, until a
    /// profile is bound.
    @discardableResult
    func remove(_ candidate: RecentsCandidate, nowEpochMs: Int64) -> RecentsRemoval? {
        let replaced = removals[candidate.id]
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
        guard let replaced else {
            restore(sessionId)
            return
        }
        removals[sessionId] = replaced
        trimToCapacity()
        save()
    }

    /// Show in Recents, or the user opened the session. False when it was not removed.
    @discardableResult
    func restore(_ sessionId: String) -> Bool {
        guard removals.removeValue(forKey: sessionId) != nil else { return false }
        lastSeen[sessionId] = nil
        save()
        return true
    }

    /// Applies the return and prune rules to the sessions Home lists now. Returns true when an
    /// entry changed.
    @discardableResult
    func reconcile(_ candidates: [RecentsCandidate], windowHours: Int, nowEpochMs: Int64) -> Bool {
        guard !removals.isEmpty else { return false }
        let cutoff = RecentWindow.cutoffEpochMs(windowHours: windowHours, nowEpochMs: nowEpochMs)
        let byId = Dictionary(candidates.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        var next: [String: RecentsRemoval] = [:]
        for (id, removal) in removals {
            if let kept = Self.reconciled(removal, current: byId[id], lastSeen: lastSeen[id], cutoff: cutoff) {
                next[id] = kept
            }
            if let current = byId[id] {
                lastSeen[id] = Sighting(current)
            }
        }
        lastSeen = lastSeen.filter { next[$0.key] != nil }
        guard next != removals else { return false }
        removals = next
        save()
        return true
    }

    /// The entry to keep for `removal`, or nil when the session came back or the entry is stale.
    private static func reconciled(
        _ removal: RecentsRemoval,
        current: RecentsCandidate?,
        lastSeen: Sighting?,
        cutoff: Int64
    ) -> RecentsRemoval? {
        let removedBeforeWindow = removal.removedAtMs < cutoff
        guard let current else {
            // Not listed (archived, deleted, or older than the loaded window): stale once both the
            // session and the removal are outside the window.
            return removedBeforeWindow && (removal.updatedAtMs ?? Int64.min) < cutoff ? nil : removal
        }
        let previous = lastSeen ?? Sighting(current)
        if current.isBusy, !previous.isBusy { return nil }
        if current.needsInput, !previous.needsInput { return nil }
        // Without a finish time (v1), only a finish seen happening counts. With one, the finish
        // time decides (``RecentsMembership/hasReturned(_:removal:)``).
        if current.finishedAtEpochMs == nil, current.isUnseen, !previous.isUnseen { return nil }
        // The run it was removed in (or a later one) ended: it returns whether or not the finish
        // moved `time.updated` or left it unseen (v2 may mark it seen elsewhere).
        if previous.isBusy, !current.isBusy { return nil }
        var kept = removal
        if current.isBusy, previous.isBusy, let updated = current.updatedAtEpochMs {
            // Still the run it was removed in: its own updates do not bring it back.
            kept.updatedAtMs = max(kept.updatedAtMs ?? Int64.min, updated)
        }
        if RecentsMembership.hasReturned(current, removal: kept) { return nil }
        // Out of the window and not attention: Recent would not list it anyway. A removal made
        // inside the window is kept for one window, so widening the window soon after does not
        // bring the session back.
        if !current.isAttention, (current.updatedAtEpochMs ?? Int64.min) < cutoff, removedBeforeWindow {
            return nil
        }
        return kept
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
