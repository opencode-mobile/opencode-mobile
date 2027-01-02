import Testing
import XCTest
@testable import OpenCode_Mobile

@MainActor
final class SessionReadyStoreTests: XCTestCase {
    func testNotifyPromptSent_idleAfterBusyWhileUnfocused_setsReady() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "idle")])
        await ready.waitUntil { $0.contains("ses-1") }
        ready.cancel()

        XCTAssertTrue(ready.latest.contains("ses-1"))
    }

    func testSnapshotFromTheLeftServer_doesNotMarkTheNewProfilesWatchReady() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let persistence = InMemorySessionReadyPersistence()
        let now = Date().timeIntervalSince1970 * 1000
        persistence.save(SessionReadyPersistedState(
            ready: [],
            watched: [SessionReadyPersistedEntry(sessionID: "ses-b", directory: "/repo", atEpochMs: now, profileID: "b")]
        ))
        let store = DefaultSessionReadyStore(
            sessionStatusLiveStore: statusStore,
            eventStream: eventStream,
            persistence: persistence
        )
        store.bindProfile(profileID: "a")
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        // A's seeded snapshot lacks B's session; it is queued when the switch lands.
        statusStore.emit(directory: "/repo", statuses: [:])
        statusStore.clearCache()
        store.bindProfile(profileID: "b")
        await settle(statusStore, eventStream)
        let readyAfterSwitch = await readyNow(store)
        XCTAssertFalse(readyAfterSwitch.contains("ses-b"))

        // A real answer from B is what restores it.
        statusStore.emit(directory: "/repo", statuses: [:])
        await ready.waitUntil { $0.contains("ses-b") }
        ready.cancel()
        XCTAssertTrue(ready.latest.contains("ses-b"))
    }

    /// A store bound to profile "a" with `ses-1` Ready in `/repo`.
    private func storeWithReadySession() -> DefaultSessionReadyStore {
        let persistence = InMemorySessionReadyPersistence()
        let now = Date().timeIntervalSince1970 * 1000
        persistence.save(SessionReadyPersistedState(
            ready: [SessionReadyPersistedEntry(sessionID: "ses-1", directory: "/repo", atEpochMs: now, profileID: "a")],
            watched: []
        ))
        let store = DefaultSessionReadyStore(
            sessionStatusLiveStore: FakeReadyStatusStore(),
            eventStream: FakeReadyEventStream(),
            persistence: persistence
        )
        store.bindProfile(profileID: "a")
        return store
    }

    func testMarkRead_clearsReadyWithoutFocus_andRestoreReadBringsItBack() async {
        let store = storeWithReadySession()
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()
        await ready.waitUntil { $0.contains("ses-1") }

        let marks = store.markRead(sessionIDs: ["ses-1", "ses-never-ready"])
        XCTAssertEqual(marks.sessionIDs, ["ses-1"])
        await ready.waitUntil { !$0.contains("ses-1") }

        XCTAssertEqual(store.restoreRead(marks), 1)
        await ready.waitUntil { $0.contains("ses-1") }
        ready.cancel()
    }

    func testRestoreRead_leavesASessionOpenedSinceRead() {
        let store = storeWithReadySession()
        let marks = store.markRead(sessionIDs: ["ses-1"])
        store.setFocusedSession(sessionID: "ses-1", directory: "/repo")
        XCTAssertEqual(store.restoreRead(marks), 0)
    }

    func testRestoreRead_leavesASessionOpenedAndClosedSinceRead() {
        let store = storeWithReadySession()
        let marks = store.markRead(sessionIDs: ["ses-1"])
        store.setFocusedSession(sessionID: "ses-1", directory: "/repo")
        store.releaseFocusedSession(sessionID: "ses-1")
        XCTAssertEqual(store.restoreRead(marks), 0)
    }

    func testRestoreRead_ofAnOlderMark_leavesASessionMarkedAgain() {
        let store = storeWithReadySession()
        let first = store.markRead(sessionIDs: ["ses-1"])
        XCTAssertEqual(store.restoreRead(first), 1)
        let second = store.markRead(sessionIDs: ["ses-1"])

        // The first Undo is spent; only the latest mark can come back, once.
        XCTAssertEqual(store.restoreRead(first), 0)
        XCTAssertEqual(store.restoreRead(second), 1)
        _ = store.markRead(sessionIDs: ["ses-1"])
        XCTAssertEqual(store.restoreRead(second), 0)
    }

    func testRestoreRead_skipsAnotherProfile() {
        let store = storeWithReadySession()
        let marks = store.markRead(sessionIDs: ["ses-1"])
        store.bindProfile(profileID: "b")
        XCTAssertEqual(store.restoreRead(marks), 0)
    }

    func testForgetProfile_ofTheBoundProfile_doesNotComeBackOnRebind() {
        let persistence = InMemorySessionReadyPersistence()
        let now = Date().timeIntervalSince1970 * 1000
        persistence.save(SessionReadyPersistedState(
            ready: [SessionReadyPersistedEntry(sessionID: "s-a", directory: "/repo", atEpochMs: now, profileID: "a")],
            watched: [SessionReadyPersistedEntry(sessionID: "w-a", directory: "/repo", atEpochMs: now, profileID: "a")]
        ))
        let store = DefaultSessionReadyStore(
            sessionStatusLiveStore: FakeReadyStatusStore(),
            eventStream: FakeReadyEventStream(),
            persistence: persistence
        )
        store.bindProfile(profileID: "a")

        store.forgetProfile(profileID: "a")
        store.bindProfile(profileID: "b")

        XCTAssertTrue(persistence.load().ready.isEmpty)
        XCTAssertTrue(persistence.load().watched.isEmpty)
    }

    func testForgetProfile_dropsOnlyThatProfilesParkedRecords() {
        let persistence = InMemorySessionReadyPersistence()
        let now = Date().timeIntervalSince1970 * 1000
        persistence.save(SessionReadyPersistedState(
            ready: [
                SessionReadyPersistedEntry(sessionID: "s-a", directory: "/repo", atEpochMs: now, profileID: "a"),
                SessionReadyPersistedEntry(sessionID: "s-b", directory: "/repo", atEpochMs: now, profileID: "b"),
            ],
            watched: [SessionReadyPersistedEntry(sessionID: "w-a", directory: "/repo", atEpochMs: now, profileID: "a")]
        ))
        let store = DefaultSessionReadyStore(
            sessionStatusLiveStore: FakeReadyStatusStore(),
            eventStream: FakeReadyEventStream(),
            persistence: persistence
        )
        store.bindProfile(profileID: "b")

        store.forgetProfile(profileID: "a")

        XCTAssertEqual(persistence.load().ready.map(\.sessionID), ["s-b"])
        XCTAssertTrue(persistence.load().watched.isEmpty)
    }

    func testIdleWhileFocused_doesNotSetReady() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.setFocusedSession(sessionID: "ses-1", directory: "/repo")
        store.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "idle")])
        await settle(statusStore, eventStream)
        let readyIDs = await readyNow(store)
        ready.cancel()

        XCTAssertTrue(readyIDs.isEmpty)
    }

    func testFocusedStatusEvent_thenLeave_thenIdleEvent_setsReadyWithoutBusySnapshot() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.setFocusedSession(sessionID: "ses-1", directory: "/repo")
        await settle(statusStore, eventStream)
        eventStream.emit(OpencodeEvent(type: "session.status", sessionID: "ses-1"))
        await settle(statusStore, eventStream)
        store.setFocusedSession(sessionID: nil, directory: nil)
        await settle(statusStore, eventStream)
        eventStream.emit(OpencodeEvent(type: "session.idle", sessionID: "ses-1"))
        await ready.waitUntil { $0.contains("ses-1") }
        ready.cancel()

        XCTAssertTrue(ready.latest.contains("ses-1"))
    }

    func testHomeOnlyBusy_neverWatched_staysQuiet() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "idle")])
        await settle(statusStore, eventStream)
        let readyIDs = await readyNow(store)
        ready.cancel()

        XCTAssertTrue(readyIDs.isEmpty)
    }

    func testStaleRelease_afterReturningToParent_keepsParentFocused() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.setFocusedSession(sessionID: "parent", directory: "/repo")
        store.notifyPromptSent(sessionID: "parent", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["parent": status(type: "busy", sessionID: "parent")])
        await settle(statusStore, eventStream)
        // Open the child, then "Back to main session": the parent re-focuses before the
        // leaving child (and the earlier parent appearance) release their focus.
        store.setFocusedSession(sessionID: "child", directory: "/repo")
        store.releaseFocusedSession(sessionID: "parent")
        store.setFocusedSession(sessionID: "parent", directory: "/repo")
        store.releaseFocusedSession(sessionID: "child")
        statusStore.emit(directory: "/repo", statuses: ["parent": status(type: "idle", sessionID: "parent")])
        await settle(statusStore, eventStream)
        let readyIDs = await readyNow(store)
        ready.cancel()

        XCTAssertTrue(readyIDs.isEmpty)
    }

    func testSwitchingFocusToAnotherSession_whileBusy_marksPriorReady() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.setFocusedSession(sessionID: "parent", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["parent": status(type: "busy", sessionID: "parent")])
        await settle(statusStore, eventStream)
        store.setFocusedSession(sessionID: "child", directory: "/repo")
        store.releaseFocusedSession(sessionID: "parent")
        statusStore.emit(directory: "/repo", statuses: ["parent": status(type: "idle", sessionID: "parent")])
        await ready.waitUntil { $0.contains("parent") }
        ready.cancel()

        XCTAssertEqual(ready.latest, ["parent"])
    }

    func testSetFocusedSession_clearsReady() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "idle")])
        await ready.waitUntil { $0.contains("ses-1") }

        store.setFocusedSession(sessionID: "ses-1", directory: "/repo")
        await ready.waitUntil { $0.isEmpty }
        ready.cancel()

        XCTAssertTrue(ready.latest.isEmpty)
    }

    func testOpenReady_thenStatusEvent_thenLeave_doesNotRestampReady() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        // Idle sessions are often absent from the status map.
        statusStore.emit(directory: "/repo", statuses: [:])
        await ready.waitUntil { $0.contains("ses-1") }

        store.setFocusedSession(sessionID: "ses-1", directory: "/repo")
        await ready.waitUntil { $0.isEmpty }

        eventStream.emit(OpencodeEvent(type: "session.status", sessionID: "ses-1"))
        await settle(statusStore, eventStream)
        store.setFocusedSession(sessionID: nil, directory: nil)
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: [:])
        await settle(statusStore, eventStream)
        let readyIDs = await readyNow(store)
        ready.cancel()

        XCTAssertTrue(readyIDs.isEmpty)
    }

    func testBindProfile_switchAway_doesNotMarkReadyFromOtherServer() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.bindProfile(profileID: "profile-a")
        store.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        store.bindProfile(profileID: "profile-b")
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: [:])
        await settle(statusStore, eventStream)
        let readyIDs = await readyNow(store)
        ready.cancel()

        XCTAssertTrue(readyIDs.isEmpty)
    }

    func testBindProfile_parksWatch_newStoreOnOriginalProfile_idleCatchUpSetsReady() async {
        let persistence = InMemorySessionReadyPersistence()
        let first = DefaultSessionReadyStore(
            sessionStatusLiveStore: FakeReadyStatusStore(),
            eventStream: FakeReadyEventStream(),
            persistence: persistence
        )
        first.bindProfile(profileID: "profile-a")
        first.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        first.bindProfile(profileID: "profile-b")

        let statusStore = FakeReadyStatusStore()
        let second = DefaultSessionReadyStore(
            sessionStatusLiveStore: statusStore,
            eventStream: FakeReadyEventStream(),
            persistence: persistence
        )
        let ready = ReadyCollector(store: second, directory: "/repo")
        await ready.waitForSubscription()
        second.bindProfile(profileID: "profile-a")
        statusStore.emit(directory: "/repo", statuses: [:])
        await ready.waitUntil { $0.contains("ses-1") }
        ready.cancel()

        XCTAssertTrue(ready.latest.contains("ses-1"))
    }

    func testBindProfile_switchAwayAndBack_idleCatchUpSetsReady() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.bindProfile(profileID: "profile-a")
        store.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        store.bindProfile(profileID: "profile-b")
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: [:])
        await settle(statusStore, eventStream)
        store.bindProfile(profileID: "profile-a")
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: [:])
        await ready.waitUntil { $0.contains("ses-1") }
        ready.cancel()

        XCTAssertTrue(ready.latest.contains("ses-1"))
    }

    func testClearCache_emptiesReady() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "idle")])
        await ready.waitUntil { $0.contains("ses-1") }
        store.clearCache()
        await ready.waitUntil { $0.isEmpty }
        ready.cancel()

        XCTAssertTrue(ready.latest.isEmpty)
    }

    func testReadySurvivesRestartViaPersistence() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let persistence = InMemorySessionReadyPersistence()
        let first = DefaultSessionReadyStore(
            sessionStatusLiveStore: statusStore,
            eventStream: eventStream,
            persistence: persistence
        )
        let ready = ReadyCollector(store: first, directory: "/repo")
        await ready.waitForSubscription()

        first.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "idle")])
        await ready.waitUntil { $0.contains("ses-1") }
        ready.cancel()

        let second = DefaultSessionReadyStore(
            sessionStatusLiveStore: FakeReadyStatusStore(),
            eventStream: FakeReadyEventStream(),
            persistence: persistence
        )
        let reloaded = ReadyCollector(store: second, directory: "/repo")
        await reloaded.waitForSubscription()
        await reloaded.waitUntil { $0.contains("ses-1") }
        reloaded.cancel()

        XCTAssertTrue(reloaded.latest.contains("ses-1"))
    }

    func testWatchedSurvivesRestart_thenIdleCatchUp_setsReady() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let persistence = InMemorySessionReadyPersistence()
        let first = DefaultSessionReadyStore(
            sessionStatusLiveStore: statusStore,
            eventStream: eventStream,
            persistence: persistence
        )
        let ready = ReadyCollector(store: first, directory: "/repo")
        await ready.waitForSubscription()

        first.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        ready.cancel()

        let statusStore2 = FakeReadyStatusStore()
        let second = DefaultSessionReadyStore(
            sessionStatusLiveStore: statusStore2,
            eventStream: FakeReadyEventStream(),
            persistence: persistence
        )
        let reloaded = ReadyCollector(store: second, directory: "/repo")
        await reloaded.waitForSubscription()
        statusStore2.emit(directory: "/repo", statuses: [:])
        await reloaded.waitUntil { $0.contains("ses-1") }
        reloaded.cancel()

        XCTAssertTrue(reloaded.latest.contains("ses-1"))
    }

    func testReadySurvivesLaterBusyUntilFocus() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        store.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "idle")])
        await ready.waitUntil { $0.contains("ses-1") }
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        let readyIDs = await readyNow(store)
        ready.cancel()

        XCTAssertTrue(readyIDs.contains("ses-1"))
    }

    func testReadyExpiresAfterTTL() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let persistence = InMemorySessionReadyPersistence()
        let clock = MutableSessionReadyClock(nowEpochMsValue: 1_000_000)
        let first = DefaultSessionReadyStore(
            sessionStatusLiveStore: statusStore,
            eventStream: eventStream,
            persistence: persistence,
            clock: clock
        )
        let ready = ReadyCollector(store: first, directory: "/repo")
        await ready.waitForSubscription()

        first.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "idle")])
        await ready.waitUntil { $0.contains("ses-1") }
        ready.cancel()

        clock.nowEpochMsValue += DefaultSessionReadyStore.readyTTLMs
        let second = DefaultSessionReadyStore(
            sessionStatusLiveStore: FakeReadyStatusStore(),
            eventStream: FakeReadyEventStream(),
            persistence: persistence,
            clock: clock
        )
        let reloaded = await readyNow(second)

        XCTAssertTrue(reloaded.isEmpty)
    }

    func testProfileSwitch_statusStoreTearsDownStreams_readyStoreResubscribes() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()
        store.bindProfile(profileID: "profile-a")
        await settle(statusStore, eventStream)

        store.bindProfile(profileID: "profile-b")
        statusStore.clearCache()
        await settle(statusStore, eventStream)

        store.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: [:])
        await ready.waitUntil { $0.contains("ses-1") }
        ready.cancel()

        XCTAssertTrue(ready.latest.contains("ses-1"))
        XCTAssertEqual(statusStore.liveSubscriberCount(directory: "/repo"), 1)
    }

    func testClearCache_statusStoreTearsDownStreams_readyStoreResubscribes() async {
        let statusStore = FakeReadyStatusStore()
        let eventStream = FakeReadyEventStream()
        let store = DefaultSessionReadyStore(sessionStatusLiveStore: statusStore, eventStream: eventStream)
        let ready = ReadyCollector(store: store, directory: "/repo")
        await ready.waitForSubscription()

        statusStore.clearCache()
        store.clearCache()
        await settle(statusStore, eventStream)

        store.notifyPromptSent(sessionID: "ses-1", directory: "/repo")
        statusStore.emit(directory: "/repo", statuses: ["ses-1": status(type: "busy")])
        await settle(statusStore, eventStream)
        statusStore.emit(directory: "/repo", statuses: [:])
        await ready.waitUntil { $0.contains("ses-1") }
        ready.cancel()

        XCTAssertTrue(ready.latest.contains("ses-1"))
        XCTAssertEqual(statusStore.liveSubscriberCount(directory: "/repo"), 1)
    }

    private func status(type: String, sessionID: String = "ses-1") -> SessionStatus {
        SessionStatus(sessionID: sessionID, raw: ["type": type])
    }

    /// Waits until the store handled every event and status sent so far.
    private func settle(
        _ statusStore: FakeReadyStatusStore,
        _ eventStream: FakeReadyEventStream,
        file: StaticString = #filePath,
        line: UInt = #line
    ) async {
        // Events first: handling one can start a status subscription.
        let eventsHandled = await eventStream.waitUntilHandled()
        let statusesHandled = await statusStore.waitUntilHandled(directory: "/repo")
        XCTAssertTrue(eventsHandled && statusesHandled, "the store did not catch up", file: file, line: line)
    }

    /// What the store holds now; `ReadyCollector.latest` can still be a step behind.
    private func readyNow(_ store: DefaultSessionReadyStore) async -> Set<String> {
        var ids = store.observeReadyIds(directory: "/repo").makeAsyncIterator()
        return await ids.next() ?? []
    }
}

