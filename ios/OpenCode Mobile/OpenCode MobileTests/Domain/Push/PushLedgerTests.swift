import Foundation
import Testing
@testable import OpenCode_Mobile

struct PushLedgerTests {
    let key = "ref:per_1"

    @Test func aLaterMessageReplacesAndAnOlderOneIsDropped() {
        var ledger = PushLedger()
        let first = ledger.shouldShow(key: key, time: 10, now: 0)
        let later = ledger.shouldShow(key: key, time: 20, now: 0)
        let older = ledger.shouldShow(key: key, time: 15, now: 0)
        let repeated = ledger.shouldShow(key: key, time: 20, now: 0)
        #expect(first)
        #expect(later)
        #expect(!older)
        // A repeated delivery is not shown again.
        #expect(!repeated)
        #expect(ledger.entries[key]?.shownTime == 20)
    }

    @Test func aRepeatedDeliveryDoesNotBringBackAnAnsweredOrReconciledNotification() {
        var ledger = PushLedger()
        _ = ledger.shouldShow(key: key, time: 10, now: 0)
        ledger.markRemoved(key: key)
        #expect(ledger.entries[key]?.shownTime == nil)
        let repeated = ledger.shouldShow(key: key, time: 10, now: 1)
        let older = ledger.shouldShow(key: key, time: 9, now: 1)
        #expect(!repeated)
        #expect(!older)
        // A newer message under the same key is still shown.
        let newer = ledger.shouldShow(key: key, time: 11, now: 1)
        #expect(newer)
        #expect(ledger.entries[key]?.shownTime == 11)
    }

    @Test func anEntryStoredBeforeSeenTimesStillBlocksItsRepeat() throws {
        let stored = #"{"entries":{"ref:per_1":{"shownTime":10,"touchedAt":0}}}"#
        var ledger = try JSONDecoder().decode(PushLedger.self, from: Data(stored.utf8))
        var removed = ledger
        removed.markRemoved(key: key)
        let repeated = ledger.shouldShow(key: key, time: 10, now: 1)
        let afterRemoval = removed.shouldShow(key: key, time: 10, now: 1)
        let newer = ledger.shouldShow(key: key, time: 11, now: 1)
        #expect(!repeated)
        #expect(!afterRemoval)
        #expect(newer)
    }

    @Test func aClearAfterARemovalStillBlocksOnlyWhatIsNotLater() {
        var ledger = PushLedger()
        _ = ledger.shouldShow(key: key, time: 20, now: 0)
        ledger.markRemoved(key: key)
        _ = ledger.shouldRemove(key: key, clearTime: 10, now: 0)
        let between = ledger.shouldShow(key: key, time: 15, now: 0)
        let newer = ledger.shouldShow(key: key, time: 21, now: 0)
        #expect(!between)
        #expect(newer)
    }

    @Test func aClearRemovesWhatIsNotLater() {
        var ledger = PushLedger()
        _ = ledger.shouldShow(key: key, time: 10, now: 0)
        let removed = ledger.shouldRemove(key: key, clearTime: 10, now: 0)
        #expect(removed)
        #expect(ledger.entries[key]?.shownTime == nil)
    }

    @Test func aClearKeepsALaterNotification() {
        var ledger = PushLedger()
        _ = ledger.shouldShow(key: key, time: 30, now: 0)
        let removed = ledger.shouldRemove(key: key, clearTime: 20, now: 0)
        #expect(!removed)
        #expect(ledger.entries[key]?.shownTime == 30)
    }

    @Test func aMessageAfterItsClearIsShownOnlyWhenLater() {
        var ledger = PushLedger()
        _ = ledger.shouldRemove(key: key, clearTime: 20, now: 0)
        let same = ledger.shouldShow(key: key, time: 20, now: 1)
        let older = ledger.shouldShow(key: key, time: 5, now: 1)
        let newer = ledger.shouldShow(key: key, time: 21, now: 1)
        #expect(!same)
        #expect(!older)
        #expect(newer)
    }

    @Test func clearsAreRememberedForAtLeastAnHour() {
        let hour: Int64 = 60 * 60 * 1000
        #expect(PushLedger.retentionMilliseconds >= hour)
        var ledger = PushLedger()
        _ = ledger.shouldRemove(key: key, clearTime: 20, now: 0)
        let withinAnHour = ledger.shouldShow(key: key, time: 20, now: hour)
        #expect(!withinAnHour)
        // Long after, the key's history is gone.
        let muchLater = ledger.shouldShow(key: key, time: 20, now: hour + PushLedger.retentionMilliseconds + 1)
        #expect(muchLater)
    }

    @Test func aClearKeepsItsLatestTime() {
        var ledger = PushLedger()
        _ = ledger.shouldRemove(key: key, clearTime: 30, now: 0)
        _ = ledger.shouldRemove(key: key, clearTime: 10, now: 0)
        #expect(ledger.entries[key]?.clearTime == 30)
    }

    @Test func serversAreKeptApart() {
        var ledger = PushLedger()
        let a = PushLedger.key(ref: "a", id: "per_1")
        let b = PushLedger.key(ref: "b", id: "per_1")
        _ = ledger.shouldRemove(key: a, clearTime: 50, now: 0)
        let shown = ledger.shouldShow(key: b, time: 10, now: 0)
        #expect(shown)
        ledger.removeAll(ref: "b")
        #expect(ledger.entries[b] == nil)
        #expect(ledger.entries[a]?.clearTime == 50)
    }

    @Test func receiver_appliesTheLedgerToOpenedMessages() throws {
        let ref = PushCrypto.newRef()
        let store = InMemoryPushLedgerStore()
        let message = try #require(PushMessage.parse(#"{"v":1,"type":"turn","id":"ses_a","time":10,"sessionID":"ses_a","body":"Finished"}"#))
        guard case .show = PushReceiver.decide(message, ref: ref, ledger: store, nowMs: 0) else {
            Issue.record("expected show")
            return
        }
        let clear = try #require(PushMessage.parse(#"{"v":1,"type":"clear","ids":["ses_a","ses_b"],"time":10}"#))
        #expect(PushReceiver.decide(clear, ref: ref, ledger: store, nowMs: 0) == .clear(keys: ["\(ref):ses_a", "\(ref):ses_b"]))
        #expect(PushReceiver.decide(message, ref: ref, ledger: store, nowMs: 0) == .outdated)
    }

    @Test func receiver_leavesWhatItCannotOpen() throws {
        let ref = PushCrypto.newRef()
        let keys = InMemoryPushKeyStore()
        let store = InMemoryPushLedgerStore()
        #expect(PushReceiver.receive(PushEnvelope(ref: ref, box: "AAAA"), keys: keys, ledger: store, nowMs: 0) == .unreadable)
        // An empty tombstone list changes nothing: a locked Keychain reads the same way.
        let tombstones = InMemoryPushTombstoneStore()
        #expect(PushReceiver.receive(PushEnvelope(ref: ref, box: "AAAA"), keys: keys, ledger: store, tombstones: tombstones, nowMs: 0)
            == .unreadable)
        let shared = Data(repeating: 3, count: 32)
        try keys.saveSharedKey(shared, ref: ref)
        let box = try PushCrypto.seal(plaintext: #"{"v":1,"type":"turn","id":"ses_a","time":1,"body":"Done"}"#, ref: ref, sharedKey: shared)
        guard case let .show(plan) = PushReceiver.receive(PushEnvelope(ref: ref, box: box), keys: keys, ledger: store, nowMs: 0) else {
            Issue.record("expected show")
            return
        }
        #expect(plan.body == "Done")
    }
}
