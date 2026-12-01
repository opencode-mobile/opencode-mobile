import CryptoKit
import Foundation

/// One Connection Profile's push registration, kept on this phone.
public nonisolated struct PushRegistrationRecord: Codable, Equatable, Sendable {
    public var profileID: String
    /// The server's `deviceID` for this phone and profile.
    public var ref: String
    /// What the user chose. With `accepted` false the server hasn't taken it yet (it refused the
    /// relay) and a later refresh tries again.
    public var level: PushNotificationLevel
    public var accepted: Bool
    public var callbackURL: String?
    public var callbackExpiresAt: Date?
    /// SHA-256 of the FCM token the callback was minted for. The token itself is not stored.
    public var tokenDigest: String?
    public var platform: String
    /// The base64 public key the callback was registered with.
    public var publicKey: String?
    /// When the server last accepted a registration.
    public var registeredAt: Date?

    public init(
        profileID: String,
        ref: String,
        level: PushNotificationLevel,
        accepted: Bool = false,
        callbackURL: String? = nil,
        callbackExpiresAt: Date? = nil,
        tokenDigest: String? = nil,
        platform: String = "ios",
        publicKey: String? = nil,
        registeredAt: Date? = nil
    ) {
        self.profileID = profileID
        self.ref = ref
        self.level = level
        self.accepted = accepted
        self.callbackURL = callbackURL
        self.callbackExpiresAt = callbackExpiresAt
        self.tokenDigest = tokenDigest
        self.platform = platform
        self.publicKey = publicKey
        self.registeredAt = registeredAt
    }
}

nonisolated public protocol PushRegistrationStore: Sendable {
    func records() -> [PushRegistrationRecord]
    func save(_ record: PushRegistrationRecord)
    func remove(profileID: String)
    func removeAll()
}

nonisolated extension PushRegistrationStore {
    public func record(profileID: String) -> PushRegistrationRecord? {
        records().first { $0.profileID == profileID }
    }

    public func record(ref: String) -> PushRegistrationRecord? {
        records().first { $0.ref == ref }
    }
}

/// Records in UserDefaults. Keys stay in the Keychain; a record restored onto another phone has
/// no key there and is minted again under a new ref.
public nonisolated final class UserDefaultsPushRegistrationStore: PushRegistrationStore, @unchecked Sendable {
    private let defaults: UserDefaults
    private let key: String
    private let lock = NSLock()

    public init(defaults: UserDefaults = .standard, key: String = "push_registrations_v1") {
        self.defaults = defaults
        self.key = key
    }

    public func records() -> [PushRegistrationRecord] {
        lock.lock(); defer { lock.unlock() }
        return read()
    }

    public func save(_ record: PushRegistrationRecord) {
        lock.lock(); defer { lock.unlock() }
        var all = read().filter { $0.profileID != record.profileID }
        all.append(record)
        write(all)
    }

    public func remove(profileID: String) {
        lock.lock(); defer { lock.unlock() }
        write(read().filter { $0.profileID != profileID })
    }

    public func removeAll() {
        lock.lock(); defer { lock.unlock() }
        defaults.removeObject(forKey: key)
    }

    private func read() -> [PushRegistrationRecord] {
        guard let data = defaults.data(forKey: key) else { return [] }
        return (try? JSONDecoder().decode([PushRegistrationRecord].self, from: data)) ?? []
    }

    private func write(_ records: [PushRegistrationRecord]) {
        guard let data = try? JSONEncoder().encode(records) else { return }
        defaults.set(data, forKey: key)
    }
}

/// What turning a level on or off came to.
public nonisolated enum PushRegistrationOutcome: Equatable, Sendable {
    case off
    case registered(PushNotificationLevel)
    /// v1 server.
    case requiresV2
    /// `GET /api/experimental/push` answered 404.
    case notOffered
    /// The server refused the relay's callback URL. The choice is kept for a later retry.
    case relayNotAllowed
    /// Push isn't available in this build (no relay, no Firebase).
    case unavailable
    /// Anything else: offline, a timeout, the relay or the server failing. Nothing was saved.
    case failed
}

