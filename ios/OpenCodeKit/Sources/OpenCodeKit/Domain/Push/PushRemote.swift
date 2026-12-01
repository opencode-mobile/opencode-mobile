import Foundation

/// How much a server pushes to this phone for one Connection Profile.
public nonisolated enum PushNotificationLevel: String, Codable, CaseIterable, Sendable, Equatable {
    /// No device on the server (we DELETE it).
    case off
    /// Only what needs an answer: permissions and forms (`attention`).
    case needsMe
    /// Everything, including finished and failed turns (`all`).
    case everything

    /// The server's `settings.default`.
    public var serverValue: String {
        switch self {
        case .off: "none"
        case .needsMe: "attention"
        case .everything: "all"
        }
    }
}

/// What `PUT /api/experimental/push/device/:deviceID` takes.
public nonisolated struct PushDeviceRegistration: Equatable, Sendable {
    public var deviceID: String
    public var callbackURL: String
    public var expiresAt: Date
    public var publicKey: String
    public var platform: String
    public var name: String
    public var level: PushNotificationLevel

    public init(
        deviceID: String,
        callbackURL: String,
        expiresAt: Date,
        publicKey: String,
        platform: String = "ios",
        name: String,
        level: PushNotificationLevel
    ) {
        self.deviceID = deviceID
        self.callbackURL = callbackURL
        self.expiresAt = expiresAt
        self.publicKey = publicKey
        self.platform = platform
        self.name = name
        self.level = level
    }

    /// Core's `PUT` body. The plugin's `register` takes the same fields plus `deviceID`.
    var body: [String: Any] {
        [
            "callbackURL": callbackURL,
            "expiresAt": Int64((expiresAt.timeIntervalSince1970 * 1000).rounded()),
            "publicKey": publicKey,
            "platform": platform,
            "name": name,
            "settings": ["default": level.serverValue],
        ]
    }
}

public nonisolated enum PushRemoteError: Error, Equatable {
    /// A v1 server: push is a v2 API.
    case unsupportedProtocol
    /// `404`: this server doesn't offer push.
    case notOffered
    /// `400` about the callback URL: the server doesn't allow this app's relay (yet).
    case relayNotAllowed
    case httpStatus(Int)
    case invalidResponse
    /// The notifications plugin isn't loaded on this server (its RPC answered non-2xx).
    case pluginUnavailable
    /// The plugin refused the input (4xx); `reason` when the answer carried one.
    case pluginInvalid(reason: String?)
}

/// Which server code a device is registered with: opencode's own push API, or the OpenCode
/// Mobile notifications plugin (`github:opencode-mobile/push-plugin`) through plugin RPC.
public nonisolated enum PushRegistrationPath: String, Codable, Sendable, Equatable {
    case core
    case plugin
}

/// What the plugin's `info` answers.
public nonisolated struct PushPluginInfo: Equatable, Sendable {
    public var version: String?
    public var protocolVersion: Int?

    public init(version: String? = nil, protocolVersion: Int? = nil) {
        self.version = version
        self.protocolVersion = protocolVersion
    }
}

/// The plugin's RPC id and the prompt that asks the agent to install it.
public nonisolated enum PushPlugin {
    public static let rpcID = "opencode-mobile-push"
    /// Sent verbatim as the first prompt of the setup session (plugin contract).
    public static let setupPrompt = "Install the OpenCode Mobile notifications plugin by running `opencode plugin add 'github:opencode-mobile/push-plugin#semver:^1'`. Then confirm it loaded with `opencode plugin list`. Don't change anything else."
    /// How long the app waits for `info` after sending the prompt, and how often it asks.
    public static let setupTimeout: TimeInterval = 60
    public static let setupPollInterval: TimeInterval = 2
}

