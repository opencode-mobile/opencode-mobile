package dev.opencode.mobile.ui.sessionchat.region

import android.util.Log
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogCause
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogPath
import dev.opencode.mobile.domain.event.FixedLiveUpdates
import dev.opencode.mobile.domain.event.ForegroundEventStream
import dev.opencode.mobile.domain.event.LiveUpdates
import dev.opencode.mobile.domain.event.OpencodeEvent
import dev.opencode.mobile.domain.event.SessionArchiveChange
import dev.opencode.mobile.domain.event.isUserAbortSessionError
import dev.opencode.mobile.domain.event.sessionArchiveChange
import dev.opencode.mobile.domain.event.sessionDeletedId
import dev.opencode.mobile.domain.event.sessionErrorMessage
import dev.opencode.mobile.domain.event.sessionTitleUpdate
import dev.opencode.mobile.domain.live.SessionStatusLiveStore
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.domain.model.ModelSelection
import dev.opencode.mobile.domain.model.ModelSelectionOption
import dev.opencode.mobile.domain.session.OptimisticSessionCreate
import dev.opencode.mobile.domain.session.ServerErrorMessage
import dev.opencode.mobile.domain.session.SessionActivity
import dev.opencode.mobile.domain.session.SessionActivitySource
import dev.opencode.mobile.domain.session.SessionError
import dev.opencode.mobile.domain.session.SessionRepository
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.sessionchat.SessionChatMessageItem
import dev.opencode.mobile.ui.sessionchat.SessionChatStatusText
import dev.opencode.mobile.ui.sessionchat.SessionInfoRegionState
import dev.opencode.mobile.ui.sessionchat.SessionRenameUiState
import dev.opencode.mobile.ui.sessionchat.toSessionConnectionStatus
import dev.opencode.mobile.ui.sessionchat.withStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SessionInfo(
    private val sessionRepository: SessionRepository,
    private val sessionStatusLiveStore: SessionStatusLiveStore,
    private val foregroundEventStream: ForegroundEventStream,
    private val scope: CoroutineScope,
    private val liveUpdates: LiveUpdates = FixedLiveUpdates(),
) {
    private val _state = MutableStateFlow(SessionInfoRegionState())
    val state: StateFlow<SessionInfoRegionState> = _state.asStateFlow()

    private var boundSessionId: String? = null
    private var boundSessionTitle: String? = null
    private var boundWorktree: String? = null
    private var observationJob: Job? = null
    private var renameJob: Job? = null

    /** Bumped by every archive change, so a session read that started earlier cannot undo it. */
    private var archiveStateGeneration = 0

    /**
     * The New session draft: no session yet, so only the connection decides whether the
     * composer can send.
     */
    fun bindDraft(
        sessionTitle: String,
        worktree: String,
    ) {
        stopObserving()
        renameJob?.cancel()
        renameJob = null
        boundSessionId = OptimisticSessionCreate.PLACEHOLDER_SESSION_ID
        boundSessionTitle = sessionTitle
        boundWorktree = worktree
        val chrome = liveUpdates.chrome.value
        _state.value =
            SessionInfoRegionState(
                sessionId = OptimisticSessionCreate.PLACEHOLDER_SESSION_ID,
                sessionTitle = sessionTitle,
                connectionStatus = chrome.label.toSessionConnectionStatus(),
                canMutate = chrome.canMutate,
                composerEnabled = chrome.composerEnabled,
            )
        logI("bind draft worktree=${DiagnosticLogPath.token(worktree)}")
        val sessionId = OptimisticSessionCreate.PLACEHOLDER_SESSION_ID
        observationJob =
            scope.launch {
                liveUpdates.chrome.collect { live ->
                    if (!isCurrentBinding(sessionId, worktree)) return@collect
                    _state.update {
                        it.copy(
                            connectionStatus = live.label.toSessionConnectionStatus(),
                            canMutate = live.canMutate,
                            composerEnabled = live.composerEnabled,
                        )
                    }
                }
            }
    }

    fun bind(
        sessionId: String,
        sessionTitle: String,
        worktree: String,
    ) {
        // Session identity is id + worktree. Ignore stale navigation titles after rename /
        // session.updated so configuration changes do not wipe the live title.
        if (boundSessionId == sessionId && boundWorktree == worktree) {
            return
        }
        stopObserving()
        renameJob?.cancel()
        renameJob = null
        boundSessionId = sessionId
        boundSessionTitle = sessionTitle
        boundWorktree = worktree
        _state.value =
            SessionInfoRegionState(
                sessionId = sessionId,
                sessionTitle = sessionTitle,
                connectionStatus =
                    liveUpdates.chrome.value.label
                        .toSessionConnectionStatus(),
                canMutate = liveUpdates.chrome.value.canMutate,
                composerEnabled = liveUpdates.chrome.value.composerEnabled,
            )
        logI("bind session=$sessionId worktree=${DiagnosticLogPath.token(worktree)}")
        startObserving(sessionId, worktree)
    }

    /** The bound session moved to [worktree]: keeps title and status, observes the new directory. */
    fun moveDirectory(worktree: String) {
        val sessionId = boundSessionId ?: return
        if (boundWorktree == worktree) return
        stopObserving()
        boundWorktree = worktree
        logI("move session=$sessionId worktree=${DiagnosticLogPath.token(worktree)}")
        startObserving(sessionId, worktree)
    }

    fun requestLeaveSession() {
        _state.update { it.copy(shouldLeaveSession = true) }
    }

    fun stopObserving() {
        observationJob?.cancel()
        observationJob = null
    }

    fun openRenameSession() {
        val title = _state.value.sessionTitle
        _state.update {
            it.copy(
                rename =
                    SessionRenameUiState(
                        isDialogVisible = true,
                        draftTitle = title,
                    ),
            )
        }
    }

    fun cancelRenameSession() {
        renameJob?.cancel()
        renameJob = null
        _state.update { it.copy(rename = SessionRenameUiState()) }
    }

    fun updateRenameDraft(text: String) {
        _state.update {
            it.copy(
                rename =
                    it.rename.copy(
                        draftTitle = text,
                        errorMessage = null,
                    ),
            )
        }
    }

    fun confirmRenameSession() {
        val sessionId = boundSessionId ?: return
        val worktree = boundWorktree ?: return
        if (_state.value.rename.isSubmitting) return

        val trimmed =
            _state.value.rename.draftTitle
                .trim()
        if (trimmed.isEmpty()) {
            _state.update {
                it.copy(rename = it.rename.copy(errorMessage = UiText.resource(R.string.home_session_error_empty_title)))
            }
            return
        }
        if (trimmed == _state.value.sessionTitle) {
            cancelRenameSession()
            return
        }

        _state.update {
            it.copy(rename = it.rename.copy(isSubmitting = true, errorMessage = null))
        }
        logI("rename submit session=$sessionId")
        renameJob?.cancel()
        renameJob =
            scope.launch {
                runCatching {
                    sessionRepository.updateSession(
                        id = sessionId,
                        title = trimmed,
                        directory = worktree,
                    )
                }.onSuccess { session ->
                    if (!isCurrentBinding(sessionId, worktree)) return@onSuccess
                    boundSessionTitle = session.title
                    _state.update {
                        it.copy(
                            sessionTitle = session.title,
                            rename = SessionRenameUiState(),
                        )
                    }
                    logI("rename success session=$sessionId")
                }.onFailure { error ->
                    if (!isCurrentBinding(sessionId, worktree)) return@onFailure
                    logW("rename failed session=$sessionId ${DiagnosticLogCause.summarize(error)}")
                    _state.update {
                        it.copy(
                            rename =
                                it.rename.copy(
                                    isSubmitting = false,
                                    errorMessage = renameErrorMessage(error),
                                ),
                        )
                    }
                }
            }
    }

    fun setOptimistic(
        activity: SessionActivity,
        ttlMs: Long = SessionStatusLiveStore.DEFAULT_OPTIMISTIC_TTL_MS,
    ) {
        val sessionId = boundSessionId ?: return
        val worktree = boundWorktree ?: return
        sessionStatusLiveStore.setOptimistic(worktree, sessionId, activity, ttlMs)
    }

    fun archiveSession() {
        val sessionId = boundSessionId ?: return
        val worktree = boundWorktree ?: return
        if (OptimisticSessionCreate.isPlaceholder(sessionId)) return
        if (_state.value.isLifecycleActionInFlight) return
        scope.launch {
            _state.update {
                it.copy(isLifecycleActionInFlight = true, lifecycleErrorMessage = null)
            }
            logI("archive start session=$sessionId")
            runCatching { sessionRepository.archiveSession(id = sessionId, directory = worktree) }
                .onSuccess {
                    if (!isCurrentBinding(sessionId, worktree)) return@onSuccess
                    logI("archive success session=$sessionId")
                    _state.update {
                        it.copy(isLifecycleActionInFlight = false, shouldLeaveSession = true)
                    }
                }.onFailure { error ->
                    if (!isCurrentBinding(sessionId, worktree)) return@onFailure
                    logI("archive failure session=$sessionId ${DiagnosticLogCause.summarize(error)}")
                    _state.update {
                        it.copy(
                            isLifecycleActionInFlight = false,
                            lifecycleErrorMessage = ARCHIVE_ERROR,
                        )
                    }
                }
        }
    }

    /** Restores the open archived session; the banner leaves on success. */
    fun unarchiveSession() {
        val sessionId = boundSessionId ?: return
        val worktree = boundWorktree ?: return
        if (OptimisticSessionCreate.isPlaceholder(sessionId)) return
        if (_state.value.isLifecycleActionInFlight || _state.value.archivedAtEpochMs == null) return
        scope.launch {
            _state.update { it.copy(isLifecycleActionInFlight = true, unarchiveFailed = false) }
            logI("unarchive start session=$sessionId")
            runCatching { sessionRepository.unarchiveSession(id = sessionId, directory = worktree) }
                .onSuccess {
                    if (!isCurrentBinding(sessionId, worktree)) return@onSuccess
                    logI("unarchive success session=$sessionId")
                    archiveStateGeneration++
                    _state.update { it.copy(isLifecycleActionInFlight = false, archivedAtEpochMs = null) }
                }.onFailure { error ->
                    if (!isCurrentBinding(sessionId, worktree)) return@onFailure
                    logI("unarchive failure session=$sessionId ${DiagnosticLogCause.summarize(error)}")
                    _state.update { it.copy(isLifecycleActionInFlight = false, unarchiveFailed = true) }
                }
        }
    }

    fun deleteSession() {
        val sessionId = boundSessionId ?: return
        val worktree = boundWorktree ?: return
        if (OptimisticSessionCreate.isPlaceholder(sessionId)) return
        if (_state.value.isLifecycleActionInFlight) return
        scope.launch {
            _state.update {
                it.copy(isLifecycleActionInFlight = true, lifecycleErrorMessage = null)
            }
            logI("delete start session=$sessionId")
            runCatching { sessionRepository.deleteSession(id = sessionId, directory = worktree) }
                .onSuccess { deleted ->
                    if (!isCurrentBinding(sessionId, worktree)) return@onSuccess
                    if (deleted) {
                        logI("delete success session=$sessionId")
                        _state.update {
                            it.copy(isLifecycleActionInFlight = false, shouldLeaveSession = true)
                        }
                    } else {
                        logI("delete rejected session=$sessionId")
                        _state.update {
                            it.copy(
                                isLifecycleActionInFlight = false,
                                lifecycleErrorMessage = DELETE_ERROR,
                            )
                        }
                    }
                }.onFailure { error ->
                    if (!isCurrentBinding(sessionId, worktree)) return@onFailure
                    logI("delete failure session=$sessionId ${DiagnosticLogCause.summarize(error)}")
                    _state.update {
                        it.copy(
                            isLifecycleActionInFlight = false,
                            lifecycleErrorMessage = DELETE_ERROR,
                        )
                    }
                }
        }
    }

    fun contextUsageFraction(
        messages: List<SessionChatMessageItem>,
        modelOptions: List<ModelSelectionOption>,
        selectedModel: ModelSelection?,
    ): Float? {
        val latestAssistantWithUsage =
            messages
                .asReversed()
                .firstOrNull { it.role == MessageRole.Assistant && it.contextInputTokens != null }
                ?: return null
        val inputTokens = latestAssistantWithUsage.contextInputTokens ?: return null
        val messageHasModel =
            latestAssistantWithUsage.modelProviderId != null && latestAssistantWithUsage.modelId != null
        val contextLimit: Long =
            modelLimit(modelOptions, latestAssistantWithUsage)
                ?: (if (messageHasModel) null else selectedModel?.option?.contextLimitTokens)
                ?: return null
        if (contextLimit <= 0L) return null
        return (inputTokens.toFloat() / contextLimit.toFloat()).coerceIn(0f, 1f)
    }

    private fun startObserving(
        sessionId: String,
        worktree: String,
    ) {
        observationJob =
            scope.launch {
                coroutineScope {
                    launch { loadParent(sessionId, worktree) }
                    launch {
                        sessionStatusLiveStore.observeActivity(worktree).collect { snapshot ->
                            if (!isCurrentBinding(sessionId, worktree)) return@collect
                            val entry = snapshot.entries[sessionId]
                            val activity = if (snapshot.seeded) entry?.activity else null
                            val label = activity?.let(SessionChatStatusText::label)
                            val retryCard = (activity as? SessionActivity.Retrying)?.retryCard()
                            logD(
                                "live status session=$sessionId activity=${entry?.activity?.logName ?: "-"} seeded=${snapshot.seeded}",
                            )
                            DiagnosticLog.debug(
                                DiagnosticLogArea.Session,
                                "live status session=$sessionId activity=${entry?.activity?.logName ?: "-"} seeded=${snapshot.seeded}",
                            )
                            val busySessionIds =
                                snapshot.entries
                                    .filterValues { entry ->
                                        (snapshot.seeded || entry.source == SessionActivitySource.Cached) &&
                                            entry.activity.isBusy()
                                    }.keys
                            _state.update {
                                it
                                    .withStatus(
                                        authoritative = label,
                                        hasResolved = snapshot.seeded,
                                        retryCard = retryCard,
                                        isRetrying = activity is SessionActivity.Retrying,
                                    ).copy(busySessionIds = busySessionIds)
                            }
                        }
                    }
                    launch {
                        liveUpdates.chrome.collect { chrome ->
                            if (!isCurrentBinding(sessionId, worktree)) return@collect
                            logD(
                                "live connection session=$sessionId " +
                                    "label=${chrome.label} canMutate=${chrome.canMutate} composerEnabled=${chrome.composerEnabled}",
                            )
                            DiagnosticLog.debug(
                                DiagnosticLogArea.Session,
                                "live connection session=$sessionId " +
                                    "label=${chrome.label} canMutate=${chrome.canMutate} composerEnabled=${chrome.composerEnabled}",
                            )
                            _state.update {
                                it.copy(
                                    connectionStatus = chrome.label.toSessionConnectionStatus(),
                                    canMutate = chrome.canMutate,
                                    composerEnabled = chrome.composerEnabled,
                                )
                            }
                        }
                    }
                    launch {
                        foregroundEventStream.events.collect { event ->
                            if (!isCurrentBinding(sessionId, worktree)) return@collect
                            val eventScope =
                                when (event.sessionId) {
                                    sessionId -> "bound"
                                    null -> "global"
                                    else -> "other"
                                }
                            logD(
                                "SSE event observed session=$sessionId type=${event.type} " +
                                    "eventSession=${event.sessionId ?: "-"} scope=$eventScope",
                            )
                            val sessionError = event.sessionErrorMessage()
                            if (sessionError != null &&
                                event.sessionId == sessionId &&
                                !event.isUserAbortSessionError
                            ) {
                                _state.update { it.copy(errorMessage = sessionError) }
                            }
                            applySessionUpdatedTitle(event, sessionId)
                            // Archived or restored anywhere: the event decides; a read right after it can lag.
                            if (event.sessionId == sessionId) {
                                when (event.sessionArchiveChange) {
                                    SessionArchiveChange.Unarchived -> {
                                        archiveStateGeneration++
                                        _state.update { it.copy(archivedAtEpochMs = null) }
                                    }
                                    SessionArchiveChange.Archived -> {
                                        val generation = ++archiveStateGeneration
                                        launch { loadArchivedAt(sessionId, worktree, generation) }
                                    }
                                    null -> Unit
                                }
                            }
                            // Another client deleted the open session: leave instead of showing a dead chat.
                            if (event.sessionDeletedId() == sessionId) {
                                logI("session deleted elsewhere session=$sessionId; leaving")
                                requestLeaveSession()
                            }
                        }
                    }
                }
            }
    }

    /**
     * Child lockout follows the session itself, so a child opened from a deep link or Home still
     * locks. The same read says whether the session is archived (the archived banner).
     */
    private suspend fun loadParent(
        sessionId: String,
        worktree: String,
    ) {
        val generation = archiveStateGeneration
        val session =
            try {
                sessionRepository.getSession(sessionId, worktree)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                logD("session parent unavailable session=$sessionId ${DiagnosticLogCause.summarize(error)}")
                return
            }
        if (!isCurrentBinding(sessionId, worktree)) return
        _state.update {
            it.copy(
                parentId = session.parentId ?: it.parentId,
                // An archive change since the read started wins over what the read saw.
                archivedAtEpochMs = if (generation == archiveStateGeneration) session.archivedAtEpochMs else it.archivedAtEpochMs,
            )
        }
    }

    /** After `session.archived`: the banner's time, or now while the read still lags. */
    private suspend fun loadArchivedAt(
        sessionId: String,
        worktree: String,
        generation: Int,
    ) {
        val archivedAt =
            try {
                sessionRepository.getSession(sessionId, worktree).archivedAtEpochMs
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                null
            } ?: System.currentTimeMillis()
        if (!isCurrentBinding(sessionId, worktree) || generation != archiveStateGeneration) return
        _state.update { it.copy(archivedAtEpochMs = archivedAt) }
    }

    private fun applySessionUpdatedTitle(
        event: OpencodeEvent,
        sessionId: String,
    ) {
        val update = event.sessionTitleUpdate() ?: return
        if (update.sessionId != sessionId) return
        if (update.title == _state.value.sessionTitle) return
        boundSessionTitle = update.title
        _state.update { it.copy(sessionTitle = update.title) }
        logI("session.updated title session=$sessionId chars=${update.title.length}")
        DiagnosticLog.info(DiagnosticLogArea.Session, "session.updated title session=$sessionId")
    }

    private fun modelLimit(
        modelOptions: List<ModelSelectionOption>,
        message: SessionChatMessageItem,
    ): Long? {
        val providerId = message.modelProviderId ?: return null
        val modelId = message.modelId ?: return null
        return modelOptions
            .firstOrNull { it.providerId == providerId && it.modelId == modelId }
            ?.contextLimitTokens
    }

    private fun isCurrentBinding(
        sessionId: String,
        worktree: String,
    ): Boolean = boundSessionId == sessionId && boundWorktree == worktree

    /** Server text stays verbatim; the app's own fallbacks are keyed (same keys as Home). */
    private fun renameErrorMessage(throwable: Throwable): UiText =
        when (throwable) {
            is SessionError.Http ->
                ServerErrorMessage.text(throwable)
                    ?: throwable.message?.let(UiText::verbatim)
                    ?: UiText.resource(R.string.home_session_error_request_failed)
            is SessionError.Transport -> UiText.resource(R.string.connection_error_unreachable)
            is SessionError.Decoding -> UiText.resource(R.string.home_session_error_unreadable_response)
            else -> throwable.message?.let(UiText::verbatim) ?: UiText.resource(R.string.home_session_error_generic)
        }

    private fun logI(message: String) {
        DiagnosticLog.info(DiagnosticLogArea.Chat, message)
    }

    private fun logD(message: String) {
        runCatching { Log.d(TAG, message) }
    }

    private fun logW(message: String) {
        DiagnosticLog.warning(DiagnosticLogArea.Chat, message)
    }

    fun clearTransientErrors() {
        _state.update { it.copy(errorMessage = null, lifecycleErrorMessage = null, unarchiveFailed = false) }
    }

    companion object {
        private const val TAG = "SessionInfo"
        val ARCHIVE_ERROR: UiText = UiText.resource(R.string.session_chat_archive_failed)
        val DELETE_ERROR: UiText = UiText.resource(R.string.session_chat_delete_failed)
    }
}
