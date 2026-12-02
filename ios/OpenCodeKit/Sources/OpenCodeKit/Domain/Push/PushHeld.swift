import Foundation

/// Permission and question pushes that were not shown because their session was on screen
/// (#1176). When the user leaves that session without answering, the app posts them after all.
///
/// Bounded: at most `limit` entries, the oldest dropped first, and none kept past
/// `PushLedger.retentionMilliseconds`. `Payload` is what the platform needs to post the
/// notification later.
public nonisolated struct PushHeld<Payload> {
    public static var limit: Int { 16 }

    public struct Entry {
        /// `<ref>:<id>`, the ledger key.
        public var key: String
        public var profileID: String
        public var sessionID: String
        /// The message's `time`.
        public var time: Int64
        /// The permission or form id the server lists while it waits.
        public var requestID: String
        public var replySessionID: String
        /// When this phone held it, for expiry.
        public var heldAt: Int64
        public var payload: Payload

        public init(
            key: String,
            profileID: String,
            sessionID: String,
            time: Int64,
            requestID: String,
            replySessionID: String,
            heldAt: Int64,
            payload: Payload
        ) {
            self.key = key
            self.profileID = profileID
            self.sessionID = sessionID
            self.time = time
            self.requestID = requestID
            self.replySessionID = replySessionID
            self.heldAt = heldAt
            self.payload = payload
        }
    }

    public private(set) var entries: [Entry] = []

    public init() {}

    /// Holds `entry`, replacing one with the same key.
    public mutating func hold(_ entry: Entry, now: Int64) {
        expire(now: now)
        entries.removeAll { $0.key == entry.key }
        entries.append(entry)
        if entries.count > Self.limit {
            entries.removeFirst(entries.count - Self.limit)
        }
    }

    /// Takes out every entry whose session is no longer on screen. `onScreen` says whether a
    /// profile's session still is.
    public mutating func release(now: Int64, onScreen: (_ profileID: String, _ sessionID: String) -> Bool) -> [Entry] {
        expire(now: now)
        let leaving = entries.filter { !onScreen($0.profileID, $0.sessionID) }
        entries.removeAll { !onScreen($0.profileID, $0.sessionID) }
        return leaving
    }

    /// A clear or an answer settled `key`: nothing to post for it.
    public mutating func drop(key: String) {
        entries.removeAll { $0.key == key }
    }

    /// Drops everything held for `ref`.
    public mutating func forget(ref: String) {
        let prefix = ref + ":"
        entries.removeAll { $0.key.hasPrefix(prefix) }
    }

    private mutating func expire(now: Int64) {
        entries.removeAll { now - $0.heldAt > PushLedger.retentionMilliseconds }
    }

    /// Whether a released entry is posted. Not after a clear at or after its time; not when the
    /// server says the request no longer waits. When the server couldn't be asked (`waiting` nil)
    /// it is posted: a lost request costs more than a stale notification, which the next clear or
    /// reconcile removes.
    public static func shouldPost(time: Int64, requestID: String, clearTime: Int64?, waiting: Set<String>?) -> Bool {
        if let clearTime, clearTime >= time { return false }
        guard let waiting else { return true }
        return waiting.contains(requestID)
    }

    /// Splits released `entries` into those to post and those already settled. The server is
    /// asked once per profile and reply session, and only for entries no clear settled.
    /// `waiting` returns nil when the server couldn't be asked.
    public static func decide(
        _ entries: [Entry],
        clearTime: (_ key: String) -> Int64?,
        waiting: (_ profileID: String, _ replySessionID: String) async -> Set<String>?
    ) async -> (post: [Entry], settled: [Entry]) {
        var answers: [String: Set<String>?] = [:]
        var post: [Entry] = []
        var settled: [Entry] = []
        for entry in entries {
            if let cleared = clearTime(entry.key), cleared >= entry.time {
                settled.append(entry)
                continue
            }
            let scope = entry.profileID + "\u{1F}" + entry.replySessionID
            if answers[scope] == nil {
                answers[scope] = .some(await waiting(entry.profileID, entry.replySessionID))
            }
            let ids = answers[scope] ?? nil
            if shouldPost(time: entry.time, requestID: entry.requestID, clearTime: nil, waiting: ids) {
                post.append(entry)
            } else {
                settled.append(entry)
            }
        }
        return (post, settled)
    }
}

extension PushHeld.Entry: Sendable where Payload: Sendable {}
extension PushHeld: Sendable where Payload: Sendable {}
