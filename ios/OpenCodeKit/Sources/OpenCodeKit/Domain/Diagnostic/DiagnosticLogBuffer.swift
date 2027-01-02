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
    /// What the app draws, whatever screen it is on, such as the theme.
    case ui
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
    /// Lines on disk that have left memory before a flush rewrites the file instead of
    /// appending to it. Bounds the file at `softCap` plus this many lines.
    public static let compactionStaleLines = softCap / 4
    /// How long past `retainMilliseconds` the oldest line on disk may get before a flush
    /// rewrites the file to drop expired lines. Bounds expiry rewrites to one per grace period.
    public static let expiryCompactionGraceMilliseconds: Int64 = 5 * 60 * 1_000

    private let lock = NSLock()
    private var entries: [DiagnosticLogEntry] = []
    private var droppedBySoftCap = 0
    private let clock: () -> Int64
    private let fileURL: URL?
    private let persistDelayMilliseconds: Int?
    private let persistQueue = DispatchQueue(label: "dev.opencode.mobile.diagnostic-log")
    private var persistScheduled = false
    // Persistence bookkeeping, all guarded by `lock`. File I/O itself runs only on `persistQueue`.
    /// Trailing `entries` that are not on disk yet.
    private var unpersistedCount = 0
    /// Lines the file holds, including ones that have since left memory.
    private var fileLineCount = 0
    /// The oldest timestamp on disk (`Int64.max` when the file is empty or absent).
    private var fileOldestTimestamp = Int64.max
    /// The file no longer matches a prefix of memory plus appended lines (torn or unreadable
    /// line, failed write, failed delete), so the next flush rewrites it whole.
    private var needsCompaction = false
    /// For `DiagnosticLogPath`; its salt is kept next to the log file.
    let pathTokens: DiagnosticLogPathTokens

    public init(
        fileURL: URL? = nil,
        clock: @escaping () -> Int64 = {
            Int64(Date().timeIntervalSince1970 * 1_000)
        },
        persistDelayMilliseconds: Int? = 250
    ) {
        self.fileURL = fileURL
        pathTokens = DiagnosticLogPathTokens(
            saltURL: fileURL?.deletingLastPathComponent().appendingPathComponent(DiagnosticLogPathTokens.fileName)
        )
        self.clock = clock
        self.persistDelayMilliseconds = persistDelayMilliseconds
        if fileURL != nil {
            loadFromDiskUnlocked()
        }
    }

    public func append(area: DiagnosticLogArea, level: DiagnosticLogLevel, message: String) {
        append(area: area, level: level, redactedMessage: DiagnosticLogRedactor.redact(message))
    }

    /// For `DiagnosticLog`, which redacts once for both the buffer and the unified log.
    /// `redactedMessage` must already be the output of `DiagnosticLogRedactor.redact`.
    func append(area: DiagnosticLogArea, level: DiagnosticLogLevel, redactedMessage: String) {
        lock.lock()
        // Take the timestamp in append order: expiry removes entries from the front.
        let entry = DiagnosticLogEntry(
            timestampEpochMilliseconds: clock(),
            area: area,
            level: level,
            message: redactedMessage
        )
        entries.append(entry)
        unpersistedCount += 1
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
            self.droppedBySoftCap = 0
            self.persistScheduled = false
            self.unpersistedCount = 0
            self.fileLineCount = 0
            self.fileOldestTimestamp = .max
            self.needsCompaction = false
            self.lock.unlock()
            if !self.removePersistedFile() {
                // The file could not be deleted: have the next flush overwrite it.
                self.lock.lock()
                self.needsCompaction = true
                self.lock.unlock()
            }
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
        // Entries stay in timestamp order (append stamps under the lock, load sorts), so only
        // the front can expire and checking the first entry is enough.
        if let first = entries.first, first.timestampEpochMilliseconds < cutoff {
            let expired = entries.firstIndex { $0.timestampEpochMilliseconds >= cutoff } ?? entries.count
            entries.removeFirst(expired)
        }
        let excess = entries.count - Self.softCap
        if excess > 0 {
            entries.removeFirst(excess)
            droppedBySoftCap += excess
        }
        // Unwritten entries are always the newest ones; an eviction can only shrink that tail.
        unpersistedCount = min(unpersistedCount, entries.count)
        return entries.count != beforeCount
    }

    private func loadFromDiskUnlocked() {
        guard let fileURL, FileManager.default.fileExists(atPath: fileURL.path) else { return }
        do {
            let data = try Data(contentsOf: fileURL)
            let decoder = JSONDecoder()
            let lines = data.split(separator: 0x0A)
            let loaded = lines.compactMap { line -> DiagnosticLogEntry? in
                try? decoder.decode(DiagnosticLogEntry.self, from: Data(line))
            }
            // Older versions could timestamp concurrent writes out of order.
            entries = loaded.sorted { $0.timestampEpochMilliseconds < $1.timestampEpochMilliseconds }
            droppedBySoftCap = 0
            unpersistedCount = 0
            fileLineCount = loaded.count
            fileOldestTimestamp = Self.oldestTimestamp(in: loaded)
            // A line cut short by a crash mid-append would swallow the next appended line.
            needsCompaction = loaded.count != lines.count || (!data.isEmpty && data.last != 0x0A)
            _ = evictLocked(now: clock())
        } catch {
            // Leave memory empty when the store is unreadable; the next flush rewrites it.
            entries = []
            droppedBySoftCap = 0
            needsCompaction = true
        }
    }

    private func schedulePersist() {
        guard let delay = persistDelayMilliseconds else { return }
        persistQueue.asyncAfter(deadline: .now() + .milliseconds(delay)) { [weak self] in
            self?.writeOnPersistQueue()
        }
    }

    private enum PersistPlan {
        case nothing
        case append([DiagnosticLogEntry])
        case compact
    }

    /// A flush appends only the entries added since the last one. It rewrites the file when
    /// enough lines on disk have left memory, when the oldest line on disk is more than
    /// `expiryCompactionGraceMilliseconds` past retention, or when the file cannot be trusted.
    /// Runs on `persistQueue`.
    private func writeOnPersistQueue() {
        guard let fileURL else { return }
        lock.lock()
        persistScheduled = false
        _ = evictLocked(now: clock())
        let plan = persistPlanLocked()
        if case .append = plan {
            unpersistedCount = 0
        }
        lock.unlock()

        switch plan {
        case .nothing:
            return
        case .compact:
            compactOnPersistQueue(fileURL)
        case let .append(tail):
            do {
                let data = try Self.encodedLines(tail)
                let handle = try FileHandle(forWritingTo: fileURL)
                defer { try? handle.close() }
                try handle.seekToEnd()
                try handle.write(contentsOf: data)
                lock.lock()
                fileLineCount += tail.count
                fileOldestTimestamp = min(fileOldestTimestamp, Self.oldestTimestamp(in: tail))
                lock.unlock()
            } catch {
                // A partial append may have left a cut line; memory still holds every entry.
                compactOnPersistQueue(fileURL)
            }
        }
    }

    private func persistPlanLocked() -> PersistPlan {
        if needsCompaction {
            return .compact
        }
        if entries.isEmpty, fileLineCount > 0 {
            // Everything expired or was evicted: deleting the file costs nothing.
            return .compact
        }
        let staleLines = fileLineCount + unpersistedCount - entries.count
        if staleLines >= Self.compactionStaleLines {
            return .compact
        }
        // Loading and export both drop expired lines, so the file may hold them a little longer.
        // Without the grace, steady logging past the retention window would rewrite on every flush.
        if fileOldestTimestamp < clock() - Self.retainMilliseconds - Self.expiryCompactionGraceMilliseconds {
            return .compact
        }
        if unpersistedCount == 0 {
            return .nothing
        }
        if fileLineCount == 0 {
            // Nothing on disk yet: the atomic write also creates the file.
            return .compact
        }
        return .append(Array(entries.suffix(unpersistedCount)))
    }

    /// Replaces the file with the entries in memory, atomically, so a crash leaves either the
    /// old file or the new one.
    private func compactOnPersistQueue(_ fileURL: URL) {
        lock.lock()
        let snapshot = entries
        unpersistedCount = 0
        needsCompaction = false
        lock.unlock()
        do {
            if snapshot.isEmpty {
                guard removePersistedFile() else { throw CocoaError(.fileWriteUnknown) }
            } else {
                let data = try Self.encodedLines(snapshot)
                try FileManager.default.createDirectory(
                    at: fileURL.deletingLastPathComponent(),
                    withIntermediateDirectories: true
                )
                try data.write(to: fileURL, options: .atomic)
            }
            lock.lock()
            fileLineCount = snapshot.count
            fileOldestTimestamp = Self.oldestTimestamp(in: snapshot)
            lock.unlock()
        } catch {
            // Persistence is best-effort; the in-memory window stays authoritative for this
            // process and the next flush retries the rewrite.
            lock.lock()
            needsCompaction = true
            lock.unlock()
        }
    }

    /// False when a file is still there afterwards.
    private func removePersistedFile() -> Bool {
        guard let fileURL else { return true }
        do {
            try FileManager.default.removeItem(at: fileURL)
            return true
        } catch {
            return !FileManager.default.fileExists(atPath: fileURL.path)
        }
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
