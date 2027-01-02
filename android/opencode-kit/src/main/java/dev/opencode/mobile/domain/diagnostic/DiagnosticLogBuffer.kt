package dev.opencode.mobile.domain.diagnostic

import androidx.core.util.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

enum class DiagnosticLogArea(
    val wireValue: String,
) {
    Sse("sse"),
    Permission("permission"),
    Question("question"),
    Session("session"),
    Chat("chat"),
    Hang("hang"),
    Connection("connection"),
    Push("push"),

    /** Hand-offs to the system: links, settings screens, share sheets, pickers (#1229). */
    System("system"),

    /** What the app draws with: its theme and components, not one screen (#1426). */
    Ui("ui"),
}

enum class DiagnosticLogLevel(
    val wireValue: String,
) {
    Debug("debug"),
    Info("info"),
    Warning("warning"),
    Error("error"),
}

@Serializable
data class DiagnosticLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestampEpochMilliseconds: Long,
    val area: String,
    val level: String,
    val message: String,
)

data class DiagnosticLogSnapshot(
    val entries: List<DiagnosticLogEntry>,
    val droppedBySoftCap: Int,
    val retainMinutes: Int,
    val softCap: Int,
)

object DiagnosticLogRedactor {
    const val MAX_MESSAGE_LENGTH = 500

    private const val SECRET_KEYS =
        "password|passwd|pwd|secret|client_secret|token|access_token|refresh_token|id_token|" +
            "auth_token|api[_-]?key|apikey|authorization|cookie|set-cookie|private_key|ticket"

    /**
     * Secret shapes, most specific first. [dev.opencode.mobile.domain.feedback.FeedbackLogRedactor]
     * runs these too before it masks addresses, so both exports share one definition of "credential".
     */
    private val patterns =
        listOf(
            // URL userinfo: scheme://user:password@host
            Regex("""(?i)\b([a-z][a-z0-9+.-]*://)[^/\s:@]+:[^/\s@]+@""") to "$1[REDACTED]@",
            // Quoted JSON keys: "password":"x", "api_key": "x"
            Regex("""(?i)("(?:$SECRET_KEYS)"\s*:\s*")[^"]*(")""") to "$1[REDACTED]$2",
            // Query parameters: ?auth_token=x&ticket=y
            Regex("""(?i)([?&](?:$SECRET_KEYS)=)[^&\s"']+""") to "$1[REDACTED]",
            // Well-known key formats
            Regex("""\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b""") to "[REDACTED-JWT]",
            Regex("""\bsk-[A-Za-z0-9_-]{8,}\b""") to "[REDACTED-KEY]",
            Regex("""\bgh[pousr]_[A-Za-z0-9]{20,}\b""") to "[REDACTED-KEY]",
            Regex("""\bgithub_pat_[A-Za-z0-9_]{20,}\b""") to "[REDACTED-KEY]",
            Regex("""\bAKIA[0-9A-Z]{16}\b""") to "[REDACTED-KEY]",
            Regex("""\bxox[baprs]-[A-Za-z0-9-]{10,}\b""") to "[REDACTED-KEY]",
            Regex("""(?i)\bBasic\s+[A-Za-z0-9+/=_-]+""") to "Basic [REDACTED]",
            Regex("""(?i)\bBearer\s+\S+""") to "Bearer [REDACTED]",
            Regex("""(?i)(authorization\s*[=:]\s*).+""") to "$1[REDACTED]",
            Regex("""(?i)(OPENCODE_SERVER_PASSWORD\s*[=:]\s*)\S+""") to "$1[REDACTED]",
            // key=value / key: value for every secret key name
            Regex("""(?i)\b((?:$SECRET_KEYS)\s*[=:]\s*)\S+""") to "$1[REDACTED]",
        )

    fun redact(message: String): String {
        var result = message
        for ((regex, replacement) in patterns) {
            result = regex.replace(result, replacement)
        }
        return if (result.length > MAX_MESSAGE_LENGTH) {
            result.take(MAX_MESSAGE_LENGTH) + "…"
        } else {
            result
        }
    }
}

