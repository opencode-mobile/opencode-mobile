import Foundation
import Testing
@testable import OpenCode_Mobile

/// Core push first, the notifications plugin when core can't take our relay (#1171).
struct PushPluginPathTests {
    typealias Harness = PushRegistrationTests.Harness
    static let v2 = PushRegistrationTests.v2

    @Test func coreAccepting_neverAsksThePlugin() async throws {
        let h = Harness()
        h.remote.pluginInfoResult = .success(PushPluginInfo(version: "1.0.0", protocolVersion: 1))
        #expect(await h.registration.setLevel(.everything, connection: Self.v2) == .registered(.everything, .core))
        #expect(h.remote.pluginInfoCalls == 0)
        #expect(h.remote.pluginRegistrations.isEmpty)
        #expect(h.store.record(profileID: "profile-1")?.path == .core)
    }

    @Test func coreRefusingTheRelay_registersThroughThePlugin() async throws {
        let h = Harness()
        h.remote.registerError = PushRemoteError.relayNotAllowed
        h.remote.pluginInfoResult = .success(PushPluginInfo(version: "1.0.0", protocolVersion: 1))
        #expect(await h.registration.setLevel(.needsMe, connection: Self.v2) == .registered(.needsMe, .plugin))
        let record = try #require(h.store.record(profileID: "profile-1"))
        #expect(record.accepted)
        #expect(record.path == .plugin)
        let sent = try #require(h.remote.pluginRegistrations.first)
        #expect(sent.deviceID == record.ref)
        #expect(sent.level == .needsMe)
        // The extension's key is the one the plugin derives.
        let privateKey = try #require(h.keys.privateKey(ref: record.ref))
        let expected = try PushCrypto.sharedKey(
            privateKey: h.remote.pluginPrivateKey,
            serverPublicKey: try PushCrypto.publicKeyBase64(privateKey: privateKey),
            ref: record.ref
        )
        #expect(h.keys.sharedKey(ref: record.ref) == expected)
    }

    @Test func coreNotOffered_goesStraightToThePlugin() async {
        let h = Harness()
        h.remote.offers = .success(false)
        h.remote.pluginInfoResult = .success(PushPluginInfo())
        #expect(await h.registration.setLevel(.everything, connection: Self.v2) == .registered(.everything, .plugin))
        #expect(h.remote.registrations.isEmpty)
    }

    @Test func coreRefusingAndNoPlugin_keepsKeysAndCallbackForTheRetry() async throws {
        let h = Harness()
        h.remote.registerError = PushRemoteError.relayNotAllowed
        #expect(await h.registration.setLevel(.everything, connection: Self.v2) == .pluginNeeded)
        let record = try #require(h.store.record(profileID: "profile-1"))
        #expect(!record.accepted)
        #expect(h.keys.privateKey(ref: record.ref) != nil)
        // The plugin loads later: the next refresh registers through it with the same callback.
        h.remote.pluginInfoResult = .success(PushPluginInfo())
        #expect(await h.registration.refresh(connection: Self.v2, tokenChanged: false) == .registered(.everything, .plugin))
        #expect(h.relay.calls.count == 1)
    }

    @Test func pluginInfoFailing_isAFailureNotPluginNeeded() async {
        let h = Harness()
        h.remote.offers = .success(false)
        h.remote.pluginInfoResult = .failure(URLError(.timedOut))
        #expect(await h.registration.setLevel(.everything, connection: Self.v2) == .failed)
        // Kept for the next refresh (#1176), as a failure rather than a missing plugin.
        #expect(h.store.records().map(\.pendingReason) == [.failed])
    }

    @Test func pluginRefusingTheInput_failsAndKeepsTheChoiceForARetry() async {
        let h = Harness()
        h.remote.offers = .success(false)
        h.remote.pluginInfoResult = .success(PushPluginInfo())
        h.remote.pluginRegisterError = PushRemoteError.pluginInvalid(reason: "bad callback URL")
        #expect(await h.registration.setLevel(.everything, connection: Self.v2) == .failed)
        #expect(h.store.records().map(\.pendingReason) == [.failed])
        #expect(h.store.records().first?.level == .everything)
    }