@MainActor
private final class ReadyCollector {
    private(set) var latest: Set<String> = []
    private var subscribed = false
    private var task: Task<Void, Never>?

    init(store: DefaultSessionReadyStore, directory: String) {
        task = Task { [weak self] in
            guard let self else { return }
            for await ids in store.observeReadyIds(directory: directory) {
                self.latest = ids
                self.subscribed = true
            }
        }
    }

    func waitForSubscription() async {
        let deadline = ContinuousClock.now + TestWait.backstop
        while ContinuousClock.now < deadline {
            if subscribed { return }
            try? await Task.sleep(for: .milliseconds(10))
        }
    }

    func waitUntil(_ predicate: (Set<String>) -> Bool) async {
        let deadline = ContinuousClock.now + TestWait.backstop
        while ContinuousClock.now < deadline {
            if predicate(latest) { return }
            try? await Task.sleep(for: .milliseconds(10))
        }
    }

    func cancel() {
        task?.cancel()
    }
}

@MainActor
private final class FakeReadyStatusStore: SessionStatusLiveStore {
    private var subscribers: [String: [ConsumedStream<SessionActivitySnapshot>]] = [:]
    private var latest: [String: SessionActivitySnapshot] = [:]
    private let changed = TestStateSignal()

    func emit(directory: String, statuses: [String: SessionStatus], seeded: Bool = true) {
        var entries: [String: SessionActivityEntry] = [:]
        for (id, status) in statuses {
            let activity = SessionActivity(raw: status.raw)
            guard activity != .idle else { continue }
            entries[id] = SessionActivityEntry(activity: activity, source: .server, observedAtMs: 0)
        }
        emit(directory: directory, snapshot: SessionActivitySnapshot(entries: entries, seeded: seeded))
    }

