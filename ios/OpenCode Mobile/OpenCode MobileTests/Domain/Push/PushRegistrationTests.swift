import Foundation
import Testing
@testable import OpenCode_Mobile

// MARK: Fakes

final class FakePushRelay: PushRelayClient, @unchecked Sendable {
    private let lock = NSLock()
    private var _calls: [(token: String, ref: String)] = []
    var result: Result<RelayRegistration, Error>

    init(result: Result<RelayRegistration, Error>) {
        self.result = result
    }

    var calls: [(token: String, ref: String)] {
        lock.lock(); defer { lock.unlock() }
        return _calls
    }

    func register(token: String, ref: String) async throws -> RelayRegistration {
        lock.withLock { _calls.append((token, ref)) }
        return try result.get()
    }
}

final class FakePushRemote: PushRemote, @unchecked Sendable {
    private let lock = NSLock()
    var offers: Result<Bool, Error> = .success(true)
    var registerError: Error?
    var removeError: Error?
    let serverPrivateKey = PushCrypto.newPrivateKey()
    private(set) var registrations: [PushDeviceRegistration] = []
    private(set) var removed: [String] = []

    func offersPush() async throws -> Bool { try offers.get() }

    func registerDevice(_ registration: PushDeviceRegistration) async throws -> String {
        lock.withLock { registrations.append(registration) }
        if let registerError { throw registerError }
        return try PushCrypto.publicKeyBase64(privateKey: serverPrivateKey)
    }

    func removeDevice(deviceID: String) async throws {
        lock.withLock { removed.append(deviceID) }
        if let removeError { throw removeError }
    }

    func updateDevice(deviceID _: String, paused _: Bool?, level _: PushNotificationLevel?) async throws {}
}

final class PushTestClock: @unchecked Sendable {
    private let lock = NSLock()
    private var current: Date

    init(_ start: Date = Date(timeIntervalSince1970: 1_800_000_000)) {
        current = start
    }

    var now: Date {
        lock.lock(); defer { lock.unlock() }
        return current
    }

    func advance(days: Double) {
        lock.lock()
        current = current.addingTimeInterval(days * 24 * 60 * 60)
        lock.unlock()
    }
}

final class PushTokenBox: @unchecked Sendable {
    var value: String? = "fcm-token-1"
}

final class MemoryPushRegistrationStore: PushRegistrationStore, @unchecked Sendable {
    private let lock = NSLock()
    private var stored: [PushRegistrationRecord] = []

    func records() -> [PushRegistrationRecord] {
        lock.lock(); defer { lock.unlock() }
        return stored
    }

    func save(_ record: PushRegistrationRecord) {
        lock.lock(); defer { lock.unlock() }
        stored.removeAll { $0.profileID == record.profileID }
        stored.append(record)
    }

    func remove(profileID: String) {
        lock.lock(); defer { lock.unlock() }
        stored.removeAll { $0.profileID == profileID }
    }

    func removeAll() {
        lock.lock(); defer { lock.unlock() }
        stored.removeAll()
    }
}

// MARK: Tests

struct PushRegistrationTests {
    static let origin = "https://relay.example.com"

    struct Harness {
        let relay: FakePushRelay
        let remote = FakePushRemote()
        let keys = InMemoryPushKeyStore()
        let store = MemoryPushRegistrationStore()
        let ledger = InMemoryPushLedgerStore()
        let tombstones = InMemoryPushTombstoneStore()
        let clock = PushTestClock()
        let token = PushTokenBox()
        let registration: PushRegistration

        var nowMs: Int64 { Int64((clock.now.timeIntervalSince1970 * 1000).rounded()) }

