package dev.opencode.mobile.domain.live

import dev.opencode.mobile.domain.connection.ServerCapabilities
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogPath
import dev.opencode.mobile.domain.event.EventDomainAdapter
import dev.opencode.mobile.domain.event.ForegroundEventStream
import dev.opencode.mobile.domain.event.OpencodeEvent
import dev.opencode.mobile.domain.event.ResumeTiming
import dev.opencode.mobile.domain.event.SessionListChange
import dev.opencode.mobile.domain.event.SessionViewedUpdate
import dev.opencode.mobile.domain.event.isSessionRunEnd
import dev.opencode.mobile.domain.event.isWorktreeUpdated
import dev.opencode.mobile.domain.event.sessionListChange
import dev.opencode.mobile.domain.json.serverPayloadJson
import dev.opencode.mobile.domain.session.Session
import dev.opencode.mobile.domain.session.SessionEventDecoder
import dev.opencode.mobile.domain.session.SessionRepository
import dev.opencode.mobile.domain.sessioncache.SessionCache
import dev.opencode.mobile.domain.sync.ProjectionKey
import dev.opencode.mobile.domain.sync.SyncCoordinator
import dev.opencode.mobile.network.ActiveConnectionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(FlowPreview::class)
@Singleton
class DefaultSessionLiveStore
    constructor(
        private val sessionRepository: SessionRepository,
        private val eventStream: ForegroundEventStream,
        private val liveStoreScope: LiveStoreScope,
        private val sessionCache: SessionCache,
        private val syncCoordinator: SyncCoordinator,
        private val eventDomainAdapter: EventDomainAdapter = EventDomainAdapter(serverPayloadJson()),
        private val capabilities: () -> ServerCapabilities = { ServerCapabilities.forProtocol(ServerProtocol.V1) },
        private val sessionAncestry: SessionAncestry = SessionAncestry(sessionRepository, liveStoreScope.coroutineScope),
        private val nowMs: () -> Long = { System.currentTimeMillis() },
        private val wait: suspend (Long) -> Unit = { delay(it) },
        private val sessionEventDecoder: SessionEventDecoder = SessionEventDecoder(),
    ) : SessionLiveStore {
        @Inject
        constructor(
            sessionRepository: SessionRepository,
            eventStream: ForegroundEventStream,
            liveStoreScope: LiveStoreScope,
            sessionCache: SessionCache,
            syncCoordinator: SyncCoordinator,
            eventDomainAdapter: EventDomainAdapter,
            activeConnectionManager: ActiveConnectionManager,
            sessionAncestry: SessionAncestry,
        ) : this(
            sessionRepository = sessionRepository,
            eventStream = eventStream,
            liveStoreScope = liveStoreScope,
            sessionCache = sessionCache,
            syncCoordinator = syncCoordinator,
            eventDomainAdapter = eventDomainAdapter,
            capabilities = { activeConnectionManager.currentCapabilities() },
            sessionAncestry = sessionAncestry,
        )

        private val cache = LiveStoreFlowCache<SessionListSnapshot>(liveStoreScope)
        private val activeDirectories = ConcurrentHashMap<String, Any>()

        /** Highest acknowledged idle watermark per session (v2), so stale REST lists never regress. */
        private val viewedWatermarks = ConcurrentHashMap<String, Long>()
        private val localViewedUpdates = MutableSharedFlow<SessionViewedUpdate>(extraBufferCapacity = 64)
        private val knownSessions = MutableStateFlow<Map<String, Session>>(emptyMap())

        /** Home's window size per directory (#981); absent means one page. */
        private val windows = HomeSessionWindows()
        private val latestByDirectory = ConcurrentHashMap<String, SessionListSnapshot>()
        private val loadingMore = ConcurrentHashMap.newKeySet<String>()

        override fun clearCache() {
            cache.clear()
            viewedWatermarks.clear()
            knownSessions.value = emptyMap()
            windows.clear()
            latestByDirectory.clear()
            sessionAncestry.clear()
        }

        private fun windowSize(directory: String): Int = windows.limit(directory)

        override suspend fun loadMore(directory: String) {
            if (!activeDirectories.containsKey(directory)) return
            if (latestByDirectory[directory]?.hasMore != true) return
            if (!loadingMore.add(directory)) return
            try {
                windows.grow(directory)
                DiagnosticLog.info(
                    DiagnosticLogArea.Session,
                    "sessionLiveStore loadMore directory=${DiagnosticLogPath.token(directory)} limit=${windowSize(directory)}",
                )
                // Load more is interactive: it reads now at the front of the queue.
                withTimeoutOrNull(LiveStoreRefreshPolicy.INVALIDATION_ACK_TIMEOUT_MS) {
                    syncCoordinator.refresh(ProjectionKey.SessionList(directory))
                }
            } finally {
                loadingMore.remove(directory)
            }
        }

        override fun knownSession(sessionId: String): Session? = knownSessions.value[sessionId]

        override fun observeKnownSession(sessionId: String): Flow<Session?> = knownSessions.map { it[sessionId] }.distinctUntilChanged()

        override fun applySessionViewed(
            sessionId: String,
            idleAtEpochMs: Long,
        ) {
            recordViewed(sessionId, idleAtEpochMs)
            localViewedUpdates.tryEmit(SessionViewedUpdate(sessionId = sessionId, idleAtEpochMs = idleAtEpochMs))
        }

        private fun recordViewed(
            sessionId: String,
            idleAtEpochMs: Long,
        ) {
            viewedWatermarks.merge(sessionId, idleAtEpochMs, ::maxOf)
            knownSessions.update { known ->
                val session = known[sessionId] ?: return@update known
                known + (sessionId to session.withViewed(idleAtEpochMs))
            }
        }

        private fun withKnownViewed(sessions: List<Session>): List<Session> {
            if (viewedWatermarks.isEmpty()) return sessions
            return sessions.map { session ->
                viewedWatermarks[session.id]?.let(session::withViewed) ?: session
            }
        }

        private fun remember(sessions: List<Session>) {
            knownSessions.update { known -> known + sessions.associateBy { it.id } }
        }

        /** v2 run end: the server sets `time.idle` / `outcome` without bumping `time.updated`. */
        private fun listChange(event: OpencodeEvent): SessionListChange? {
            val capabilities = capabilities()
            return event.sessionListChange(
                fullSessionPayloads = capabilities.sessionEventsCarrySession,
                runEndChangesRows = capabilities.supportsSessionViewed,
            )
        }

        override suspend fun invalidate(directory: String?) {
            val keys =
                if (directory != null) {
                    listOf(directory).filter { activeDirectories.containsKey(it) }
                } else {
                    activeDirectories.keys.toList()
                }
            // Manual refresh re-resolves list scopes: [directory]'s, or every one (same as iOS).
            sessionRepository.invalidateListScope(directory)
            if (keys.isEmpty()) return
            coroutineScope {
                keys
                    .map { key ->
                        async {
                            // Manual: runs now even while SSE is down. A failure publishes `loadFailed`.
                            withTimeoutOrNull(LiveStoreRefreshPolicy.INVALIDATION_ACK_TIMEOUT_MS) {
                                syncCoordinator.refresh(ProjectionKey.SessionList(key))
                            }
                        }
                    }.awaitAll()
            }
        }

        override fun observeSessions(directory: String): Flow<SessionListSnapshot> =
            cache.observe(directory) { scope -> buildSharedFlow(directory, scope) }

        private fun buildSharedFlow(
            directory: String,
            sharingScope: CoroutineScope,
        ): SharedFlow<SessionListSnapshot> =
            buildSessionFlow(directory)
                .shareIn(
                    scope = sharingScope,
                    started = SharingStarted.WhileSubscribed(LiveStoreRefreshPolicy.SUBSCRIBER_STOP_TIMEOUT_MS),
                    replay = 1,
                )

        private fun buildSessionFlow(directory: String): Flow<SessionListSnapshot> =
            channelFlow {
                val flowOwner = Any()
                val key = ProjectionKey.SessionList(directory)
                val gate = LiveStoreRefreshGate()
                val publishLock = Mutex()
                val ledger = SessionListPatchLedger()
                var latest: SessionListSnapshot? = null

                suspend fun publish(snapshot: SessionListSnapshot) {
                    latest = snapshot
                    latestByDirectory[directory] = snapshot
                    remember(snapshot.sessions)
                    sessionAncestry.record(snapshot.sessions)
                    send(snapshot)
                }
                val registration =
                    syncCoordinator.register(key) {
                        val loadStamp = syncCoordinator.loadStamp()
                        var readFailure: Throwable? = null
                        ledger.beginRead()
                        val outcome =
                            gate.refresh(
                                load = {
                                    // One request for the current window, never every page (#981).
                                    runCatching {
                                        sessionRepository.listRootSessionsWindow(directory = directory, limit = windowSize(directory))
                                    }.onFailure {
                                        rethrowIfCancellation(it)
                                        readFailure = it
                                    }.getOrNull()
                                },
                                commit = { window ->
                                    windows.markCommitted(directory)
                                    val sessions =
                                        publishLock.withLock {
                                            // Rows patched from events during the read win when newer.
                                            withKnownViewed(ledger.merge(window.sessions)).also { sessions ->
                                                publish(
                                                    SessionListSnapshot(
                                                        sessions = sessions,
                                                        isFromCache = false,
                                                        hasMore = window.hasMore,
                                                        projectId = window.projectId,
                                                    ),
                                                )
                                            }
                                        }
                                    sessionCache.rememberSessions(directory, sessions)
                                    DiagnosticLog.info(
                                        DiagnosticLogArea.Session,
                                        "sessionLiveStore refresh count=${sessions.size} hasMore=${window.hasMore}",
                                    )
                                },
                                isCurrent = { syncCoordinator.isCurrent(loadStamp) },
                            )
                        if (outcome == LiveStoreRefreshOutcome.FAILED) {
                            // Tell observers now; the coordinator keeps retrying with backoff.
                            publishLock.withLock {
                                val known = latest
                                publish(
                                    SessionListSnapshot(
                                        sessions = known?.sessions.orEmpty(),
                                        isFromCache = true,
                                        loadFailed = true,
                                        hasMore = known?.hasMore == true,
                                        projectId = known?.projectId,
                                    ),
                                )
                            }
                            // The cause stays: the coordinator stops on a terminal one (401/403/404).
                            throw IllegalStateException("session list refresh failed", readFailure)
                        }
                    }
                syncCoordinator.visible(key, true)

                // Never cancels a read in flight; a steady event stream still reads about once a second.
                val throttle =
                    ListRefreshThrottle(nowMs = nowMs, wait = wait) { eventWaitMs ->
                        ResumeTiming.countListRefetch(eventWaitMs)
                        syncCoordinator.invalidate(key)
                        syncCoordinator.ensureFresh(key)
                    }

                suspend fun onListEvent(event: OpencodeEvent) {
                    // A project's worktrees changed: re-resolve which project each list reads.
                    if (event.isWorktreeUpdated) sessionRepository.invalidateListScope(null)
                    val change = listChange(event) ?: return
                    if (latest == null) {
                        // No snapshot yet (uncached first load in flight): nothing to patch, but a
                        // delete or rename must not be lost to the read that answers next.
                        when (change) {
                            is SessionListChange.Remove -> {
                                ledger.noteRemoved(change.sessionId)
                                return
                            }
                            is SessionListChange.PatchTitle -> {
                                ledger.noteTitle(change.sessionId, change.title)
                                return
                            }
                            else -> Unit
                        }
                    }
                    // A run end changes rows a list holds; it never adds one.
                    val canAddRow = !event.isSessionRunEnd
                    if (!SessionListEvents.concerns(event, change, directory, latest, canAddRow)) {
                        ResumeTiming.countRefetchSkipped()
                        return
                    }
                    val patch =
                        publishLock.withLock {
                            val current = latest
                            if (current == null && change !is SessionListChange.Refetch) {
                                // Nothing painted yet: the first read answers it.
                                return@withLock SessionListEvents.Patch.Refetch
                            }
                            val patch =
                                SessionListEvents.apply(
                                    change = change,
                                    sessions = current?.sessions.orEmpty(),
                                    hasMore = current?.hasMore == true,
                                    windowSize = windowSize(directory),
                                    decode = sessionEventDecoder::decode,
                                )
                            if (patch is SessionListEvents.Patch.Applied && current != null) {
                                patch.upserted?.let(ledger::notePatched)
                                patch.removedId?.let(ledger::noteRemoved)
                                publish(current.copy(sessions = withKnownViewed(patch.sessions), hasMore = patch.hasMore))
                            }
                            patch
                        }
                    when (patch) {
                        is SessionListEvents.Patch.Applied -> {
                            DiagnosticLog.info(DiagnosticLogArea.Session, "sessionLiveStore patched reason=${event.type}")
                            latest?.let { sessionCache.rememberSessions(directory, it.sessions) }
                        }
                        SessionListEvents.Patch.Refetch -> {
                            DiagnosticLog.info(DiagnosticLogArea.Session, "sessionLiveStore mutation reason=${event.type}")
                            throttle.request()
                        }
                        SessionListEvents.Patch.Ignored -> Unit
                    }
                }

                try {
                    activeDirectories[directory] = flowOwner
                    sessionCache.seedSessions(directory)?.let { seeded ->
                        // Match the first live load to the painted rows, not one page (no shrink/grow).
                        windows.seedFromCache(directory, seeded.size)
                        ResumeTiming.markCachePainted(nowMs())
                        syncCoordinator.markPainted(key)
                        publishLock.withLock {
                            publish(SessionListSnapshot(sessions = withKnownViewed(seeded), isFromCache = true))
                        }
                    }
                    launch {
                        merge(
                            eventStream.events.mapNotNull { eventDomainAdapter.sessionViewed(it) },
                            localViewedUpdates,
                        ).collect { update ->
                            recordViewed(update.sessionId, update.idleAtEpochMs)
                            publishLock.withLock {
                                val current = latest ?: return@withLock
                                if (current.sessions.none { it.id == update.sessionId }) return@withLock
                                val patched = withKnownViewed(current.sessions)
                                if (patched == current.sessions) return@withLock
                                publish(current.copy(sessions = patched))
                                sessionCache.rememberSessions(directory, patched)
                            }
                        }
                    }
                    launch { throttle.run() }
                    // Subscribed before the first read starts, so an event during it is never lost.
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        eventStream.events.collect { event -> onListEvent(event) }
                    }
                    launch { syncCoordinator.ensureFresh(key) }
                    awaitCancellation()
                } finally {
                    syncCoordinator.visible(key, false)
                    syncCoordinator.unregister(registration)
                    activeDirectories.remove(directory, flowOwner)
                }
            }
    }