/// Registers this phone for one Connection Profile's pushes: mints or reuses a relay callback,
/// keeps a key pair per ref, and puts the device on the server.
///
/// - A saved callback is reused while more than 3 days remain and the token, platform and
///   public key are unchanged; otherwise a new one is minted.
/// - A choice is saved only once the server accepted it, except a relay refusal, which keeps the
///   choice so a later refresh can succeed.
/// - Off, or forgetting a profile, sends DELETE and forgets the ref, keys and callback. The ref
///   goes on the tombstone list, so a push the server still sends for it shows nothing; a DELETE
///   that didn't get through is sent again by `retryForgottenDeletes`.
public actor PushRegistration {
    public static let callbackReuseMargin: TimeInterval = 3 * 24 * 60 * 60
    public static let refreshInterval: TimeInterval = 24 * 60 * 60

    private let relay: (any PushRelayClient)?
    private let keys: any PushKeyStore
    private let store: any PushRegistrationStore
    private let ledger: (any PushLedgerStore)?
    private let tombstones: (any PushTombstoneStore)?
    private let makeRemote: @Sendable (ServerConnection) -> any PushRemote
    private let token: @Sendable () async throws -> String?
    private let now: @Sendable () -> Date
    private let deviceName: String
    private let platform: String

    public init(
        relay: (any PushRelayClient)?,
        keys: any PushKeyStore,
        store: any PushRegistrationStore,
        ledger: (any PushLedgerStore)? = nil,
        tombstones: (any PushTombstoneStore)? = nil,
        makeRemote: @escaping @Sendable (ServerConnection) -> any PushRemote = { PushRemotes.make(connection: $0) },
        token: @escaping @Sendable () async throws -> String?,
        now: @escaping @Sendable () -> Date = { Date() },
        deviceName: String,
        platform: String = "ios"
    ) {
        self.relay = relay
        self.keys = keys
        self.store = store
        self.ledger = ledger
        self.tombstones = tombstones
        self.makeRemote = makeRemote
        self.token = token
        self.now = now
        self.deviceName = deviceName
        self.platform = platform
    }

    public nonisolated var isAvailable: Bool { relay != nil }

    public func record(profileID: String) -> PushRegistrationRecord? {
        store.record(profileID: profileID)
    }

    public func profileID(ref: String) -> String? {
        store.record(ref: ref)?.profileID
    }

    /// Turns the profile's pushes to `level`. `connection` must carry the profile's id, its
    /// credentials and its detected protocol.
    public func setLevel(_ level: PushNotificationLevel, connection: ServerConnection) async -> PushRegistrationOutcome {
        let profileID = connection.profileID
        guard level != .off else {
            await forget(profileID: profileID, connection: connection)
            return .off
        }
        guard connection.serverProtocol == .v2 else { return .requiresV2 }
        guard let relay else { return .unavailable }
        let remote = makeRemote(connection)
        do {
            guard try await remote.offersPush() else { return .notOffered }
        } catch PushRemoteError.unsupportedProtocol {
            return .requiresV2
        } catch {
            DiagnosticLog.warning(.connection, "push offer check failed profile=\(profileID)")
            return .failed
        }
        let fcmToken: String
        do {
            guard let value = try await token(), !value.isEmpty else { return .failed }
            fcmToken = value
        } catch {
            DiagnosticLog.warning(.connection, "push token unavailable")
            return .failed
        }

        let previous = store.record(profileID: profileID)
        // A ref whose private key is gone (a backup restored onto another phone) starts over.
        let reusable = previous.flatMap { keys.privateKey(ref: $0.ref) != nil ? $0 : nil }
        let ref = reusable?.ref ?? PushCrypto.newRef()
        let isNewRef = reusable == nil
        let privateKey: Data
        let publicKey: String
        do {
            if let existing = keys.privateKey(ref: ref) {
                privateKey = existing
            } else {
                privateKey = PushCrypto.newPrivateKey()
                try keys.savePrivateKey(privateKey, ref: ref)
            }
            publicKey = try PushCrypto.publicKeyBase64(privateKey: privateKey)
        } catch {
            DiagnosticLog.warning(.connection, "push key unavailable profile=\(profileID)")
            if isNewRef { keys.remove(ref: ref) }
            return .failed
        }

        let digest = Self.digest(fcmToken)
        let callback: RelayRegistration
        if let reusable, let url = reusable.callbackURL, let expiresAt = reusable.callbackExpiresAt,
           expiresAt.timeIntervalSince(now()) > Self.callbackReuseMargin,
           reusable.tokenDigest == digest, reusable.platform == platform, reusable.publicKey == publicKey {
            callback = RelayRegistration(callbackURL: url, expiresAt: expiresAt)
        } else {
            do {
                callback = try await relay.register(token: fcmToken, ref: ref)
            } catch {
                DiagnosticLog.warning(.connection, "push relay register failed profile=\(profileID)")
                if isNewRef { keys.remove(ref: ref) }
                return .failed
            }
        }

        var record = PushRegistrationRecord(
            profileID: profileID,
            ref: ref,
            level: level,
            accepted: false,
            callbackURL: callback.callbackURL,
            callbackExpiresAt: callback.expiresAt,
            tokenDigest: digest,
            platform: platform,
            publicKey: publicKey,
            registeredAt: reusable?.registeredAt
        )
        let registration = PushDeviceRegistration(
            deviceID: ref,
            callbackURL: callback.callbackURL,
            expiresAt: callback.expiresAt,
            publicKey: publicKey,
            platform: platform,
            name: deviceName,
            level: level
        )
        do {
            let serverKey = try await remote.registerDevice(registration)
            let shared = try PushCrypto.sharedKey(privateKey: privateKey, serverPublicKey: serverKey, ref: ref)
            try keys.saveSharedKey(shared, ref: ref)
        } catch PushRemoteError.relayNotAllowed {
            DiagnosticLog.info(.connection, "push relay not allowed by server profile=\(profileID)")
            store.save(record)
            return .relayNotAllowed
        } catch PushRemoteError.notOffered {
            if isNewRef { keys.remove(ref: ref) }
            return .notOffered
        } catch {
            DiagnosticLog.warning(.connection, "push device register failed profile=\(profileID)")
            if isNewRef { keys.remove(ref: ref) }
            return .failed
        }
        if let previous, previous.ref != ref {
            // The old device would keep sending boxes this phone can no longer open.
            let removed = (try? await remote.removeDevice(deviceID: previous.ref)) != nil
            bury(previous, serverTold: removed)
            keys.remove(ref: previous.ref)
            ledger?.update { $0.removeAll(ref: previous.ref) }
        }
        record.accepted = true
        record.registeredAt = now()
        store.save(record)
        DiagnosticLog.info(.connection, "push registered profile=\(profileID) level=\(level.rawValue)")
        return .registered(level)
    }

    /// Registers again when the FCM token changed, the server hasn't accepted the choice yet, or
    /// the last registration is a day old. Nil when nothing was due.
    public func refresh(connection: ServerConnection, tokenChanged: Bool) async -> PushRegistrationOutcome? {
        guard let record = store.record(profileID: connection.profileID), record.level != .off else { return nil }
        let due = tokenChanged || !record.accepted
            || record.registeredAt.map { now().timeIntervalSince($0) >= Self.refreshInterval } ?? true
        guard due else { return nil }
        return await setLevel(record.level, connection: connection)
    }

    /// Removes the device from the server (best effort) and forgets the ref, keys and callback.
    /// `connection` nil only forgets locally.
    public func forget(profileID: String, connection: ServerConnection?) async {
        guard let record = store.record(profileID: profileID) else { return }
        var serverTold = false
        if let connection, connection.serverProtocol == .v2 {
            do {
                try await makeRemote(connection).removeDevice(deviceID: record.ref)
                serverTold = true
            } catch {
                DiagnosticLog.info(.connection, "push device delete failed profile=\(profileID)")
            }
        }
        bury(record, serverTold: serverTold)
        keys.remove(ref: record.ref)
        ledger?.update { $0.removeAll(ref: record.ref) }
        store.remove(profileID: profileID)
    }

    /// Clear All: forgets every registration locally.
    public func forgetAll() {
        for record in store.records() {
            bury(record, serverTold: false)
            keys.remove(ref: record.ref)
            ledger?.update { $0.removeAll(ref: record.ref) }
        }
        store.removeAll()
    }

    /// Sends the DELETE again for forgotten refs whose server couldn't be told. `connection`
    /// gives a profile's current connection, nil when the profile or its credentials are gone;
    /// such an entry just waits out its expiry.
    public func retryForgottenDeletes(connection: @Sendable (String) async -> ServerConnection?) async {
        guard let tombstones else { return }
        let nowMs = Self.milliseconds(now())
        for entry in tombstones.read().pendingDeletes(now: nowMs) {
            guard let profileID = entry.pendingProfileID,
                  let connection = await connection(profileID), connection.serverProtocol == .v2
            else { continue }
            do {
                try await makeRemote(connection).removeDevice(deviceID: entry.ref)
                tombstones.update { $0.markDeleted(ref: entry.ref) }
                DiagnosticLog.info(.connection, "push forgotten device deleted profile=\(profileID)")
            } catch {
                DiagnosticLog.info(.connection, "push forgotten device delete failed profile=\(profileID)")
            }
        }
    }

    /// Lists a forgotten ref before its keys go, so the extension never sees it keyless and unlisted.
    private func bury(_ record: PushRegistrationRecord, serverTold: Bool) {
        let nowMs = Self.milliseconds(now())
        tombstones?.update {
            $0.add(
                ref: record.ref,
                callbackExpiresAt: record.callbackExpiresAt.map(Self.milliseconds),
                pendingProfileID: serverTold ? nil : record.profileID,
                now: nowMs
            )
        }
    }

    private static func milliseconds(_ date: Date) -> Int64 {
        Int64((date.timeIntervalSince1970 * 1000).rounded())
    }

    static func digest(_ token: String) -> String {
        SHA256.hash(data: Data(token.utf8)).map { String(format: "%02x", $0) }.joined()
    }
}