        init(expiresInDays: Double = 30) {
            let clock = self.clock
            relay = FakePushRelay(result: .success(RelayRegistration(
                callbackURL: PushRegistrationTests.origin + "/v2/notify/sealed-1",
                expiresAt: clock.now.addingTimeInterval(expiresInDays * 24 * 60 * 60)
            )))
            let remote = self.remote
            let token = self.token
            registration = PushRegistration(
                relay: relay,
                keys: keys,
                store: store,
                ledger: ledger,
                tombstones: tombstones,
                makeRemote: { _ in remote },
                token: { token.value },
                now: { clock.now },
                deviceName: "iPhone"
            )
        }
    }

    static let v2 = ServerConnection(
        baseURL: URL(string: "http://192.168.1.2:4096/")!,
        password: "test-password",
        serverProtocol: .v2,
        profileID: "profile-1"
    )

    @Test func turningOn_mintsRegistersAndStoresTheSharedKey() async throws {
        let h = Harness()
        let outcome = await h.registration.setLevel(.needsMe, connection: Self.v2)
        #expect(outcome == .registered(.needsMe))
        #expect(h.relay.calls.count == 1)
        let record = try #require(h.store.record(profileID: "profile-1"))
        #expect(PushCrypto.isValidRef(record.ref))
        #expect(record.accepted)
        #expect(record.level == .needsMe)
        #expect(record.tokenDigest != "fcm-token-1")
        let sent = try #require(h.remote.registrations.last)
        #expect(sent.deviceID == record.ref)
        #expect(sent.level.serverValue == "attention")
        #expect(sent.platform == "ios")
        #expect(sent.callbackURL == Self.origin + "/v2/notify/sealed-1")
        // The extension's key matches what the server derives.
        let privateKey = try #require(h.keys.privateKey(ref: record.ref))
        let expected = try PushCrypto.sharedKey(
            privateKey: h.remote.serverPrivateKey,
            serverPublicKey: try PushCrypto.publicKeyBase64(privateKey: privateKey),
            ref: record.ref
        )
        #expect(h.keys.sharedKey(ref: record.ref) == expected)
    }

    @Test func aSavedCallbackIsReusedWhileMoreThanThreeDaysRemain() async {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        h.clock.advance(days: 26)
        _ = await h.registration.setLevel(.needsMe, connection: Self.v2)
        #expect(h.relay.calls.count == 1)
        #expect(h.remote.registrations.count == 2)
        #expect(h.remote.registrations[0].deviceID == h.remote.registrations[1].deviceID)
    }

    @Test func aCallbackWithThreeDaysOrLessLeftIsMintedAgain() async {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        h.clock.advance(days: 27.5)
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        #expect(h.relay.calls.count == 2)
    }

    @Test func aNewTokenMintsAgainUnderTheSameRef() async {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        h.token.value = "fcm-token-2"
        let outcome = await h.registration.refresh(connection: Self.v2, tokenChanged: true)
        #expect(outcome == .registered(.everything))
        #expect(h.relay.calls.count == 2)
        #expect(h.relay.calls[0].ref == h.relay.calls[1].ref)
    }

    @Test func refreshRunsAtMostOnceADay() async {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        #expect(await h.registration.refresh(connection: Self.v2, tokenChanged: false) == nil)
        h.clock.advance(days: 1)
        #expect(await h.registration.refresh(connection: Self.v2, tokenChanged: false) == .registered(.everything))
        #expect(h.remote.registrations.count == 2)
    }

    @Test func off_deletesTheDeviceAndForgetsEverything() async throws {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let ref = try #require(h.store.record(profileID: "profile-1")?.ref)
        #expect(await h.registration.setLevel(.off, connection: Self.v2) == .off)
        #expect(h.remote.removed == [ref])
        #expect(h.store.record(profileID: "profile-1") == nil)
        #expect(h.keys.privateKey(ref: ref) == nil)
        #expect(h.keys.sharedKey(ref: ref) == nil)
    }

    @Test func v1_requiresV2() async {
        let h = Harness()
        let v1 = ServerConnection(baseURL: URL(string: "http://192.168.1.2:4096/")!, password: "test-password", serverProtocol: .v1, profileID: "p")
        #expect(await h.registration.setLevel(.everything, connection: v1) == .requiresV2)
        #expect(h.relay.calls.isEmpty)
    }

