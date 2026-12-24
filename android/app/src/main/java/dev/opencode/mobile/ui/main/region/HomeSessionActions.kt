package dev.opencode.mobile.ui.main.region

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.command.ClientSlashActionCatalog
import dev.opencode.mobile.domain.command.ClientSlashMessageRef
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogCause
import dev.opencode.mobile.domain.home.RecentsActiveReason
import dev.opencode.mobile.domain.message.MessageRepository
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.domain.session.ServerErrorMessage
import dev.opencode.mobile.domain.session.SessionError
import dev.opencode.mobile.domain.session.SessionRepository
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.main.HomeRecentsSheetAction
import dev.opencode.mobile.ui.main.HomeSessionActionTarget
import dev.opencode.mobile.ui.main.HomeSessionActionsUiState
import dev.opencode.mobile.ui.main.SessionOpenTarget
import dev.opencode.mobile.ui.main.suggestedHomeForkTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Long-press session actions on home: sheet, rename / fork dialogs, archive, delete.
 */
class HomeSessionActions(
    private val sessionRepository: SessionRepository,
    private val messageRepository: MessageRepository,
    private val scope: CoroutineScope,
    private val onLifecycleError: (UiText) -> Unit,
    /** Reports every state change synchronously, in the same call as the write. */
    private val onChange: (HomeSessionActionsUiState) -> Unit = {},
    /** The session was archived or deleted; local state about it can go (#1217). */
    private val onSessionGone: (String) -> Unit = {},
) {
    private val _state = MutableStateFlow(HomeSessionActionsUiState())
    val state: StateFlow<HomeSessionActionsUiState> = _state.asStateFlow()

    private var forkCheckJob: Job? = null
    private var forkedOpenTarget: SessionOpenTarget? = null

    fun begin(
        sessionId: String,
        title: String,
        worktree: String,
        canArchive: Boolean,
        recentsAction: HomeRecentsSheetAction? = null,
        recentsRemovalBlocked: RecentsActiveReason? = null,
        canMarkRead: Boolean = false,
    ) {
        forkCheckJob?.cancel()
        forkCheckJob = null
        forkedOpenTarget = null
        setState(
            HomeSessionActionsUiState(
                target =
                    HomeSessionActionTarget(
                        sessionId = sessionId,
                        title = title,
                        worktree = worktree,
                    ),
                sheetVisible = true,
                canArchive = canArchive,
                recentsAction = recentsAction,
                recentsRemovalBlocked = recentsRemovalBlocked,
                canMarkRead = canMarkRead,
            ),
        )
    }

    /** The sheet's Mark as read was chosen: the sheet closes and the screen model marks it read. */
    fun takeMarkReadTarget(): HomeSessionActionTarget? {
        val target = _state.value.target ?: return null
        if (!_state.value.canMarkRead) return null
        clear()
        return target
    }

    /** The sheet's Recents entry was chosen: the sheet closes and the screen model acts on it. */
    fun takeRecentsTarget(): HomeSessionActionTarget? {
        val target = _state.value.target ?: return null
        if (_state.value.recentsAction == null) return null
        clear()
        return target
    }

    fun dismissSheet() {
        updateState { it.copy(sheetVisible = false) }
        if (!_state.value.hasOpenDialog) {
            clear()
        }
    }

    fun chooseRename() {
        val target = _state.value.target ?: return
        updateState {
            it.copy(
                sheetVisible = false,
                renameVisible = true,
                renameDraft = target.title,
                renameSubmitting = false,
                renameError = null,
            )
        }
    }

    fun updateRenameDraft(text: String) {
        updateState { it.copy(renameDraft = text, renameError = null) }
    }

    fun cancelRename() {
        if (_state.value.renameSubmitting) return
        clear()
    }

    fun confirmRename(onOutcome: (String) -> Unit) {
        val snapshot = _state.value
        val target = snapshot.target ?: return
        if (snapshot.renameSubmitting) return
        val trimmed = snapshot.renameDraft.trim()
        if (trimmed.isEmpty()) {
            onOutcome(OUTCOME_BLOCKED)
            updateState { it.copy(renameError = EMPTY_TITLE_ERROR) }
            return
        }
        if (trimmed == target.title) {
            onOutcome(OUTCOME_BLOCKED)
            clear()
            return
        }
        updateState { it.copy(renameSubmitting = true, renameError = null) }
        logI("rename submit session=${target.sessionId}")
        scope.launch {
            runCatching {
                sessionRepository.updateSession(
                    id = target.sessionId,
                    title = trimmed,
                    directory = target.worktree,
                )
            }.onSuccess {
                logI("rename success session=${target.sessionId}")
                onOutcome(OUTCOME_SUCCESS)
                clear(target.sessionId)
            }.onFailure { error ->
                logW("rename failed session=${target.sessionId} ${DiagnosticLogCause.summarize(error)}")
                onOutcome(OUTCOME_FAILURE)
                updateState { current ->
                    if (current.target?.sessionId != target.sessionId) {
                        current
                    } else {
                        current.copy(renameSubmitting = false, renameError = mutationErrorMessage(error))
                    }
                }
            }
        }
    }

    fun chooseFork() {
        val target = _state.value.target ?: return
        updateState {
            it.copy(
                sheetVisible = false,
                forkVisible = true,
                forkDraft = suggestedHomeForkTitle(target.title),
                forkSubmitting = false,
                forkError = null,
                forkBlockedMessage = null,
            )
        }
        forkCheckJob?.cancel()
        forkCheckJob = scope.launch { resolveForkCheck(target.sessionId, target.worktree) }
    }

    fun updateForkDraft(text: String) {
        updateState { it.copy(forkDraft = text, forkError = null) }
    }

    fun cancelFork() {
        if (_state.value.forkSubmitting) return
        clear()
    }

    fun confirmFork(onOutcome: (String) -> Unit) {
        val snapshot = _state.value
        val target = snapshot.target ?: return
        if (snapshot.forkSubmitting) return
        if (snapshot.forkBlockedMessage != null) {
            onOutcome(OUTCOME_BLOCKED)
            return
        }
        val title = snapshot.forkDraft.trim()
        if (title.isEmpty()) {
            onOutcome(OUTCOME_BLOCKED)
            updateState { it.copy(forkError = EMPTY_TITLE_ERROR) }
            return
        }
        updateState { it.copy(forkSubmitting = true, forkError = null) }
        logI("fork submit session=${target.sessionId}")
        val check = forkCheckJob
        scope.launch {
            // A quick confirm can beat the check started when the dialog opened.
            check?.join()
            val checked = _state.value
            if (checked.target?.sessionId != target.sessionId) return@launch
            if (checked.forkBlockedMessage != null) {
                onOutcome(OUTCOME_BLOCKED)
                updateState { it.copy(forkSubmitting = false) }
                return@launch
            }
            runCatching {
                val forked =
                    sessionRepository.forkSession(
                        id = target.sessionId,
                        atMessageId = null,
                        directory = target.worktree,
                    )
                sessionRepository.updateSession(
                    id = forked.id,
                    title = title,
                    directory = target.worktree,
                )
            }.onSuccess { forked ->
                logI("fork success session=${target.sessionId} forkedSession=${forked.id}")
                onOutcome(OUTCOME_SUCCESS)
                forkedOpenTarget =
                    SessionOpenTarget(
                        sessionId = forked.id,
                        title = forked.title,
                        worktree = target.worktree,
                    )
                updateState { current ->
                    if (current.target?.sessionId != target.sessionId) {
                        current
                    } else {
                        current.copy(
                            forkVisible = false,
                            forkSubmitting = false,
                            forkResultVisible = true,
                            forkedTitle = forked.title,
                        )
                    }
                }
            }.onFailure { error ->
                logW("fork failed session=${target.sessionId} ${DiagnosticLogCause.summarize(error)}")
                onOutcome(OUTCOME_FAILURE)
                updateState { current ->
                    if (current.target?.sessionId != target.sessionId) {
                        current
                    } else {
                        current.copy(forkSubmitting = false, forkError = mutationErrorMessage(error))
                    }
                }
            }
        }
    }

    fun takeForkedOpenTarget(): SessionOpenTarget? {
        val target = forkedOpenTarget
        forkedOpenTarget = null
        clear()
        return target
    }

    fun clearForkedOpenTarget() {
        forkedOpenTarget = null
        clear()
    }

    fun chooseArchive() {
        val snapshot = _state.value
        val target = snapshot.target ?: return
        if (!snapshot.canArchive) return
        if (snapshot.lifecycleInFlight) return
        updateState { it.copy(sheetVisible = false, lifecycleInFlight = true) }
        logI("archive start session=${target.sessionId}")
        scope.launch {
            runCatching { sessionRepository.archiveSession(id = target.sessionId, directory = target.worktree) }
                .onSuccess {
                    logI("archive success session=${target.sessionId}")
                    clear(target.sessionId)
                    onSessionGone(target.sessionId)
                }.onFailure { error ->
                    logW("archive failed session=${target.sessionId} ${DiagnosticLogCause.summarize(error)}")
                    clear(target.sessionId)
                    onLifecycleError(ARCHIVE_ERROR)
                }
        }
    }

    fun chooseDelete() {
        if (_state.value.target == null) return
        updateState { it.copy(sheetVisible = false, deleteConfirmVisible = true) }
    }

    fun dismissDeleteConfirm() {
        if (_state.value.lifecycleInFlight) return
        clear()
    }

    fun confirmDelete() {
        val snapshot = _state.value
        val target = snapshot.target ?: return
        if (snapshot.lifecycleInFlight) return
        updateState { it.copy(deleteConfirmVisible = false, lifecycleInFlight = true) }
        logI("delete start session=${target.sessionId}")
        scope.launch {
            runCatching { sessionRepository.deleteSession(id = target.sessionId, directory = target.worktree) }
                .onSuccess { deleted ->
                    clear(target.sessionId)
                    if (deleted) {
                        logI("delete success session=${target.sessionId}")
                        onSessionGone(target.sessionId)
                    } else {
                        logW("delete rejected session=${target.sessionId}")
                        onLifecycleError(DELETE_ERROR)
                    }
                }.onFailure { error ->
                    logW("delete failed session=${target.sessionId} ${DiagnosticLogCause.summarize(error)}")
                    clear(target.sessionId)
                    onLifecycleError(DELETE_ERROR)
                }
        }
    }

    /**
     * Fork needs at least one visible user message, matching the Commands sheet rule. The sheet
     * always lists Fork so it never reflows; this runs once the fork dialog opens and blocks the
     * dialog when there is nothing to fork. A failed fetch leaves the server to decide. Home
     * keeps this to one request per fork and so passes no revert boundary (see parity gaps).
     */
    private suspend fun resolveForkCheck(
        sessionId: String,
        worktree: String,
    ) {
        val messages =
            runCatching { messageRepository.listMessages(sessionId = sessionId, directory = worktree) }
                .getOrNull() ?: return
        val refs =
            messages.map { message ->
                ClientSlashMessageRef(
                    id = message.id,
                    isUser = message.role == MessageRole.User,
                    isPending = false,
                    isStreaming = false,
                    hasNonEmptyText = message.text.isNotBlank(),
                )
            }
        val visibility =
            ClientSlashActionCatalog.visibilityInput(
                messages = refs,
                revertMessageId = null,
                hasSelectedComposerModel = false,
            )
        if (visibility.visibleUserMessageCount > 0) return
        updateState { current ->
            if (current.target?.sessionId != sessionId || !current.forkVisible) {
                current
            } else {
                current.copy(forkBlockedMessage = NOTHING_TO_FORK_ERROR)
            }
        }
    }

    /** Resets the whole action surface; [sessionId] guards against a stale in-flight action. */
    private fun clear(sessionId: String? = null) {
        forkCheckJob?.cancel()
        forkCheckJob = null
        updateState { current ->
            if (sessionId != null && current.target?.sessionId != sessionId) {
                current
            } else {
                HomeSessionActionsUiState()
            }
        }
    }

    private fun setState(next: HomeSessionActionsUiState) {
        _state.value = next
        onChange(_state.value)
    }

    private fun updateState(transform: (HomeSessionActionsUiState) -> HomeSessionActionsUiState) {
        _state.update(transform)
        onChange(_state.value)
    }

    /** Server text stays verbatim; the app's own fallbacks are keyed. */
    private fun mutationErrorMessage(throwable: Throwable): UiText =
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

    private fun logW(message: String) {
        DiagnosticLog.warning(DiagnosticLogArea.Chat, message)
    }

    private companion object {
        val EMPTY_TITLE_ERROR = UiText.resource(R.string.home_session_error_empty_title)
        val NOTHING_TO_FORK_ERROR = UiText.resource(R.string.home_session_error_nothing_to_fork)
        val ARCHIVE_ERROR = UiText.resource(R.string.home_session_error_archive_failed)
        val DELETE_ERROR = UiText.resource(R.string.home_session_error_delete_failed)
        const val OUTCOME_BLOCKED = "blocked"
        const val OUTCOME_SUCCESS = "success"
        const val OUTCOME_FAILURE = "failure"
    }
}
