package dev.opencode.mobile.domain.live

import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogPath
import dev.opencode.mobile.domain.event.ForegroundEventStream
import dev.opencode.mobile.domain.session.SessionActivity
import dev.opencode.mobile.domain.session.SessionActivitySnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultSessionReadyStore
    @Inject
    constructor(
        private val sessionStatusLiveStore: SessionStatusLiveStore,
        private val eventStream: ForegroundEventStream,
        private val liveStoreScope: LiveStoreScope,
        private val persistence: SessionReadyPersistence,
        private val clock: SessionReadyClock,
    ) : SessionReadyStore {
        private val lock = Any()
        private val watched = mutableMapOf<String, WatchRecord>()
        private val ready = mutableMapOf<String, ReadyRecord>()
        private var currentProfileId: String = ""
        private var focusedSessionId: String? = null
        private var focusedDirectory: String? = null
        private val previousTypes = mutableMapOf<String, MutableMap<String, String?>>()

        /**
         * Sessions a Home Mark as read cleared, by the mark that cleared them, until Session Chat
         * opens them. Undo restores only marks still listed here, so opening a session and leaving
         * it again keeps it read. Bounded; the oldest marks drop first and their Undo does nothing.
         */
        private val pendingReadMarks = LinkedHashMap<String, Long>()
        private var readMarkGeneration = 0L
        private val readyFlows = ConcurrentHashMap<String, MutableStateFlow<Set<String>>>()
        private val statusJobs = ConcurrentHashMap<String, Job>()

        /** Bumped when observations restart, so a snapshot already in flight cannot land on the next profile. */
        private var observationEpoch = 0L
        private val eventJob: Job =
            liveStoreScope.coroutineScope.launch {
                eventStream.events.collect { event ->
                    onEvent(event.type, event.sessionId)
                }
            }

        init {
            val directoriesToObserve: Set<String>
            synchronized(lock) {
                loadPersistedLocked()
                directoriesToObserve = watched.values.map { it.directory }.toSet()
            }
            directoriesToObserve.forEach { ensureStatusObservation(it) }
        }

        override fun observeReadyIds(directory: String): Flow<Set<String>> {
            synchronized(lock) {
                val prunedDirectories = pruneExpiredLocked()
                prunedDirectories.forEach { publishReadyLocked(it, prune = false) }
            }
            ensureStatusObservation(directory)
            return readyFlow(directory)
        }

        override fun notifyPromptSent(
            sessionId: String,
            directory: String,
        ) {
            synchronized(lock) {
                startWatchLocked(sessionId, directory, reason = "prompt")
            }
            ensureStatusObservation(directory)
        }

        override fun setFocusedSession(
            sessionId: String?,
            directory: String?,
        ) {
            synchronized(lock) {
                if (sessionId == null) {
                    // Leave while Working: keep a watch even if debounced status never
                    // delivered a busy snapshot before unfocus.
                    val priorId = focusedSessionId
                    armLeaveWhileBusyLocked()
                    focusedSessionId = null
                    focusedDirectory = null
                    if (priorId != null) {
                        logI("focus cleared session=$priorId")
                    }
                } else {
                    if (focusedSessionId != sessionId) {
                        // Moving straight to another session (child, parent, fork) leaves
                        // the prior one just like navigating away from it.
                        armLeaveWhileBusyLocked()
                    }
                    focusedSessionId = sessionId
                    focusedDirectory = directory
                    pendingReadMarks.remove(sessionId)
                    // Opening Session Chat acknowledges Ready. Drop Ready and any
                    // leftover watch so idle catch-up cannot immediately re-stamp Ready
                    // after a focused session.status arms a speculative watch.
                    val readyRecord = ready.remove(sessionId)
                    val watchRecord = watched.remove(sessionId)
                    if (readyRecord != null || watchRecord != null) {
                        if (readyRecord != null) {
                            logI("ready cleared on focus session=$sessionId")
                        }
                        if (watchRecord != null) {
                            logI("watch cleared on focus session=$sessionId")
                        }
                        persistStateLocked()
                        val directoryToPublish = readyRecord?.directory ?: watchRecord?.directory
                        publishReadyLocked(directoryToPublish)
                    }
                    if (directory != null) {
                        val previous = previousTypes.getOrPut(directory) { mutableMapOf() }
                        if (!previous[sessionId].isBusy()) {
                            previous[sessionId] = "idle"
                        }
                    }
                }
            }
            if (sessionId != null && directory != null) {
                ensureStatusObservation(directory)
            }
        }

        override fun releaseFocusedSession(sessionId: String) {
            synchronized(lock) {
                if (focusedSessionId != sessionId) {
                    if (focusedSessionId != null) {
                        logI("focus release ignored session=$sessionId focused=$focusedSessionId")
                    }
                    return
                }
                // synchronized is reentrant; clearing under the same lock keeps the check atomic.
                setFocusedSession(null)
            }
        }

        override fun markRead(sessionIds: Collection<String>): SessionReadyMarks {
            synchronized(lock) {
                val generation = ++readMarkGeneration
                val records =
                    sessionIds.distinct().mapNotNull { sessionId ->
                        val record = ready.remove(sessionId) ?: return@mapNotNull null
                        SessionReadyMarks.Record(sessionId, record.directory, record.readyAtEpochMs)
                    }
                records.forEach { record ->
                    // Re-insert so the newest mark is last when the bound trims the oldest.
                    pendingReadMarks.remove(record.sessionId)
                    pendingReadMarks[record.sessionId] = generation
                }
                trimPendingReadMarksLocked()
                if (records.isNotEmpty()) {
                    persistStateLocked()
                    records.map { it.directory }.toSet().forEach { publishReadyLocked(it) }
                }
                logI("ready marked read requested=${sessionIds.size} cleared=${records.size}")
                return SessionReadyMarks(profileId = currentProfileId, records = records, generation = generation)
            }
        }

        override fun restoreRead(marks: SessionReadyMarks): Int {
            synchronized(lock) {
                if (marks.records.isEmpty()) return 0
                if (marks.profileId != currentProfileId) {
                    logI("ready restore skipped count=${marks.records.size} reason=other-profile")
                    return 0
                }
                val now = clock.nowEpochMs()
                val restored =
                    marks.records.filter { mark ->
                        // Opened since (even if closed again), marked again, watching a new run, or
                        // expired: the read stands.
                        pendingReadMarks[mark.sessionId] == marks.generation &&
                            mark.sessionId != focusedSessionId &&
                            mark.sessionId !in ready &&
                            mark.sessionId !in watched &&
                            now - mark.readyAtEpochMs < READY_TTL_MS
                    }
                marks.records.forEach { mark ->
                    if (pendingReadMarks[mark.sessionId] == marks.generation) pendingReadMarks.remove(mark.sessionId)
                }
                restored.forEach { mark ->
                    ready[mark.sessionId] = ReadyRecord(directory = mark.directory, readyAtEpochMs = mark.readyAtEpochMs)
                }
                if (restored.isNotEmpty()) {
                    persistStateLocked()
                    restored.map { it.directory }.toSet().forEach { publishReadyLocked(it) }
                }
                logI("ready restored requested=${marks.records.size} restored=${restored.size}")
                return restored.size
            }
        }

        private fun trimPendingReadMarksLocked() {
            val iterator = pendingReadMarks.entries.iterator()
            while (pendingReadMarks.size > MAX_PENDING_READ_MARKS && iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }

        private fun armLeaveWhileBusyLocked() {
            val priorId = focusedSessionId ?: return
            val priorDirectory = focusedDirectory ?: return
            val type = previousTypes[priorDirectory]?.get(priorId)
            if (type.isBusy()) {
                startWatchLocked(priorId, priorDirectory, reason = "leave-while-busy")
            }
        }

        override fun bindProfile(profileId: String?) {
            val directoriesToObserve: Set<String>
            synchronized(lock) {
                val next = profileId.orEmpty()
                if (next == currentProfileId) return
                val migrateUnscoped =
                    currentProfileId.isEmpty() &&
                        next.isNotEmpty() &&
                        (ready.isNotEmpty() || watched.isNotEmpty())
                if (migrateUnscoped) {
                    currentProfileId = next
                    persistStateLocked()
                    focusedSessionId = null
                    focusedDirectory = null
                    previousTypes.clear()
                    logI("bindProfile migrated unscoped profile=$next")
                    return
                }
                persistStateLocked()
                watched.clear()
                ready.clear()
                pendingReadMarks.clear()
                focusedSessionId = null
                focusedDirectory = null
                previousTypes.clear()
                currentProfileId = next
                loadPersistedLocked()
                readyFlows.keys.toList().forEach { directory ->
                    publishReadyLocked(directory, prune = false)
                }
                cancelStatusObservationsLocked()
                directoriesToObserve = subscribedDirectoriesLocked() + watched.values.map { it.directory }
                logI("bindProfile profile=$next ready=${ready.size} watched=${watched.size}")
            }
            directoriesToObserve.forEach { ensureStatusObservation(it) }
        }

        override fun forgetProfile(profileId: String) {
            synchronized(lock) {
                if (profileId == currentProfileId) {
                    val directories = (ready.values.map { it.directory } + watched.values.map { it.directory }).toSet()
                    ready.clear()
                    watched.clear()
                    pendingReadMarks.clear()
                    directories.forEach { publishReadyLocked(it, prune = false) }
                }
                val stored = persistence.load()
                persistence.save(
                    SessionReadyPersistedState(
                        ready = stored.ready.filterNot { it.profileId == profileId },
                        watched = stored.watched.filterNot { it.profileId == profileId },
                    ),
                )
            }
        }

        override fun clearCache() {
            val directoriesToObserve: Set<String>
            synchronized(lock) {
                watched.clear()
                ready.clear()
                pendingReadMarks.clear()
                focusedSessionId = null
                focusedDirectory = null
                previousTypes.clear()
                persistence.save(SessionReadyPersistedState())
                readyFlows.keys.toList().forEach { directory ->
                    readyFlows[directory]?.value = emptySet()
                }
                cancelStatusObservationsLocked()
                directoriesToObserve = subscribedDirectoriesLocked()
                logI("clearCache")
            }
            directoriesToObserve.forEach { ensureStatusObservation(it) }
        }

        private fun onEvent(
            type: String,
            sessionId: String?,
        ) {
            if (sessionId == null) return
            synchronized(lock) {
                when (type) {
                    "session.status" -> {
                        val directory = focusedDirectory
                        if (sessionId == focusedSessionId && directory != null) {
                            startWatchLocked(sessionId, directory, reason = "focused-status-event")
                            ensureStatusObservationLocked(directory)
                        }
                    }
                    "session.idle" -> {
                        val directory = watched[sessionId]?.directory ?: return
                        handleIdleLocked(sessionId, directory, markPreviousIdle = true)
                    }
                }
            }
        }

        private fun ensureStatusObservation(directory: String) {
            synchronized(lock) {
                ensureStatusObservationLocked(directory)
            }
            readyFlow(directory)
        }

        private fun ensureStatusObservationLocked(directory: String) {
            val epoch = observationEpoch
            statusJobs.computeIfAbsent(directory) {
                liveStoreScope.coroutineScope.launch {
                    sessionStatusLiveStore.observeActivity(directory).collect { snapshot ->
                        onActivity(directory, snapshot, epoch)
                    }
                }
            }
        }

        private fun cancelStatusObservationsLocked() {
            observationEpoch += 1
            statusJobs.values.forEach { it.cancel() }
            statusJobs.clear()
        }

        /** Directories something on screen still collects Ready ids for. */
        private fun subscribedDirectoriesLocked(): Set<String> = readyFlows.filterValues { it.subscriptionCount.value > 0 }.keys.toSet()

        private fun onActivity(
            directory: String,
            snapshot: SessionActivitySnapshot,
            epoch: Long,
        ) {
            synchronized(lock) {
                if (epoch != observationEpoch) return
                val prunedDirectories = pruneExpiredLocked()
                prunedDirectories.forEach { publishReadyLocked(it, prune = false) }
                val previous = previousTypes.getOrPut(directory) { mutableMapOf() }
                val watchedIds = watched.filterValues { it.directory == directory }.keys
                val sessionIds = previous.keys + snapshot.entries.keys + watchedIds
                var readyChanged = false

                for (sessionId in sessionIds) {
                    val activity = snapshot.entries[sessionId]?.activity
                    val type = activity?.wireType()
                    val prev = previous[sessionId]
                    val isBusy = activity?.isBusy() == true
                    val wasBusy = prev.isBusy()
                    val firstSighting = watched[sessionId]?.directory == directory && !previous.containsKey(sessionId)
                    val observed = snapshot.seeded || snapshot.entries.containsKey(sessionId)

                    if (sessionId == focusedSessionId &&
                        directory == focusedDirectory &&
                        isBusy
                    ) {
                        startWatchLocked(sessionId, directory, reason = "focused-busy")
                    }

                    if (watched[sessionId]?.directory == directory && observed) {
                        val watch = watched[sessionId]
                        val becameIdle = wasBusy && !isBusy
                        val restoredAlreadyIdle =
                            // Only a real answer from this server can say a restored watch finished.
                            snapshot.seeded && firstSighting && !isBusy && (watch?.allowIdleCatchUp == true)
                        if (becameIdle || restoredAlreadyIdle) {
                            if (handleIdleLocked(sessionId, directory, markPreviousIdle = false)) {
                                readyChanged = true
                            }
                        }
                    }

                    if (snapshot.entries.containsKey(sessionId)) {
                        previous[sessionId] = type
                    } else if (snapshot.seeded && previous.containsKey(sessionId)) {
                        previous.remove(sessionId)
                    }
                }

                if (readyChanged) {
                    publishReadyLocked(directory)
                }
            }
        }

        /** @return true if a new watch was armed */
        private fun startWatchLocked(
            sessionId: String,
            directory: String,
            reason: String,
        ): Boolean {
            if (watched[sessionId]?.directory == directory) return false
            // focused-status-event is speculative (type unknown before debounce). It must
            // not use restoredAlreadyIdle catch-up, or opening an idle Ready session can
            // re-arm Ready after leave when the status map still omits idle rows.
            val allowIdleCatchUp = reason != "focused-status-event"
            watched[sessionId] =
                WatchRecord(
                    directory = directory,
                    watchedAtEpochMs = clock.nowEpochMs(),
                    allowIdleCatchUp = allowIdleCatchUp,
                )
            logI("watch started reason=$reason session=$sessionId directory=${DiagnosticLogPath.token(directory)}")
            persistStateLocked()
            return true
        }

        /** @return true if Ready set changed */
        private fun handleIdleLocked(
            sessionId: String,
            directory: String,
            markPreviousIdle: Boolean,
        ): Boolean {
            if (watched[sessionId]?.directory != directory) return false
            watched.remove(sessionId)
            if (markPreviousIdle) {
                previousTypes.getOrPut(directory) { mutableMapOf() }[sessionId] = "idle"
            }
            return if (sessionId == focusedSessionId) {
                persistStateLocked()
                logI("idle handled outcome=suppressed-open session=$sessionId directory=${DiagnosticLogPath.token(directory)}")
                false
            } else {
                ready[sessionId] = ReadyRecord(directory = directory, readyAtEpochMs = clock.nowEpochMs())
                logI("idle handled outcome=ready session=$sessionId directory=${DiagnosticLogPath.token(directory)}")
                persistStateLocked()
                publishReadyLocked(directory)
                true
            }
        }

        private fun loadPersistedLocked() {
            val now = clock.nowEpochMs()
            val state = persistence.load()
            var pruned = false
            for (entry in state.ready) {
                if (entry.profileId != currentProfileId) continue
                if (now - entry.atEpochMs >= READY_TTL_MS) {
                    pruned = true
                    continue
                }
                ready[entry.sessionId] =
                    ReadyRecord(
                        directory = entry.directory,
                        readyAtEpochMs = entry.atEpochMs,
                    )
            }
            for (entry in state.watched) {
                if (entry.profileId != currentProfileId) continue
                if (now - entry.atEpochMs >= READY_TTL_MS) {
                    pruned = true
                    continue
                }
                if (ready.containsKey(entry.sessionId)) continue
                watched[entry.sessionId] =
                    WatchRecord(
                        directory = entry.directory,
                        watchedAtEpochMs = entry.atEpochMs,
                        allowIdleCatchUp = true,
                    )
            }
            if (pruned || ready.isNotEmpty() || watched.isNotEmpty()) {
                persistStateLocked()
            }
            if (ready.isNotEmpty()) {
                logI("loaded persisted ready count=${ready.size}")
            }
            if (watched.isNotEmpty()) {
                logI("loaded persisted watched count=${watched.size}")
            }
        }

        /** @return directories whose Ready sets changed because of expiry */
        private fun pruneExpiredLocked(): Set<String> {
            val now = clock.nowEpochMs()
            val expiredReady =
                ready.filterValues { now - it.readyAtEpochMs >= READY_TTL_MS }.keys.toList()
            val expiredWatched =
                watched.filterValues { now - it.watchedAtEpochMs >= READY_TTL_MS }.keys.toList()
            if (expiredReady.isEmpty() && expiredWatched.isEmpty()) return emptySet()
            val directories = mutableSetOf<String>()
            expiredReady.forEach { id ->
                ready.remove(id)?.directory?.let { directories.add(it) }
                logI("ready expired session=$id")
            }
            expiredWatched.forEach { id ->
                watched.remove(id)?.directory?.let { directories.add(it) }
                logI("watch expired session=$id")
            }
            persistStateLocked()
            return directories
        }

        private fun persistStateLocked() {
            val now = clock.nowEpochMs()
            val stored = persistence.load()
            val otherReady =
                stored.ready.filter {
                    it.profileId != currentProfileId && now - it.atEpochMs < READY_TTL_MS
                }
            val otherWatched =
                stored.watched.filter {
                    it.profileId != currentProfileId && now - it.atEpochMs < READY_TTL_MS
                }
            persistence.save(
                SessionReadyPersistedState(
                    ready =
                        otherReady +
                            ready.map { (sessionId, record) ->
                                SessionReadyPersistedEntry(
                                    sessionId = sessionId,
                                    directory = record.directory,
                                    atEpochMs = record.readyAtEpochMs,
                                    profileId = currentProfileId,
                                )
                            },
                    watched =
                        otherWatched +
                            watched.map { (sessionId, record) ->
                                SessionReadyPersistedEntry(
                                    sessionId = sessionId,
                                    directory = record.directory,
                                    atEpochMs = record.watchedAtEpochMs,
                                    profileId = currentProfileId,
                                )
                            },
                ),
            )
        }

        private fun publishReadyLocked(
            directory: String?,
            prune: Boolean = true,
        ) {
            if (prune) {
                val prunedDirectories = pruneExpiredLocked()
                prunedDirectories.filter { it != directory }.forEach { publishReadyLocked(it, prune = false) }
            }
            if (directory == null) {
                readyFlows.keys.toList().forEach { dir ->
                    readyFlows[dir]?.value = readyIdsFor(dir)
                }
                return
            }
            readyFlow(directory).value = readyIdsFor(directory)
        }

        private fun readyIdsFor(directory: String): Set<String> = ready.filterValues { it.directory == directory }.keys.toSet()

        private fun readyFlow(directory: String): MutableStateFlow<Set<String>> =
            readyFlows.getOrPut(directory) {
                MutableStateFlow(readyIdsFor(directory))
            }

        private fun logI(message: String) {
            DiagnosticLog.info(DiagnosticLogArea.Session, message)
        }

        private data class ReadyRecord(
            val directory: String,
            val readyAtEpochMs: Long,
        )

        private data class WatchRecord(
            val directory: String,
            val watchedAtEpochMs: Long,
            val allowIdleCatchUp: Boolean,
        )

        companion object {
            const val READY_TTL_MS: Long = 24L * 60L * 60L * 1000L
            private const val MAX_PENDING_READ_MARKS = 512
        }
    }

private fun String?.isBusy(): Boolean = this == "busy" || this == "retry"

private fun SessionActivity.wireType(): String =
    when (this) {
        SessionActivity.Idle -> "idle"
        SessionActivity.Running -> "busy"
        is SessionActivity.Retrying -> "retry"
    }