    @Test func pushNotOffered_needsAServerUpdateAndMintsNothing() async throws {
        let h = Harness()
        h.remote.offers = .success(false)
        #expect(await h.registration.setLevel(.everything, connection: Self.v2) == .serverUpdateNeeded)
        #expect(h.relay.calls.isEmpty)
        #expect(h.remote.registrations.isEmpty)
        let record = try #require(h.store.record(profileID: "profile-1"))
        #expect(record.level == .everything)
        #expect(!record.accepted)
        #expect(record.pendingReason == .serverUpdateNeeded)
        #expect(h.keys.privateKey(ref: record.ref) == nil)
    }

    @Test func aDeviceRegister404_needsAServerUpdate() async throws {
        let h = Harness()
        h.remote.registerError = PushRemoteError.notOffered
        #expect(await h.registration.setLevel(.everything, connection: Self.v2) == .serverUpdateNeeded)
        #expect(h.store.record(profileID: "profile-1")?.pendingReason == .serverUpdateNeeded)
    }

    @Test func relayRefusal_needsAServerUpdateAndKeepsTheChoiceForALaterRetry() async throws {
        let h = Harness()
        h.remote.registerError = PushRemoteError.relayNotAllowed
        #expect(await h.registration.setLevel(.needsMe, connection: Self.v2) == .serverUpdateNeeded)
        let record = try #require(h.store.record(profileID: "profile-1"))
        #expect(record.level == .needsMe)
        #expect(!record.accepted)
        #expect(record.pendingReason == .serverUpdateNeeded)
        // Keys and callback stay, so the retry after the server update mints nothing new.
        #expect(h.keys.privateKey(ref: record.ref) != nil)
        // The server is updated: the next foreground retries even within the day.
        h.remote.registerError = nil
        #expect(await h.registration.refresh(connection: Self.v2, tokenChanged: false) == .registered(.needsMe))
        #expect(h.relay.calls.count == 1)
        #expect(h.store.record(profileID: "profile-1")?.accepted == true)
    }

    @Test func otherFailures_keepTheChoiceButDropTheNewKey() async throws {
        let h = Harness()
        h.remote.registerError = PushRemoteError.httpStatus(500)
        #expect(await h.registration.setLevel(.everything, connection: Self.v2) == .failed)
        let kept = try #require(h.store.record(profileID: "profile-1"))
        #expect(kept.level == .everything)
        #expect(!kept.accepted)
        #expect(kept.pendingReason == .failed)
        let ref = h.relay.calls.first?.ref ?? ""
        #expect(h.keys.privateKey(ref: ref) == nil)
    }

    @Test func aChoiceMadeWhileUnreachable_isKeptAndSentOnTheNextRefresh() async throws {
        let h = Harness()
        h.remote.offers = .failure(URLError(.cannotConnectToHost))
        #expect(await h.registration.setLevel(.needsMe, connection: Self.v2) == .failed)
        let kept = try #require(h.store.record(profileID: "profile-1"))
        #expect(kept.level == .needsMe)
        #expect(kept.pendingReason == .failed)
        #expect(h.relay.calls.isEmpty)

        // Still unreachable on the next foreground: still kept.
        #expect(await h.registration.refresh(connection: Self.v2, tokenChanged: false) == .failed)
        #expect(h.store.record(profileID: "profile-1")?.level == .needsMe)

        // Back: the kept choice goes out, and nothing is deleted for the ref that never registered.
        h.remote.offers = .success(true)
        #expect(await h.registration.refresh(connection: Self.v2, tokenChanged: false) == .registered(.needsMe))
        let record = try #require(h.store.record(profileID: "profile-1"))
        #expect(record.accepted)
        #expect(record.pendingReason == nil)
        #expect(h.remote.removed.isEmpty)
        #expect(h.tombstones.read().entries.isEmpty)
    }

