import Foundation

/// Refs this phone has forgotten: notifications were turned off, or the profile was removed.
///
/// Forgetting a ref deletes its keys, so a push the server still sends for it can't be opened.
/// Without this list the Notification Service Extension couldn't tell that apart from a push it
/// should be able to read, and would leave the relay's generic text on screen. A ref listed here
/// is shown as nothing instead.
///
/// An entry also remembers whether the server still has to be told (`pendingProfileID`), so the
/// DELETE that failed while the server was unreachable can be sent again later.
///
/// Bounded: at most `maximumCount` entries, each dropped when the callback the server pushes
/// through expires (never later than `maximumRetentionMilliseconds`).
public nonisolated struct PushTombstones: Codable, Equatable, Sendable {
    public static let maximumCount = 32
    /// Kept this long when the callback's expiry is unknown.
    public static let defaultRetentionMilliseconds: Int64 = 30 * 24 * 60 * 60 * 1000
    public static let maximumRetentionMilliseconds: Int64 = 60 * 24 * 60 * 60 * 1000

    public struct Entry: Codable, Equatable, Sendable {
        public var ref: String
        public var forgottenAt: Int64
        public var expiresAt: Int64
        /// The profile whose server hasn't confirmed the DELETE yet; nil once it has.
        public var pendingProfileID: String?
        /// Where that DELETE goes (core or the notifications plugin); nil means core.
        public var pendingPath: PushRegistrationPath?
    }

    public private(set) var entries: [Entry] = []

    public init() {}

    /// Lists `ref`. `callbackExpiresAt` is when the server stops being able to push for it;
    /// `pendingProfileID` names the profile to retry the DELETE with, nil when it went through.
    public mutating func add(
        ref: String,
        callbackExpiresAt: Int64?,
        pendingProfileID: String?,
        pendingPath: PushRegistrationPath? = nil,
        now: Int64
    ) {
        expire(now: now)
        let latest = now + Self.maximumRetentionMilliseconds
        let expiresAt = min(callbackExpiresAt ?? (now + Self.defaultRetentionMilliseconds), latest)
        entries.removeAll { $0.ref == ref }
        guard expiresAt > now else { return }
        entries.append(Entry(
            ref: ref,
            forgottenAt: now,
            expiresAt: expiresAt,
            pendingProfileID: pendingProfileID,
            pendingPath: pendingProfileID == nil ? nil : pendingPath
        ))
        if entries.count > Self.maximumCount {
            // Oldest first: the newest forgotten refs are the ones still likely to get pushes.
            entries = Array(entries.sorted { $0.forgottenAt < $1.forgottenAt }.suffix(Self.maximumCount))
        }
    }

    public func contains(ref: String, now: Int64) -> Bool {
        entries.contains { $0.ref == ref && $0.expiresAt > now }
    }

    /// Entries whose server still has to be told.
    public func pendingDeletes(now: Int64) -> [Entry] {
        entries.filter { $0.pendingProfileID != nil && $0.expiresAt > now }
    }

    /// The server confirmed the DELETE. The entry stays: a push already on its way still arrives.
    public mutating func markDeleted(ref: String) {
        guard let index = entries.firstIndex(where: { $0.ref == ref }) else { return }
        entries[index].pendingProfileID = nil
    }

    public mutating func expire(now: Int64) {
        entries.removeAll { $0.expiresAt <= now }
    }
}

/// Where the forgotten refs are kept. The app writes it and its Notification Service Extension
/// reads it.
nonisolated public protocol PushTombstoneStore: Sendable {
    /// Loads the list, lets `change` edit it, saves it, and passes back `change`'s result.
    func update<T>(_ change: (inout PushTombstones) -> T) -> T
    func read() -> PushTombstones
}

/// The list in memory, for tests and previews.
public nonisolated final class InMemoryPushTombstoneStore: PushTombstoneStore, @unchecked Sendable {
    private let lock = NSLock()
    private var tombstones = PushTombstones()

    public init() {}

    public func update<T>(_ change: (inout PushTombstones) -> T) -> T {
        lock.lock()
        defer { lock.unlock() }
        return change(&tombstones)
    }

    public func read() -> PushTombstones {
        lock.lock()
        defer { lock.unlock() }
        return tombstones
    }
}

/// The list as one Keychain item in the group the app shares with its extension, readable after
/// first unlock like the keys it stands in for.
public nonisolated struct KeychainPushTombstoneStore: PushTombstoneStore {
    private let keychain: KeychainPushStore
    private static let account = "tombstones"
    private static let lock = NSLock()

    public init(accessGroup: String? = PushKeychainAccessGroup.fromBundle()) {
        keychain = KeychainPushStore(accessGroup: accessGroup)
    }

    public func update<T>(_ change: (inout PushTombstones) -> T) -> T {
        Self.lock.lock()
        defer { Self.lock.unlock() }
        var tombstones = load()
        let before = tombstones
        let result = change(&tombstones)
        if tombstones != before, let data = try? JSONEncoder().encode(tombstones) {
            try? keychain.write(data, account: Self.account)
        }
        return result
    }

    public func read() -> PushTombstones {
        Self.lock.lock()
        defer { Self.lock.unlock() }
        return load()
    }

    private func load() -> PushTombstones {
        keychain.read(account: Self.account)
            .flatMap { try? JSONDecoder().decode(PushTombstones.self, from: $0) } ?? PushTombstones()
    }
}