    func emit(directory: String, snapshot: SessionActivitySnapshot) {
        latest[directory] = snapshot
        live(directory).forEach { $0.yield(snapshot) }
    }

    func liveSubscriberCount(directory: String) -> Int {
        live(directory).count
    }

    /// The store is subscribed and has handled every snapshot. A profile switch or a cleared
    /// cache ends the old subscription at once, so this also waits for the new one.
    func waitUntilHandled(directory: String) async -> Bool {
        await changed.wait(until: {
            let live = self.live(directory)
            return !live.isEmpty && live.allSatisfy(\.isCaughtUp)
        })
    }

    func observeActivity(directory: String) -> AsyncStream<SessionActivitySnapshot> {
        let subscriber = ConsumedStream<SessionActivitySnapshot>(onChange: { [changed] in changed.notify() })
        subscribers[directory] = live(directory) + [subscriber]
        subscriber.yield(latest[directory] ?? SessionActivitySnapshot.empty)
        return subscriber.stream
    }

    func clearCache() {
        let ended = subscribers.values.flatMap(\.self)
        subscribers.removeAll()
        latest.removeAll()
        ended.forEach { $0.finish() }
    }

    private func live(_ directory: String) -> [ConsumedStream<SessionActivitySnapshot>] {
        (subscribers[directory] ?? []).filter(\.isLive)
    }
}

/// Events for the one store under test; ones sent before it subscribes wait for it.
private nonisolated final class FakeReadyEventStream: ForegroundEventStream {
    private let changed: TestStateSignal
    private let stream: ConsumedStream<OpencodeEvent>

    init() {
        let changed = TestStateSignal()
        self.changed = changed
        stream = ConsumedStream(onChange: { changed.notify() })
    }

    var connectionState: EventStreamConnectionState { .connected }
    func connectionStateUpdates() -> AsyncStream<EventStreamConnectionState> { AsyncStream { $0.finish() } }
    func events() -> AsyncStream<OpencodeEvent> { stream.stream }
    func start() {}
    func stop() async {}

    func emit(_ event: OpencodeEvent) {
        stream.yield(event)
    }

    @MainActor
    func waitUntilHandled() async -> Bool {
        await changed.wait(until: { self.stream.isCaughtUp })
    }
}

final class MutableSessionReadyClock: SessionReadyClock, @unchecked Sendable {
    var nowEpochMsValue: Double

    init(nowEpochMsValue: Double) {
        self.nowEpochMsValue = nowEpochMsValue
    }

    func nowEpochMs() -> Double { nowEpochMsValue }
}
