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
    /// Where the device is registered: core push or the notifications plugin. Nil in records
    /// saved before the plugin existed, which were all core.
    public var path: PushRegistrationPath?
    /// Why the server hasn't taken `level` yet. Nil once it has, and in unaccepted records saved
    /// before this existed, which were all `pluginNeeded`.
    public var failure: PushRegistrationFailure?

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
        registeredAt: Date? = nil,
        path: PushRegistrationPath? = nil,
        failure: PushRegistrationFailure? = nil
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
        self.path = path
        self.failure = failure
    }

    /// The path a server-side delete or update goes to.
    public var registeredPath: PushRegistrationPath { path ?? .core }

    /// Why a kept choice is still waiting, for a record the server hasn't accepted.
    public var pendingReason: PushRegistrationFailure? {
        accepted ? nil : (failure ?? .pluginNeeded)
    }
}

/// Why a kept choice hasn't reached the server yet.
public nonisolated enum PushRegistrationFailure: String, Codable, Equatable, Sendable {
    /// Core push can't be used and the notifications plugin doesn't answer.
    case pluginNeeded
    /// The server, the relay or the network failed. The next refresh tries again.
    case failed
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
    case registered(PushNotificationLevel, PushRegistrationPath)
    /// v1 server.
    case requiresV2
    /// Core push doesn't offer push or refuses this app's relay, and the notifications plugin
    /// doesn't answer. The choice is kept so a later refresh (or the plugin setup) can succeed.
    case pluginNeeded
    /// Push isn't available in this build (no relay, no Firebase).
    case unavailable
    /// Anything else: offline, a timeout, the relay or the server failing. A new choice is kept
    /// so a later refresh can send it.
    case failed
}

