import Foundation

public nonisolated enum DiagnosticLogArea: String, Codable, Sendable, CaseIterable {
    case sse
    case permission
    case question
    case session
    case chat
    case hang
    case connection
    /// Links and Settings pages handed to the system.
    case external
}

public nonisolated enum DiagnosticLogLevel: String, Codable, Sendable, CaseIterable {
    case debug
    case info
    case warning
    case error
}

public nonisolated struct DiagnosticLogEntry: Identifiable, Codable, Hashable, Sendable {
    public let id: UUID
    public let timestampEpochMilliseconds: Int64
    public let area: DiagnosticLogArea
    public let level: DiagnosticLogLevel
    public let message: String

    public init(
        id: UUID = UUID(),
        timestampEpochMilliseconds: Int64,
        area: DiagnosticLogArea,
        level: DiagnosticLogLevel,
        message: String
    ) {
        self.id = id
        self.timestampEpochMilliseconds = timestampEpochMilliseconds
        self.area = area
        self.level = level
        self.message = message
    }
}

public nonisolated struct DiagnosticLogSnapshot: Sendable {
    public let entries: [DiagnosticLogEntry]
    public let droppedBySoftCap: Int
    public let retainMinutes: Int
    public let softCap: Int

    public init(
        entries: [DiagnosticLogEntry],
        droppedBySoftCap: Int,
        retainMinutes: Int,
        softCap: Int
    ) {
        self.entries = entries
        self.droppedBySoftCap = droppedBySoftCap
        self.retainMinutes = retainMinutes
        self.softCap = softCap
    }
}