    @Test func coreStartingToAccept_movesToCoreAndRemovesThePluginCopy() async throws {
        let h = Harness()
        h.remote.registerError = PushRemoteError.relayNotAllowed
        h.remote.pluginInfoResult = .success(PushPluginInfo())
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let ref = try #require(h.store.record(profileID: "profile-1")?.ref)

        h.remote.registerError = nil
        h.clock.advance(days: 1)
        #expect(await h.registration.refresh(connection: Self.v2, tokenChanged: false) == .registered(.everything, .core))
        let record = try #require(h.store.record(profileID: "profile-1"))
        #expect(record.path == .core)
        #expect(record.ref == ref)
        #expect(h.remote.pluginRemoved == [ref])
        #expect(h.remote.removed.isEmpty)
        // The key now matches core's server key.
        let privateKey = try #require(h.keys.privateKey(ref: ref))
        let expected = try PushCrypto.sharedKey(
            privateKey: h.remote.serverPrivateKey,
            serverPublicKey: try PushCrypto.publicKeyBase64(privateKey: privateKey),
            ref: ref
        )
        #expect(h.keys.sharedKey(ref: ref) == expected)
    }

    @Test func off_removesOnThePluginWhenRegisteredThere() async throws {
        let h = Harness()
        h.remote.offers = .success(false)
        h.remote.pluginInfoResult = .success(PushPluginInfo())
        _ = await h.registration.setLevel(.everything, connection: Self.v2)
        let ref = try #require(h.store.record(profileID: "profile-1")?.ref)
        #expect(await h.registration.setLevel(.off, connection: Self.v2) == .off)
        #expect(h.remote.pluginRemoved == [ref])
        #expect(h.remote.removed.isEmpty)
        #expect(h.store.record(profileID: "profile-1") == nil)
    }

    @Test func recordsWithoutAPath_areCore() throws {
        let old = #"{"profileID":"p","ref":"3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a","level":"everything","accepted":true,"platform":"ios"}"#
        let record = try JSONDecoder().decode(PushRegistrationRecord.self, from: Data(old.utf8))
        #expect(record.path == nil)
        #expect(record.registeredPath == .core)
    }

    // MARK: Waiting for the plugin

    final class FakeTime: @unchecked Sendable {
        private let lock = NSLock()
        private var seconds: TimeInterval = 0
        var now: Date { lock.withLock { Date(timeIntervalSince1970: seconds) } }
        func sleep(_ interval: TimeInterval) { lock.withLock { seconds += interval } }
    }

    final class Answers: @unchecked Sendable {
        private let lock = NSLock()
        private var calls = 0
        let answerOnCall: Int?
        init(answerOnCall: Int?) { self.answerOnCall = answerOnCall }
        var count: Int { lock.withLock { calls } }
        func ask() -> Bool? {
            lock.withLock {
                calls += 1
                return answerOnCall.map { calls >= $0 } ?? false
            }
        }
    }

    @Test func waiter_returnsAsSoonAsInfoAnswers() async {
        let time = FakeTime()
        let answers = Answers(answerOnCall: 4)
        let waiter = PushPluginWaiter(now: { time.now }, sleep: { time.sleep($0) })
        #expect(await waiter.wait { answers.ask() })
        #expect(answers.count == 4)
        #expect(time.now.timeIntervalSince1970 == 6)
    }

    @Test func waiter_givesUpAfterSixtySeconds() async {
        let time = FakeTime()
        let answers = Answers(answerOnCall: nil)
        let waiter = PushPluginWaiter(now: { time.now }, sleep: { time.sleep($0) })
        #expect(await waiter.wait { answers.ask() } == false)
        #expect(time.now.timeIntervalSince1970 == 60)
        // Asked at 0, 2, …, 60 s.
        #expect(answers.count == 31)
    }

    @Test func waiter_treatsUnreachableAsNotYet() async {
        let time = FakeTime()
        let waiter = PushPluginWaiter(timeout: 4, interval: 2, now: { time.now }, sleep: { time.sleep($0) })
        #expect(await waiter.wait { nil } == false)
    }
}

