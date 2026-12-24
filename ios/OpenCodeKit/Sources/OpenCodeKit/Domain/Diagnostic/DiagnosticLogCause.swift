import Foundation

/// An error whose own type cannot say why it happened, so it names the reason itself.
public nonisolated protocol LogSafeCause: Error {
    /// A fixed token from the code or an HTTP status. Never server text, a path, a URL or a name.
    var logCause: String { get }
}

/// Why something failed, safe for the diagnostic log: error types and cases, HTTP statuses, and
/// `domain:code` of system errors. An error's message can carry a URL, a path or the server's own
/// words, so it is never read here.
public nonisolated enum DiagnosticLogCause: Sendable {
    private static let maxDepth = 4

    /// `cause=MessageError.transport <- NSURLErrorDomain:-1004`
    public static func summarize(_ error: Error) -> String {
        "cause=" + describe(error)
    }

    /// `summarize` without the `cause=` key.
    public static func describe(_ error: Error) -> String {
        var parts: [String] = []
        var current: Error? = error
        var seen: Set<ObjectIdentifier> = []
        while let unwrapped = current, parts.count < maxDepth {
            let identity = ObjectIdentifier(unwrapped as AnyObject)
            if seen.contains(identity) { break }
            seen.insert(identity)
            parts.append(frame(unwrapped))
            current = underlying(unwrapped)
        }
        return parts.joined(separator: " <- ")
    }

    public static func appendTo(_ message: String, error: Error?) -> String {
        guard let error else { return message }
        let summary = summarize(error)
        if message.contains(summary) { return message }
        return "\(message) \(summary)"
    }

    private static func frame(_ error: Error) -> String {
        let type = String(describing: Swift.type(of: error))
        if let safe = error as? any LogSafeCause {
            return safe.logCause == type ? type : "\(type): \(safe.logCause)"
        }
        let mirror = Mirror(reflecting: error)
        if mirror.displayStyle == .enum {
            guard let name = caseName(error, mirror) else { return type }
            guard let status = httpStatus(mirror) else { return "\(type).\(name)" }
            return "\(type).\(name): HTTP \(status)"
        }
        // System errors (NSError, URLError, CocoaError) are told apart by their code. A Swift
        // error's bridged domain only repeats its type.
        if error is any CustomNSError || Swift.type(of: error) is NSError.Type {
            let nsError = error as NSError
            return "\(nsError.domain):\(nsError.code)"
        }
        return type
    }

    /// The enum case, without its payload.
    private static func caseName(_ error: Error, _ mirror: Mirror) -> String? {
        if let payload = mirror.children.first { return payload.label }
        // With no payload the default description is the case name; a custom one could be anything.
        let value: Any = error
        if value is any CustomStringConvertible || value is any CustomDebugStringConvertible { return nil }
        return String(describing: error)
    }

    /// The status of an `http(…)` / `httpStatus(…)` case, or of any case with a `statusCode`.
    private static func httpStatus(_ mirror: Mirror) -> Int? {
        guard let payload = mirror.children.first else { return nil }
        let isHTTPCase = payload.label == "http" || payload.label == "httpStatus"
        if let status = payload.value as? Int { return isHTTPCase ? status : nil }
        let fields = Mirror(reflecting: payload.value).children
        if let labeled = fields.first(where: { $0.label == "statusCode" }) { return labeled.value as? Int }
        return isHTTPCase ? fields.lazy.compactMap { $0.value as? Int }.first : nil
    }

    private static func underlying(_ error: Error) -> Error? {
        let mirror = Mirror(reflecting: error)
        if mirror.displayStyle == .enum,
           let failure = mirror.children.first?.value as? TransportFailure,
           let domain = failure.urlErrorDomain,
           let code = failure.urlErrorCode {
            return NSError(domain: domain, code: code)
        }
        return (error as NSError).userInfo[NSUnderlyingErrorKey] as? Error
    }
}