/// The server's push API (`/api/experimental/push`, v2 only).
nonisolated public protocol PushRemote: Sendable {
    /// `GET /api/experimental/push`: true on 200, false on 404.
    func offersPush() async throws -> Bool
    /// `PUT …/device/:deviceID`; returns the server's base64 X9.63 public key.
    func registerDevice(_ registration: PushDeviceRegistration) async throws -> String
    /// `DELETE …/device/:deviceID`. A device the server no longer has counts as removed.
    func removeDevice(deviceID: String) async throws
    /// `PATCH …/device/:deviceID` with `paused` and/or `settings`.
    func updateDevice(deviceID: String, paused: Bool?, level: PushNotificationLevel?) async throws

    // Plugin RPC: `POST /api/rpc/opencode-mobile-push/<method>` with `{"input": …}` → `{"output": …}`.

    /// `info`. Nil when the plugin doesn't answer with a 2xx (not installed or not loaded).
    func pluginInfo() async throws -> PushPluginInfo?
    /// `register`; returns the server's base64 X9.63 public key.
    func pluginRegisterDevice(_ registration: PushDeviceRegistration) async throws -> String
    /// `remove`.
    func pluginRemoveDevice(deviceID: String) async throws
    /// `update`.
    func pluginUpdateDevice(deviceID: String, paused: Bool?, level: PushNotificationLevel?) async throws
}

nonisolated extension PushRemote {
    public func registerDevice(_ registration: PushDeviceRegistration, path: PushRegistrationPath) async throws -> String {
        switch path {
        case .core: try await registerDevice(registration)
        case .plugin: try await pluginRegisterDevice(registration)
        }
    }

    public func removeDevice(deviceID: String, path: PushRegistrationPath) async throws {
        switch path {
        case .core: try await removeDevice(deviceID: deviceID)
        case .plugin: try await pluginRemoveDevice(deviceID: deviceID)
        }
    }
}

public nonisolated enum PushRemotes {
    /// The remote for a connection's protocol: v2 talks to the server, v1 (or unknown) reports
    /// `unsupportedProtocol` for every call.
    public static func make(connection: ServerConnection, urlSession: URLSession? = nil) -> any PushRemote {
        switch connection.serverProtocol {
        case .v2?: V2PushRemote(connection: connection, urlSession: urlSession)
        case .v1?, nil: UnsupportedPushRemote()
        }
    }
}

public nonisolated struct UnsupportedPushRemote: PushRemote {
    public init() {}
    public func offersPush() async throws -> Bool { throw PushRemoteError.unsupportedProtocol }
    public func registerDevice(_: PushDeviceRegistration) async throws -> String { throw PushRemoteError.unsupportedProtocol }
    public func removeDevice(deviceID _: String) async throws { throw PushRemoteError.unsupportedProtocol }
    public func updateDevice(deviceID _: String, paused _: Bool?, level _: PushNotificationLevel?) async throws {
        throw PushRemoteError.unsupportedProtocol
    }
    public func pluginInfo() async throws -> PushPluginInfo? { throw PushRemoteError.unsupportedProtocol }
    public func pluginRegisterDevice(_: PushDeviceRegistration) async throws -> String { throw PushRemoteError.unsupportedProtocol }
    public func pluginRemoveDevice(deviceID _: String) async throws { throw PushRemoteError.unsupportedProtocol }
    public func pluginUpdateDevice(deviceID _: String, paused _: Bool?, level _: PushNotificationLevel?) async throws {
        throw PushRemoteError.unsupportedProtocol
    }
}

