import Foundation
import Security

/// The key material for each ref: the phone's private key, and the shared key derived once the
/// server answered with its public key. The Notification Service Extension reads the shared key.
nonisolated public protocol PushKeyStore: Sendable {
    func privateKey(ref: String) -> Data?
    func savePrivateKey(_ key: Data, ref: String) throws
    func sharedKey(ref: String) -> Data?
    func saveSharedKey(_ key: Data, ref: String) throws
    /// Forgets both keys of a ref.
    func remove(ref: String)
}

public nonisolated enum PushKeyStoreError: Error, Equatable {
    case writeFailed(status: Int32)
}

/// The Keychain access group the app shares with its Notification Service Extension, read from the
/// `OpenCodePushKeychainGroup` Info.plist key (`$(AppIdentifierPrefix)…`). Nil when the bundle has none.
public nonisolated enum PushKeychainAccessGroup {
    public static let infoPlistKey = "OpenCodePushKeychainGroup"

    public static func fromBundle(_ bundle: Bundle = .main) -> String? {
        guard let value = bundle.object(forInfoDictionaryKey: infoPlistKey) as? String else { return nil }
        let trimmed = value.trimmingCharacters(in: .whitespacesAndNewlines)
        return isValid(trimmed) ? trimmed : nil
    }

    /// `<TEAMID>.<group>`. An unsigned build leaves the team prefix empty; then the items stay in
    /// the app's own group and the extension can't read them, so pushes keep the generic text.
    static func isValid(_ group: String) -> Bool {
        let parts = group.split(separator: ".", maxSplits: 1)
        guard parts.count == 2, parts[0].count == 10, !parts[1].isEmpty else { return false }
        return parts[0].allSatisfy { ($0.isUppercase || $0.isNumber) && $0.isASCII }
    }
}

/// Generic-password items in the shared access group, readable after first unlock and never
/// leaving this device (no iCloud Keychain, no backup restore onto another phone).
public nonisolated struct KeychainPushStore: Sendable {
    static let service = "dev.opencode.mobile.push"

    private let accessGroup: String?

    public init(accessGroup: String? = PushKeychainAccessGroup.fromBundle()) {
        self.accessGroup = accessGroup
    }

    func read(account: String) -> Data? {
        var query = baseQuery(account: account)
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        guard status == errSecSuccess else { return nil }
        return item as? Data
    }

    func write(_ data: Data, account: String) throws {
        let query = baseQuery(account: account)
        let attributes: [String: Any] = [
            kSecValueData as String: data,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
        ]
        var status = SecItemUpdate(query as CFDictionary, attributes as CFDictionary)
        if status == errSecItemNotFound {
            status = SecItemAdd(query.merging(attributes) { _, new in new } as CFDictionary, nil)
        }
        guard status == errSecSuccess else {
            DiagnosticLog.warning(.connection, "push keychain write failed status=\(status)")
            throw PushKeyStoreError.writeFailed(status: status)
        }
    }

    func delete(account: String) {
        SecItemDelete(baseQuery(account: account) as CFDictionary)
    }

    private func baseQuery(account: String) -> [String: Any] {
        var query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: Self.service,
            kSecAttrAccount as String: account,
            kSecAttrSynchronizable as String: false,
        ]
        if let accessGroup {
            query[kSecAttrAccessGroup as String] = accessGroup
        }
        return query
    }
}

public nonisolated struct KeychainPushKeyStore: PushKeyStore {
    private let keychain: KeychainPushStore

    public init(accessGroup: String? = PushKeychainAccessGroup.fromBundle()) {
        keychain = KeychainPushStore(accessGroup: accessGroup)
    }

    public func privateKey(ref: String) -> Data? {
        keychain.read(account: "private.\(ref)")
    }

    public func savePrivateKey(_ key: Data, ref: String) throws {
        try keychain.write(key, account: "private.\(ref)")
    }

    public func sharedKey(ref: String) -> Data? {
        keychain.read(account: "shared.\(ref)")
    }

    public func saveSharedKey(_ key: Data, ref: String) throws {
        try keychain.write(key, account: "shared.\(ref)")
    }

    public func remove(ref: String) {
        keychain.delete(account: "private.\(ref)")
        keychain.delete(account: "shared.\(ref)")
    }
}

/// The ledger as one Keychain item in the shared group, so the extension and the app see the same
/// order. Two processes writing at the same moment can lose one entry; the worst case is a stale
/// notification that the next reconcile removes.
public nonisolated struct KeychainPushLedgerStore: PushLedgerStore {
    private let keychain: KeychainPushStore
    private static let account = "ledger"
    private static let lock = NSLock()

    public init(accessGroup: String? = PushKeychainAccessGroup.fromBundle()) {
        keychain = KeychainPushStore(accessGroup: accessGroup)
    }

    public func update<T>(_ change: (inout PushLedger) -> T) -> T {
        Self.lock.lock()
        defer { Self.lock.unlock() }
        var ledger = keychain.read(account: Self.account)
            .flatMap { try? JSONDecoder().decode(PushLedger.self, from: $0) } ?? PushLedger()
        let result = change(&ledger)
        if let data = try? JSONEncoder().encode(ledger) {
            try? keychain.write(data, account: Self.account)
        }
        return result
    }

    public func clear() {
        Self.lock.lock()
        defer { Self.lock.unlock() }
        keychain.delete(account: Self.account)
    }
}

/// Keys in memory, for tests and previews.
public nonisolated final class InMemoryPushKeyStore: PushKeyStore, @unchecked Sendable {
    private let lock = NSLock()
    private var privateKeys: [String: Data] = [:]
    private var sharedKeys: [String: Data] = [:]

    public init() {}

    public func privateKey(ref: String) -> Data? {
        lock.lock(); defer { lock.unlock() }
        return privateKeys[ref]
    }

    public func savePrivateKey(_ key: Data, ref: String) throws {
        lock.lock(); defer { lock.unlock() }
        privateKeys[ref] = key
    }

    public func sharedKey(ref: String) -> Data? {
        lock.lock(); defer { lock.unlock() }
        return sharedKeys[ref]
    }

    public func saveSharedKey(_ key: Data, ref: String) throws {
        lock.lock(); defer { lock.unlock() }
        sharedKeys[ref] = key
    }

    public func remove(ref: String) {
        lock.lock(); defer { lock.unlock() }
        privateKeys[ref] = nil
        sharedKeys[ref] = nil
    }
}