public nonisolated enum DiagnosticLogRedactor: Sendable {
    public static let maxMessageLength = 500

    /// Secret shapes, most specific first. `FeedbackLogRedactor` runs these too before it
    /// masks addresses, so both exports share one definition of "credential".
    private static let patterns: [(NSRegularExpression, String)] = {
        let secretKeys = "password|passwd|pwd|secret|client_secret|token|access_token|refresh_token|id_token|"
            + "auth_token|api[_-]?key|apikey|authorization|cookie|set-cookie|private_key|ticket"
        let specs: [(String, String)] = [
            // URL userinfo: scheme://user:password@host
            (#"(?i)\b([a-z][a-z0-9+.\-]*://)[^/\s:@]+:[^/\s@]+@"#, "$1[REDACTED]@"),
            // Quoted JSON keys: "password":"x", "api_key": "x"
            (#"(?i)("(?:\#(secretKeys))"\s*:\s*")[^"]*(")"#, "$1[REDACTED]$2"),
            // Query parameters: ?auth_token=x&ticket=y
            (#"(?i)([?&](?:\#(secretKeys))=)[^&\s"']+"#, "$1[REDACTED]"),
            // Well-known key formats
            (#"\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b"#, "[REDACTED-JWT]"),
            (#"\bsk-[A-Za-z0-9_-]{8,}\b"#, "[REDACTED-KEY]"),
            (#"\bgh[pousr]_[A-Za-z0-9]{20,}\b"#, "[REDACTED-KEY]"),
            (#"\bgithub_pat_[A-Za-z0-9_]{20,}\b"#, "[REDACTED-KEY]"),
            (#"\bAKIA[0-9A-Z]{16}\b"#, "[REDACTED-KEY]"),
            (#"\bxox[baprs]-[A-Za-z0-9-]{10,}\b"#, "[REDACTED-KEY]"),
            (#"(?i)\bBasic\s+[A-Za-z0-9+/=_-]+"#, "Basic [REDACTED]"),
            (#"(?i)\bBearer\s+\S+"#, "Bearer [REDACTED]"),
            (#"(?i)(authorization\s*[=:]\s*).+"#, "$1[REDACTED]"),
            (#"(?i)(OPENCODE_SERVER_PASSWORD\s*[=:]\s*)\S+"#, "$1[REDACTED]"),
            // key=value / key: value for every secret key name
            (#"(?i)\b((?:\#(secretKeys))\s*[=:]\s*)\S+"#, "$1[REDACTED]"),
        ]
        return specs.compactMap { pattern, template in
            guard let regex = try? NSRegularExpression(pattern: pattern) else { return nil }
            return (regex, template)
        }
    }()

    public static func redact(_ message: String) -> String {
        var result = message
        for (regex, template) in patterns {
            result = regex.stringByReplacingMatches(
                in: result,
                options: [],
                range: NSRange(result.startIndex..<result.endIndex, in: result),
                withTemplate: template
            )
        }
        if result.count > maxMessageLength {
            let end = result.index(result.startIndex, offsetBy: maxMessageLength)
            result = String(result[..<end]) + "…"
        }
        return result
    }
}

public nonisolated final class DiagnosticLogBuffer: @unchecked Sendable {
    public static let shared = DiagnosticLogBuffer(fileURL: defaultFileURL())

    public static let retainMinutes = 60
    public static let retainMilliseconds: Int64 = 60 * 60 * 1_000
    public static let softCap = 10_000

    private let lock = NSLock()
    private var entries: [DiagnosticLogEntry] = []
    /// The smallest timestamp in `entries` (`Int64.max` when empty), so eviction scans the
    /// buffer only when something has actually expired instead of on every append.
    private var oldestTimestamp = Int64.max
    private var droppedBySoftCap = 0
    private let clock: () -> Int64
    private let fileURL: URL?
    private let persistDelayMilliseconds: Int?
    private let persistQueue = DispatchQueue(label: "dev.opencode.mobile.diagnostic-log")
    private var persistGeneration: UInt64 = 0
    private var persistScheduled = false

    public init(
        fileURL: URL? = nil,
        clock: @escaping () -> Int64 = {
            Int64(Date().timeIntervalSince1970 * 1_000)
        },
        persistDelayMilliseconds: Int? = 250
    ) {
        self.fileURL = fileURL
        self.clock = clock
        self.persistDelayMilliseconds = persistDelayMilliseconds
        if fileURL != nil {
            loadFromDiskUnlocked()
        }
    }

    public func append(area: DiagnosticLogArea, level: DiagnosticLogLevel, message: String) {
        let entry = DiagnosticLogEntry(
            timestampEpochMilliseconds: clock(),
            area: area,
            level: level,
            message: DiagnosticLogRedactor.redact(message)
        )
        lock.lock()
        entries.append(entry)
        oldestTimestamp = min(oldestTimestamp, entry.timestampEpochMilliseconds)
        evictLocked(now: entry.timestampEpochMilliseconds)
        let shouldSchedule = fileURL != nil && persistDelayMilliseconds != nil && !persistScheduled
        if shouldSchedule {
            persistScheduled = true
        }
        lock.unlock()
        if shouldSchedule {
            schedulePersist()
        }
    }

    public func snapshot() -> DiagnosticLogSnapshot {
        lock.lock()
        defer { lock.unlock() }
        let now = clock()
        _ = evictLocked(now: now)
        return DiagnosticLogSnapshot(
            entries: entries,
            droppedBySoftCap: droppedBySoftCap,
            retainMinutes: Self.retainMinutes,
            softCap: Self.softCap
        )
    }

    public func flushPersisted() {
        persistQueue.sync { writeOnPersistQueue() }
    }

    public func clear() {
        persistQueue.sync {
            self.lock.lock()
            self.entries.removeAll(keepingCapacity: true)
            self.oldestTimestamp = .max
            self.droppedBySoftCap = 0
            self.persistScheduled = false
            self.persistGeneration += 1
            self.lock.unlock()
            self.clearPersistedLocked()
        }
    }

    /// - Parameter message: extra pass over each exported message (feedback
    ///   reports mask server addresses); the Settings export leaves it as is.
    public func exportJSONL(
        window: DiagnosticLogExportWindow = .default,
        message: (String) -> String = { $0 }
    ) throws -> Data {
        let snapshot = snapshot()
        let now = clock()
        let cutoff = now - window.milliseconds
        let exported = snapshot.entries.filter { $0.timestampEpochMilliseconds >= cutoff }
        var lines: [String] = [
            try jsonObjectLine([
                "type": "meta",
                "schemaVersion": 1,
                "windowMinutes": window.minutes,
                "retainMinutes": snapshot.retainMinutes,
                "exportWindowMinutes": window.minutes,
                "softCap": snapshot.softCap,
                "droppedBySoftCap": snapshot.droppedBySoftCap,
                "entryCount": exported.count,
                "exportedAtEpochMilliseconds": now,
            ]),
        ]
        for entry in exported {
            lines.append(
                try jsonObjectLine([
                    "type": "entry",
                    "id": entry.id.uuidString,
                    "timestampEpochMilliseconds": entry.timestampEpochMilliseconds,
                    "area": entry.area.rawValue,
                    "level": entry.level.rawValue,
                    "message": message(entry.message),
                ])
            )
        }
        return Data((lines.joined(separator: "\n") + "\n").utf8)
    }

    @discardableResult
    private func evictLocked(now: Int64) -> Bool {
        let beforeCount = entries.count
        let cutoff = now - Self.retainMilliseconds
        if oldestTimestamp < cutoff {
            entries.removeAll { $0.timestampEpochMilliseconds < cutoff }
            oldestTimestamp = Self.oldestTimestamp(in: entries)
        }
        let excess = entries.count - Self.softCap
        if excess > 0 {
            entries.removeFirst(excess)
            droppedBySoftCap += excess
            oldestTimestamp = Self.oldestTimestamp(in: entries)
        }
        return entries.count != beforeCount
    }

    private func loadFromDiskUnlocked() {
        guard let fileURL, FileManager.default.fileExists(atPath: fileURL.path) else { return }
        do {
            let data = try Data(contentsOf: fileURL)
            let decoder = JSONDecoder()
            let loaded = data.split(separator: 0x0A).compactMap { line -> DiagnosticLogEntry? in
                guard !line.isEmpty else { return nil }
                return try? decoder.decode(DiagnosticLogEntry.self, from: Data(line))
            }
            entries = loaded
            oldestTimestamp = Self.oldestTimestamp(in: loaded)
            droppedBySoftCap = 0
            _ = evictLocked(now: clock())
        } catch {
            // Leave memory empty when the store is unreadable; next append recreates it.
            entries = []
            oldestTimestamp = .max
            droppedBySoftCap = 0
        }
    }

    private func schedulePersist() {
        guard let delay = persistDelayMilliseconds else { return }
        persistQueue.asyncAfter(deadline: .now() + .milliseconds(delay)) { [weak self] in
            self?.writeOnPersistQueue()
        }
    }

    private func writeOnPersistQueue() {
        guard fileURL != nil else { return }
        let snapshot: [DiagnosticLogEntry]
        let generation: UInt64
        lock.lock()
        snapshot = entries
        persistScheduled = false
        persistGeneration += 1
        generation = persistGeneration
        lock.unlock()
        writeEntries(snapshot, generation: generation)
    }

    private func writeEntries(_ entries: [DiagnosticLogEntry], generation: UInt64) {
        guard let fileURL else { return }
        do {
            let data = try Self.encodedLines(entries)
            lock.lock()
            let stale = generation != persistGeneration
            lock.unlock()
            if stale { return }
            try FileManager.default.createDirectory(
                at: fileURL.deletingLastPathComponent(),
                withIntermediateDirectories: true
            )
            try data.write(to: fileURL, options: .atomic)
        } catch {
            // Persistence is best-effort; in-memory window remains authoritative for this process.
        }
    }

    private func clearPersistedLocked() {
        guard let fileURL else { return }
        try? FileManager.default.removeItem(at: fileURL)
    }

    private func jsonObjectLine(_ object: [String: Any]) throws -> String {
        let data = try JSONSerialization.data(withJSONObject: object, options: [.sortedKeys])
        guard let line = String(data: data, encoding: .utf8) else {
            throw CocoaError(.fileWriteInapplicableStringEncoding)
        }
        return line
    }

    private static func oldestTimestamp(in entries: [DiagnosticLogEntry]) -> Int64 {
        entries.reduce(Int64.max) { min($0, $1.timestampEpochMilliseconds) }
    }

    private static func encodedLines(_ entries: [DiagnosticLogEntry]) throws -> Data {
        let encoder = JSONEncoder()
        var output = Data()
        for entry in entries {
            output.append(try encoder.encode(entry))
            output.append(0x0A)
        }
        return output
    }

    public static func defaultFileURL() -> URL? {
        // Backup-excluded and file-protected (see ProtectedStorage).
        guard let debugDirectory = try? ProtectedStorage.directory("Debug") else {
            return nil
        }
        return debugDirectory
            .appendingPathComponent("diagnostic-logs-v1.jsonl", isDirectory: false)
    }
}
