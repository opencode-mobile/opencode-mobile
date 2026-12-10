import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct RecentsRemovalStoreTests {
    private let now: Int64 = 1_785_967_200_000
    private let hour: Int64 = 3_600_000

    private func session(
        _ id: String = "s",
        updated: Int64,
        busy: Bool = false,
        unseen: Bool = false,
        needsInput: Bool = false,
        finished: Int64? = nil
    ) -> RecentsCandidate {
        RecentsCandidate(
            id: id,
            updatedAtEpochMs: updated,
            isBusy: busy,
            isUnseen: unseen,
            needsInput: needsInput,
            finishedAtEpochMs: finished
        )
    }

    private func boundStore(_ persistence: InMemoryRecentsRemovalPersistence = InMemoryRecentsRemovalPersistence(), profile: String = "profile-a") -> RecentsRemovalStore {
        let store = RecentsRemovalStore(persistence: persistence)
        store.bind(profileKey: profile)
        return store
    }

    @Test func removeStoresIdAndUpdatedTimePerProfile() {
        let persistence = InMemoryRecentsRemovalPersistence()
        let store = boundStore(persistence)
        store.remove(session(updated: now - hour), nowEpochMs: now)

        #expect(store.removals["s"] == RecentsRemoval(sessionId: "s", updatedAtMs: now - hour, removedAtMs: now))
        #expect(persistence.load(profileKey: "profile-a").map(\.sessionId) == ["s"])
        #expect(persistence.load(profileKey: "profile-b").isEmpty)

        let relaunched = boundStore(persistence)
        #expect(relaunched.isRemoved("s"))
        relaunched.bind(profileKey: "profile-b")
        #expect(!relaunched.isRemoved("s"))
    }

    @Test func undoAndOpeningRestore() {
        let store = boundStore()
        store.remove(session(updated: now - hour), nowEpochMs: now)
        #expect(store.restore("s"))
        #expect(!store.isRemoved("s"))
        #expect(!store.restore("s"))
    }

    @Test func returnsWhenUpdatedMovesPastTheStoredValue() {
        let store = boundStore()
        store.remove(session(updated: now - hour), nowEpochMs: now)
        store.reconcile([session(updated: now - hour)], windowHours: 24, nowEpochMs: now)
        #expect(store.isRemoved("s"))
        store.reconcile([session(updated: now + 1_000)], windowHours: 24, nowEpochMs: now + 2_000)
        #expect(!store.isRemoved("s"))
    }

    @Test func returnsWhenItBecomesRunning() {
        let store = boundStore()
        store.remove(session(updated: now - hour), nowEpochMs: now)
        // v1: a busy `session.status` without a new `time.updated`.
        store.reconcile([session(updated: now - hour, busy: true)], windowHours: 24, nowEpochMs: now + 1_000)
        #expect(!store.isRemoved("s"))
    }

    @Test func returnsWhenFirstSeenRunningOrNeedingInputAfterARelaunch() {
        // Only an idle session can be removed: running or needing input on the first sighting is new.
        let persistence = InMemoryRecentsRemovalPersistence()
        boundStore(persistence).remove(session("a", updated: now - hour), nowEpochMs: now)
        boundStore(persistence).remove(session("b", updated: now - hour), nowEpochMs: now)
        let relaunched = boundStore(persistence)
        relaunched.reconcile(
            [session("a", updated: now - hour, busy: true), session("b", updated: now - hour, needsInput: true)],
            windowHours: 24,
            nowEpochMs: now + 1_000
        )
        #expect(relaunched.removals.isEmpty)
    }

    @Test func returnsWhenItNewlyNeedsInput() {
        let store = boundStore()
        store.remove(session(updated: now - hour), nowEpochMs: now)
        store.reconcile([session(updated: now - hour)], windowHours: 24, nowEpochMs: now + 1_000)
        #expect(store.isRemoved("s"))
        store.reconcile([session(updated: now - hour, needsInput: true)], windowHours: 24, nowEpochMs: now + 2_000)
        #expect(!store.isRemoved("s"))
    }

    @Test func aKnownFinishBeforeTheRemovalDoesNotBringItBack() {
        let store = boundStore()
        store.remove(session(updated: now - hour), nowEpochMs: now)
        store.reconcile([session(updated: now - hour)], windowHours: 24, nowEpochMs: now + 1_000)
        // v2 reports unread late: the run finished before the removal.
        store.reconcile([session(updated: now - hour, unseen: true, finished: now - hour)], windowHours: 24, nowEpochMs: now + 2_000)
        #expect(store.isRemoved("s"))
    }

    @Test func removeReturnsTheRemovalItReplacedAndUndoPutsItBack() {
        let store = boundStore()
        #expect(store.remove(session(updated: now - 2 * hour), nowEpochMs: now - hour) == nil)
        let earlier = store.removals["s"]
        let replaced = store.remove(session(updated: now - 2 * hour), nowEpochMs: now)
        #expect(replaced == earlier)

        store.undoRemove("s", replaced: replaced)
        #expect(store.removals["s"] == earlier)

        store.undoRemove("s", replaced: nil)
        #expect(!store.isRemoved("s"))
    }

    @Test func profileKeyIsTheIdNeverTheAddress() {
        let profile = ConnectionProfile(baseURL: "http://192.0.2.1:4096/", username: "opencode", password: "", id: "profile-a")
        #expect(RecentsRemovalStore.profileKey(for: profile) == "profile-a")
        var unsaved = profile
        unsaved.id = ""
        #expect(RecentsRemovalStore.profileKey(for: unsaved) == nil)
        #expect(RecentsRemovalStore.profileKey(for: nil) == nil)
    }

    @Test func forgettingADeletedProfileClearsOnlyItsRemovals() {
        let persistence = InMemoryRecentsRemovalPersistence()
        let removal = RecentsRemoval(sessionId: "s", updatedAtMs: nil, removedAtMs: now)
        persistence.save([removal], profileKey: "profile-a")
        persistence.save([removal], profileKey: "profile-b")
        let deleted = ConnectionProfile(baseURL: "http://192.0.2.1:4096/", username: "opencode", password: "", id: "profile-a")

        RecentsRemovalStore.forget(profile: deleted, persistence: persistence)

        #expect(persistence.load(profileKey: "profile-a").isEmpty)
        #expect(persistence.load(profileKey: "profile-b") == [removal])
    }

    @Test func removedWhileUnseenStaysOutUntilANewFinish() {
        let store = boundStore()
        store.remove(session(updated: now - hour, unseen: true, finished: now - hour), nowEpochMs: now)
        store.reconcile([session(updated: now - hour, unseen: true, finished: now - hour)], windowHours: 24, nowEpochMs: now + 1_000)
        #expect(store.isRemoved("s"))
        // v2: a later run finished unseen (time.idle after the removal).
        store.reconcile([session(updated: now - hour, unseen: true, finished: now + 500)], windowHours: 24, nowEpochMs: now + 2_000)
        #expect(!store.isRemoved("s"))
    }

    @Test func returnsWhenItFinishesUnseenAfterBeingSeen() {
        let store = boundStore()
        store.remove(session(updated: now - hour), nowEpochMs: now)
        store.reconcile([session(updated: now - hour)], windowHours: 24, nowEpochMs: now + 1_000)
        store.reconcile([session(updated: now - hour, unseen: true)], windowHours: 24, nowEpochMs: now + 2_000)
        #expect(!store.isRemoved("s"))
    }

    @Test func prunesEntriesOutsideTheWindowThatAreNotAttention() {
        let store = boundStore()
        store.remove(session("old", updated: now - 30 * hour), nowEpochMs: now - 26 * hour)
        store.remove(session("gone", updated: now - 30 * hour), nowEpochMs: now - 26 * hour)
        store.remove(session("recent-removal", updated: now - 30 * hour), nowEpochMs: now - hour)
        // Finished unseen before the removal: attention, but not a return.
        store.remove(session("unseen", updated: now - 30 * hour, unseen: true, finished: now - 27 * hour), nowEpochMs: now - 26 * hour)

        store.reconcile(
            [
                session("old", updated: now - 30 * hour),
                session("recent-removal", updated: now - 30 * hour),
                session("unseen", updated: now - 30 * hour, unseen: true, finished: now - 27 * hour),
            ],
            windowHours: 24,
            nowEpochMs: now
        )

        // "gone" is no longer listed (archived or deleted) and both times are outside the window.
        #expect(Set(store.removals.keys) == ["recent-removal", "unseen"])
    }

    @Test func keepsAtMostTheCapacityNewestFirst() {
        let store = boundStore()
        for index in 0 ..< RecentsRemovalStore.capacity + 20 {
            store.remove(session("s\(index)", updated: now), nowEpochMs: now + Int64(index))
        }
        #expect(store.removals.count == RecentsRemovalStore.capacity)
        #expect(!store.isRemoved("s0"))
        #expect(store.isRemoved("s\(RecentsRemovalStore.capacity + 19)"))
    }

    @Test func aRemovalSavedWhileRunningReturnsWhenTheRunEndsSeenElsewhereWithoutAnUpdate() {
        // Removals saved before active sessions could no longer be removed.
        let store = boundStore()
        store.remove(session(updated: now - hour, busy: true), nowEpochMs: now)
        // v2: the run ended, another client already viewed it, and time.updated did not move.
        store.reconcile([session(updated: now - hour)], windowHours: 24, nowEpochMs: now + 1_000)
        #expect(!store.isRemoved("s"))
    }

    @Test func removingAnIdleSessionStaysOutWhileItStaysIdle() {
        let store = boundStore()
        store.remove(session(updated: now - hour), nowEpochMs: now)
        store.reconcile([session(updated: now - hour)], windowHours: 24, nowEpochMs: now + 1_000)
        store.reconcile([session(updated: now - hour)], windowHours: 24, nowEpochMs: now + 2_000)
        #expect(store.isRemoved("s"))
    }

    @Test func unboundStoreKeepsRemovalsInMemoryOnly() {
        let persistence = InMemoryRecentsRemovalPersistence()
        let store = RecentsRemovalStore(persistence: persistence)
        store.remove(session(updated: now), nowEpochMs: now)
        #expect(store.isRemoved("s"))
        #expect(store.restore("s"))
        store.remove(session(updated: now), nowEpochMs: now)
        // Binding a profile replaces the in-memory removals with that profile's.
        store.bind(profileKey: "profile-a")
        #expect(!store.isRemoved("s"))
        #expect(persistence.load(profileKey: "profile-a").isEmpty)
    }

    @Test func userDefaultsPersistenceRoundTripsAndClears() {
        let name = "RecentsRemovalStoreTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let persistence = UserDefaultsRecentsRemovalPersistence(defaults: defaults)
        let removal = RecentsRemoval(sessionId: "s", updatedAtMs: nil, removedAtMs: now)
        persistence.save([removal], profileKey: "p")
        #expect(persistence.load(profileKey: "p") == [removal])
        persistence.save([], profileKey: "p")
        #expect(persistence.load(profileKey: "p").isEmpty)
        #expect(defaults.object(forKey: "recents_removals.p") == nil)

        persistence.save([removal], profileKey: "p")
        persistence.save([removal], profileKey: "q")
        persistence.clear(profileKey: "p")
        #expect(defaults.object(forKey: "recents_removals.p") == nil)
        #expect(persistence.load(profileKey: "q") == [removal])
    }
}
