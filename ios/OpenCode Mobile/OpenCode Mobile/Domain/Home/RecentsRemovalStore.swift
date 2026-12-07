import Foundation

nonisolated protocol RecentsRemovalPersistence: AnyObject, Sendable {
    func load(profileKey: String) -> [RecentsRemoval]
    func save(_ removals: [RecentsRemoval], profileKey: String)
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
            OpenCodeLog.sessionChat.warning("recents removals unreadable error=\(error.localizedDescription)")
            return []
        }
    }

    func save(_ removals: [RecentsRemoval], profileKey: String) {
        let key = Self.keyPrefix + profileKey
        if removals.isEmpty {
            defaults.removeObject(forKey: key)
            return
        }
        guard let data = try? JSONEncoder().encode(removals) else { return }
        defaults.set(data, forKey: key)
    }
}

/// Sessions removed from Recents on this device, per Connection Profile (#1217). No server call.
///
/// A removed session comes back when its `time.updated` moves past the stored value, it becomes
/// Running or Retrying, it finishes unseen after the removal, it needs input, or the user opens
/// it. A session removed while running stays out until that run ends or needs input. Entries are
/// dropped once their session is outside the window and not attention, and the store keeps at
/// most ``capacity`` per profile.
@MainActor
final class RecentsRemovalStore {
    static let capacity = 500

    /// Removals of the bound profile, by session id.
    private(set) var removals: [String: RecentsRemoval] = [:]

    private let persistence: any RecentsRemovalPersistence
    private var profileKey: String?
    /// What each removed session looked like when last seen: becoming busy or unseen after this
    /// brings it back. In memory only; after a relaunch the first sighting is the baseline.
    private var lastSeen: [String: Sighting] = [:]

    private struct Sighting: Equatable {
        let isBusy: Bool
        let isUnseen: Bool
    }

    init(persistence: any RecentsRemovalPersistence = UserDefaultsRecentsRemovalPersistence()) {
        self.persistence = persistence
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

    /// Removes the session from Recents now, even while it runs. Without a bound profile the
    /// removal is kept in memory only, until a profile is bound.
    func remove(_ candidate: RecentsCandidate, nowEpochMs: Int64) {
        removals[candidate.id] = RecentsRemoval(
            sessionId: candidate.id,
            updatedAtMs: candidate.updatedAtEpochMs,
            removedAtMs: nowEpochMs
        )
        lastSeen[candidate.id] = Sighting(isBusy: candidate.isBusy, isUnseen: candidate.isUnseen)
        trimToCapacity()
        save()
    }

    /// Undo, Show in Recents, or the user opened the session. False when it was not removed.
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
                lastSeen[id] = Sighting(isBusy: current.isBusy, isUnseen: current.isUnseen)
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
        let previous = lastSeen ?? Sighting(isBusy: current.isBusy, isUnseen: current.isUnseen)
        if current.isBusy, !previous.isBusy { return nil }
        if current.isUnseen, !previous.isUnseen { return nil }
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
        // inside the window is kept for one window, so a session removed while it only filled
        // Recent up to five does not fill it again at once.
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
