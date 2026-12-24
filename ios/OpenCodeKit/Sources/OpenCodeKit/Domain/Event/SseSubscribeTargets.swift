import Foundation

public nonisolated enum SseSubscribeTargets {
    public struct Target: Equatable, Sendable {
        public let path: String
        public let directory: String?

        public init(path: String, directory: String?) {
            self.path = path
            self.directory = directory
        }

        public var key: String {
            if let directory {
                return "\(path):\(directory)"
            }
            return path
        }

        /// `key` for the diagnostic log, which never carries the directory.
        public var logKey: String {
            guard let directory else { return path }
            return "\(path):\(DiagnosticLogPath.token(directory))"
        }
    }

    public static func targets(protocol serverProtocol: ServerProtocol, directories: [String] = []) -> [Target] {
        switch serverProtocol {
        case .v2:
            [Target(path: "api/event", directory: nil)]
        case .v1:
            [Target(path: "global/event", directory: nil)] +
                directories
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
                .uniqued()
                .map { Target(path: "event", directory: $0) }
        }
    }

    /// The lease whose live stream covers state read for `directory`, so the protocol
    /// difference stays here. v2: the one `api/event` stream covers everything. v1: the
    /// directory's own `event` stream when it has one, else `global/event`.
    public static func covering(
        protocol serverProtocol: ServerProtocol,
        directory: String,
        directories: [String]
    ) -> Target {
        let all = targets(protocol: serverProtocol, directories: directories)
        return all.first { $0.directory == normalized(directory) } ?? all[0]
    }

    /// `covering`, read from the target keys a connection requires (`requiredTargets`), for
    /// callers that hold keys rather than a configuration. Nil while no target is required.
    public static func coveringKey(requiredKeys: [String], directory: String) -> String? {
        if requiredKeys.contains(v2Path) { return v2Path }
        let own = Target(path: v1InstancePath, directory: normalized(directory)).key
        if requiredKeys.contains(own) { return own }
        if requiredKeys.contains(v1GlobalPath) { return v1GlobalPath }
        return requiredKeys.first
    }

    /// The directory a target key streams for (`event:<dir>`), or nil for a connection-wide one.
    public static func directory(ofKey key: String) -> String? {
        let prefix = "\(v1InstancePath):"
        guard key.hasPrefix(prefix) else { return nil }
        return String(key.dropFirst(prefix.count))
    }

    /// A target key for the diagnostic log, which never carries the directory.
    public static func logKey(_ key: String) -> String {
        guard let directory = directory(ofKey: key) else { return key }
        return Target(path: v1InstancePath, directory: directory).logKey
    }

    public static let v2Path = "api/event"
    public static let v1GlobalPath = "global/event"
    public static let v1InstancePath = "event"

    private static func normalized(_ directory: String) -> String {
        directory.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

private extension Array where Element == String {
    func uniqued() -> [String] {
        var seen = Set<String>()
        return filter { seen.insert($0).inserted }
    }
}