/// The plugin RPC over HTTP: `POST /api/rpc/opencode-mobile-push/<method>`, `{"input"}` → `{"output"}`.
/// In `PushHTTPTests` so it shares that suite's serialized use of `PushStubURLProtocol`. Error
/// bodies are the ones measured on opencode 2.4.3 (plugin contract, "Update").
extension PushHTTPTests {
    static let rpcUnavailable = #"{"_tag":"RpcError","type":"rpc.unavailable","message":"RPC unavailable"}"#
    static let rpcMethodNotFound = #"{"_tag":"RpcError","type":"rpc.method_not_found","message":"Method not found"}"#
    static let rpcInvalid = #"{"_tag":"RpcError","type":"invalid","message":"callbackURL origin not allowed","data":{"reason":"callbackURL origin not allowed"}}"#
    static let rpcInvalidMessageOnly = #"{"_tag":"RpcError","type":"invalid","message":"bad public key"}"#
    static let rpcNotFound = #"{"_tag":"RpcError","type":"not_found","data":{"deviceID":"3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a"}}"#
    static let rpcInvalidInput = #"{"_tag":"RpcError","type":"rpc.invalid_input","message":"Expected string"}"#
    static let invalidRequest = #"{"_tag":"InvalidRequestError","message":"Invalid JSON"}"#
    static let rpcInternal = #"{"_tag":"RpcInternalError","type":"rpc.internal"}"#
    static let unauthorized = #"{"_tag":"UnauthorizedError"}"#

    final class Sleeps: @unchecked Sendable {
        private let lock = NSLock()
        private var waits: [TimeInterval] = []
        var all: [TimeInterval] { lock.withLock { waits } }
        func record(_ interval: TimeInterval) { lock.withLock { waits.append(interval) } }
    }

    static func pluginRemote(_ sleeps: Sleeps = Sleeps()) -> V2PushRemote {
        V2PushRemote(connection: connection, urlSession: PushStubURLProtocol.session, sleep: { sleeps.record($0) })
    }

    static func pluginRegistration() -> PushDeviceRegistration {
        PushDeviceRegistration(
            deviceID: "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a",
            callbackURL: "https://relay.example.com/v2/notify/a",
            expiresAt: Date(timeIntervalSince1970: 1_800_000_000),
            publicKey: "PUB",
            name: "iPhone",
            level: .everything
        )
    }