/// Registers this phone for one Connection Profile's pushes: mints or reuses a relay callback,
/// keeps a key pair per ref, and puts the device on the server.
///
/// - A saved callback is reused while more than 3 days remain and the token, platform and
///   public key are unchanged; otherwise a new one is minted.
/// - Core push is always tried first. When core doesn't offer push (404) or refuses the relay, the
///   device goes through the notifications plugin's RPC if its `info` answers; otherwise the
///   outcome is `pluginNeeded`. A plugin registration moves to core once core accepts the relay,
///   and the plugin's copy is removed so each event is delivered once.
/// - A choice the server hasn't taken (`pluginNeeded`, or `failed` while it was unreachable) is
///   kept unaccepted with its reason, so a later refresh sends it, as on Android. A failed refresh
///   of a level the server already has changes nothing.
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
        let outcome = await register(level, connection: connection, relay: relay)
        if outcome == .failed { keepAfterFailure(level: level, profileID: profileID) }
        return outcome
    }

    private func register(
        _ level: PushNotificationLevel,
        connection: ServerConnection,
        relay: any PushRelayClient
    ) async -> PushRegistrationOutcome {
        let profileID = connection.profileID
        let remote = makeRemote(connection)
        let coreOffered: Bool
        do {
            coreOffered = try await remote.offersPush()
        } catch PushRemoteError.unsupportedProtocol {
            return .requiresV2
        } catch {
            DiagnosticLog.warning(.connection, "push offer check failed profile=\(profileID)")
            return .failed
        }
        let previous = store.record(profileID: profileID)
        // Without core, ask the plugin before minting anything.
        if !coreOffered {
            switch await pluginAvailability(remote) {
            case nil: return .failed
            case false?: return keepForLater(level: level, previous: previous, profileID: profileID)
            case true?: break
            }
        }

        let fcmToken: String
        do {
            guard let value = try await token(), !value.isEmpty else { return .failed }
            fcmToken = value
        } catch {
            DiagnosticLog.warning(.connection, "push token unavailable")
            return .failed
        }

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
            registeredAt: reusable?.registeredAt,
            path: reusable?.path,
            // Only saved unaccepted, by the plugin-needed paths below; a success clears it.
            failure: .pluginNeeded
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

        var serverKey: String?
        var path = PushRegistrationPath.core
        if coreOffered {
            do {
                serverKey = try await remote.registerDevice(registration)
            } catch PushRemoteError.relayNotAllowed, PushRemoteError.notOffered {
                DiagnosticLog.info(.connection, "push core refused the relay profile=\(profileID)")
            } catch {
                DiagnosticLog.warning(.connection, "push device register failed profile=\(profileID)")
                if isNewRef { keys.remove(ref: ref) }
                return .failed
            }
            if serverKey == nil {
                switch await pluginAvailability(remote) {
                case nil:
                    if isNewRef { keys.remove(ref: ref) }
                    return .failed
                case false?:
                    // Keys and callback stay with the kept choice for the next try.
                    store.save(record)
                    return .pluginNeeded
                case true?:
                    break
                }
            }
        }
        if serverKey == nil {
            path = .plugin
            do {
                serverKey = try await remote.pluginRegisterDevice(registration)
            } catch PushRemoteError.pluginUnavailable {
                store.save(record)
                return .pluginNeeded
            } catch {
                DiagnosticLog.warning(.connection, "push plugin register failed profile=\(profileID)")
                if isNewRef { keys.remove(ref: ref) }
                return .failed
            }
        }
        do {
            let shared = try PushCrypto.sharedKey(privateKey: privateKey, serverPublicKey: serverKey ?? "", ref: ref)
            try keys.saveSharedKey(shared, ref: ref)
        } catch {
            DiagnosticLog.warning(.connection, "push server key unusable profile=\(profileID)")
            if isNewRef { keys.remove(ref: ref) }
            return .failed
        }
        if let previous, previous.ref != ref {
            // The old device would keep sending boxes this phone can no longer open. A ref the
            // server never accepted (a choice kept while it was unreachable) has nothing to delete.
            if previous.registeredAt != nil {
                let removed = (try? await remote.removeDevice(deviceID: previous.ref, path: previous.registeredPath)) != nil
                bury(previous, serverTold: removed)
            }
            keys.remove(ref: previous.ref)
            ledger?.update { $0.removeAll(ref: previous.ref) }
        } else if let previous, previous.registeredAt != nil, previous.path == .plugin, path == .core {
            // `registeredAt`, not `accepted`: a level change kept after a failure is unaccepted,
            // and the plugin still has the device.
            // Moved to core: the plugin's copy would deliver every event a second time.
            do {
                try await remote.pluginRemoveDevice(deviceID: ref)
                DiagnosticLog.info(.connection, "push moved from plugin to core profile=\(profileID)")
            } catch {
                DiagnosticLog.info(.connection, "push plugin remove after move failed profile=\(profileID)")
            }
        }
        record.accepted = true
        record.registeredAt = now()
        record.path = path
        record.failure = nil
        store.save(record)
        DiagnosticLog.info(.connection, "push registered profile=\(profileID) level=\(level.rawValue) path=\(path.rawValue)")
        return .registered(level, path)
    }

    /// True when the plugin's `info` answers, false when it doesn't, nil when the server couldn't
    /// be asked at all.
    private func pluginAvailability(_ remote: any PushRemote) async -> Bool? {
        do {
            return try await remote.pluginInfo() != nil
        } catch {
            DiagnosticLog.info(.connection, "push plugin info failed")
            return nil
        }
    }

    /// Plugin needed: keep the choice (unaccepted) so a refresh or the plugin setup retries it.
    private func keepForLater(level: PushNotificationLevel, previous: PushRegistrationRecord?, profileID: String) -> PushRegistrationOutcome {
        var kept = previous ?? PushRegistrationRecord(profileID: profileID, ref: PushCrypto.newRef(), level: level)
        kept.level = level
        kept.accepted = false
        kept.failure = .pluginNeeded
        store.save(kept)
        return .pluginNeeded
    }

    /// Failed: keep the choice (unaccepted) so the next refresh sends it, as Android does. The
    /// ref, keys and callback already saved stay. A level the server already has stays accepted:
    /// only a failed refresh of it, which the daily refresh retries anyway.
    private func keepAfterFailure(level: PushNotificationLevel, profileID: String) {
        let saved = store.record(profileID: profileID)
        if let saved, saved.accepted, saved.level == level { return }
        var kept = saved ?? PushRegistrationRecord(profileID: profileID, ref: PushCrypto.newRef(), level: level)
        kept.level = level
        kept.accepted = false
        kept.failure = .failed
        store.save(kept)
        DiagnosticLog.info(.connection, "push choice kept for retry profile=\(profileID) level=\(level.rawValue)")
    }

    /// Whether the plugin's `info` answers on this connection. Nil when it couldn't be asked.
    public func pluginAnswers(connection: ServerConnection) async -> Bool? {
        guard connection.serverProtocol == .v2 else { return false }
        return await pluginAvailability(makeRemote(connection))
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
                try await makeRemote(connection).removeDevice(deviceID: record.ref, path: record.registeredPath)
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
                try await makeRemote(connection).removeDevice(deviceID: entry.ref, path: entry.pendingPath ?? .core)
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
                pendingPath: serverTold ? nil : record.path,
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
