package dev.opencode.mobile.domain.diagnostic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes

class DiagnosticLogBufferTest {
    @Test
    fun evictsEntriesOlderThanRetainWindow() {
        var now = 10_000_000L
        val buffer = DiagnosticLogBuffer(clockEpochMilliseconds = { now })

        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "old")
        now += DiagnosticLogBuffer.RETAIN_MILLISECONDS + 1
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "new")

        val snapshot = buffer.snapshot()
        assertEquals(listOf("new"), snapshot.entries.map { it.message })
        assertEquals(60, snapshot.retainMinutes)
    }

    @Test
    fun keepsEntriesAcrossRestartInsideRetainWindow() {
        val directory = Files.createTempDirectory("diagnostic-logs-restart").toFile()
        val file = DiagnosticLogBuffer.fileIn(directory)
        var now = 1_700_000_000_000L

        val first = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { now })
        first.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "before restart")
        first.flushPersisted()

        now += 6 * 60 * 1_000L
        val reopened = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { now })
        assertEquals(listOf("before restart"), reopened.snapshot().entries.map { it.message })
    }

    @Test
    fun softCapDropsOldestAndRecordsCount() {
        var now = 1_000L
        val buffer = DiagnosticLogBuffer(clockEpochMilliseconds = { now })

        repeat(DiagnosticLogBuffer.SOFT_CAP + 25) { index ->
            now += 1
            buffer.append(DiagnosticLogArea.Session, DiagnosticLogLevel.Info, "line-$index")
        }

        val snapshot = buffer.snapshot()
        assertEquals(DiagnosticLogBuffer.SOFT_CAP, snapshot.entries.size)
        assertEquals(25, snapshot.droppedBySoftCap)
        assertEquals("line-25", snapshot.entries.first().message)
        assertEquals("line-${DiagnosticLogBuffer.SOFT_CAP + 24}", snapshot.entries.last().message)
    }

    @Test
    fun clearResetsEntriesAndDroppedCount() {
        val buffer = DiagnosticLogBuffer(clockEpochMilliseconds = { 42L })
        buffer.append(DiagnosticLogArea.Permission, DiagnosticLogLevel.Warning, "pending count=1")
        buffer.snapshot()
        buffer.clear()
        val snapshot = buffer.snapshot()
        assertTrue(snapshot.entries.isEmpty())
        assertEquals(0, snapshot.droppedBySoftCap)
    }

    @Test
    fun redactsUrlUserinfoQuotedJsonKeysAndKnownKeyFormats() {
        val cases =
            listOf(
                "dial http://opencode:hunter2@192.168.0.5:4096/global/health" to "hunter2",
                """body {"password":"hunter2","username":"opencode"}""" to "hunter2",
                """body {"api_key": "sk-live-abcdef"}""" to "sk-live-abcdef",
                """body {"token":"tok_123"}""" to "tok_123",
                "ws://host/pty/1/connect?cursor=0&auth_token=b3BlbmNvZGU6cGFzcw==" to "b3BlbmNvZGU6cGFzcw",
                "redeem ?ticket=4f3c2b1a" to "4f3c2b1a",
                "api_key=sk-1234567890abcdef" to "sk-1234567890abcdef",
                "apikey: AKIAIOSFODNN7EXAMPLE" to "AKIAIOSFODNN7EXAMPLE",
                "header ghp_abcdefghijklmnopqrstuvwxyz0123456789" to "ghp_abcdefghijklmnopqrstuvwxyz0123456789",
                "jwt eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U" to "eyJzdWIi",
                "slack xoxb-123456789012-abcdefghijkl" to "xoxb-123456789012",
                "client_secret: s3cr3t" to "s3cr3t",
            )
        for ((message, secret) in cases) {
            val redacted = DiagnosticLogRedactor.redact(message)
            assertFalse("$message -> $redacted", redacted.contains(secret))
        }
        assertTrue(
            DiagnosticLogRedactor
                .redact("dial http://opencode:hunter2@192.168.0.5:4096/x")
                .contains("http://[REDACTED]@192.168.0.5:4096/x"),
        )
        assertEquals(
            """{"password":"[REDACTED]","healthy":true}""",
            DiagnosticLogRedactor.redact("""{"password":"x","healthy":true}"""),
        )
        listOf(
            "protocol=v2 version=1.19.1",
            "status=401 for GET /global/health",
            "session.updated id=ses_123 at 12:30:45",
            "token count=2048 budget=4096",
        ).forEach { line -> assertEquals(line, DiagnosticLogRedactor.redact(line)) }
    }

    @Test
    fun redactsSecretsAndPreservesSafeStatusLines() {
        assertTrue(
            DiagnosticLogRedactor
                .redact("auth failed password=super-secret token=abc123")
                .contains("[REDACTED]"),
        )
        assertFalse(DiagnosticLogRedactor.redact("password=super-secret").contains("super-secret"))
        assertFalse(DiagnosticLogRedactor.redact("Authorization: Basic dXNlcjpwYXNz").contains("dXNlcjpwYXNz"))
        assertFalse(DiagnosticLogRedactor.redact("Bearer eyJhbGciOi").contains("eyJhbGciOi"))

        val safe = DiagnosticLogRedactor.redact("permission refresh count=2 trigger=permission.asked")
        assertEquals("permission refresh count=2 trigger=permission.asked", safe)
    }

    @Test
    fun appendRedactsBeforeStorage() {
        val buffer = DiagnosticLogBuffer(clockEpochMilliseconds = { 99L })
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "opened password=leak status=200")
        val message =
            buffer
                .snapshot()
                .entries
                .single()
                .message
        assertFalse(message.contains("leak"))
        assertTrue(message.contains("[REDACTED]"))
        assertTrue(message.contains("status=200"))
    }

    @Test
    fun exportJsonlIncludesMetaAndEntriesWithoutSecrets() {
        val buffer = DiagnosticLogBuffer(clockEpochMilliseconds = { 1_700_000_000_000L })
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "GET /global/event opened status=200")
        buffer.append(DiagnosticLogArea.Permission, DiagnosticLogLevel.Warning, "refresh failed password=nope")

        val text = buffer.exportJsonl()
        assertTrue(text.contains("\"type\":\"meta\""))
        assertTrue(text.contains("\"windowMinutes\":15"))
        assertTrue(text.contains("\"retainMinutes\":60"))
        assertTrue(text.contains("\"exportWindowMinutes\":15"))
        assertTrue(text.contains("\"area\":\"sse\""))
        assertFalse(text.contains("nope"))
        assertTrue(text.contains("[REDACTED]"))
    }

    @Test
    fun appendDoesNotPersistSynchronously() {
        val directory = Files.createTempDirectory("diagnostic-logs-async").toFile()
        val file = DiagnosticLogBuffer.fileIn(directory)
        val buffer =
            DiagnosticLogBuffer(
                file = file,
                clockEpochMilliseconds = { 99L },
                persistDelayMilliseconds = null,
            )
        repeat(50) { index ->
            buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "delta-$index")
        }
        assertFalse(file.exists())
        assertEquals(50, buffer.snapshot().entries.size)

        buffer.flushPersisted()
        assertTrue(file.exists())
        val reopened = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { 99L })
        assertEquals(50, reopened.snapshot().entries.size)
    }

    @Test
    fun persistsAcrossRelaunchWithinWindow() {
        val directory = Files.createTempDirectory("diagnostic-logs-persist").toFile()
        val file = DiagnosticLogBuffer.fileIn(directory)
        var now = 1_700_000_000_000L

        val first = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { now })
        first.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "before restart")
        first.append(DiagnosticLogArea.Session, DiagnosticLogLevel.Warning, "busy stuck")
        first.flushPersisted()

        val reopened = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { now })
        assertEquals(
            listOf("before restart", "busy stuck"),
            reopened.snapshot().entries.map { it.message },
        )
        assertTrue(file.exists())

        now += DiagnosticLogBuffer.RETAIN_MILLISECONDS + 1
        val expired = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { now })
        assertTrue(expired.snapshot().entries.isEmpty())
    }

    @Test
    fun exportJsonlFiltersToChosenWindow() {
        var now = 1_700_000_000_000L
        val buffer = DiagnosticLogBuffer(clockEpochMilliseconds = { now })
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "old")
        now += 20 * 60 * 1_000L
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "recent")

        val fifteen = buffer.exportJsonl(DiagnosticLogExportWindow.FifteenMinutes)
        assertTrue(fifteen.contains("recent"))
        assertFalse(fifteen.contains("\"message\":\"old\""))
        assertTrue(fifteen.contains("\"exportWindowMinutes\":15"))

        val sixty = buffer.exportJsonl(DiagnosticLogExportWindow.SixtyMinutes)
        assertTrue(sixty.contains("old"))
        assertTrue(sixty.contains("recent"))
        assertTrue(sixty.contains("\"exportWindowMinutes\":60"))
    }

    @Test
    fun clearRemovesPersistedFile() {
        val directory = Files.createTempDirectory("diagnostic-logs-clear").toFile()
        val file = DiagnosticLogBuffer.fileIn(directory)
        val buffer = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { 99L })
        buffer.append(DiagnosticLogArea.Permission, DiagnosticLogLevel.Info, "pending count=1")
        buffer.flushPersisted()
        assertTrue(file.exists())

        buffer.clear()
        assertTrue(buffer.snapshot().entries.isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun bindSharedAbsorbsEarlyEphemeralEntriesIntoFileBackedBuffer() {
        DiagnosticLogBuffer.resetSharedForTests()
        try {
            val directory = Files.createTempDirectory("diagnostic-logs-bind").toFile()
            val file = DiagnosticLogBuffer.fileIn(directory)
            var now = 1_700_000_000_000L

            // Pre-DI facade path: install a memory-only shared buffer first.
            val ephemeral = DiagnosticLogBuffer(clockEpochMilliseconds = { now })
            DiagnosticLogBuffer.bindShared(ephemeral)
            ephemeral.append(
                DiagnosticLogArea.Sse,
                DiagnosticLogLevel.Info,
                "early before bind",
            )

            // Prior session residue on disk (separate writer, same clock).
            val previous =
                DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { now })
            previous.append(
                DiagnosticLogArea.Session,
                DiagnosticLogLevel.Warning,
                "from previous process",
            )
            previous.flushPersisted()

            val bound =
                DiagnosticLogBuffer(
                    file = file,
                    clockEpochMilliseconds = { now },
                )
            DiagnosticLogBuffer.bindShared(bound)

            assertTrue(DiagnosticLogBuffer.shared === bound)
            assertEquals(
                listOf("from previous process", "early before bind"),
                bound.snapshot().entries.map { it.message },
            )

            val reopened = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { now })
            assertEquals(
                listOf("from previous process", "early before bind"),
                reopened.snapshot().entries.map { it.message },
            )
        } finally {
            DiagnosticLogBuffer.resetSharedForTests()
        }
    }

    // Incremental persistence

    @Test
    fun flushAppendsNewLinesWithoutRewritingTheFile() {
        val file = temporaryLogFile()
        val buffer = fileBackedBuffer(file) { 99L }
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "first")
        buffer.flushPersisted()
        val fileKey = fileKey(file)
        val firstBytes = file.readBytes()

        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "second")
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "third")
        buffer.flushPersisted()
        buffer.flushPersisted()

        // An atomic rewrite replaces the file; an append keeps it and its earlier bytes.
        assertEquals(fileKey, fileKey(file))
        assertTrue(file.readBytes().copyOf(firstBytes.size).contentEquals(firstBytes))
        assertEquals(3, lineCount(file))
        val reopened = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { 99L })
        assertEquals(listOf("first", "second", "third"), reopened.snapshot().entries.map { it.message })
    }

    @Test
    fun flushCompactsOnceEnoughLinesOnDiskLeftMemory() {
        val file = temporaryLogFile()
        var now = 1_000L
        val buffer = fileBackedBuffer(file) { now }
        val append = { count: Int ->
            repeat(count) {
                now += 1
                buffer.append(DiagnosticLogArea.Session, DiagnosticLogLevel.Info, "line at=$now")
            }
        }

        append(DiagnosticLogBuffer.SOFT_CAP)
        buffer.flushPersisted()
        append(DiagnosticLogBuffer.COMPACTION_STALE_LINES - 1)
        buffer.flushPersisted()
        assertEquals(
            DiagnosticLogBuffer.SOFT_CAP + DiagnosticLogBuffer.COMPACTION_STALE_LINES - 1,
            lineCount(file),
        )

        append(1)
        buffer.flushPersisted()
        assertEquals(DiagnosticLogBuffer.SOFT_CAP, lineCount(file))

        val reopened = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { now })
        assertEquals(buffer.snapshot().entries, reopened.snapshot().entries)
    }

    @Test
    fun expiredLinesLeaveDiskAfterTheGraceAndNeverReachLoadOrExport() {
        val file = temporaryLogFile()
        var now = 1_700_000_000_000L
        val buffer = fileBackedBuffer(file) { now }
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "expired-line")
        buffer.flushPersisted()
        val fileKey = fileKey(file)

        // Inside the grace the expired line stays on disk and the new one is appended.
        now += DiagnosticLogBuffer.RETAIN_MILLISECONDS + 1
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "kept-line")
        buffer.flushPersisted()
        assertEquals(fileKey, fileKey(file))
        assertEquals(2, lineCount(file))
        assertFalse(buffer.exportJsonl(DiagnosticLogExportWindow.SixtyMinutes).contains("expired-line"))
        val reopened = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { now })
        assertEquals(listOf("kept-line"), reopened.snapshot().entries.map { it.message })

        // Past the grace the next flush rewrites the file without it.
        now += DiagnosticLogBuffer.EXPIRY_COMPACTION_GRACE_MILLISECONDS
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "later-line")
        buffer.flushPersisted()
        val text = file.readText()
        assertFalse(text.contains("expired-line"))
        assertTrue(text.contains("kept-line"))
        assertTrue(text.contains("later-line"))
        assertEquals(2, lineCount(file))
    }

    @Test
    fun steadyLoggingPastRetentionAppendsInsteadOfRewritingEveryFlush() {
        val file = temporaryLogFile()
        var now = 1_700_000_000_000L
        val buffer = fileBackedBuffer(file) { now }
        val stepMilliseconds = 10_000L
        val steps = (2 * DiagnosticLogBuffer.RETAIN_MILLISECONDS / stepMilliseconds).toInt()
        var rewrites = 0
        var flushesPastRetention = 0
        var previousKey: Any? = null

        for (step in 0 until steps) {
            now += stepMilliseconds
            buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "tick at=$now")
            buffer.flushPersisted()
            val key = fileKey(file)
            if (step * stepMilliseconds > DiagnosticLogBuffer.RETAIN_MILLISECONDS) {
                flushesPastRetention += 1
                if (key != previousKey) rewrites += 1
            }
            previousKey = key

            if (step % 30 == 0) {
                val cutoff = now - DiagnosticLogBuffer.RETAIN_MILLISECONDS
                val exported =
                    Regex(""""type":"entry".*"timestampEpochMilliseconds":(\d+)""")
                        .findAll(buffer.exportJsonl(DiagnosticLogExportWindow.SixtyMinutes))
                        .map { it.groupValues[1].toLong() }
                        .toList()
                assertTrue(exported.isNotEmpty())
                assertTrue(exported.all { it >= cutoff })
                val reopened = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { now })
                assertTrue(reopened.snapshot().entries.all { it.timestampEpochMilliseconds >= cutoff })
            }
        }

        // One expiry rewrite per grace period, not one per flush.
        val graceRewrites = (DiagnosticLogBuffer.RETAIN_MILLISECONDS / DiagnosticLogBuffer.EXPIRY_COMPACTION_GRACE_MILLISECONDS).toInt()
        assertTrue("rewrites=$rewrites of $flushesPastRetention", rewrites <= graceRewrites + 1)
        assertTrue(flushesPastRetention > 10 * rewrites)
        val windowLines =
            ((DiagnosticLogBuffer.RETAIN_MILLISECONDS + DiagnosticLogBuffer.EXPIRY_COMPACTION_GRACE_MILLISECONDS) / stepMilliseconds).toInt() + 1
        assertTrue(lineCount(file) <= windowLines)
    }

    @Test
    fun flushRemovesTheFileOnceEveryLineExpired() {
        val file = temporaryLogFile()
        var now = 1_700_000_000_000L
        val buffer = fileBackedBuffer(file) { now }
        buffer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "expired-line")
        buffer.flushPersisted()

        now += DiagnosticLogBuffer.RETAIN_MILLISECONDS + 1
        buffer.flushPersisted()
        assertFalse(file.exists())
    }

    @Test
    fun loadOrdersLinesByTimestamp() {
        val file = temporaryLogFile()
        var now = 1_700_000_000_000L
        val writer = fileBackedBuffer(file) { now }
        writer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "later")
        now -= 1_000L
        writer.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "earlier")
        writer.flushPersisted()

        val reopened = fileBackedBuffer(file) { now }
        assertEquals(listOf("earlier", "later"), reopened.snapshot().entries.map { it.message })
    }

    @Test
    fun repairsALineCutShortByACrash() {
        val file = temporaryLogFile()
        val first = fileBackedBuffer(file) { 99L }
        first.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "before crash")
        first.flushPersisted()
        file.appendText("""{"id":"0000""")

        val second = fileBackedBuffer(file) { 99L }
        assertEquals(listOf("before crash"), second.snapshot().entries.map { it.message })
        second.append(DiagnosticLogArea.Sse, DiagnosticLogLevel.Info, "after crash")
        second.flushPersisted()

        assertEquals(2, lineCount(file))
        val third = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { 99L })
        assertEquals(listOf("before crash", "after crash"), third.snapshot().entries.map { it.message })
    }

    @Test
    fun clearDropsPersistedAndUnwrittenLinesForGood() {
        val file = temporaryLogFile()
        val buffer = fileBackedBuffer(file) { 99L }
        buffer.append(DiagnosticLogArea.Chat, DiagnosticLogLevel.Info, "persisted-before-clear")
        buffer.flushPersisted()
        buffer.append(DiagnosticLogArea.Chat, DiagnosticLogLevel.Info, "unwritten-before-clear")

        buffer.clear()
        buffer.flushPersisted()
        assertFalse(file.exists())

        buffer.append(DiagnosticLogArea.Chat, DiagnosticLogLevel.Info, "after-clear")
        buffer.flushPersisted()
        assertFalse(file.readText().contains("before-clear"))
        val reopened = DiagnosticLogBuffer(file = file, clockEpochMilliseconds = { 99L })
        assertEquals(listOf("after-clear"), reopened.snapshot().entries.map { it.message })
    }

    @Test
    fun persistedLinesStayRedacted() {
        val file = temporaryLogFile()
        val buffer = fileBackedBuffer(file) { 99L }
        buffer.append(DiagnosticLogArea.Connection, DiagnosticLogLevel.Info, "probe password=first-leak")
        buffer.flushPersisted()
        buffer.append(DiagnosticLogArea.Connection, DiagnosticLogLevel.Info, "probe token=second-leak")
        buffer.flushPersisted()

        val text = file.readText()
        assertFalse(text.contains("first-leak"))
        assertFalse(text.contains("second-leak"))
        assertEquals(3, text.split("[REDACTED]").size)
    }

    private fun temporaryLogFile(): File = DiagnosticLogBuffer.fileIn(Files.createTempDirectory("diagnostic-logs").toFile())

    private fun fileBackedBuffer(
        file: File,
        clock: () -> Long,
    ): DiagnosticLogBuffer =
        DiagnosticLogBuffer(
            file = file,
            clockEpochMilliseconds = clock,
            persistDelayMilliseconds = null,
        )

    private fun lineCount(file: File): Int = file.readLines().count(String::isNotBlank)

    private fun fileKey(file: File): Any? = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java).fileKey()
}