    @Test func plugin_info_answers() async throws {
        let remote = Self.pluginRemote()
        PushStubURLProtocol.reset { _ in (200, #"{"output":{"version":"1.2.0","protocol":1}}"#) }
        #expect(try await remote.pluginInfo() == PushPluginInfo(version: "1.2.0", protocolVersion: 1))
        let request = try #require(PushStubURLProtocol.requests.first)
        #expect(request.httpMethod == "POST")
        #expect(request.url?.path == "/api/rpc/opencode-mobile-push/info")
        #expect(request.url?.query == nil)
        let body = try #require(JSONSerialization.jsonObject(with: PushStubURLProtocol.bodies[0]) as? [String: Any])
        #expect((body["input"] as? [String: Any])?.isEmpty == true)
    }

    @Test func plugin_info_unavailableIsRetriedOnceThenMeansNoPlugin() async throws {
        let sleeps = Sleeps()
        PushStubURLProtocol.reset { _ in (400, Self.rpcUnavailable) }
        #expect(try await Self.pluginRemote(sleeps).pluginInfo() == nil)
        #expect(PushStubURLProtocol.requests.count == 2)
        #expect(sleeps.all == [1])

        PushStubURLProtocol.reset { _ in (400, Self.rpcMethodNotFound) }
        #expect(try await Self.pluginRemote().pluginInfo() == nil)
        #expect(PushStubURLProtocol.requests.count == 1)
    }

    @Test func plugin_info_answeringAfterAColdStartRetry() async throws {
        let sleeps = Sleeps()
        PushStubURLProtocol.reset { _ in
            PushStubURLProtocol.requests.count == 1
                ? (400, Self.rpcUnavailable)
                : (200, #"{"output":{"version":"1.0.0","protocol":1}}"#)
        }
        #expect(try await Self.pluginRemote(sleeps).pluginInfo() == PushPluginInfo(version: "1.0.0", protocolVersion: 1))
        #expect(sleeps.all == [1])
    }

    @Test func plugin_info_internalAndAuthErrorsAreFailures() async throws {
        for (status, body) in [(500, Self.rpcInternal), (401, Self.unauthorized)] {
            PushStubURLProtocol.reset { _ in (status, body) }
            await #expect(throws: PushRemoteError.httpStatus(status)) { try await Self.pluginRemote().pluginInfo() }
        }
    }

    @Test func plugin_register_sendsCoresFieldsPlusDeviceID() async throws {
        PushStubURLProtocol.reset { _ in (200, #"{"output":{"publicKey":"KEY"}}"#) }
        #expect(try await Self.pluginRemote().pluginRegisterDevice(Self.pluginRegistration()) == "KEY")
        #expect(PushStubURLProtocol.requests.first?.url?.path == "/api/rpc/opencode-mobile-push/register")
        let body = try #require(JSONSerialization.jsonObject(with: PushStubURLProtocol.bodies[0]) as? [String: Any])
        let input = try #require(body["input"] as? [String: Any])
        #expect(input["deviceID"] as? String == "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a")
        #expect(input["platform"] as? String == "ios")
        #expect(input["expiresAt"] as? Int64 == 1_800_000_000_000)
        #expect((input["settings"] as? [String: String]) == ["default": "all"])
    }

    @Test func plugin_register_mapsTheMeasuredErrors() async throws {
        let cases: [(Int, String, PushRemoteError, Int)] = [
            (400, Self.rpcInvalid, .pluginInvalid(reason: "callbackURL origin not allowed"), 1),
            (400, Self.rpcInvalidMessageOnly, .pluginInvalid(reason: "bad public key"), 1),
            (400, Self.rpcInvalidInput, .pluginInvalid(reason: "Expected string"), 1),
            (400, Self.invalidRequest, .pluginInvalid(reason: "Invalid JSON"), 1),
            (400, Self.rpcNotFound, .pluginInvalid(reason: nil), 1),
            (400, Self.rpcMethodNotFound, .pluginUnavailable, 1),
            (400, Self.rpcUnavailable, .pluginUnavailable, 2),
            (401, Self.unauthorized, .httpStatus(401), 1),
            (500, Self.rpcInternal, .httpStatus(500), 1),
        ]
        for (status, body, error, requests) in cases {
            PushStubURLProtocol.reset { _ in (status, body) }
            await #expect(throws: error) { try await Self.pluginRemote().pluginRegisterDevice(Self.pluginRegistration()) }
            #expect(PushStubURLProtocol.requests.count == requests, "\(body)")
        }
    }

    @Test func plugin_removeAndUpdate_treatAnUnknownDeviceAsDone() async throws {
        let remote = Self.pluginRemote()
        PushStubURLProtocol.reset { _ in (400, Self.rpcNotFound) }
        try await remote.pluginRemoveDevice(deviceID: Self.pluginRegistration().deviceID)
        try await remote.pluginUpdateDevice(deviceID: Self.pluginRegistration().deviceID, paused: true, level: nil)
        PushStubURLProtocol.reset { _ in (400, Self.rpcUnavailable) }
        await #expect(throws: PushRemoteError.pluginUnavailable) {
            try await remote.pluginRemoveDevice(deviceID: Self.pluginRegistration().deviceID)
        }
    }

    @Test func plugin_removeAndUpdate_useTheirMethods() async throws {
        let remote = Self.pluginRemote()
        PushStubURLProtocol.reset { _ in (200, #"{"output":{}}"#) }
        try await remote.pluginRemoveDevice(deviceID: Self.pluginRegistration().deviceID)
        try await remote.pluginUpdateDevice(deviceID: Self.pluginRegistration().deviceID, paused: true, level: .needsMe)
        #expect(PushStubURLProtocol.requests.map { $0.url?.path } == [
            "/api/rpc/opencode-mobile-push/remove",
            "/api/rpc/opencode-mobile-push/update",
        ])
        let update = try #require(JSONSerialization.jsonObject(with: PushStubURLProtocol.bodies[1]) as? [String: Any])
        let input = try #require(update["input"] as? [String: Any])
        #expect(input["paused"] as? Bool == true)
        #expect((input["settings"] as? [String: String]) == ["default": "attention"])
    }

    @Test func plugin_setupPromptUsesTheSemverRange() {
        #expect(PushPlugin.setupPrompt.contains("opencode plugin add 'github:opencode-mobile/push-plugin#semver:^1'"))
    }
}