    @Test func aLevelChangeWhileUnreachable_keepsTheRefAndIsRetried() async throws {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let ref = try #require(h.store.record(profileID: "profile-1")?.ref)
        h.remote.offers = .failure(URLError(.timedOut))
        #expect(await h.registration.setLevel(.needsMe, connection: Self.v2) == .failed)
        let kept = try #require(h.store.record(profileID: "profile-1"))
        #expect(kept.ref == ref)
        #expect(kept.level == .needsMe)
        #expect(!kept.accepted)
        h.remote.offers = .success(true)
        #expect(await h.registration.refresh(connection: Self.v2, tokenChanged: false) == .registered(.needsMe))
        #expect(h.remote.registrations.last?.deviceID == ref)
        #expect(h.remote.registrations.last?.level == .needsMe)
    }

    @Test func aFailedRefreshOfTheLevelTheServerHas_changesNothing() async throws {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        h.clock.advance(days: 1)
        h.remote.offers = .failure(URLError(.notConnectedToInternet))
        #expect(await h.registration.refresh(connection: Self.v2, tokenChanged: false) == .failed)
        let record = try #require(h.store.record(profileID: "profile-1"))
        #expect(record.accepted)
        #expect(record.pendingReason == nil)
    }

    @Test func recordsWithoutAReason_waitForAServerUpdate() async throws {
        // Records saved before the reason existed were all waiting on the server.
        let legacy = PushRegistrationRecord(profileID: "p", ref: PushCrypto.newRef(), level: .needsMe)
        #expect(legacy.pendingReason == .serverUpdateNeeded)
        let data = try JSONEncoder().encode(legacy)
        let decoded = try JSONDecoder().decode(PushRegistrationRecord.self, from: data)
        #expect(decoded.failure == nil)
    }