class DiagnosticLogBuffer(
    private val file: File? = null,
    private val clockEpochMilliseconds: () -> Long = System::currentTimeMillis,
    private val persistDelayMilliseconds: Long? = 250L,
) {
    private val lock = ReentrantLock()
    private val entries = ArrayDeque<DiagnosticLogEntry>()
    private var droppedBySoftCap = 0
    private val persistExecutor =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "diagnostic-log").apply { isDaemon = true }
        }

    private var persistScheduled = false

    /** For [DiagnosticLogPath]; its salt is kept next to [file]. */
    internal val pathTokens = DiagnosticLogPathTokens(file?.resolveSibling(DiagnosticLogPathTokens.FILE_NAME))

    // Persistence bookkeeping, all guarded by [lock]. File I/O itself runs only on [persistExecutor].

    /** Trailing [entries] that are not on disk yet. */
    private var unpersistedCount = 0

    /** Lines the file holds, including ones that have since left memory. */
    private var fileLineCount = 0

    /** The oldest timestamp on disk ([Long.MAX_VALUE] when the file is empty or absent). */
    private var fileOldestTimestamp = Long.MAX_VALUE

    /**
     * The file no longer matches a prefix of memory plus appended lines (torn or unreadable
     * line, failed write, failed delete, merged entries), so the next flush rewrites it whole.
     */
    private var needsCompaction = false

    init {
        if (file != null) {
            loadFromDisk()
        }
    }

    fun append(
        area: DiagnosticLogArea,
        level: DiagnosticLogLevel,
        message: String,
    ) {
        appendRedacted(area, level, DiagnosticLogRedactor.redact(message))
    }

    /**
     * For [DiagnosticLog], which redacts once for both the buffer and logcat.
     * [redactedMessage] must already be the output of [DiagnosticLogRedactor.redact].
     */
    internal fun appendRedacted(
        area: DiagnosticLogArea,
        level: DiagnosticLogLevel,
        redactedMessage: String,
    ) {
        val shouldSchedule =
            lock.withLock {
                // Take the timestamp in append order: expiry removes entries from the front.
                val entry =
                    DiagnosticLogEntry(
                        timestampEpochMilliseconds = clockEpochMilliseconds(),
                        area = area.wireValue,
                        level = level.wireValue,
                        message = redactedMessage,
                    )
                entries.addLast(entry)
                unpersistedCount += 1
                evictLocked(now = entry.timestampEpochMilliseconds)
                val schedule = file != null && persistDelayMilliseconds != null && !persistScheduled
                if (schedule) persistScheduled = true
                schedule
            }
        if (shouldSchedule) schedulePersist()
    }

    fun snapshot(): DiagnosticLogSnapshot =
        lock.withLock {
            val now = clockEpochMilliseconds()
            evictLocked(now = now)
            DiagnosticLogSnapshot(
                entries = entries.toList(),
                droppedBySoftCap = droppedBySoftCap,
                retainMinutes = RETAIN_MINUTES,
                softCap = SOFT_CAP,
            )
        }

    fun flushPersisted() {
        persistExecutor.submit { writeOnPersistThread() }.get()
    }

    fun clear() {
        persistExecutor
            .submit {
                lock.withLock {
                    entries.clear()
                    droppedBySoftCap = 0
                    persistScheduled = false
                    unpersistedCount = 0
                    fileLineCount = 0
                    fileOldestTimestamp = Long.MAX_VALUE
                    needsCompaction = false
                }
                if (!removePersistedFile()) {
                    // The file could not be deleted: have the next flush overwrite it.
                    lock.withLock { needsCompaction = true }
                }
            }.get()
    }

    fun exportJsonl(window: DiagnosticLogExportWindow = DiagnosticLogExportWindow.DEFAULT): String {
        val snapshot = snapshot()
        val now = clockEpochMilliseconds()
        val cutoff = now - window.milliseconds
        val exported = snapshot.entries.filter { it.timestampEpochMilliseconds >= cutoff }
        val lines = ArrayList<String>(exported.size + 1)
        lines +=
            json.encodeToString(
                DiagnosticExportMeta(
                    windowMinutes = window.minutes,
                    retainMinutes = snapshot.retainMinutes,
                    exportWindowMinutes = window.minutes,
                    softCap = snapshot.softCap,
                    droppedBySoftCap = snapshot.droppedBySoftCap,
                    entryCount = exported.size,
                    exportedAtEpochMilliseconds = now,
                ),
            )
        for (entry in exported) {
            lines +=
                json.encodeToString(
                    DiagnosticExportEntry(
                        id = entry.id,
                        timestampEpochMilliseconds = entry.timestampEpochMilliseconds,
                        area = entry.area,
                        level = entry.level,
                        message = entry.message,
                    ),
                )
        }
        return lines.joinToString(separator = "\n", postfix = "\n")
    }

    private fun evictLocked(now: Long): Boolean {
        val beforeCount = entries.size
        val cutoff = now - RETAIN_MILLISECONDS
        while (entries.isNotEmpty() && entries.first().timestampEpochMilliseconds < cutoff) {
            entries.removeFirst()
        }
        while (entries.size > SOFT_CAP) {
            entries.removeFirst()
            droppedBySoftCap += 1
        }
        // Unwritten entries are always the newest ones; an eviction can only shrink that tail.
        unpersistedCount = minOf(unpersistedCount, entries.size)
        return entries.size != beforeCount
    }

    private fun loadFromDisk() {
        val store = file ?: return
        if (!store.exists()) return
        val bytes = runCatching { store.readBytes() }.getOrNull()
        entries.clear()
        droppedBySoftCap = 0
        unpersistedCount = 0
        if (bytes == null) {
            // Leave memory empty when the store is unreadable; the next flush rewrites it.
            needsCompaction = true
            return
        }
        val lines = bytes.decodeToString().split('\n').filter(String::isNotBlank)
        val loaded =
            lines.mapNotNull { line ->
                runCatching { json.decodeFromString<DiagnosticLogEntry>(line) }.getOrNull()
            }
        // Older versions could timestamp concurrent writes out of order.
        entries.addAll(loaded.sortedBy { it.timestampEpochMilliseconds })
        fileLineCount = loaded.size
        fileOldestTimestamp = oldestTimestamp(loaded)
        // A line cut short by a crash mid-append would swallow the next appended line.
        needsCompaction = loaded.size != lines.size || (bytes.isNotEmpty() && bytes.last() != NEWLINE)
        evictLocked(now = clockEpochMilliseconds())
    }

    private fun schedulePersist() {
        val delay = persistDelayMilliseconds ?: return
        persistExecutor.schedule({ writeOnPersistThread() }, delay, TimeUnit.MILLISECONDS)
    }

    private sealed interface PersistPlan {
        data object Nothing : PersistPlan

        data class Append(
            val tail: List<DiagnosticLogEntry>,
        ) : PersistPlan

        data object Compact : PersistPlan
    }

    /**
     * A flush appends only the entries added since the last one. It rewrites the file when
     * enough lines on disk have left memory, when the oldest line on disk is more than
     * [EXPIRY_COMPACTION_GRACE_MILLISECONDS] past retention, or when the file cannot be
     * trusted. Runs on [persistExecutor].
     */
    private fun writeOnPersistThread() {
        val store = file ?: return
        val plan =
            lock.withLock {
                persistScheduled = false
                evictLocked(now = clockEpochMilliseconds())
                persistPlanLocked().also { if (it is PersistPlan.Append) unpersistedCount = 0 }
            }
        when (plan) {
            PersistPlan.Nothing -> Unit
            PersistPlan.Compact -> compactOnPersistThread(store)
            is PersistPlan.Append -> {
                val appended =
                    runCatching {
                        val data = encodedLines(plan.tail)
                        FileOutputStream(store, true).use { it.write(data) }
                    }.isSuccess
                if (appended) {
                    lock.withLock {
                        fileLineCount += plan.tail.size
                        fileOldestTimestamp = minOf(fileOldestTimestamp, oldestTimestamp(plan.tail))
                    }
                } else {
                    // A partial append may have left a cut line; memory still holds every entry.
                    compactOnPersistThread(store)
                }
            }
        }
    }

    private fun persistPlanLocked(): PersistPlan {
        if (needsCompaction) return PersistPlan.Compact
        // Everything expired or was evicted: deleting the file costs nothing.
        if (entries.isEmpty() && fileLineCount > 0) return PersistPlan.Compact
        val staleLines = fileLineCount + unpersistedCount - entries.size
        if (staleLines >= COMPACTION_STALE_LINES) return PersistPlan.Compact
        // Loading and export both drop expired lines, so the file may hold them a little longer.
        // Without the grace, steady logging past the retention window would rewrite on every flush.
        val expiryCutoff = clockEpochMilliseconds() - RETAIN_MILLISECONDS - EXPIRY_COMPACTION_GRACE_MILLISECONDS
        if (fileOldestTimestamp < expiryCutoff) return PersistPlan.Compact
        if (unpersistedCount == 0) return PersistPlan.Nothing
        // Nothing on disk yet: the atomic write also creates the file.
        if (fileLineCount == 0) return PersistPlan.Compact
        return PersistPlan.Append(entries.takeLast(unpersistedCount))
    }

    /**
     * Replaces the file with the entries in memory, atomically, so a crash leaves either the
     * old file or the new one.
     */
    private fun compactOnPersistThread(store: File) {
        val snapshot =
            lock.withLock {
                unpersistedCount = 0
                needsCompaction = false
                entries.toList()
            }
        val written =
            runCatching {
                if (snapshot.isEmpty()) {
                    check(removePersistedFile())
                } else {
                    val data = encodedLines(snapshot)
                    store.parentFile?.mkdirs()
                    val atomicFile = AtomicFile(store)
                    val output = atomicFile.startWrite()
                    try {
                        output.write(data)
                        atomicFile.finishWrite(output)
                    } catch (failure: Throwable) {
                        atomicFile.failWrite(output)
                        throw failure
                    }
                }
            }.isSuccess
        lock.withLock {
            if (written) {
                fileLineCount = snapshot.size
                fileOldestTimestamp = oldestTimestamp(snapshot)
            } else {
                // Persistence is best-effort; the in-memory window stays authoritative for this
                // process and the next flush retries the rewrite.
                needsCompaction = true
            }
        }
    }

    /** False when a file is still there afterwards. */
    private fun removePersistedFile(): Boolean {
        val store = file ?: return true
        runCatching { AtomicFile(store).delete() }
        return !store.exists()
    }

    /** Drain entries when handing off an early in-memory buffer to a file-backed one. */
    private fun drainForHandoff(): List<DiagnosticLogEntry> =
        lock.withLock {
            if (entries.isEmpty()) return@withLock emptyList()
            val drained = entries.toList()
            entries.clear()
            droppedBySoftCap = 0
            drained
        }

    /** Merge orphaned early entries into this buffer and persist when file-backed. */
    private fun absorb(incoming: List<DiagnosticLogEntry>) {
        if (incoming.isEmpty()) return
        lock.withLock {
            val byId = LinkedHashMap<String, DiagnosticLogEntry>()
            for (entry in entries) {
                byId[entry.id] = entry
            }
            for (entry in incoming) {
                byId.putIfAbsent(entry.id, entry)
            }
            val merged = byId.values.sortedBy { it.timestampEpochMilliseconds }
            entries.clear()
            entries.addAll(merged)
            // Merged entries can land between ones already on disk, so appending cannot express it.
            needsCompaction = true
            evictLocked(now = clockEpochMilliseconds())
        }
        flushPersisted()
    }

    companion object {
        const val RETAIN_MINUTES = 60
        const val RETAIN_MILLISECONDS: Long = RETAIN_MINUTES * 60L * 1_000L
        const val SOFT_CAP = 10_000

        /**
         * Lines on disk that have left memory before a flush rewrites the file instead of
         * appending to it. Bounds the file at [SOFT_CAP] plus this many lines.
         */
        const val COMPACTION_STALE_LINES = SOFT_CAP / 4

        /**
         * How long past [RETAIN_MILLISECONDS] the oldest line on disk may get before a flush
         * rewrites the file to drop expired lines. Bounds expiry rewrites to one per grace period.
         */
        const val EXPIRY_COMPACTION_GRACE_MILLISECONDS: Long = 5 * 60L * 1_000L

        private const val NEWLINE: Byte = 0x0A

        private fun oldestTimestamp(entries: List<DiagnosticLogEntry>): Long =
            entries.minOfOrNull { it.timestampEpochMilliseconds } ?: Long.MAX_VALUE

        private fun encodedLines(entries: List<DiagnosticLogEntry>): ByteArray =
            buildString {
                entries.forEach { entry ->
                    append(json.encodeToString(entry))
                    append('\n')
                }
            }.toByteArray()

        private val json =
            Json {
                encodeDefaults = true
                ignoreUnknownKeys = true
            }

        private val sharedLock = Any()

        @Volatile
        private var sharedInstance: DiagnosticLogBuffer? = null

        /**
         * Process-lifetime buffer shared by DI and non-injected call sites.
         *
         * May start as an in-memory buffer before Hilt binds the file-backed
         * singleton; [bindShared] absorbs any early entries into that singleton.
         */
        val shared: DiagnosticLogBuffer
            get() =
                synchronized(sharedLock) {
                    sharedInstance ?: DiagnosticLogBuffer().also { sharedInstance = it }
                }

        fun bindShared(buffer: DiagnosticLogBuffer) {
            synchronized(sharedLock) {
                val previous = sharedInstance
                if (previous != null && previous !== buffer) {
                    buffer.absorb(previous.drainForHandoff())
                }
                sharedInstance = buffer
            }
        }

        /** Test-only: clear the process-wide shared handle between cases. */
        fun resetSharedForTests() {
            synchronized(sharedLock) {
                sharedInstance = null
            }
        }

        fun fileIn(filesDirectory: File): File = File(filesDirectory, "debug/diagnostic-logs-v1.jsonl")
    }
}

@Serializable
private data class DiagnosticExportMeta(
    val type: String = "meta",
    val schemaVersion: Int = 1,
    val windowMinutes: Int,
    val retainMinutes: Int,
    val exportWindowMinutes: Int,
    val softCap: Int,
    val droppedBySoftCap: Int,
    val entryCount: Int,
    val exportedAtEpochMilliseconds: Long,
)

@Serializable
private data class DiagnosticExportEntry(
    val type: String = "entry",
    val id: String,
    val timestampEpochMilliseconds: Long,
    val area: String,
    val level: String,
    val message: String,
)
