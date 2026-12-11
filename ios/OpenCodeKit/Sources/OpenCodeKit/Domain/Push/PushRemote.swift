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

    /// Core's `PUT` body.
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
    /// `404`: this server doesn't offer push (opencode older than 2.4.5, or push turned off).
    case notOffered
    /// `400` about the callback URL: an opencode older than 2.4.5, which only takes relays on
    /// its allowlist, refused this app's relay.
    case relayNotAllowed
    case httpStatus(Int)
    case invalidResponse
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
}

/// Uses the app's REST pool (and its redirect policy, which never forwards credentials to another
/// origin) like every other server call; an injected session is for tests.
public nonisolated struct V2PushRemote: PushRemote {
    private let connection: ServerConnection
    private let resolveURLSession: @Sendable () -> URLSession

    public init(connection: ServerConnection, urlSession: URLSession? = nil) {
        self.connection = connection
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

    /// The 400 an opencode older than 2.4.5 gives for a callback URL outside its relay
    /// allowlist. The same check as Android's.
    static func isRelayRejection(_ data: Data) -> Bool {
        let text = String(data: data, encoding: .utf8) ?? ""
        return text.contains("/v2/notify/") || text.contains("notification relay")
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