    /// Records saved by earlier builds: a `path` key, and reasons since retired. They still
    /// decode, and nothing else in the list is lost.
    @Test func recordsFromEarlierBuilds_decode() throws {
        let json = #"""
        [
          {"profileID":"a","ref":"ref-a","level":"everything","accepted":true,"platform":"ios","path":"plugin"},
          {"profileID":"b","ref":"ref-b","level":"needsMe","accepted":false,"platform":"ios","path":"core","failure":"pluginNeeded"},
          {"profileID":"c","ref":"ref-c","level":"needsMe","accepted":false,"platform":"ios","failure":"relayNotAllowed"},
          {"profileID":"d","ref":"ref-d","level":"needsMe","accepted":false,"platform":"ios","failure":"failed"},
          {"profileID":"e","ref":"ref-e","level":"needsMe","accepted":false,"platform":"ios","failure":"somethingNew"}
        ]
        """#
        let defaults = try #require(UserDefaults(suiteName: "push-legacy-\(UUID().uuidString)"))
        defaults.set(Data(json.utf8), forKey: "push_registrations_v1")
        let records = UserDefaultsPushRegistrationStore(defaults: defaults).records()
        #expect(records.map(\.profileID) == ["a", "b", "c", "d", "e"])
        #expect(records.map(\.pendingReason) == [nil, .serverUpdateNeeded, .serverUpdateNeeded, .failed, .failed])
        #expect(records[0].accepted)
    }

    @Test func tombstonesFromEarlierBuilds_decode() throws {
        let json = #"""
        {"entries":[{"ref":"ref-a","forgottenAt":1,"expiresAt":2,"pendingProfileID":"a","pendingPath":"plugin"}]}
        """#
        let tombstones = try JSONDecoder().decode(PushTombstones.self, from: Data(json.utf8))
        #expect(tombstones.entries.map(\.pendingProfileID) == ["a"])
    }

    @Test func noRelay_isUnavailable() async {
        let registration = PushRegistration(
            relay: nil,
            keys: InMemoryPushKeyStore(),
            store: MemoryPushRegistrationStore(),
            token: { "t" },
            deviceName: "iPhone"
        )
        #expect(!registration.isAvailable)
        #expect(await registration.setLevel(.everything, connection: Self.v2) == .unavailable)
    }

    @Test func aRefWhoseKeyIsGoneStartsOverAndRemovesTheOldDevice() async throws {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let old = try #require(h.store.record(profileID: "profile-1")?.ref)
        h.keys.remove(ref: old)
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let new = try #require(h.store.record(profileID: "profile-1")?.ref)
        #expect(new != old)
        #expect(h.remote.removed == [old])
        #expect(h.relay.calls.count == 2)
        // Pushes still on their way for the old ref show nothing.
        #expect(h.tombstones.read().contains(ref: old, now: h.nowMs))
        #expect(!h.tombstones.read().contains(ref: new, now: h.nowMs))
    }

    // MARK: Forgotten refs

    @Test func off_whileTheServerIsUnreachable_hidesItsLaterPushesAndRetriesTheDelete() async throws {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let ref = try #require(h.store.record(profileID: "profile-1")?.ref)
        h.remote.removeError = URLError(.cannotConnectToHost)
        #expect(await h.registration.setLevel(.off, connection: Self.v2) == .off)
        #expect(h.keys.sharedKey(ref: ref) == nil)

        // The server never heard, so it keeps pushing: the extension shows nothing for it.
        let envelope = PushEnvelope(ref: ref, box: "AAAA")
        let decision = PushReceiver.receive(envelope, keys: h.keys, ledger: h.ledger, tombstones: h.tombstones, nowMs: h.nowMs)
        #expect(decision == .forgotten)
        #expect(h.tombstones.read().pendingDeletes(now: h.nowMs).map(\.pendingProfileID) == ["profile-1"])

        // Still unreachable: the entry waits.
        await h.registration.retryForgottenDeletes { _ in Self.v2 }
        #expect(h.tombstones.read().pendingDeletes(now: h.nowMs).count == 1)

        // Reachable again: the DELETE goes out once and is not repeated.
        h.remote.removeError = nil
        await h.registration.retryForgottenDeletes { _ in Self.v2 }
        #expect(h.remote.removed == [ref, ref, ref])
        #expect(h.tombstones.read().pendingDeletes(now: h.nowMs).isEmpty)
        await h.registration.retryForgottenDeletes { _ in Self.v2 }
        #expect(h.remote.removed.count == 3)
        // A push that was already on its way is still hidden.
        #expect(PushReceiver.receive(envelope, keys: h.keys, ledger: h.ledger, tombstones: h.tombstones, nowMs: h.nowMs) == .forgotten)
    }

    @Test func off_withTheServerTold_isListedButNotRetried() async throws {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let ref = try #require(h.store.record(profileID: "profile-1")?.ref)
        _ = await h.registration.setLevel(.off, connection: Self.v2)
        #expect(h.tombstones.read().contains(ref: ref, now: h.nowMs))
        #expect(h.tombstones.read().pendingDeletes(now: h.nowMs).isEmpty)
        await h.registration.retryForgottenDeletes { _ in Self.v2 }
        #expect(h.remote.removed == [ref])
    }

    @Test func aRemovedProfileWithoutCredentialsIsHiddenAndLeftAlone() async throws {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let ref = try #require(h.store.record(profileID: "profile-1")?.ref)
        await h.registration.forget(profileID: "profile-1", connection: nil)
        #expect(h.remote.removed.isEmpty)
        #expect(PushReceiver.receive(PushEnvelope(ref: ref, box: "AAAA"), keys: h.keys, ledger: h.ledger, tombstones: h.tombstones, nowMs: h.nowMs)
            == .forgotten)
        // The profile is gone: there is nobody to send the DELETE as.
        await h.registration.retryForgottenDeletes { _ in nil }
        #expect(h.remote.removed.isEmpty)
        #expect(h.tombstones.read().pendingDeletes(now: h.nowMs).count == 1)
    }

    @Test func aForgottenRefStopsBeingHiddenWhenItsCallbackExpires() async throws {
        let h = Harness(expiresInDays: 30)
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let ref = try #require(h.store.record(profileID: "profile-1")?.ref)
        h.remote.removeError = URLError(.timedOut)
        _ = await h.registration.setLevel(.off, connection: Self.v2)
        h.clock.advance(days: 29)
        #expect(h.tombstones.read().contains(ref: ref, now: h.nowMs))
        h.clock.advance(days: 2)
        #expect(!h.tombstones.read().contains(ref: ref, now: h.nowMs))
        // Nothing left to retry either.
        h.remote.removeError = nil
        await h.registration.retryForgottenDeletes { _ in Self.v2 }
        #expect(h.remote.removed == [ref])
    }

    @Test func aRefThatWasNeverForgottenKeepsTheGenericText() async throws {
        let h = Harness()
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let ref = try #require(h.store.record(profileID: "profile-1")?.ref)
        // A box that doesn't open, and a ref this phone doesn't know: both stay unreadable.
        #expect(PushReceiver.receive(PushEnvelope(ref: ref, box: "AAAA"), keys: h.keys, ledger: h.ledger, tombstones: h.tombstones, nowMs: h.nowMs)
            == .unreadable)
        #expect(PushReceiver.receive(PushEnvelope(ref: PushCrypto.newRef(), box: "AAAA"), keys: h.keys, ledger: h.ledger, tombstones: h.tombstones, nowMs: h.nowMs)
            == .unreadable)
    }
}

// MARK: Relay and remote over HTTP

final class PushStubURLProtocol: URLProtocol {
    nonisolated(unsafe) static var handler: ((URLRequest) -> (Int, String))?
    nonisolated(unsafe) static var requests: [URLRequest] = []
    nonisolated(unsafe) static var bodies: [Data] = []

    static func reset(_ handler: @escaping (URLRequest) -> (Int, String)) {
        self.handler = handler
        requests = []
        bodies = []
    }

    static var session: URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [PushStubURLProtocol.self]
        return URLSession(configuration: configuration)
    }

    override class func canInit(with _: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        Self.requests.append(request)
        Self.bodies.append(Self.body(of: request))
        let (status, body) = Self.handler?(request) ?? (500, "{}")
        let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: "HTTP/1.1", headerFields: nil)!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: Data(body.utf8))
        client?.urlProtocolDidFinishLoading(self)
    }

    override func stopLoading() {}

    private static func body(of request: URLRequest) -> Data {
        if let body = request.httpBody { return body }
        guard let stream = request.httpBodyStream else { return Data() }
        stream.open()
        defer { stream.close() }
        var data = Data()
        var buffer = [UInt8](repeating: 0, count: 4096)
        while stream.hasBytesAvailable {
            let read = stream.read(&buffer, maxLength: buffer.count)
            if read <= 0 { break }
            data.append(buffer, count: read)
        }
        return data
    }
}

@Suite(.serialized)
struct PushHTTPTests {
    static let origin = "https://relay.example.com"

    @Test func relayRegister_sendsAppCheckAndValidatesTheCallback() async throws {
        PushStubURLProtocol.reset { _ in
            (200, #"{"callbackURL":"https://relay.example.com/v2/notify/AbC_-1","expiresAt":"2027-01-01T00:00:00.000Z"}"#)
        }
        let client = try #require(RelayClient(origin: Self.origin + "/", appCheckToken: { "check" }, urlSession: PushStubURLProtocol.session))
        let ref = PushCrypto.newRef()
        let minted = try await client.register(token: "fcm", ref: ref)
        #expect(minted.callbackURL == "https://relay.example.com/v2/notify/AbC_-1")
        #expect(minted.expiresAt == Date(timeIntervalSince1970: 1_798_761_600))
        let request = try #require(PushStubURLProtocol.requests.first)
        #expect(request.url?.absoluteString == "https://relay.example.com/v2/register")
        #expect(request.value(forHTTPHeaderField: "X-Firebase-AppCheck") == "check")
        let body = try #require(JSONSerialization.jsonObject(with: PushStubURLProtocol.bodies[0]) as? [String: String])
        #expect(body == ["token": "fcm", "platform": "ios", "ref": ref])
    }

    @Test func relayRegister_refusesACallbackOnAnotherOrigin() async throws {
        PushStubURLProtocol.reset { _ in
            (200, #"{"callbackURL":"https://evil.example.net/v2/notify/x","expiresAt":"2027-01-01T00:00:00Z"}"#)
        }
        let client = try #require(RelayClient(origin: Self.origin, appCheckToken: { "check" }, urlSession: PushStubURLProtocol.session))
        await #expect(throws: RelayClientError.invalidCallbackURL) {
            try await client.register(token: "fcm", ref: PushCrypto.newRef())
        }
    }

    @Test func relayRegister_mapsStatuses() async throws {
        let client = try #require(RelayClient(origin: Self.origin, appCheckToken: { "check" }, urlSession: PushStubURLProtocol.session))
        for (status, error) in [(400, RelayClientError.badRequest), (401, .unauthorized), (429, .rateLimited), (503, .httpStatus(503))] {
            PushStubURLProtocol.reset { _ in (status, "{}") }
            await #expect(throws: error) { try await client.register(token: "fcm", ref: PushCrypto.newRef()) }
        }
    }

    @Test func callbackValidation() {
        let ok = "https://relay.example.com/v2/notify/AbC_-1"
        #expect(RelayClient.isValidCallbackURL(ok, origin: Self.origin))
        #expect(RelayClient.isValidCallbackURL(ok, origin: "https://RELAY.example.com/"))
        #expect(!RelayClient.isValidCallbackURL("http://relay.example.com/v2/notify/a", origin: Self.origin))
        #expect(!RelayClient.isValidCallbackURL("https://relay.example.com.evil.net/v2/notify/a", origin: Self.origin))
        #expect(!RelayClient.isValidCallbackURL("https://relay.example.com/v2/notify/", origin: Self.origin))
        #expect(!RelayClient.isValidCallbackURL(ok + "?x=1", origin: Self.origin))
        #expect(!RelayClient.isValidCallbackURL(ok + "#f", origin: Self.origin))
        #expect(!RelayClient.isValidCallbackURL(ok + "/more", origin: Self.origin))
        #expect(!RelayClient.isValidCallbackURL("https://u:p@relay.example.com/v2/notify/a", origin: Self.origin))
        #expect(!RelayClient.isValidCallbackURL("https://relay.example.com/v2/notify/" + String(repeating: "a", count: 1025), origin: Self.origin))
        #expect(RelayClient.isValidCallbackURL("https://relay.example.com/v2/notify/" + String(repeating: "a", count: 1024), origin: Self.origin))
        #expect(!RelayClient.isValidCallbackURL("https://relay.example.com:8443/v2/notify/a", origin: Self.origin))
    }

    @Test func originNormalization() {
        #expect(RelayClient.normalizedOrigin("https://relay.example.com/") == "https://relay.example.com")
        #expect(RelayClient.normalizedOrigin(" https://Relay.Example.com:443 ") == "https://relay.example.com")
        #expect(RelayClient.normalizedOrigin("https://relay.example.com:8443") == "https://relay.example.com:8443")
        #expect(RelayClient.normalizedOrigin("") == nil)
        #expect(RelayClient.normalizedOrigin("http://relay.example.com") == nil)
        #expect(RelayClient.normalizedOrigin("https://relay.example.com/path") == nil)
        #expect(RelayClient.normalizedOrigin("$(PUSH_RELAY_URL)") == nil)
    }

    static let connection = ServerConnection(
        baseURL: URL(string: "http://192.168.1.2:4096/")!,
        password: "test-password",
        serverProtocol: .v2,
        profileID: "p"
    )

    @Test func remote_registersWithTheServersShapeAndReadsEitherEnvelope() async throws {
        let ref = PushCrypto.newRef()
        let remote = V2PushRemote(connection: Self.connection, urlSession: PushStubURLProtocol.session)
        PushStubURLProtocol.reset { _ in (200, #"{"data":{"publicKey":"KEY1"}}"#) }
        let registration = PushDeviceRegistration(
            deviceID: ref,
            callbackURL: Self.origin + "/v2/notify/a",
            expiresAt: Date(timeIntervalSince1970: 1_800_000_000.5),
            publicKey: "PUB",
            name: "iPhone",
            level: .needsMe
        )
        #expect(try await remote.registerDevice(registration) == "KEY1")
        let request = try #require(PushStubURLProtocol.requests.first)
        #expect(request.httpMethod == "PUT")
        #expect(request.url?.path == "/api/experimental/push/device/\(ref)")
        #expect(request.value(forHTTPHeaderField: "Authorization")?.hasPrefix("Basic ") == true)
        let body = try #require(JSONSerialization.jsonObject(with: PushStubURLProtocol.bodies[0]) as? [String: Any])
        #expect(body["platform"] as? String == "ios")
        #expect(body["expiresAt"] as? Int64 == 1_800_000_000_500)
        #expect((body["settings"] as? [String: String]) == ["default": "attention"])

        PushStubURLProtocol.reset { _ in (200, #"{"publicKey":"KEY2"}"#) }
        #expect(try await remote.registerDevice(registration) == "KEY2")
    }

    @Test func remote_mapsRelayRefusalAndAbsence() async throws {
        let remote = V2PushRemote(connection: Self.connection, urlSession: PushStubURLProtocol.session)
        let registration = PushDeviceRegistration(
            deviceID: PushCrypto.newRef(), callbackURL: "c", expiresAt: Date(), publicKey: "p", name: "n", level: .everything
        )
        PushStubURLProtocol.reset { _ in (400, #"{"error":"callbackURL must be a /v2/notify/ URL on a notification relay"}"#) }
        await #expect(throws: PushRemoteError.relayNotAllowed) { try await remote.registerDevice(registration) }
        PushStubURLProtocol.reset { _ in (400, #"{"error":"Not allowed: not a notification relay"}"#) }
        await #expect(throws: PushRemoteError.relayNotAllowed) { try await remote.registerDevice(registration) }
        PushStubURLProtocol.reset { _ in (400, #"{"error":"bad"}"#) }
        await #expect(throws: PushRemoteError.httpStatus(400)) { try await remote.registerDevice(registration) }
        PushStubURLProtocol.reset { _ in (404, "") }
        await #expect(throws: PushRemoteError.notOffered) { try await remote.registerDevice(registration) }
        #expect(try await remote.offersPush() == false)
        PushStubURLProtocol.reset { _ in (200, #"{"settings":{},"devices":[],"sessions":[]}"#) }
        #expect(try await remote.offersPush() == true)
        #expect(PushStubURLProtocol.requests.last?.url?.path == "/api/experimental/push")
        PushStubURLProtocol.reset { _ in (404, "") }
        try await remote.removeDevice(deviceID: PushCrypto.newRef())
        #expect(PushStubURLProtocol.requests.last?.httpMethod == "DELETE")
    }

    @Test func v1_isUnsupported() async {
        let v1 = ServerConnection(baseURL: URL(string: "http://192.168.1.2:4096/")!, password: nil, serverProtocol: .v1)
        await #expect(throws: PushRemoteError.unsupportedProtocol) {
            try await PushRemotes.make(connection: v1).offersPush()
        }
    }
}
