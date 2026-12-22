import Foundation
import Testing
@testable import OpenCode_Mobile

/// Pushes skipped because their session was on screen (#1176). Mirrors Android's `PushHeldTest`.
struct PushHeldTests {
    static let now: Int64 = 1_000_000

    static func entry(
        _ id: String,
        session: String = "ses_a",
        profile: String = "profile-1",
        replySession: String? = nil,
        time: Int64 = 10,
        heldAt: Int64 = now
    ) -> PushHeld<String>.Entry {
        PushHeld.Entry(
            key: PushLedger.key(ref: "ref-1", id: id),
            profileID: profile,
            sessionID: session,
            time: time,
            requestID: id,
            replySessionID: replySession ?? session,
            heldAt: heldAt,
            payload: id
        )
    }

    @Test func aHeldPushIsReleasedOnceItsSessionLeavesTheScreen() {
        var held = PushHeld<String>()
        held.hold(Self.entry("per_1"), now: Self.now)
        #expect(held.release(now: Self.now) { _, session in session == "ses_a" }.isEmpty)
        #expect(held.release(now: Self.now) { _, _ in false }.map(\.payload) == ["per_1"])
        #expect(held.entries.isEmpty)
    }

    @Test func onlyTheSessionsThatLeftAreReleased() {
        var held = PushHeld<String>()
        held.hold(Self.entry("per_1", session: "ses_a"), now: Self.now)
        held.hold(Self.entry("per_2", session: "ses_b"), now: Self.now)
        held.hold(Self.entry("per_3", session: "ses_a", profile: "profile-2"), now: Self.now)
        let released = held.release(now: Self.now) { profile, session in profile == "profile-1" && session == "ses_a" }
        #expect(released.map(\.payload) == ["per_2", "per_3"])
        #expect(held.entries.map(\.payload) == ["per_1"])
    }

    @Test func theSamePushHeldTwiceIsKeptOnce() {
        var held = PushHeld<String>()
        held.hold(Self.entry("per_1", time: 10), now: Self.now)
        held.hold(Self.entry("per_1", time: 20), now: Self.now)
        #expect(held.entries.map(\.time) == [20])
    }

    @Test func holdingIsBoundedOldestFirst() {
        var held = PushHeld<String>()
        for index in 0..<(PushHeld<String>.limit + 3) {
            held.hold(Self.entry("per_\(index)"), now: Self.now)
        }
        #expect(held.entries.count == PushHeld<String>.limit)
        #expect(held.entries.first?.payload == "per_3")
    }

    @Test func anEntryOlderThanTheLedgerRetentionIsDropped() {
        var held = PushHeld<String>()
        held.hold(Self.entry("per_1"), now: Self.now)
        #expect(held.release(now: Self.now + PushLedger.retentionMilliseconds + 1) { _, _ in false }.isEmpty)
    }

    @Test func dropAndForgetRemoveEntries() {
        var held = PushHeld<String>()
        held.hold(Self.entry("per_1"), now: Self.now)
        held.hold(Self.entry("per_2"), now: Self.now)
        var dropped = held
        dropped.drop(key: PushLedger.key(ref: "ref-1", id: "per_1"))
        #expect(dropped.entries.map(\.payload) == ["per_2"])
        var otherRef = held
        otherRef.forget(ref: "ref-10")
        #expect(otherRef.entries.count == 2)
        held.forget(ref: "ref-1")
        #expect(held.entries.isEmpty)
    }

    @Test func aReleasedPushIsPostedOnlyWhileItStillWaits() {
        #expect(PushHeld<String>.shouldPost(time: 10, requestID: "per_1", clearTime: nil, waiting: ["per_1"]))
        #expect(!PushHeld<String>.shouldPost(time: 10, requestID: "per_1", clearTime: nil, waiting: []))
        // A clear at or after its time settles it, whatever the server says.
        #expect(!PushHeld<String>.shouldPost(time: 10, requestID: "per_1", clearTime: 10, waiting: nil))
        #expect(PushHeld<String>.shouldPost(time: 10, requestID: "per_1", clearTime: 9, waiting: ["per_1"]))
        // The server couldn't be asked: posted rather than lost.
        #expect(PushHeld<String>.shouldPost(time: 10, requestID: "per_1", clearTime: nil, waiting: nil))
    }

    @Test func decideAsksEachSessionOnceAndSkipsClearedEntries() async {
        let entries = [
            Self.entry("per_1", replySession: "ses_child"),
            Self.entry("frm_2", replySession: "ses_child"),
            Self.entry("per_3", replySession: "ses_other"),
            Self.entry("per_4", replySession: "ses_cleared"),
        ]
        let asked = AskedSessions()
        let decided = await PushHeld.decide(
            entries,
            clearTime: { key in key.hasSuffix("per_4") ? 20 : nil },
            waiting: { profile, session in
                await asked.append("\(profile)/\(session)")
                return session == "ses_child" ? ["per_1"] : nil
            }
        )
        #expect(decided.post.map(\.payload) == ["per_1", "per_3"])
        #expect(decided.settled.map(\.payload) == ["frm_2", "per_4"])
        #expect(await asked.values == ["profile-1/ses_child", "profile-1/ses_other"])
    }

    @Test func theLedgerReportsTheLatestClear() {
        var ledger = PushLedger()
        #expect(ledger.clearTime(key: "ref-1:per_1") == nil)
        _ = ledger.shouldRemove(key: "ref-1:per_1", clearTime: 12, now: 0)
        _ = ledger.shouldRemove(key: "ref-1:per_1", clearTime: 8, now: 0)
        #expect(ledger.clearTime(key: "ref-1:per_1") == 12)
    }
}

private actor AskedSessions {
    private(set) var values: [String] = []

    func append(_ value: String) {
        values.append(value)
    }
}