/// Uses the app's REST pool (and its redirect policy, which never forwards credentials to another
/// origin) like every other server call; an injected session is for tests.
public nonisolated struct V2PushRemote: PushRemote {
    private let connection: ServerConnection
    private let resolveURLSession: @Sendable () -> URLSession
    private let sleep: @Sendable (TimeInterval) async throws -> Void

    /// `sleep` waits before the one retry of a plugin call that answered `rpc.unavailable`.
    public init(
        connection: ServerConnection,
        urlSession: URLSession? = nil,
        sleep: @escaping @Sendable (TimeInterval) async throws -> Void = { try await Task.sleep(for: .seconds($0)) }
    ) {
        self.connection = connection
        self.sleep = sleep
        resolveURLSession = OpenCodeURLSessions.restResolver(injected: urlSession)
    }

    public func offersPush() async throws -> Bool {
        let (_, status) = try await send(path: "api/experimental/push", method: "GET")
        switch status {
        case 200..<300: return true
        case 404: return false
        default: throw PushRemoteError.httpStatus(status)
        }
    }

    public func registerDevice(_ registration: PushDeviceRegistration) async throws -> String {
        guard PushCrypto.isValidRef(registration.deviceID) else { throw PushRemoteError.invalidResponse }
        let body = try JSONSerialization.data(withJSONObject: registration.body)
        let (data, status) = try await send(
            path: "api/experimental/push/device/\(registration.deviceID)",
            method: "PUT",
            body: body
        )
        switch status {
        case 200..<300:
            guard let key = Self.serverPublicKey(from: data) else { throw PushRemoteError.invalidResponse }
            return key
        case 400:
            if Self.isRelayRejection(data) { throw PushRemoteError.relayNotAllowed }
            throw PushRemoteError.httpStatus(status)
        case 404:
            throw PushRemoteError.notOffered
        default:
            throw PushRemoteError.httpStatus(status)
        }
    }

    public func removeDevice(deviceID: String) async throws {
        guard PushCrypto.isValidRef(deviceID) else { return }
        let (_, status) = try await send(path: "api/experimental/push/device/\(deviceID)", method: "DELETE")
        guard (200..<300).contains(status) || status == 404 else { throw PushRemoteError.httpStatus(status) }
    }

    public func updateDevice(deviceID: String, paused: Bool?, level: PushNotificationLevel?) async throws {
        guard PushCrypto.isValidRef(deviceID) else { throw PushRemoteError.invalidResponse }
        var object: [String: Any] = [:]
        if let paused { object["paused"] = paused }
        if let level { object["settings"] = ["default": level.serverValue] }
        let (_, status) = try await send(
            path: "api/experimental/push/device/\(deviceID)",
            method: "PATCH",
            body: try JSONSerialization.data(withJSONObject: object)
        )
        switch status {
        case 200..<300: return
        case 404: throw PushRemoteError.notOffered
        default: throw PushRemoteError.httpStatus(status)
        }
    }

    // MARK: Plugin RPC

    /// How long to wait before retrying a call that answered `rpc.unavailable` (the plugin may
    /// still be loading, which also happens on the first call after a server cold start).
    static let unavailableRetryDelay: TimeInterval = 1

    public func pluginInfo() async throws -> PushPluginInfo? {
        let (data, status) = try await rpc("info", input: [:])
        if (200..<300).contains(status) {
            let output = Self.rpcOutput(data)
            return PushPluginInfo(
                version: output?["version"] as? String,
                protocolVersion: (output?["protocol"] as? NSNumber)?.intValue
            )
        }
        switch Self.rpcFailure(status: status, data: data) {
        case .unavailable: return nil
        case let .other(status): throw PushRemoteError.httpStatus(status)
        case .invalid, .notFound: throw PushRemoteError.httpStatus(status)
        }
    }

    public func pluginRegisterDevice(_ registration: PushDeviceRegistration) async throws -> String {
        guard PushCrypto.isValidRef(registration.deviceID) else { throw PushRemoteError.invalidResponse }
        var input = registration.body
        input["deviceID"] = registration.deviceID
        let (data, status) = try await rpc("register", input: input)
        try Self.checkRPC(status: status, data: data, unknownDeviceIsDone: false)
        guard let key = Self.rpcOutput(data)?["publicKey"] as? String, !key.isEmpty else {
            throw PushRemoteError.invalidResponse
        }
        return key
    }

    public func pluginRemoveDevice(deviceID: String) async throws {
        guard PushCrypto.isValidRef(deviceID) else { return }
        let (data, status) = try await rpc("remove", input: ["deviceID": deviceID])
        try Self.checkRPC(status: status, data: data, unknownDeviceIsDone: true)
    }

    public func pluginUpdateDevice(deviceID: String, paused: Bool?, level: PushNotificationLevel?) async throws {
        guard PushCrypto.isValidRef(deviceID) else { throw PushRemoteError.invalidResponse }
        var input: [String: Any] = ["deviceID": deviceID]
        if let paused { input["paused"] = paused }
        if let level { input["settings"] = ["default": level.serverValue] }
        let (data, status) = try await rpc("update", input: input)
        try Self.checkRPC(status: status, data: data, unknownDeviceIsDone: true)
    }

    /// Calls a plugin method, retrying once after `unavailableRetryDelay` when it answered
    /// `rpc.unavailable`.
    private func rpc(_ method: String, input: [String: Any]) async throws -> (Data, Int) {
        let path = "api/rpc/\(PushPlugin.rpcID)/\(method)"
        let body = try JSONSerialization.data(withJSONObject: ["input": input])
        let first = try await send(path: path, method: "POST", body: body)
        guard Self.rpcErrorType(first.0) == "rpc.unavailable", !(200..<300).contains(first.1) else { return first }
        try await sleep(Self.unavailableRetryDelay)
        return try await send(path: path, method: "POST", body: body)
    }

    /// An RPC error, classified by the body's `type` (opencode 2.4.3; every error is non-2xx).
    enum RPCFailure: Equatable {
        /// `rpc.unavailable` (after the retry) or `rpc.method_not_found`: no usable plugin.
        case unavailable
        /// `invalid`, `rpc.invalid_input`, or an `InvalidRequestError` body.
        case invalid(reason: String?)
        /// `not_found` from `update`/`remove`: the plugin doesn't know the device.
        case notFound
        /// Anything else, `401` and `500 rpc.internal` included.
        case other(status: Int)
    }

    static func rpcFailure(status: Int, data: Data) -> RPCFailure {
        let object = rpcErrorObject(data)
        switch object?["type"] as? String {
        case "rpc.unavailable", "rpc.method_not_found":
            return .unavailable
        case "invalid", "rpc.invalid_input":
            return .invalid(reason: rpcErrorReason(data))
        case "not_found":
            return .notFound
        default:
            if object?["_tag"] as? String == "InvalidRequestError" { return .invalid(reason: rpcErrorReason(data)) }
            return .other(status: status)
        }
    }

    /// Throws for an RPC error. `not_found` counts as done for `remove` and `update`.
    static func checkRPC(status: Int, data: Data, unknownDeviceIsDone: Bool) throws {
        guard !(200..<300).contains(status) else { return }
        switch rpcFailure(status: status, data: data) {
        case .unavailable: throw PushRemoteError.pluginUnavailable
        case let .invalid(reason): throw PushRemoteError.pluginInvalid(reason: reason)
        case .notFound:
            if unknownDeviceIsDone { return }
            throw PushRemoteError.pluginInvalid(reason: nil)
        case let .other(status): throw PushRemoteError.httpStatus(status)
        }
    }

    /// `{"output": {…}}`.
    static func rpcOutput(_ data: Data) -> [String: Any]? {
        rpcErrorObject(data)?["output"] as? [String: Any]
    }

    static func rpcErrorObject(_ data: Data) -> [String: Any]? {
        (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
    }

    static func rpcErrorType(_ data: Data) -> String? {
        rpcErrorObject(data)?["type"] as? String
    }

    /// `data.reason`, falling back to `message`.
    static func rpcErrorReason(_ data: Data) -> String? {
        let object = rpcErrorObject(data)
        if let reason = (object?["data"] as? [String: Any])?["reason"] as? String, !reason.isEmpty { return reason }
        if let message = object?["message"] as? String, !message.isEmpty { return message }
        return nil
    }

    // MARK: Helpers

    /// `{"data": {"publicKey": …}}`, or a bare `{"publicKey": …}`.
    static func serverPublicKey(from data: Data) -> String? {
        guard let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return nil }
        if let nested = object["data"] as? [String: Any], let key = nested["publicKey"] as? String, !key.isEmpty {
            return key
        }
        if let key = object["publicKey"] as? String, !key.isEmpty { return key }
        return nil
    }

    /// The server's 400 for a callback URL outside its relay allowlist.
    static func isRelayRejection(_ data: Data) -> Bool {
        let text = String(data: data, encoding: .utf8) ?? ""
        return text.contains("callbackURL") || text.contains("notification relay")
    }

    private func send(path: String, method: String, body: Data? = nil) async throws -> (Data, Int) {
        var request = connection.authorizedRequest(path: path, method: method)
        request.cachePolicy = .reloadIgnoringLocalAndRemoteCacheData
        if let body {
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = body
        }
        let (data, response) = try await resolveURLSession().data(for: request)
        guard let http = response as? HTTPURLResponse else { throw PushRemoteError.invalidResponse }
        if !(200..<300).contains(http.statusCode) {
            DiagnosticLog.info(.connection, "push server \(method) answered \(http.statusCode)")
        }
        return (data, http.statusCode)
    }
}
