import Foundation

/// A callback URL the relay minted for this phone, and when it stops working.
public nonisolated struct RelayRegistration: Equatable, Sendable {
    public var callbackURL: String
    public var expiresAt: Date

    public init(callbackURL: String, expiresAt: Date) {
        self.callbackURL = callbackURL
        self.expiresAt = expiresAt
    }
}

public nonisolated enum RelayClientError: Error, Equatable {
    case badRequest
    case unauthorized
    case rateLimited
    case httpStatus(Int)
    case invalidResponse
    /// The relay answered with a callback URL outside its own origin and notify path.
    case invalidCallbackURL
    case appCheckUnavailable
}

/// Mints callback URLs from the notification relay.
nonisolated public protocol PushRelayClient: Sendable {
    func register(token: String, ref: String) async throws -> RelayRegistration
}

/// `POST <origin>/v2/register` with the FCM token and the ref, proven by an App Check token.
/// 3 s timeout, no redirects, no caching. The FCM token, callback URL and reply are never logged.
public nonisolated struct RelayClient: PushRelayClient {
    public let origin: String
    private let platform: String
    private let appCheckToken: @Sendable () async throws -> String
    private let urlSession: URLSession

    /// Nil when `origin` isn't an `https` origin with no path, query or credentials.
    public init?(
        origin: String,
        platform: String = "ios",
        appCheckToken: @escaping @Sendable () async throws -> String,
        urlSession: URLSession = RelayHTTP.session
    ) {
        guard let normalized = Self.normalizedOrigin(origin) else { return nil }
        self.origin = normalized
        self.platform = platform
        self.appCheckToken = appCheckToken
        self.urlSession = urlSession
    }

    public func register(token: String, ref: String) async throws -> RelayRegistration {
        guard let url = URL(string: origin + "/v2/register") else { throw RelayClientError.invalidResponse }
        let check: String
        do {
            check = try await appCheckToken()
        } catch {
            DiagnosticLog.warning(.connection, "push relay app check unavailable")
            throw RelayClientError.appCheckUnavailable
        }
        var request = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalAndRemoteCacheData, timeoutInterval: RelayHTTP.timeout)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue(check, forHTTPHeaderField: "X-Firebase-AppCheck")
        request.httpBody = try JSONSerialization.data(withJSONObject: ["token": token, "platform": platform, "ref": ref])
        let (data, response) = try await urlSession.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw RelayClientError.invalidResponse }
        switch http.statusCode {
        case 200:
            break
        case 400:
            throw RelayClientError.badRequest
        case 401:
            throw RelayClientError.unauthorized
        case 429:
            throw RelayClientError.rateLimited
        default:
            DiagnosticLog.warning(.connection, "push relay register status=\(http.statusCode)")
            throw RelayClientError.httpStatus(http.statusCode)
        }
        guard let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
              let callbackURL = object["callbackURL"] as? String,
              let expiresText = object["expiresAt"] as? String,
              let expiresAt = Self.parseDate(expiresText)
        else { throw RelayClientError.invalidResponse }
        guard Self.isValidCallbackURL(callbackURL, origin: origin) else {
            DiagnosticLog.warning(.connection, "push relay returned a callback outside its origin")
            throw RelayClientError.invalidCallbackURL
        }
        return RelayRegistration(callbackURL: callbackURL, expiresAt: expiresAt)
    }

    // MARK: Validation

    /// `https://host[:port]` with no trailing slash, or nil. Lowercases the scheme and host.
    public static func normalizedOrigin(_ text: String) -> String? {
        var trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        while trimmed.hasSuffix("/") { trimmed.removeLast() }
        guard !trimmed.isEmpty,
              let components = URLComponents(string: trimmed),
              components.scheme?.lowercased() == "https",
              let host = components.host, !host.isEmpty,
              components.user == nil, components.password == nil,
              components.path.isEmpty, components.query == nil, components.fragment == nil
        else { return nil }
        let port = components.port.map { $0 == 443 ? "" : ":\($0)" } ?? ""
        return "https://\(host.lowercased())\(port)"
    }

    /// Exactly `<origin>/v2/notify/<token>` with a token of 1–1,024 `[A-Za-z0-9_-]`, and nothing
    /// else: no credentials, query or fragment, and the same text the server will rebuild.
    public static func isValidCallbackURL(_ text: String, origin: String) -> Bool {
        guard let origin = normalizedOrigin(origin) else { return false }
        let prefix = origin + "/v2/notify/"
        guard text.hasPrefix(prefix) else { return false }
        let token = text.dropFirst(prefix.count)
        guard (1...1024).contains(token.utf8.count),
              token.utf8.allSatisfy({ byte in
                  (48...57).contains(byte) || (65...90).contains(byte) || (97...122).contains(byte) || byte == 95 || byte == 45
              }),
              let components = URLComponents(string: text),
              components.user == nil, components.password == nil,
              components.query == nil, components.fragment == nil,
              URL(string: text)?.absoluteString == text
        else { return false }
        return true
    }

    static func parseDate(_ text: String) -> Date? {
        let fractional = ISO8601DateFormatter()
        fractional.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let date = fractional.date(from: text) { return date }
        let plain = ISO8601DateFormatter()
        plain.formatOptions = [.withInternetDateTime]
        return plain.date(from: text)
    }
}

/// The relay's URLSession, as contract §4 asks: 3 s, no redirects, nothing cached or stored.
public nonisolated enum RelayHTTP {
    public static let timeout: TimeInterval = 3

    public static let session: URLSession = {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.timeoutIntervalForRequest = timeout
        configuration.timeoutIntervalForResource = timeout
        configuration.waitsForConnectivity = false
        configuration.urlCache = nil
        configuration.requestCachePolicy = .reloadIgnoringLocalAndRemoteCacheData
        configuration.httpCookieStorage = nil
        configuration.httpShouldSetCookies = false
        return URLSession(configuration: configuration, delegate: NoRedirectDelegate.shared, delegateQueue: nil)
    }()
}

/// Refuses every redirect: the 3xx answer comes back as the response.
public nonisolated final class NoRedirectDelegate: NSObject, URLSessionTaskDelegate, Sendable {
    public static let shared = NoRedirectDelegate()

    public func urlSession(
        _: URLSession,
        task _: URLSessionTask,
        willPerformHTTPRedirection _: HTTPURLResponse,
        newRequest _: URLRequest,
        completionHandler: @escaping @Sendable (URLRequest?) -> Void
    ) {
        completionHandler(nil)
    }
}
