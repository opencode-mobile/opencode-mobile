import Foundation
import Testing
@testable import OpenCode_Mobile

struct DiagnosticLogBufferTests {
    @Test func evictsEntriesOlderThanRetainWindow() {
        var now: Int64 = 10_000_000
        let buffer = DiagnosticLogBuffer(clock: { now })

        buffer.append(area: .sse, level: .info, message: "old")
        now += DiagnosticLogBuffer.retainMilliseconds + 1
        buffer.append(area: .sse, level: .info, message: "new")

        let snapshot = buffer.snapshot()
        #expect(snapshot.entries.map(\.message) == ["new"])
        #expect(snapshot.retainMinutes == 60)
    }

    @Test func keepsEntriesAcrossRestartInsideRetainWindow() throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("diagnostic-logs-restart-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let file = directory.appendingPathComponent("diagnostic-logs-v1.jsonl")
        defer { try? FileManager.default.removeItem(at: directory) }

        var now: Int64 = 1_700_000_000_000
        let first = DiagnosticLogBuffer(fileURL: file, clock: { now })
        first.append(area: .sse, level: .info, message: "before restart")
        first.flushPersisted()

        now += 6 * 60 * 1_000
        let reopened = DiagnosticLogBuffer(fileURL: file, clock: { now })
        #expect(reopened.snapshot().entries.map(\.message) == ["before restart"])
    }

    @Test func softCapDropsOldestAndRecordsCount() {
        var now: Int64 = 1_000
        let buffer = DiagnosticLogBuffer(clock: { now })

        for index in 0 ..< (DiagnosticLogBuffer.softCap + 25) {
            now += 1
            buffer.append(area: .session, level: .info, message: "line-\(index)")
        }

        let snapshot = buffer.snapshot()
        #expect(snapshot.entries.count == DiagnosticLogBuffer.softCap)
        #expect(snapshot.droppedBySoftCap == 25)
        #expect(snapshot.entries.first?.message == "line-25")
        #expect(snapshot.entries.last?.message == "line-\(DiagnosticLogBuffer.softCap + 24)")
    }

    @Test func clearResetsEntriesAndDroppedCount() {
        let buffer = DiagnosticLogBuffer(clock: { 42 })
        buffer.append(area: .permission, level: .warning, message: "pending count=1")
        _ = buffer.snapshot()
        buffer.clear()
        let snapshot = buffer.snapshot()
        #expect(snapshot.entries.isEmpty)
        #expect(snapshot.droppedBySoftCap == 0)
    }

    @Test func redactsSecretsAndPreservesSafeStatusLines() {
        #expect(
            DiagnosticLogRedactor.redact("auth failed password=super-secret token=abc123")
                .contains("[REDACTED]")
        )
        #expect(!DiagnosticLogRedactor.redact("password=super-secret").contains("super-secret"))
        #expect(!DiagnosticLogRedactor.redact("Authorization: Basic dXNlcjpwYXNz").contains("dXNlcjpwYXNz"))
        #expect(!DiagnosticLogRedactor.redact("Bearer eyJhbGciOi").contains("eyJhbGciOi"))

