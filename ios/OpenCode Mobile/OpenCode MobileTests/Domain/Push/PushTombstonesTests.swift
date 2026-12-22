import Foundation
import Testing
@testable import OpenCode_Mobile

struct PushTombstonesTests {
    static let day: Int64 = 24 * 60 * 60 * 1000

    @Test func aForgottenRefIsListedUntilItsCallbackExpires() {
        var tombstones = PushTombstones()
        tombstones.add(ref: "ref-a", callbackExpiresAt: 10 * Self.day, pendingProfileID: nil, now: 0)
        #expect(tombstones.contains(ref: "ref-a", now: 0))
        #expect(tombstones.contains(ref: "ref-a", now: 10 * Self.day - 1))
        #expect(!tombstones.contains(ref: "ref-a", now: 10 * Self.day))
        #expect(!tombstones.contains(ref: "ref-b", now: 0))
        tombstones.expire(now: 10 * Self.day)
        #expect(tombstones.entries.isEmpty)
    }

    @Test func retentionIsBoundedWhateverTheCallbackSays() {
        var tombstones = PushTombstones()
        tombstones.add(ref: "unknown", callbackExpiresAt: nil, pendingProfileID: nil, now: 0)
        tombstones.add(ref: "far", callbackExpiresAt: 400 * Self.day, pendingProfileID: nil, now: 0)
        tombstones.add(ref: "past", callbackExpiresAt: -1, pendingProfileID: nil, now: 0)
        #expect(tombstones.entries.first { $0.ref == "unknown" }?.expiresAt == PushTombstones.defaultRetentionMilliseconds)
        #expect(tombstones.entries.first { $0.ref == "far" }?.expiresAt == PushTombstones.maximumRetentionMilliseconds)
        // A callback that already expired can't deliver anything.
        #expect(!tombstones.contains(ref: "past", now: 0))
    }

    @Test func theListKeepsOnlyItsNewestEntries() {
        var tombstones = PushTombstones()
        let count = PushTombstones.maximumCount + 5
        for index in 0..<count {
            tombstones.add(ref: "ref-\(index)", callbackExpiresAt: nil, pendingProfileID: nil, now: Int64(index))
        }
        #expect(tombstones.entries.count == PushTombstones.maximumCount)
        #expect(!tombstones.contains(ref: "ref-0", now: Int64(count)))
        #expect(!tombstones.contains(ref: "ref-4", now: Int64(count)))
        #expect(tombstones.contains(ref: "ref-5", now: Int64(count)))
        #expect(tombstones.contains(ref: "ref-\(count - 1)", now: Int64(count)))
    }

    @Test func aRefAddedAgainIsListedOnce() {
        var tombstones = PushTombstones()
        tombstones.add(ref: "ref-a", callbackExpiresAt: nil, pendingProfileID: "profile-1", now: 0)
        tombstones.add(ref: "ref-a", callbackExpiresAt: nil, pendingProfileID: nil, now: 5)
        #expect(tombstones.entries.count == 1)
        #expect(tombstones.pendingDeletes(now: 5).isEmpty)
    }

    @Test func aConfirmedDeleteStaysListedButIsNoLongerPending() {
        var tombstones = PushTombstones()
        tombstones.add(ref: "ref-a", callbackExpiresAt: nil, pendingProfileID: "profile-1", now: 0)
        #expect(tombstones.pendingDeletes(now: 1).map(\.ref) == ["ref-a"])
        tombstones.markDeleted(ref: "ref-a")
        #expect(tombstones.pendingDeletes(now: 1).isEmpty)
        // A push already on its way is still hidden.
        #expect(tombstones.contains(ref: "ref-a", now: 1))
    }

    @Test func itRoundTripsThroughJSON() throws {
        var tombstones = PushTombstones()
        tombstones.add(ref: "ref-a", callbackExpiresAt: 99, pendingProfileID: "profile-1", now: 1)
        let decoded = try JSONDecoder().decode(PushTombstones.self, from: JSONEncoder().encode(tombstones))
        #expect(decoded == tombstones)
    }
}
