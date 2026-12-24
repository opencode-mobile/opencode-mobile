import CryptoKit
import Foundation

/// Stands in for a directory in the diagnostic log, so lines about the same one can be matched.
public nonisolated enum DiagnosticLogPath {
    /// `dir-1a2b3c4d`, the same for the same `path` on this install; `-` without one.
    public static func token(_ path: String?) -> String {
        var trimmed = (path ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty { return "-" }
        while trimmed.count > 1, trimmed.hasSuffix("/") { trimmed.removeLast() }
        return DiagnosticLogBuffer.shared.pathTokens.token(trimmed)
    }
}

/// A short hash salted per install, so a guessed path cannot be checked against an exported log.
/// The salt lives next to the log in `saltURL`; without a readable one it lasts for the process.
public nonisolated final class DiagnosticLogPathTokens: @unchecked Sendable {
    public static let fileName = "diagnostic-log-salt"
    private static let saltBytes = 16
    private static let tokenBytes = 4

    private let saltURL: URL?
    private let lock = NSLock()
    /// Guarded by `lock`.
    private var loadedSalt: Data?

    public init(saltURL: URL?) {
        self.saltURL = saltURL
    }

    public func token(_ path: String) -> String {
        let digest = SHA256.hash(data: salt() + Data(path.utf8))
        return "dir-" + digest.prefix(Self.tokenBytes).map { String(format: "%02x", $0) }.joined()
    }

    private func salt() -> Data {
        lock.withLock {
            if let loadedSalt { return loadedSalt }
            let salt = storedSalt() ?? newSalt()
            loadedSalt = salt
            return salt
        }
    }

    private func storedSalt() -> Data? {
        guard let saltURL, let stored = try? Data(contentsOf: saltURL), stored.count == Self.saltBytes else { return nil }
        return stored
    }

    private func newSalt() -> Data {
        let fresh = SymmetricKey(size: .bits128).withUnsafeBytes { Data($0) }
        // Best effort, and it cannot log: tokens then only match until the app restarts. The write
        // also fails while the device is locked, which keeps the salt that is there.
        if let saltURL { try? fresh.write(to: saltURL, options: .withoutOverwriting) }
        return fresh
    }
}