        let safe = DiagnosticLogRedactor.redact("permission refresh count=2 trigger=permission.asked")
        #expect(safe == "permission refresh count=2 trigger=permission.asked")
    }

    @Test func redactsURLUserinfoQuotedJSONKeysAndKnownKeyFormats() {
        let cases: [(String, String)] = [
            ("dial http://opencode:hunter2@192.168.0.5:4096/global/health", "hunter2"),
            (#"body {"password":"hunter2","username":"opencode"}"#, "hunter2"),
            (#"body {"api_key": "sk-live-abcdef"}"#, "sk-live-abcdef"),
            (#"body {"token":"tok_123"}"#, "tok_123"),
            ("ws://host/pty/1/connect?cursor=0&auth_token=b3BlbmNvZGU6cGFzcw==", "b3BlbmNvZGU6cGFzcw"),
            ("redeem ?ticket=4f3c2b1a", "4f3c2b1a"),
            ("api_key=sk-1234567890abcdef", "sk-1234567890abcdef"),
            ("apikey: AKIAIOSFODNN7EXAMPLE", "AKIAIOSFODNN7EXAMPLE"),
            ("header ghp_abcdefghijklmnopqrstuvwxyz0123456789", "ghp_abcdefghijklmnopqrstuvwxyz0123456789"),
            ("jwt eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U", "eyJzdWIi"),
            ("slack xoxb-123456789012-abcdefghijkl", "xoxb-123456789012"),
            ("client_secret: s3cr3t", "s3cr3t"),
        ]
        for (message, secret) in cases {
            let redacted = DiagnosticLogRedactor.redact(message)
            #expect(!redacted.contains(secret), "\(message) -> \(redacted)")
        }
        #expect(DiagnosticLogRedactor.redact("dial http://opencode:hunter2@192.168.0.5:4096/x")
            .contains("http://[REDACTED]@192.168.0.5:4096/x"))
        #expect(DiagnosticLogRedactor.redact(#"{"password":"x","healthy":true}"#) == #"{"password":"[REDACTED]","healthy":true}"#)
    }

    @Test func redactorKeepsOrdinaryStatusLines() {
        let safe = [
            "protocol=v2 version=1.19.1",
            "status=401 for GET /global/health",
            "session.updated id=ses_123 at 12:30:45",
            "token count=2048 budget=4096",
        ]
        for line in safe {
            #expect(DiagnosticLogRedactor.redact(line) == line)
        }
    }

    @Test func appendRedactsBeforeStorage() {
        let buffer = DiagnosticLogBuffer(clock: { 99 })
        buffer.append(area: .sse, level: .info, message: "opened password=leak status=200")
        let message = buffer.snapshot().entries.single().message
        #expect(!message.contains("leak"))
        #expect(message.contains("[REDACTED]"))
        #expect(message.contains("status=200"))
    }

    @Test func exportJSONLIncludesMetaAndEntriesWithoutSecrets() throws {
        let buffer = DiagnosticLogBuffer(clock: { 1_700_000_000_000 })
        buffer.append(area: .sse, level: .info, message: "GET /global/event opened status=200")
        buffer.append(area: .permission, level: .warning, message: "refresh failed password=nope")

        let data = try buffer.exportJSONL()
        let text = String(data: data, encoding: .utf8) ?? ""
        #expect(text.contains(#""type":"meta""#))
        #expect(text.contains(#""windowMinutes":15"#))
        #expect(text.contains(#""retainMinutes":60"#))
        #expect(text.contains(#""exportWindowMinutes":15"#))
        #expect(text.contains(#""area":"sse""#))
        #expect(!text.contains("nope"))
        #expect(text.contains("[REDACTED]"))
    }

    @Test func appendDoesNotPersistSynchronously() throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("diagnostic-logs-async-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let file = directory.appendingPathComponent("diagnostic-logs-v1.jsonl")
        defer { try? FileManager.default.removeItem(at: directory) }

        let buffer = DiagnosticLogBuffer(fileURL: file, clock: { 99 }, persistDelayMilliseconds: nil)
        for index in 0 ..< 50 {
            buffer.append(area: .sse, level: .info, message: "delta-\(index)")
        }
        #expect(!FileManager.default.fileExists(atPath: file.path))
        #expect(buffer.snapshot().entries.count == 50)

        buffer.flushPersisted()
        #expect(FileManager.default.fileExists(atPath: file.path))
        let reopened = DiagnosticLogBuffer(fileURL: file, clock: { 99 })
        #expect(reopened.snapshot().entries.count == 50)
    }

    @Test func persistsAcrossRelaunchWithinWindow() throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("diagnostic-logs-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let file = directory.appendingPathComponent("diagnostic-logs-v1.jsonl")
        defer { try? FileManager.default.removeItem(at: directory) }

        var now: Int64 = 1_700_000_000_000
        let first = DiagnosticLogBuffer(fileURL: file, clock: { now })
        first.append(area: .sse, level: .info, message: "before restart")
        first.append(area: .session, level: .warning, message: "busy stuck")
        first.flushPersisted()

        let reopened = DiagnosticLogBuffer(fileURL: file, clock: { now })
        #expect(reopened.snapshot().entries.map(\.message) == ["before restart", "busy stuck"])
        #expect(FileManager.default.fileExists(atPath: file.path))

        now += DiagnosticLogBuffer.retainMilliseconds + 1
        let expired = DiagnosticLogBuffer(fileURL: file, clock: { now })
        #expect(expired.snapshot().entries.isEmpty)
    }

    @Test func exportJSONLFiltersToChosenWindow() throws {
        var now: Int64 = 1_700_000_000_000
        let buffer = DiagnosticLogBuffer(clock: { now })
        buffer.append(area: .sse, level: .info, message: "old")
        now += 20 * 60 * 1_000
        buffer.append(area: .sse, level: .info, message: "recent")

        let fifteen = String(data: try buffer.exportJSONL(window: .fifteenMinutes), encoding: .utf8) ?? ""
        #expect(fifteen.contains("recent"))
        #expect(!fifteen.contains(#""message":"old""#))
        #expect(fifteen.contains(#""exportWindowMinutes":15"#))

        let sixty = String(data: try buffer.exportJSONL(window: .sixtyMinutes), encoding: .utf8) ?? ""
        #expect(sixty.contains("old"))
        #expect(sixty.contains("recent"))
        #expect(sixty.contains(#""exportWindowMinutes":60"#))
    }

    @Test func clearRemovesPersistedFile() throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("diagnostic-logs-clear-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let file = directory.appendingPathComponent("diagnostic-logs-v1.jsonl")
        defer { try? FileManager.default.removeItem(at: directory) }

        let buffer = DiagnosticLogBuffer(fileURL: file, clock: { 99 })
        buffer.append(area: .permission, level: .info, message: "pending count=1")
        buffer.flushPersisted()
        #expect(FileManager.default.fileExists(atPath: file.path))

        buffer.clear()
        #expect(buffer.snapshot().entries.isEmpty)
        #expect(!FileManager.default.fileExists(atPath: file.path))
    }

    // MARK: - Incremental persistence

    @Test func flushAppendsNewLinesWithoutRewritingTheFile() throws {
        let store = try TemporaryLogStore()
        defer { store.remove() }
        let buffer = DiagnosticLogBuffer(fileURL: store.file, clock: { 99 }, persistDelayMilliseconds: nil)
        buffer.append(area: .sse, level: .info, message: "first")
        buffer.flushPersisted()
        let fileNumber = try store.fileNumber()
        let firstBytes = try Data(contentsOf: store.file)

        buffer.append(area: .sse, level: .info, message: "second")
        buffer.append(area: .sse, level: .info, message: "third")
        buffer.flushPersisted()
        buffer.flushPersisted()

        // An atomic rewrite replaces the file; an append keeps it and its earlier bytes.
        #expect(try store.fileNumber() == fileNumber)
        #expect(try Data(contentsOf: store.file).prefix(firstBytes.count) == firstBytes)
        #expect(try store.lineCount() == 3)
        let reopened = DiagnosticLogBuffer(fileURL: store.file, clock: { 99 })
        #expect(reopened.snapshot().entries.map(\.message) == ["first", "second", "third"])
    }

    @Test func flushCompactsOnceEnoughLinesOnDiskLeftMemory() throws {
        let store = try TemporaryLogStore()
        defer { store.remove() }
        var now: Int64 = 1_000
        let buffer = DiagnosticLogBuffer(fileURL: store.file, clock: { now }, persistDelayMilliseconds: nil)
        func append(_ count: Int) {
            for _ in 0 ..< count {
                now += 1
                buffer.append(area: .session, level: .info, message: "line at=\(now)")
            }
        }

        append(DiagnosticLogBuffer.softCap)
        buffer.flushPersisted()
        append(DiagnosticLogBuffer.compactionStaleLines - 1)
        buffer.flushPersisted()
        #expect(try store.lineCount() == DiagnosticLogBuffer.softCap + DiagnosticLogBuffer.compactionStaleLines - 1)

        append(1)
        buffer.flushPersisted()
        #expect(try store.lineCount() == DiagnosticLogBuffer.softCap)

        let reopened = DiagnosticLogBuffer(fileURL: store.file, clock: { now })
        #expect(reopened.snapshot().entries == buffer.snapshot().entries)
    }

    @Test func expiredLinesLeaveDiskAfterTheGraceAndNeverReachLoadOrExport() throws {
        let store = try TemporaryLogStore()
        defer { store.remove() }
        var now: Int64 = 1_700_000_000_000
        let buffer = DiagnosticLogBuffer(fileURL: store.file, clock: { now }, persistDelayMilliseconds: nil)
        buffer.append(area: .sse, level: .info, message: "expired-line")
        buffer.flushPersisted()
        let fileNumber = try store.fileNumber()

        // Inside the grace the expired line stays on disk and the new one is appended.
        now += DiagnosticLogBuffer.retainMilliseconds + 1
        buffer.append(area: .sse, level: .info, message: "kept-line")
        buffer.flushPersisted()
        #expect(try store.fileNumber() == fileNumber)
        #expect(try store.lineCount() == 2)
        let exported = String(data: try buffer.exportJSONL(window: .sixtyMinutes), encoding: .utf8) ?? ""
        #expect(!exported.contains("expired-line"))
        let reopened = DiagnosticLogBuffer(fileURL: store.file, clock: { now })
        #expect(reopened.snapshot().entries.map(\.message) == ["kept-line"])

        // Past the grace the next flush rewrites the file without it.
        now += DiagnosticLogBuffer.expiryCompactionGraceMilliseconds
        buffer.append(area: .sse, level: .info, message: "later-line")
        buffer.flushPersisted()
        let text = try store.text()
        #expect(!text.contains("expired-line"))
        #expect(text.contains("kept-line"))
        #expect(text.contains("later-line"))
        #expect(try store.lineCount() == 2)
    }

    @Test func steadyLoggingPastRetentionAppendsInsteadOfRewritingEveryFlush() throws {
        let store = try TemporaryLogStore()
        defer { store.remove() }
        var now: Int64 = 1_700_000_000_000
        let buffer = DiagnosticLogBuffer(fileURL: store.file, clock: { now }, persistDelayMilliseconds: nil)
        let stepMilliseconds: Int64 = 10_000
        let steps = Int(2 * DiagnosticLogBuffer.retainMilliseconds / stepMilliseconds)
        var rewrites = 0
        var flushesPastRetention = 0
        var previousFileNumber: UInt64?
        let timestampPattern = try NSRegularExpression(pattern: #""timestampEpochMilliseconds":(\d+)"#)

        for step in 0 ..< steps {
            now += stepMilliseconds
            buffer.append(area: .sse, level: .info, message: "tick at=\(now)")
            buffer.flushPersisted()
            let fileNumber = try store.fileNumber()
            if Int64(step) * stepMilliseconds > DiagnosticLogBuffer.retainMilliseconds {
                flushesPastRetention += 1
                if fileNumber != previousFileNumber { rewrites += 1 }
            }
            previousFileNumber = fileNumber

            if step % 30 == 0 {
                let cutoff = now - DiagnosticLogBuffer.retainMilliseconds
                let exported = String(data: try buffer.exportJSONL(window: .sixtyMinutes), encoding: .utf8) ?? ""
                let timestamps = timestampPattern
                    .matches(in: exported, range: NSRange(exported.startIndex..., in: exported))
                    .compactMap { Range($0.range(at: 1), in: exported).flatMap { Int64(exported[$0]) } }
                #expect(!timestamps.isEmpty)
                #expect(timestamps.allSatisfy { $0 >= cutoff })
                let reopened = DiagnosticLogBuffer(fileURL: store.file, clock: { now }, persistDelayMilliseconds: nil)
                #expect(reopened.snapshot().entries.allSatisfy { $0.timestampEpochMilliseconds >= cutoff })
            }
        }

        // One expiry rewrite per grace period, not one per flush.
        let graceRewrites = Int(DiagnosticLogBuffer.retainMilliseconds / DiagnosticLogBuffer.expiryCompactionGraceMilliseconds)
        #expect(rewrites <= graceRewrites + 1, "rewrites=\(rewrites) of \(flushesPastRetention)")
        #expect(flushesPastRetention > 10 * rewrites)
        let windowLines = Int(
            (DiagnosticLogBuffer.retainMilliseconds + DiagnosticLogBuffer.expiryCompactionGraceMilliseconds) / stepMilliseconds
        ) + 1
        #expect(try store.lineCount() <= windowLines)
    }

    @Test func loadOrdersLinesByTimestamp() throws {
        let store = try TemporaryLogStore()
        defer { store.remove() }
        var now: Int64 = 1_700_000_000_000
        let writer = DiagnosticLogBuffer(fileURL: store.file, clock: { now }, persistDelayMilliseconds: nil)
        writer.append(area: .sse, level: .info, message: "later")
        now -= 1_000
        writer.append(area: .sse, level: .info, message: "earlier")
        writer.flushPersisted()

        let reopened = DiagnosticLogBuffer(fileURL: store.file, clock: { now }, persistDelayMilliseconds: nil)
        #expect(reopened.snapshot().entries.map(\.message) == ["earlier", "later"])
    }

    @Test func flushRemovesTheFileOnceEveryLineExpired() throws {
        let store = try TemporaryLogStore()
        defer { store.remove() }
        var now: Int64 = 1_700_000_000_000
        let buffer = DiagnosticLogBuffer(fileURL: store.file, clock: { now }, persistDelayMilliseconds: nil)
        buffer.append(area: .sse, level: .info, message: "expired-line")
        buffer.flushPersisted()

        now += DiagnosticLogBuffer.retainMilliseconds + 1
        buffer.flushPersisted()
        #expect(!FileManager.default.fileExists(atPath: store.file.path))
    }

    @Test func repairsALineCutShortByACrash() throws {
        let store = try TemporaryLogStore()
        defer { store.remove() }
        let first = DiagnosticLogBuffer(fileURL: store.file, clock: { 99 }, persistDelayMilliseconds: nil)
        first.append(area: .sse, level: .info, message: "before crash")
        first.flushPersisted()
        let handle = try FileHandle(forWritingTo: store.file)
        try handle.seekToEnd()
        try handle.write(contentsOf: Data(#"{"id":"0000"#.utf8))
        try handle.close()

        let second = DiagnosticLogBuffer(fileURL: store.file, clock: { 99 }, persistDelayMilliseconds: nil)
        #expect(second.snapshot().entries.map(\.message) == ["before crash"])
        second.append(area: .sse, level: .info, message: "after crash")
        second.flushPersisted()

        #expect(try store.lineCount() == 2)
        let third = DiagnosticLogBuffer(fileURL: store.file, clock: { 99 })
        #expect(third.snapshot().entries.map(\.message) == ["before crash", "after crash"])
    }

    @Test func clearDropsPersistedAndUnwrittenLinesForGood() throws {
        let store = try TemporaryLogStore()
        defer { store.remove() }
        let buffer = DiagnosticLogBuffer(fileURL: store.file, clock: { 99 }, persistDelayMilliseconds: nil)
        buffer.append(area: .chat, level: .info, message: "persisted-before-clear")
        buffer.flushPersisted()
        buffer.append(area: .chat, level: .info, message: "unwritten-before-clear")

        buffer.clear()
        buffer.flushPersisted()
        #expect(!FileManager.default.fileExists(atPath: store.file.path))

        buffer.append(area: .chat, level: .info, message: "after-clear")
        buffer.flushPersisted()
        let text = try store.text()
        #expect(!text.contains("before-clear"))
        let reopened = DiagnosticLogBuffer(fileURL: store.file, clock: { 99 })
        #expect(reopened.snapshot().entries.map(\.message) == ["after-clear"])
    }

    @Test func persistedLinesStayRedacted() throws {
        let store = try TemporaryLogStore()
        defer { store.remove() }
        let buffer = DiagnosticLogBuffer(fileURL: store.file, clock: { 99 }, persistDelayMilliseconds: nil)
        buffer.append(area: .connection, level: .info, message: "probe password=first-leak")
        buffer.flushPersisted()
        buffer.append(area: .connection, level: .info, message: "probe token=second-leak")
        buffer.flushPersisted()

        let text = try store.text()
        #expect(!text.contains("first-leak"))
        #expect(!text.contains("second-leak"))
        #expect(text.components(separatedBy: "[REDACTED]").count == 3)
    }

    @Test func diagnosticLogStoresTheRedactedLine() {
        let marker = "redaction-\(UUID().uuidString)"
        DiagnosticLog.info(.connection, "\(marker) password=leaked-value status=200")
        let stored = DiagnosticLogBuffer.shared.snapshot().entries.last { $0.message.contains(marker) }
        #expect(stored?.message == "\(marker) password=[REDACTED] status=200")
    }
}

private struct TemporaryLogStore {
    let directory: URL
    let file: URL

    init() throws {
        directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("diagnostic-logs-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        file = directory.appendingPathComponent("diagnostic-logs-v1.jsonl")
    }

    func remove() {
        try? FileManager.default.removeItem(at: directory)
    }

    func text() throws -> String {
        try String(contentsOf: file, encoding: .utf8)
    }

    func lineCount() throws -> Int {
        try text().split(separator: "\n").count
    }

    func fileNumber() throws -> UInt64 {
        let attributes = try FileManager.default.attributesOfItem(atPath: file.path)
        return (attributes[.systemFileNumber] as? NSNumber)?.uint64Value ?? 0
    }
}

private extension Array {
    func single() -> Element {
        precondition(count == 1)
        return self[0]
    }
}
