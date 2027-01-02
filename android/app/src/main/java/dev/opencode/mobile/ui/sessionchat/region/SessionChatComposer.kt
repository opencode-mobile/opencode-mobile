package dev.opencode.mobile.ui.sessionchat.region

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.agent.AgentModelRef
import dev.opencode.mobile.domain.agent.AgentRepository
import dev.opencode.mobile.domain.agent.ComposerMentionRouting
import dev.opencode.mobile.domain.agent.ComposerSuggestionMode
import dev.opencode.mobile.domain.agent.FileMention
import dev.opencode.mobile.domain.agent.SelectableAgent
import dev.opencode.mobile.domain.agent.SkillMention
import dev.opencode.mobile.domain.command.CommandError
import dev.opencode.mobile.domain.command.CommandInvocationCollapser
import dev.opencode.mobile.domain.command.CommandRepository
import dev.opencode.mobile.domain.command.CommandRunOptions
import dev.opencode.mobile.domain.command.ComposerShellCommand
import dev.opencode.mobile.domain.command.ComposerSubmitIntent
import dev.opencode.mobile.domain.command.ComposerSubmitRouting
import dev.opencode.mobile.domain.command.ServerCommand
import dev.opencode.mobile.domain.composer.ComposerDraft
import dev.opencode.mobile.domain.composer.ComposerDraftStore
import dev.opencode.mobile.domain.connection.ConnectionSessionCoordinator
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogCause
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogPath
import dev.opencode.mobile.domain.event.ForegroundEventStream
import dev.opencode.mobile.domain.event.isStreamReconnect
import dev.opencode.mobile.domain.event.triggersModelCatalogRefresh
import dev.opencode.mobile.domain.filesystem.MissingFolderError
import dev.opencode.mobile.domain.filesystem.ProjectFilesRepository
import dev.opencode.mobile.domain.goal.SessionGoalCommandEcho
import dev.opencode.mobile.domain.message.Attachment
import dev.opencode.mobile.domain.message.AttachmentDestination
import dev.opencode.mobile.domain.message.AttachmentIngestionResult
import dev.opencode.mobile.domain.message.AttachmentKind
import dev.opencode.mobile.domain.message.AttachmentLimits
import dev.opencode.mobile.domain.message.AttachmentRejection
import dev.opencode.mobile.domain.message.AttachmentUpload
import dev.opencode.mobile.domain.message.AttachmentUploadPolicy
import dev.opencode.mobile.domain.message.AttachmentUploadResult
import dev.opencode.mobile.domain.message.AttachmentUploadService
import dev.opencode.mobile.domain.message.ClientMessageId
import dev.opencode.mobile.domain.message.FollowUpDelivery
import dev.opencode.mobile.domain.message.InlineRejection
import dev.opencode.mobile.domain.message.MessageError
import dev.opencode.mobile.domain.message.MessageRepository
import dev.opencode.mobile.domain.message.PresentationBlockId
import dev.opencode.mobile.domain.message.PromptModelSelection
import dev.opencode.mobile.domain.message.PromptSendOptions
import dev.opencode.mobile.domain.message.PromptSendProgress
import dev.opencode.mobile.domain.message.PromptSendProgressReporter
import dev.opencode.mobile.domain.message.ShellCommandOptions
import dev.opencode.mobile.domain.message.UnavailableAttachmentUploadService
import dev.opencode.mobile.domain.message.text
import dev.opencode.mobile.domain.model.InMemoryModelPreferencesStore
import dev.opencode.mobile.domain.model.ModelCatalogStore
import dev.opencode.mobile.domain.model.ModelPreferenceEdits
import dev.opencode.mobile.domain.model.ModelPreferences
import dev.opencode.mobile.domain.model.ModelPreferencesStore
import dev.opencode.mobile.domain.model.ModelSelection
import dev.opencode.mobile.domain.model.ModelSelectionCatalog
import dev.opencode.mobile.domain.model.ModelSelectionConnectionIdentity
import dev.opencode.mobile.domain.model.ModelSelectionError
import dev.opencode.mobile.domain.model.ModelSelectionOption
import dev.opencode.mobile.domain.model.ModelVariants
import dev.opencode.mobile.domain.model.ProviderVisibilityAction
import dev.opencode.mobile.domain.model.SessionModelSelection
import dev.opencode.mobile.domain.model.SessionModelSelectionStore
import dev.opencode.mobile.domain.model.modelSelectionIdentity
import dev.opencode.mobile.domain.preferences.SessionChatDisplayPreferences
import dev.opencode.mobile.domain.session.OptimisticSessionCreate
import dev.opencode.mobile.domain.session.ServerErrorMessage
import dev.opencode.mobile.domain.session.ServerErrorReason
import dev.opencode.mobile.domain.session.SessionError
import dev.opencode.mobile.domain.session.SessionRepository
import dev.opencode.mobile.domain.text.TitleCaseIdentifier
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.sessionchat.AttachmentPresentationMapper
import dev.opencode.mobile.ui.sessionchat.LatestAgentHint
import dev.opencode.mobile.ui.sessionchat.LatestModelHint
import dev.opencode.mobile.ui.sessionchat.ModelSelectionHistoryHints
import dev.opencode.mobile.ui.sessionchat.ModelSelectionHistorySource
import dev.opencode.mobile.ui.sessionchat.SessionChatComposerRegionState
import dev.opencode.mobile.ui.sessionchat.SessionChatComposerState
import dev.opencode.mobile.ui.sessionchat.SessionChatMessageItem
import dev.opencode.mobile.ui.sessionchat.SessionChatModelNotice
import dev.opencode.mobile.ui.sessionchat.SessionChatTimelineBlock
import dev.opencode.mobile.ui.sessionchat.SessionChatTimelineBlocks
import dev.opencode.mobile.ui.sessionchat.SessionChatTimelineRegionState
import dev.opencode.mobile.ui.sessionchat.SessionChatTimelineState
import dev.opencode.mobile.ui.sessionchat.knownChildSessionIds
import dev.opencode.mobile.ui.sessionchat.toAtSuggestion
import dev.opencode.mobile.ui.sessionchat.toFileSuggestion
import dev.opencode.mobile.ui.sessionchat.toSlashSuggestion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.TimeSource

/**
 * The first prompt of a New session draft. [context] pins it to the connection the session was
 * created on. [onDelivered] ends the draft. [onKept] puts it back, after a lost connection or
 * when the send job ended without settling; it does nothing once the draft is settled.
 */
class PinnedFirstSend(
    val context: CoroutineContext,
    val connectionLost: () -> Boolean,
    val onDelivered: () -> Unit,
    val onKept: () -> Unit,
) {
    /** A closed screen cannot offer Retry, so its draft goes back to the store. */
    fun settleFailed(sendJobActive: Boolean) {
        if (!sendJobActive || connectionLost()) onKept() else onDelivered()
    }
}

class SessionChatComposer(
    private val messageRepository: MessageRepository,
    private val modelCatalogStore: ModelCatalogStore,
    private val commandRepository: CommandRepository,
    private val agentRepository: AgentRepository,
    private val sessionRepository: SessionRepository,
    private val connectionSessionCoordinator: ConnectionSessionCoordinator,
    private val sessionModelSelectionStore: SessionModelSelectionStore,
    private val composerDraftStore: ComposerDraftStore,
    private val scope: CoroutineScope,
    private val foregroundEventStream: ForegroundEventStream? = null,
    private val projectFilesRepository: ProjectFilesRepository? = null,
    private val attachmentUploads: AttachmentUploadService = UnavailableAttachmentUploadService,
    private val modelPreferencesStore: ModelPreferencesStore = InMemoryModelPreferencesStore(),
) {
    var ioDispatcher: CoroutineDispatcher = kotlinx.coroutines.Dispatchers.IO

    /** Debounce before `findFiles` while an `@` query is open. Tests set this to 0. */
    var fileSearchDelayMs: Long = 200L

    /** Backoff for refetching a catalog that came back empty (a server still loading providers). */
    var catalogRetryDelaysMs: List<Long> = DEFAULT_CATALOG_RETRY_DELAYS_MS

    private val _state = MutableStateFlow(SessionChatComposerRegionState())
    val state: StateFlow<SessionChatComposerRegionState> = _state.asStateFlow()

    private var boundSessionId: String? = null
    private var boundWorktree: String? = null

    /** The connection this chat bound to. Drafts and picks are saved under it, even after a switch. */
    private var boundIdentity: ModelSelectionConnectionIdentity? = null
    private var loadedCatalog: ModelSelectionCatalog? = null
    private var loadedSelectableAgents = false
    private var cachedSelection: SessionModelSelection? = null

    /** The New session draft's model, variant and agent; stands in for a session's saved selection. */
    private var draftSelection: SessionModelSelection? = null
    private var newSessionPreference: SessionModelSelection? = null
    private var initialSelectionState = InitialSelectionState.LoadingCache
    private var latestTimelineState: SessionChatTimelineRegionState? = null
    private var latestHistoryHints: ModelSelectionHistoryHints? = null
    private var lastSelectionTimestamp = 0L
    private var draftRevision = 0
    private var draftLoadGeneration = 0
    private var persistDraftJob: Job? = null
    private var nextAttachmentRevision = 1
    private val attachmentRevisions = mutableMapOf<String, Int>()
    private val uploadJobs = mutableMapOf<String, Job>()
    private var catalogLoadGeneration = 0
    private var catalogEventJob: Job? = null
    private var catalogRetryJob: Job? = null
    private var fileSearchJob: Job? = null
    private var fileSearchGeneration = 0

    /** The chip shows a selection seeded from [ModelCatalogStore] that the gate has not reconciled yet. */
    private var provisionalSelection = false

    /** The user picked a model, variant, or agent while the selection was provisional; reconcile keeps it. */
    private var pickedDuringProvisional = false

    /** The catalog came from [ModelCatalogStore]; a failed or empty refresh must not hide it. */
    private var catalogSeededFromCache = false

    /**
     * The model each agent last had in this session (#1278): an agent switched back to gets it
     * again. An agent not in here runs with its own configured model, else the server default.
     */
    private val agentPicks = mutableMapOf<String, ModelSelection>()

    /** Collects the bound profile's favorites, visibility and speeds. */
    private var preferencesJob: Job? = null
    private var preferencesProfileId: String? = null

    fun bind(
        sessionId: String,
        worktree: String,
    ) {
        val sameIdentity = boundSessionId == sessionId && boundWorktree == worktree
        if (sameIdentity) {
            if (_state.value.composer.modelOptions
                    .isEmpty()
            ) {
                loadCachedSelection()
                loadServerCommands()
                loadMentionableAgents()
                loadSelectableAgents()
            }
            return
        }
        val previousSessionId = boundSessionId
        val previousWorktree = boundWorktree
        val preserve =
            if (previousSessionId != null &&
                OptimisticSessionCreate.isPlaceholder(previousSessionId) &&
                !OptimisticSessionCreate.isPlaceholder(sessionId)
            ) {
                currentDraft()
            } else {
                null
            }
        if (previousSessionId != null && previousWorktree != null) {
            persistDraftJob?.cancel()
            val snapshot = currentDraft()
            val previousIdentity = boundIdentity
            scope.launch { persistDraft(previousSessionId, previousWorktree, snapshot, previousIdentity) }
        }
        cancelUploads()
        // A New session draft keeps its attachments in memory for the next draft screen.
        if (previousSessionId == null || !OptimisticSessionCreate.isPlaceholder(previousSessionId)) {
            discardStoredAttachments(_state.value.composer.attachments)
        }
        boundSessionId = sessionId
        boundWorktree = worktree
        boundIdentity = currentIdentity()
        loadedCatalog = null
        loadedSelectableAgents = false
        cachedSelection = null
        newSessionPreference = null
        initialSelectionState = InitialSelectionState.LoadingCache
        latestTimelineState = null
        latestHistoryHints = null
        provisionalSelection = false
        pickedDuringProvisional = false
        catalogSeededFromCache = false
        draftRevision = 0
        nextAttachmentRevision = 1
        attachmentRevisions.clear()
        agentPicks.clear()
        val keptPreferences = _state.value.composer.modelPreferences
        _state.value =
            SessionChatComposerRegionState(
                composer =
                    SessionChatComposerState(
                        followUpDelivery = SessionChatDisplayPreferences.followUpDelivery,
                        modelPreferences = keptPreferences,
                    ),
            )
        observeModelPreferences()
        logI("bind session=$sessionId worktree=${DiagnosticLogPath.token(worktree)}")
        seedFromCatalogStore(sessionId, worktree)
        loadCachedSelection()
        loadServerCommands()
        loadMentionableAgents()
        loadSelectableAgents(force = true)
        applyOrLoadDraft(preserve)
        startCatalogEventRefresh()
    }

    /**
     * The New session draft in [worktree]: nothing exists on the server yet. Restores the draft's
     * text, attachments and model selection; picks persist in memory only, except the new-session
     * preference a model pick updates as in any session.
     */
    fun bindDraft(
        worktree: String,
        draft: ComposerDraft,
        attachments: List<Attachment>,
        selection: SessionModelSelection?,
    ) {
        val placeholder = OptimisticSessionCreate.PLACEHOLDER_SESSION_ID
        if (boundSessionId == placeholder && boundWorktree == worktree) return
        draftSelection = selection
        bind(placeholder, worktree)
        if (draft.text.isNotEmpty()) {
            applyDraft(draft)
            draftRevision += 1
        }
        if (attachments.isNotEmpty()) {
            attachments.forEach { attachmentRevisions[it.id] = nextAttachmentRevision++ }
            updateComposer { it.copy(attachments = attachments) }
        }
    }

    /**
     * The draft's first send created session [sessionId] in [worktree]: the composer keeps its
     * text, attachments and selection and now belongs to that session, so the send goes through
     * the normal path.
     */
    fun adoptCreatedSession(
        sessionId: String,
        worktree: String,
    ) {
        val previousWorktree = boundWorktree
        boundSessionId = sessionId
        boundWorktree = worktree
        draftSelection = null
        logI("adopt created session=$sessionId worktree=${DiagnosticLogPath.token(worktree)}")
        if (previousWorktree != worktree) {
            fileSearchJob?.cancel()
            fileSearchGeneration++
            _state.update { it.copy(fileSuggestions = emptyList(), fileSuggestionQuery = null) }
            loadServerCommands(force = true)
            loadMentionableAgents(force = true)
        }
        if (_state.value.composer.selectedModel != null) persistCurrentSelection(updatePreference = false)
    }

    /**
     * The bound session moved to [worktree] (v2 `session.moved`). Keeps the draft, attachments
     * and model; carries the draft and selection over to the new directory and reloads what the
     * directory scopes (models, commands, mentionable agents, file search).
     */
    fun moveDirectory(worktree: String) {
        val sessionId = boundSessionId ?: return
        val previousWorktree = boundWorktree ?: return
        if (previousWorktree == worktree || OptimisticSessionCreate.isPlaceholder(sessionId)) return
        persistDraftJob?.cancel()
        persistDraftJob = null
        val snapshot = currentDraft()
        boundWorktree = worktree
        logI("move session=$sessionId from=${DiagnosticLogPath.token(previousWorktree)} to=${DiagnosticLogPath.token(worktree)}")
        scope.launch {
            persistDraft(sessionId, previousWorktree, ComposerDraft(text = ""), chatIdentity())
            persistDraft(sessionId, worktree, snapshot, chatIdentity())
        }
        // A search still running answers for the old directory.
        fileSearchJob?.cancel()
        fileSearchGeneration++
        _state.update { it.copy(fileSuggestions = emptyList(), fileSuggestionQuery = null) }
        if (!provisionalSelection) persistCurrentSelection(updatePreference = false)
        // Project config can differ per directory; a model the new one lacks falls back with a notice.
        loadCatalog(keepLoadedCatalogOnFailure = true)
        loadServerCommands(force = true)
        loadMentionableAgents(force = true)
    }

    /**
     * Shows the store's catalog and agents at once, and for a session with a remembered selection
     * also publishes that selection, so switching back to it never shows "Loading model…". The
     * gate reconciles it later against the persisted selection and history. A session without one
     * keeps waiting for the gate: a guessed default would flip once history arrives.
     */
    private fun seedFromCatalogStore(
        sessionId: String,
        worktree: String,
    ) {
        // A session still being created keeps waiting; its promotion rebinds with the seeded selection.
        if (OptimisticSessionCreate.isPlaceholder(sessionId)) return
        val entry = modelCatalogStore.peek(worktree) ?: return
        val catalog = entry.catalog?.takeIf { it.options.isNotEmpty() } ?: return
        val agents = entry.selectableAgents?.ifEmpty { SelectableAgent.Fallback }
        loadedCatalog = catalog
        catalogSeededFromCache = true
        if (agents != null) loadedSelectableAgents = true
        updateComposer { composer ->
            val selectableAgents = agents ?: composer.selectableAgents
            composer.copy(
                modelOptions = catalog.options,
                selectableAgents = selectableAgents,
                selectedMode = resolveSelectedAgentId(composer.selectedMode, selectableAgents),
            )
        }
        val remembered = modelCatalogStore.lastSelection(worktree, sessionId) ?: return
        val selection = catalog.selection(remembered.providerId, remembered.modelId, remembered.variant) ?: return
        val variant = selection.selectedVariant
        provisionalSelection = true
        updateComposer { composer ->
            composer.copy(
                selectedModel = selection,
                selectedVariant = variant,
                selectedMode = resolveSelectedAgentId(remembered.agentId ?: composer.selectedMode, composer.selectableAgents),
                isModelSelectionReady = true,
            )
        }
        logI("modelSelection provisional source=memory")
    }

    /**
     * Refetches the model catalog when the server announces a provider or model change, or
     * when the stream reconnects (the server may have restarted and announced its catalog
     * while the stream was down), so an empty answer recovers without a manual retry.
     */
    @OptIn(FlowPreview::class)
    private fun startCatalogEventRefresh() {
        val stream = foregroundEventStream ?: return
        if (catalogEventJob?.isActive == true) return
        catalogEventJob =
            scope.launch {
                // Any catalog change in a debounced burst forces the reload.
                // debounce collects upstream in its own coroutine, so the flag is atomic.
                val burstHasCatalogChange = AtomicBoolean(false)
                stream.events
                    .filter { it.triggersModelCatalogRefresh }
                    .onEach { if (!it.isStreamReconnect) burstHasCatalogChange.set(true) }
                    // A provider change announces every model; one reload covers the burst.
                    .debounce(CATALOG_REFRESH_DEBOUNCE_MS)
                    .collect { event ->
                        val force = burstHasCatalogChange.getAndSet(false)
                        logI("model catalog refresh reason=${event.type} force=$force")
                        // A reconnect only needs an answer, so it joins a fetch already running
                        // (the bind's own load); a catalog change needs one newer than it.
                        loadCatalog(keepLoadedCatalogOnFailure = true, force = force)
                    }
            }
    }

    fun loadServerCommands(force: Boolean = false) {
        val worktree = boundWorktree ?: return
        if (!force && _state.value.serverCommands.isNotEmpty()) return
        scope.launch {
            runCatching {
                withContext(ioDispatcher) {
                    commandRepository.listCommands(directory = worktree)
                }
            }.onSuccess { commands ->
                if (boundWorktree != worktree) return@onSuccess
                _state.update { state ->
                    state.copy(serverCommands = commands).withComposerSuggestions(
                        text = state.composer.text,
                        cursor = state.composer.cursor,
                        mentions = state.composer.agentMentions,
                        fileMentions = state.composer.fileMentions,
                        skillMentions = state.composer.skillMentions,
                    )
                }
            }.onFailure { throwable ->
                if (boundWorktree != worktree) return@onFailure
                logW("server command catalog failed ${DiagnosticLogCause.summarize(throwable)}")
                // Keep any previously loaded catalog on transient refresh failures.
                _state.update { state ->
                    state.withComposerSuggestions(
                        text = state.composer.text,
                        cursor = state.composer.cursor,
                        mentions = state.composer.agentMentions,
                        fileMentions = state.composer.fileMentions,
                        skillMentions = state.composer.skillMentions,
                    )
                }
            }
        }
    }

    fun loadSelectableAgents(force: Boolean = false) {
        val worktree = boundWorktree ?: return
        if (!force && loadedSelectableAgents) return
        scope.launch {
            runCatching {
                withContext(ioDispatcher) {
                    modelCatalogStore.refreshSelectableAgents(worktree)
                }
            }.onSuccess { agents ->
                if (boundWorktree != worktree) return@onSuccess
                loadedSelectableAgents = true
                applySelectableAgents(agents)
            }.onFailure { throwable ->
                if (boundWorktree != worktree) return@onFailure
                logW("selectable agent catalog failed ${DiagnosticLogCause.summarize(throwable)}")
                loadedSelectableAgents = true
                applyInitialSelectionIfReady()
            }
        }
    }

    fun loadMentionableAgents(force: Boolean = false) {
        val worktree = boundWorktree ?: return
        if (!force && _state.value.mentionableAgents.isNotEmpty()) return
        scope.launch {
            runCatching {
                withContext(ioDispatcher) {
                    agentRepository.listMentionableAgents(directory = worktree)
                }
            }.onSuccess { agents ->
                if (boundWorktree != worktree) return@onSuccess
                _state.update { state ->
                    state.copy(mentionableAgents = agents).withComposerSuggestions(
                        text = state.composer.text,
                        cursor = state.composer.cursor,
                        mentions = state.composer.agentMentions,
                        fileMentions = state.composer.fileMentions,
                        skillMentions = state.composer.skillMentions,
                    )
                }
            }.onFailure { throwable ->
                if (boundWorktree != worktree) return@onFailure
                logW("mentionable agent catalog failed ${DiagnosticLogCause.summarize(throwable)}")
                _state.update { state ->
                    state.withComposerSuggestions(
                        text = state.composer.text,
                        cursor = state.composer.cursor,
                        mentions = state.composer.agentMentions,
                        fileMentions = state.composer.fileMentions,
                        skillMentions = state.composer.skillMentions,
                    )
                }
            }
        }
    }

    fun loadCatalog() = loadCatalog(keepLoadedCatalogOnFailure = false)

    /**
     * [emptyRetryAttempt] is non-zero only for a backoff retry of an empty answer. [force] asks
     * the store for an answer newer than a fetch already in flight (server catalog events).
     */
    private fun loadCatalog(
        keepLoadedCatalogOnFailure: Boolean,
        emptyRetryAttempt: Int = 0,
        force: Boolean = false,
    ) {
        val worktree = boundWorktree ?: return
        val keepLoaded = keepLoadedCatalogOnFailure || catalogSeededFromCache
        val generation = ++catalogLoadGeneration
        if (emptyRetryAttempt == 0) {
            catalogRetryJob?.cancel()
            catalogRetryJob = null
        }
        val started = TimeSource.Monotonic.markNow()
        scope.launch {
            runCatching {
                withContext(ioDispatcher) {
                    modelCatalogStore.refreshCatalog(worktree, force = force)
                }
            }.onSuccess { catalog ->
                if (generation != catalogLoadGeneration) {
                    // An older request must not overwrite the answer to a newer one, but while the
                    // chip still waits it is the best answer there is; the newer one replaces it.
                    if (boundWorktree == worktree && catalog.options.isNotEmpty() && loadedCatalog == null) {
                        logI("loadCatalog superseded answer applied options=${catalog.options.size} ms=${started.elapsedNow().inWholeMilliseconds}")
                        applyCatalog(catalog)
                    }
                    return@onSuccess
                }
                if (boundWorktree == worktree) {
                    logI(
                        "loadCatalog options=${catalog.options.size} " +
                            "default=${catalog.serverDefault?.modelLabel ?: "-"} " +
                            "ms=${started.elapsedNow().inWholeMilliseconds}",
                    )
                    if (catalog.options.isEmpty()) {
                        scheduleEmptyCatalogRetry(emptyRetryAttempt)
                        // A server still loading must not hide a catalog this session already has.
                        if (keepLoaded && loadedCatalog?.options?.isNotEmpty() == true) return@onSuccess
                    }
                    applyCatalog(catalog)
                }
            }.onFailure { throwable ->
                if (generation != catalogLoadGeneration) return@onFailure
                val isFolderMissing = MissingFolderError.matches(throwable)
                logW(
                    "loadCatalog failed ${DiagnosticLogCause.summarize(throwable)} " +
                        "ms=${started.elapsedNow().inWholeMilliseconds}" +
                        if (isFolderMissing) " reason=folder-missing" else "",
                )
                if (isFolderMissing) {
                    if (boundWorktree == worktree) showFolderMissing()
                    return@onFailure
                }
                if (emptyRetryAttempt > 0 || isServerStarting(throwable)) scheduleEmptyCatalogRetry(emptyRetryAttempt)
                if (keepLoaded && loadedCatalog?.options?.isNotEmpty() == true) return@onFailure
                if (boundWorktree == worktree) {
                    updateComposer {
                        it.copy(
                            isModelSelectionReady = false,
                            modelCatalogError = SessionChatModelNotice.loadFailed,
                            modelNotice = SessionChatModelNotice.loadFailed,
                        )
                    }
                }
            }
        }
    }

    /** Asking again does not bring the folder back; the notice names the real problem. */
    private fun showFolderMissing() {
        val hasCatalog = loadedCatalog?.options?.isNotEmpty() == true
        updateComposer {
            if (hasCatalog) {
                it.copy(isFolderMissing = true)
            } else {
                it.copy(
                    isFolderMissing = true,
                    isModelSelectionReady = false,
                    modelCatalogError = SessionChatModelNotice.folderMissing,
                    modelNotice = null,
                )
            }
        }
    }

    /** v2 answers 503 while the folder's plugins still load. */
    private fun isServerStarting(error: Throwable): Boolean = error is ModelSelectionError.Http && error.statusCode == 503

    private fun scheduleEmptyCatalogRetry(attempt: Int) {
        val delayMs = catalogRetryDelaysMs.getOrNull(attempt) ?: return
        logI("model catalog empty; retry attempt=${attempt + 1} delayMs=$delayMs")
        catalogRetryJob =
            scope.launch {
                delay(delayMs)
                loadCatalog(keepLoadedCatalogOnFailure = true, emptyRetryAttempt = attempt + 1)
            }
    }

    fun tryApplyInitialSelection(
        timelineState: SessionChatTimelineRegionState,
        historyHints: ModelSelectionHistoryHints,
    ) {
        latestTimelineState = timelineState
        latestHistoryHints = historyHints
        applyInitialSelectionIfReady()
    }

    private fun applyInitialSelectionIfReady() {
        if (initialSelectionState == InitialSelectionState.Resolved ||
            initialSelectionState == InitialSelectionState.FailedWithFallback
        ) {
            return
        }
        if (initialSelectionState == InitialSelectionState.LoadingCache) return
        if (!loadedSelectableAgents) return
        val catalog = loadedCatalog ?: return
        if (catalog.options.isEmpty()) return
        val timelineState = latestTimelineState ?: return
        val historyHints = latestHistoryHints ?: return

        when (timelineState.timeline) {
            SessionChatTimelineState.Loading,
            -> return
            SessionChatTimelineState.Draft,
            SessionChatTimelineState.Error,
            SessionChatTimelineState.Empty,
            SessionChatTimelineState.Ready,
            -> resolveAndPublishInitialSelection(catalog, historyHints)
        }
    }

    private fun resolveAndPublishInitialSelection(
        catalog: ModelSelectionCatalog,
        historyHints: ModelSelectionHistoryHints,
    ) {
        if (provisionalSelection) {
            provisionalSelection = false
            if (pickedDuringProvisional) {
                initialSelectionState = resolvedInitialSelectionState()
                logI("modelSelection reconcile kept user pick")
                return
            }
        }
        val staleCached = staleCachedSelection()
        val validCached = cachedSelection?.takeIf { staleCached == null }
        val validUserHint = historyHints.user?.takeIf { catalog.option(it.providerId, it.modelId) != null }
        val validAssistantHint = historyHints.assistant?.takeIf { catalog.option(it.providerId, it.modelId) != null }
        val validPreference = newSessionPreference?.takeIf { catalog.option(it.providerId, it.modelId) != null }
        val chosen = chooseInitialSelection(validCached, validUserHint, validAssistantHint, validPreference)
        val initialAgent =
            resolveSelectedAgentId(
                chooseInitialAgent(
                    cached = validCached?.agentId,
                    cachedAt = validCached?.savedAtEpochMs,
                    userHint = historyHints.userAgent,
                    assistantHint = historyHints.assistantAgent,
                ) ?: _state.value.composer.selectedMode,
                _state.value.composer.selectableAgents,
            )
        // Nothing recorded for this session: the agent's own model comes before the last pick
        // in a new session and the server default (#1278).
        val agentSelection =
            if (chosen == null || chosen is InitialSelection.Preference) agentModelSelection(initialAgent, catalog) else null
        val recorded =
            when (chosen) {
                is InitialSelection.Cached -> catalog.selection(chosen.value.providerId, chosen.value.modelId)
                is InitialSelection.History -> catalog.selection(chosen.value.providerId, chosen.value.modelId)
                is InitialSelection.Preference -> catalog.selection(chosen.value.providerId, chosen.value.modelId)
                null -> null
            }
        val base =
            agentSelection
                ?: recorded
                ?: ModelSelection(catalog.serverDefault ?: catalog.options.first()).withRememberedSpeed()
        val option = base.option
        val rememberedVariant =
            when {
                agentSelection != null -> agentSelection.selectedVariant
                chosen is InitialSelection.Cached -> chosen.value.variant
                chosen is InitialSelection.History -> chosen.value.variant
                chosen is InitialSelection.Preference -> chosen.value.variant
                else -> null
            }
        val variant = resolvedVariant(rememberedVariant, option)
        val variantNotice =
            rememberedVariant
                ?.takeIf { agentSelection == null && !ModelVariants.isDefault(it, option.variants) && it !in option.variants }
                ?.let { SessionChatModelNotice.variantUnavailable }
        initialSelectionState = resolvedInitialSelectionState()
        // Uploaded files go to the server as files, so any model takes them (as [selectModel]).
        val droppedForModel =
            _state.value.composer.attachments
                .filterNot { !it.isInline || option.acceptsAttachmentKind(it.kind) }
        droppedForModel.forEach { attachmentRevisions.remove(it.id) }
        _state.update { state ->
            val keptAttachments = state.composer.attachments.filter { !it.isInline || option.acceptsAttachmentKind(it.kind) }
            state.copy(
                composer =
                    state.composer.copy(
                        modelOptions = catalog.options,
                        selectedModel = base.copy(selectedVariant = variant),
                        selectedVariant = variant,
                        selectedMode = initialAgent,
                        attachments = keptAttachments,
                        isModelSelectionReady = true,
                        modelCatalogError = null,
                        modelNotice =
                            when {
                                staleCached != null -> SessionChatModelNotice.modelUnavailable(option.modelLabel)
                                variantNotice != null -> variantNotice
                                else -> null
                            },
                    ),
            )
        }
        discardStoredAttachments(droppedForModel)
        val source =
            when {
                agentSelection != null -> "agent"
                chosen != null -> chosen.sourceName
                catalog.serverDefault != null -> "server-default"
                else -> "first-usable"
            }
        logI("modelSelection source=$source")
        if ((agentSelection != null || chosen !is InitialSelection.Cached) && staleCached == null) {
            persistCurrentSelection(updatePreference = false)
        } else if (chosen is InitialSelection.Cached && agentSelection == null) {
            boundSessionId
                ?.takeUnless(OptimisticSessionCreate::isPlaceholder)
                ?.let { modelCatalogStore.rememberSelection(boundWorktree, it, chosen.value) }
        }
    }

    private fun resolvedInitialSelectionState(): InitialSelectionState =
        if (initialSelectionState == InitialSelectionState.WaitingForFallback) {
            InitialSelectionState.FailedWithFallback
        } else {
            InitialSelectionState.Resolved
        }

    private fun chooseInitialSelection(
        cached: SessionModelSelection?,
        userHint: LatestModelHint?,
        assistantHint: LatestModelHint?,
        preference: SessionModelSelection?,
    ): InitialSelection? {
        if (userHint != null) {
            if (cached == null) return InitialSelection.History(userHint)
            if (cached.savedAtEpochMs == null) return InitialSelection.History(userHint)
            val historyTime = userHint.sentAtEpochMs ?: return InitialSelection.Cached(cached)
            return if (historyTime > cached.savedAtEpochMs) {
                InitialSelection.History(userHint)
            } else {
                InitialSelection.Cached(cached)
            }
        }
        if (cached != null) return InitialSelection.Cached(cached)
        return assistantHint?.let(InitialSelection::History) ?: preference?.let(InitialSelection::Preference)
    }

    private fun chooseInitialAgent(
        cached: String?,
        cachedAt: Long?,
        userHint: LatestAgentHint?,
        assistantHint: LatestAgentHint?,
    ): String? {
        if (userHint != null) {
            if (cached == null || cachedAt == null) return userHint.mode
            val historyTime = userHint.sentAtEpochMs ?: return cached
            return if (historyTime > cachedAt) userHint.mode else cached
        }
        if (cached != null) return cached
        return assistantHint?.mode
    }

    fun updateComposerText(
        text: String,
        cursor: Int = text.length,
    ) {
        val previous = _state.value.composer
        if (text == previous.text) {
            val mode =
                ComposerMentionRouting.suggestionMode(
                    text = text,
                    cursor = cursor,
                    mentions = previous.agentMentions,
                    fileMentions = previous.fileMentions,
                    skillMentions = previous.skillMentions,
                )
            when (mode) {
                is ComposerSuggestionMode.At -> {
                    if (_state.value.mentionableAgents.isEmpty()) {
                        loadMentionableAgents(force = true)
                    }
                }
                is ComposerSuggestionMode.Slash -> {
                    if (_state.value.serverCommands.isEmpty()) {
                        loadServerCommands(force = true)
                    }
                }
                ComposerSuggestionMode.None -> Unit
            }
            _state.update { state ->
                state
                    .copy(composer = state.composer.copy(cursor = cursor.coerceIn(0, text.length)))
                    .withComposerSuggestions(
                        text = text,
                        cursor = cursor.coerceIn(0, text.length),
                        mentions = previous.agentMentions,
                        fileMentions = previous.fileMentions,
                        skillMentions = previous.skillMentions,
                    )
            }
            scheduleFileSearch()
            return
        }

        draftRevision += 1
        val reconciled =
            ComposerMentionRouting.reconcileAfterEdit(
                previousText = previous.text,
                previousMentions = previous.agentMentions,
                proposedText = text,
                proposedCursor = cursor,
                previousFileMentions = previous.fileMentions,
                previousSkillMentions = previous.skillMentions,
            )
        val mode =
            ComposerMentionRouting.suggestionMode(
                text = reconciled.text,
                cursor = reconciled.cursor,
                mentions = reconciled.mentions,
                fileMentions = reconciled.fileMentions,
                skillMentions = reconciled.skillMentions,
            )
        when (mode) {
            is ComposerSuggestionMode.At -> {
                if (_state.value.mentionableAgents.isEmpty()) {
                    loadMentionableAgents(force = true)
                }
            }
            is ComposerSuggestionMode.Slash -> {
                if (_state.value.serverCommands.isEmpty()) {
                    loadServerCommands(force = true)
                }
            }
            ComposerSuggestionMode.None -> Unit
        }
        val selectionChanged = reconciled.text != text || reconciled.cursor != cursor
        _state.update { state ->
            state
                .copy(
                    composer =
                        state.composer.copy(
                            text = reconciled.text,
                            agentMentions = reconciled.mentions,
                            fileMentions = reconciled.fileMentions,
                            skillMentions = reconciled.skillMentions,
                            cursor = reconciled.cursor,
                            selectionRevision =
                                if (selectionChanged) {
                                    state.composer.selectionRevision + 1
                                } else {
                                    state.composer.selectionRevision
                                },
                        ),
                ).withComposerSuggestions(
                    text = reconciled.text,
                    cursor = reconciled.cursor,
                    mentions = reconciled.mentions,
                    fileMentions = reconciled.fileMentions,
                    skillMentions = reconciled.skillMentions,
                )
        }
        scheduleFileSearch()
        schedulePersistDraft()
    }

    fun dismissSuggestions() {
        _state.update {
            it.copy(
                slashSuggestionsVisible = false,
                slashSuggestions = emptyList(),
                atSuggestionsVisible = false,
                atSuggestions = emptyList(),
            )
        }
    }

    /**
     * Replaces the open `/query` at the caret. A v2 skill becomes a tracked `/name` span;
     * a server command inserts `/name ` with no span. The rest of the draft stays.
     */

    /**
     * Inserts the pick at the caret, keeping the rest of the draft: a v2 skill becomes a `/name`
     * span, a command the leading `/name ` token. A draft without an open `/` query (the Commands
     * sheet) gets the pick at the caret too.
     */
    fun selectSlashSuggestion(commandName: String) {
        val composer = _state.value.composer
        val command = _state.value.serverCommands.firstOrNull { it.name == commandName }
        val skillId = command?.skillId?.takeIf { command.isV2Skill }
        var text = composer.text
        var cursor = composer.cursor.coerceIn(0, text.length)
        val openQuery =
            ComposerMentionRouting.slashSuggestionQuery(
                text = text,
                cursor = cursor,
                mentions = composer.agentMentions,
                fileMentions = composer.fileMentions,
                skillMentions = composer.skillMentions,
            )
        if (openQuery == null) {
            // No open query at the caret: open one so the insert replaces only itself.
            val needsSpace = cursor > 0 && !text[cursor - 1].isWhitespace()
            val opener = if (needsSpace) " /" else "/"
            text = text.substring(0, cursor) + opener + text.substring(cursor)
            cursor += opener.length
        }
        val result =
            if (skillId != null) {
                ComposerMentionRouting.insertSkillMention(
                    text = text,
                    cursor = cursor,
                    skillId = skillId,
                    name = commandName,
                    mentionId = UUID.randomUUID().toString(),
                    existingMentions = composer.agentMentions,
                    existingFileMentions = composer.fileMentions,
                    existingSkillMentions = composer.skillMentions,
                )
            } else {
                ComposerMentionRouting.insertCommandSelection(
                    text = text,
                    cursor = cursor,
                    commandName = commandName,
                    existingMentions = composer.agentMentions,
                    existingFileMentions = composer.fileMentions,
                    existingSkillMentions = composer.skillMentions,
                )
            }
        draftRevision += 1
        fileSearchJob?.cancel()
        fileSearchGeneration += 1
        _state.update { state ->
            state.copy(
                composer =
                    state.composer.copy(
                        text = result.text,
                        agentMentions = result.mentions,
                        fileMentions = result.fileMentions,
                        skillMentions = result.skillMentions,
                        cursor = result.cursor,
                        selectionRevision = state.composer.selectionRevision + 1,
                    ),
                slashSuggestionsVisible = false,
                slashSuggestions = emptyList(),
                atSuggestionsVisible = false,
                atSuggestions = emptyList(),
                fileSuggestions = emptyList(),
                fileSuggestionQuery = null,
            )
        }
        schedulePersistDraft()
    }

    fun selectAtSuggestion(id: String) {
        val composer = _state.value.composer
        val suggestion = _state.value.atSuggestions.firstOrNull { it.id == id || it.agentName == id }
        val filePath = suggestion?.filePath
        val result =
            if (filePath != null) {
                ComposerMentionRouting.insertFileMention(
                    text = composer.text,
                    cursor = composer.cursor,
                    path = filePath,
                    mentionId = UUID.randomUUID().toString(),
                    existingMentions = composer.agentMentions,
                    existingFileMentions = composer.fileMentions,
                    existingSkillMentions = composer.skillMentions,
                )
            } else {
                ComposerMentionRouting.insertMention(
                    text = composer.text,
                    cursor = composer.cursor,
                    agentName = suggestion?.agentName ?: id,
                    mentionId = UUID.randomUUID().toString(),
                    existingMentions = composer.agentMentions,
                    existingFileMentions = composer.fileMentions,
                    existingSkillMentions = composer.skillMentions,
                )
            }
        draftRevision += 1
        fileSearchJob?.cancel()
        fileSearchGeneration += 1
        _state.update { state ->
            state.copy(
                composer =
                    state.composer.copy(
                        text = result.text,
                        agentMentions = result.mentions,
                        fileMentions = result.fileMentions,
                        skillMentions = result.skillMentions,
                        cursor = result.cursor,
                        selectionRevision = state.composer.selectionRevision + 1,
                    ),
                // Close after select; the inserted token would otherwise still match the at-trigger.
                atSuggestionsVisible = false,
                atSuggestions = emptyList(),
                slashSuggestionsVisible = false,
                slashSuggestions = emptyList(),
                fileSuggestions = emptyList(),
                fileSuggestionQuery = null,
            )
        }
        schedulePersistDraft()
    }

    fun addAttachments(attachments: List<Attachment>) {
        if (attachments.isEmpty()) return
        val option =
            _state.value.composer.selectedModel
                ?.option
        val uploadAvailable = uploadsAvailable()
        val draft = _state.value.composer.attachments
        val duplicates = mutableListOf<Attachment>()
        val fresh = mutableListOf<Attachment>()
        attachments.forEach { attachment ->
            val seen = draft + fresh
            if (AttachmentUploadPolicy.isDuplicate(attachment, seen)) duplicates += attachment else fresh += attachment
        }
        val toUpload =
            fresh.filter { destinationFor(it, option, uploadAvailable) == AttachmentDestination.Upload && it.localPath != null }
        val inlineVerdicts = fresh.filter { it !in toUpload }.associateWith { AttachmentUploadPolicy.inlineRejection(it, option) }
        val accepted = inlineVerdicts.filterValues { it == null }.keys.toList()
        val tooLarge = inlineVerdicts.filterValues { it == InlineRejection.TooLarge }.keys.toList()
        val rejected = inlineVerdicts.filterValues { it == InlineRejection.Unsupported }.keys.toList()
        val staged = accepted + toUpload.map { it.copy(upload = AttachmentUpload.Uploading()) }
        if (staged.isNotEmpty()) {
            updateComposer { composer ->
                val ordered = composer.attachments.toMutableList()
                staged.forEach { attachment ->
                    attachmentRevisions[attachment.id] = nextAttachmentRevision++
                    val index = ordered.indexOfFirst { it.id == attachment.id }
                    if (index >= 0) {
                        val previous = ordered[index]
                        if (previous.localPath != attachment.localPath) {
                            AttachmentLimits.discard(previous.localPath)
                        }
                        ordered[index] = attachment
                    } else {
                        ordered.add(attachment)
                    }
                }
                composer.copy(attachments = ordered)
            }
            toUpload.forEach(::startUpload)
        }
        if (staged.isNotEmpty()) {
            DiagnosticLog.info(
                DiagnosticLogArea.Chat,
                "attachments selected accepted=${staged.size} rejected=${rejected.size + tooLarge.size + duplicates.size}",
            )
        }
        discardStoredAttachments(duplicates + tooLarge)
        when {
            tooLarge.isNotEmpty() -> reportAttachmentError(AttachmentRejection.TooLarge())
            duplicates.isNotEmpty() -> reportAttachmentError(AttachmentRejection.Duplicate)
            rejected.isNotEmpty() -> reportAttachmentError(unsupportedAttachmentRejection(rejected))
            staged.isNotEmpty() -> _state.update { it.copy(errorMessage = null) }
        }
        if (rejected.isNotEmpty()) discardStoredAttachments(rejected)
    }

    /**
     * Pasted or dropped content (#870), already ingested: attached like files from the picker. An
     * item that failed to ingest, or a skipped folder, shows its error only when adding the rest
     * left nothing else to say. Returns whether a chip was added.
     */
    fun addPastedOrDroppedAttachments(
        result: AttachmentIngestionResult,
        skippedFolders: Int,
    ): Boolean {
        val before = _state.value.composer.attachments.size
        val errorBefore = _state.value.errorMessage
        addAttachments(result.attachments)
        val errorAfter = _state.value.errorMessage
        val quiet = errorAfter == null || errorAfter == errorBefore
        val error = result.errors.firstOrNull()
        when {
            quiet && error != null -> reportAttachmentError(error)
            quiet && skippedFolders > 0 -> reportAttachmentError(AttachmentRejection.Folder)
        }
        return _state.value.composer.attachments.size > before
    }

    private fun uploadsAvailable(): Boolean = boundWorktree != null && attachmentUploads.isAvailable()

    private fun destinationFor(
        attachment: Attachment,
        option: ModelSelectionOption?,
        uploadAvailable: Boolean,
    ): AttachmentDestination =
        if (!attachment.isInline) {
            AttachmentDestination.Inline
        } else {
            AttachmentUploadPolicy.destination(attachment.mime, attachment.byteCount, option, uploadAvailable)
        }

    /** Streams [attachment]'s staged file; the chip carries progress and its remove control cancels. */
    private fun startUpload(attachment: Attachment) {
        val file = attachment.localPath?.let(::File) ?: return
        val directory = boundWorktree ?: return
        uploadJobs[attachment.id] =
            scope.launch {
                val result =
                    withContext(ioDispatcher) {
                        attachmentUploads.upload(file, attachment.filename, directory) { sent, total ->
                            applyUploadProgress(attachment.id, sent, total)
                        }
                    }
                uploadJobs.remove(attachment.id)
                finishUpload(attachment, result)
            }
    }

    private fun applyUploadProgress(
        id: String,
        sent: Long,
        total: Long,
    ) {
        val percent = (sent * 100 / total).toInt().coerceIn(0, 100)
        updateAttachment(id) { current ->
            val upload = current.upload as? AttachmentUpload.Uploading ?: return@updateAttachment current
            if (upload.percent == percent) current else current.copy(upload = AttachmentUpload.Uploading(percent))
        }
    }

    private fun finishUpload(
        attachment: Attachment,
        result: AttachmentUploadResult,
    ) {
        if (_state.value.composer.attachments
                .none { it.id == attachment.id }
        ) {
            return
        }
        when (result) {
            is AttachmentUploadResult.Uploaded ->
                updateAttachment(attachment.id) { it.copy(upload = AttachmentUpload.Uploaded(result.serverPath)) }
            AttachmentUploadResult.ContractMiss -> {
                // The route is not what the contract promised: stop trying it and send this file the old way.
                attachmentUploads.onContractMiss()
                val option =
                    _state.value.composer.selectedModel
                        ?.option
                when (AttachmentUploadPolicy.inlineRejection(attachment, option)) {
                    null -> updateAttachment(attachment.id) { it.copy(upload = AttachmentUpload.Inline) }
                    InlineRejection.TooLarge -> {
                        dropAttachment(attachment.id)
                        reportAttachmentError(AttachmentRejection.TooLarge())
                    }
                    InlineRejection.Unsupported -> {
                        dropAttachment(attachment.id)
                        reportAttachmentError(unsupportedAttachmentRejection(listOf(attachment)))
                    }
                }
            }
            AttachmentUploadResult.TransportFailure -> {
                dropAttachment(attachment.id)
                reportAttachmentError(AttachmentRejection.UploadFailed)
            }
        }
    }

    private fun updateAttachment(
        id: String,
        transform: (Attachment) -> Attachment,
    ) {
        _state.update { state ->
            val index = state.composer.attachments.indexOfFirst { it.id == id }
            if (index < 0) return@update state
            val updated = transform(state.composer.attachments[index])
            if (updated == state.composer.attachments[index]) return@update state
            val attachments =
                state.composer.attachments
                    .toMutableList()
                    .also { it[index] = updated }
            state.copy(composer = state.composer.copy(attachments = attachments))
        }
    }

    private fun dropAttachment(id: String) {
        val removed =
            _state.value.composer.attachments
                .filter { it.id == id }
        attachmentRevisions.remove(id)
        updateComposer { composer -> composer.copy(attachments = composer.attachments.filterNot { it.id == id }) }
        discardStoredAttachments(removed)
    }

    private fun cancelUploads() {
        uploadJobs.values.forEach { it.cancel() }
        uploadJobs.clear()
    }

    fun removeAttachment(id: String) {
        // Removing a chip that is still uploading is the cancel control: abort quietly.
        uploadJobs.remove(id)?.cancel()
        dropAttachment(id)
    }

    fun removeAllAttachments() {
        val ids =
            _state.value.composer.attachments
                .map { it.id }
        DiagnosticLog.info(DiagnosticLogArea.Chat, "attachments remove all start count=${ids.size}")
        ids.forEach(::removeAttachment)
        DiagnosticLog.info(DiagnosticLogArea.Chat, "attachments remove all success count=${ids.size}")
    }

    fun reportAttachmentError(rejection: AttachmentRejection) {
        _state.update { it.copy(errorMessage = rejection.text) }
        DiagnosticLog.warning(DiagnosticLogArea.Chat, "attachment rejected error=${rejection.logMessage}")
    }

    fun selectModel(option: ModelSelectionOption) {
        val dropped =
            _state.value.composer.attachments
                .filterNot { !it.isInline || option.acceptsAttachmentKind(it.kind) }
        dropped.forEach { attachmentRevisions.remove(it.id) }
        updateComposer { composer ->
            val previousVariant = composer.selectedVariant
            val variant = previousVariant?.takeIf { it in option.variants }
            val keptAttachments =
                composer.attachments.filter { !it.isInline || option.acceptsAttachmentKind(it.kind) }
            composer.copy(
                selectedModel = ModelSelection(option, variant, composer.modelPreferences.speed(option)),
                selectedVariant = variant,
                attachments = keptAttachments,
                modelNotice = null,
            )
        }
        rememberAgentPick()
        persistCurrentSelection(updatePreference = true)
        discardStoredAttachments(dropped)
    }

    /**
     * The user switched agent. The agent gets back the model it last had in this session, else
     * its own configured model, else the server default (#1278); the agent it leaves keeps the
     * model it showed for when it is picked again.
     */
    fun selectMode(mode: String) {
        val composer = _state.value.composer
        val match =
            composer.selectableAgents
                .firstOrNull { it.id.equals(mode, ignoreCase = true) }
                ?: run {
                    logI("agent.model.select skipped agent=$mode reason=unknown-agent")
                    return
                }
        if (match.id.equals(composer.selectedMode, ignoreCase = true)) {
            logI("agent.model.select skipped agent=${match.id} reason=same-agent")
            return
        }
        composer.selectedModel?.let { agentPicks[composer.selectedMode] = it }
        val catalog = loadedCatalog
        val remembered = agentPicks[match.id]?.takeIf { pick -> catalog?.option(pick.option.providerId, pick.option.modelId) != null }
        val configured = catalog?.let { agentModelSelection(match.id, it) }
        val fallback =
            catalog
                ?.serverDefault
                ?.takeIf { remembered == null && configured == null && composer.selectedModel != null }
                ?.let { ModelSelection(it).withRememberedSpeed() }
        val (target, source) =
            when {
                remembered != null -> remembered to "session"
                configured != null -> configured to "agent"
                fallback != null -> fallback to "server-default"
                else -> null to "unchanged"
            }
        val switched = target != null && target != composer.selectedModel
        if (target != null && switched) {
            val option = target.option
            val dropped =
                composer.attachments
                    .filterNot { !it.isInline || option.acceptsAttachmentKind(it.kind) }
            dropped.forEach { attachmentRevisions.remove(it.id) }
            updateComposer {
                it.copy(
                    selectedMode = match.id,
                    selectedModel = target,
                    selectedVariant = target.selectedVariant,
                    attachments =
                        it.attachments.filter { attachment ->
                            !attachment.isInline || option.acceptsAttachmentKind(attachment.kind)
                        },
                    modelNotice = null,
                )
            }
            discardStoredAttachments(dropped)
        } else {
            updateComposer { it.copy(selectedMode = match.id) }
        }
        logI(
            "agent.model.select agent=${match.id} source=$source switched=${if (switched) 1 else 0}" +
                (target?.let { " provider=${it.option.providerId} model=${it.wireModelId}" } ?: ""),
        )
        persistCurrentSelection(updatePreference = false)
    }

    fun selectVariant(variant: String) {
        updateComposer { composer ->
            if (variant == ModelSelection.DefaultVariantLabel) {
                return@updateComposer composer.copy(
                    selectedModel = composer.selectedModel?.copy(selectedVariant = null),
                    selectedVariant = null,
                )
            }
            val selectedModel = composer.selectedModel ?: return@updateComposer composer
            if (variant !in selectedModel.option.variants) return@updateComposer composer
            composer.copy(
                selectedModel = selectedModel.copy(selectedVariant = variant),
                selectedVariant = variant,
            )
        }
        rememberAgentPick()
        persistCurrentSelection(updatePreference = true)
    }

    /**
     * Done in Model options: applies the reasoning effort and, for a model with a Fast speed,
     * the speed together. The speed is remembered per model on this Connection Profile; effort
     * stays with the session.
     */
    fun applyModelOptions(
        variant: String,
        fast: Boolean,
    ) {
        val selected =
            _state.value.composer.selectedModel ?: run {
                logI("model.speed skipped reason=no-model")
                return
            }
        val option = selected.option
        val speed = if (fast) option.fastSpeed else null
        if (fast && speed == null) logI("model.speed skipped provider=${option.providerId} model=${option.modelId} reason=unsupported")
        val speedChanged = speed != selected.speed && (speed != null || selected.speed != null)
        selectVariant(variant)
        if (!speedChanged) return
        updateComposer { composer ->
            val current = composer.selectedModel ?: return@updateComposer composer
            composer.copy(selectedModel = current.copy(speed = speed))
        }
        rememberAgentPick()
        persistCurrentSelection(updatePreference = true)
        val profileId = preferencesProfileId
        logI("model.speed start provider=${option.providerId} model=${option.modelId} speed=${speed?.id ?: "standard"}")
        if (profileId == null) {
            logI("model.speed skipped provider=${option.providerId} model=${option.modelId} reason=no-profile")
            return
        }
        scope.launch {
            try {
                withContext(ioDispatcher) { modelPreferencesStore.update(profileId) { ModelPreferenceEdits.setSpeed(it, option, speed) } }
                logI("model.speed success provider=${option.providerId} model=${option.modelId} speed=${speed?.id ?: "standard"}")
            } catch (cancellation: CancellationException) {
                logI("model.speed cancelled provider=${option.providerId} model=${option.modelId}")
                throw cancellation
            } catch (error: Exception) {
                DiagnosticLog.warning(
                    DiagnosticLogArea.Chat,
                    "model.speed failed provider=${option.providerId} model=${option.modelId}",
                    error,
                )
            }
        }
    }

    /** Stars or unstars [option] on this Connection Profile. */
    fun toggleFavorite(option: ModelSelectionOption) {
        val starring = !_state.value.composer.modelPreferences.isFavorite(option)
        val action = if (starring) "add" else "remove"
        editModelPreferences(
            event = "model.favorite",
            detail = "action=$action provider=${option.providerId} model=${option.modelId}",
        ) { ModelPreferenceEdits.toggleFavorite(it, option) }
    }

    /** Manage models: shows or hides one model in the picker. */
    fun setModelVisible(
        option: ModelSelectionOption,
        visible: Boolean,
    ) {
        editModelPreferences(
            event = "model.visibility",
            detail =
                "provider=${option.providerId} model=${option.modelId} visible=${if (visible) 1 else 0} " +
                    "default=${if (option.hiddenByDefault) "hidden" else "shown"}",
        ) { ModelPreferenceEdits.setVisible(it, option, visible) }
    }

    /** Manage models: Show all, Hide all or Reset to default for one provider. */
    fun setProviderVisibility(
        providerId: String,
        action: ProviderVisibilityAction,
    ) {
        val models = _state.value.composer.modelOptions.filter { it.providerId == providerId }
        if (models.isEmpty()) {
            logI("model.visibility skipped provider=$providerId action=${action.logValue} reason=no-models")
            return
        }
        editModelPreferences(
            event = "model.visibility",
            detail = "provider=$providerId action=${action.logValue} models=${models.size}",
        ) { ModelPreferenceEdits.setProvider(it, models, action) }
    }

    private fun editModelPreferences(
        event: String,
        detail: String,
        transform: (ModelPreferences) -> ModelPreferences,
    ) {
        val profileId =
            preferencesProfileId ?: run {
                logI("$event skipped $detail reason=no-profile")
                return
            }
        logI("$event start $detail")
        // Shown at once; the store's answer replaces it.
        updateComposer { it.copy(modelPreferences = transform(it.modelPreferences)) }
        scope.launch {
            try {
                withContext(ioDispatcher) { modelPreferencesStore.update(profileId, transform) }
                logI("$event success $detail")
            } catch (cancellation: CancellationException) {
                logI("$event cancelled $detail")
                throw cancellation
            } catch (error: Exception) {
                DiagnosticLog.warning(DiagnosticLogArea.Chat, "$event failed $detail", error)
            }
        }
    }

    /** Follows the bound profile's preferences; a rebind to another profile starts from empty. */
    private fun observeModelPreferences() {
        // Stored profiles always carry an id (the profile catalog assigns one on save and on the
        // legacy migration), so preferences key on it alone and profile removal clears them.
        // Without one the picker still works; edits log `skipped reason=no-profile`.
        val profileId = chatIdentity()?.profileId?.takeIf { it.isNotBlank() }
        if (profileId == preferencesProfileId && preferencesJob?.isActive == true) return
        preferencesJob?.cancel()
        preferencesProfileId = profileId
        if (profileId == null) {
            updateComposer { it.copy(modelPreferences = ModelPreferences()) }
            return
        }
        preferencesJob =
            scope.launch {
                try {
                    modelPreferencesStore.preferences(profileId).collect { preferences ->
                        if (preferencesProfileId != profileId) return@collect
                        updateComposer { it.copy(modelPreferences = preferences) }
                    }
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    DiagnosticLog.warning(DiagnosticLogArea.Chat, "model preferences read failed", error)
                }
            }
    }

    /** The current pick belongs to the current agent for the rest of this session. */
    private fun rememberAgentPick() {
        val composer = _state.value.composer
        composer.selectedModel?.let { agentPicks[composer.selectedMode] = it }
    }

    /** [agentId]'s configured model when the catalog lists it, with its variant if the model has it. */
    private fun agentModelSelection(
        agentId: String,
        catalog: ModelSelectionCatalog,
    ): ModelSelection? {
        val ref: AgentModelRef =
            _state.value.composer.selectableAgents
                .firstOrNull { it.id.equals(agentId, ignoreCase = true) }
                ?.model ?: return null
        val selection = catalog.selection(ref.providerId, ref.modelId, ref.variant)
        if (selection == null) {
            logI("agent.model.select unavailable agent=$agentId provider=${ref.providerId} model=${ref.modelId}")
            return null
        }
        return if (selection.speed == null) selection.withRememberedSpeed() else selection
    }

    /** A model chosen for the user, not by them, runs at the speed they last chose for it. */
    private fun ModelSelection.withRememberedSpeed(): ModelSelection =
        copy(speed = speed ?: _state.value.composer.modelPreferences.speed(option))

    fun restoreComposerText(text: String) {
        draftRevision += 1
        updateComposer {
            it.copy(
                text = text,
                agentMentions = emptyList(),
                fileMentions = emptyList(),
                skillMentions = emptyList(),
                cursor = text.length,
                selectionRevision = it.selectionRevision + 1,
            )
        }
        schedulePersistDraft()
    }

    /** Sets the composer's Send while working mode, as View options chose it (#1250). No notice. */
    fun applyFollowUpDelivery(mode: FollowUpDelivery) {
        if (_state.value.composer.followUpDelivery == mode) return
        updateComposer { it.copy(followUpDelivery = mode) }
    }

    fun toggleFollowUp(): FollowUpDelivery {
        val next =
            _state.value.composer.followUpDelivery
                .toggled()
        updateComposer { it.copy(followUpDelivery = next) }
        _state.update { it.copy(followUpNotice = next.switchedSnackbar) }
        scope.launch {
            delay(2_200)
            _state.update { current ->
                if (current.followUpNotice == next.switchedSnackbar) {
                    current.copy(followUpNotice = null)
                } else {
                    current
                }
            }
        }
        return next
    }

    fun sendPrompt(
        sessionId: String,
        worktree: String,
        onOptimisticRows: suspend (List<SessionChatMessageItem>) -> Unit,
        onSendAccepted: suspend () -> Unit,
        /**
         * [error] is the failure text. [appCaused] marks a failure the app caused (shown as a
         * notice); otherwise it is the server or transport error, shown on the timeline.
         */
        onSendFailed: (optimisticId: String, error: UiText, appCaused: Boolean) -> Unit,
        isSessionBusy: Boolean,
        supportsFollowUp: Boolean,
        commandKeepsClientMessageId: Boolean = false,
        holdUntil: suspend () -> Boolean = { true },
        serverAlreadyAccepted: () -> Boolean = { false },
        beforePrompt: suspend () -> Unit = {},
        /** A New session draft's first prompt: it runs on the connection the draft's create used. */
        firstSend: PinnedFirstSend? = null,
    ): Boolean {
        if (ComposerShellCommand.isShellMode(_state.value.composer.text)) {
            return runShellCommand(
                sessionId = sessionId,
                worktree = worktree,
                isSessionBusy = isSessionBusy,
                supportsFollowUp = supportsFollowUp,
                firstSend = firstSend,
            )
        }
        val composer = _state.value.composer
        val submittedText = composer.text
        val submittedMentions = composer.agentMentions
        val submittedFileMentions = composer.fileMentions
        val submittedSkillMentions = composer.skillMentions
        val trimmed =
            ComposerMentionRouting.trimForSend(
                composer.text,
                composer.agentMentions,
                composer.fileMentions,
                composer.skillMentions,
            )
        val prompt = trimmed.text
        val mentionsForSend = trimmed.agentMentions
        val filesForSend = trimmed.fileMentions
        val skillsForSend = withLeadingSkill(prompt, trimmed.skillMentions, _state.value.serverCommands)
        val attachments = composer.attachments
        val submittedDraftRevision = draftRevision
        val submittedAttachmentRevisions =
            attachments
                .mapNotNull { attachment ->
                    attachmentRevisions[attachment.id]?.let { attachment.id to it }
                }.toMap()
        val selectedModel = composer.selectedModel ?: return false
        if (OptimisticSessionCreate.isPlaceholder(sessionId)) return false
        if ((prompt.isEmpty() && attachments.isEmpty()) || _state.value.isSending || !composer.isModelSelectionReady) return false
        if (composer.hasPendingUploads) return false

        val collapsedDisplay =
            CommandInvocationCollapser.collapseSkillMentions(prompt, skillsForSend)
                ?: CommandInvocationCollapser.collapse(
                    text = prompt,
                    commands = _state.value.serverCommands,
                )
        val displayText = collapsedDisplay?.text ?: prompt
        val intent =
            ComposerSubmitRouting.resolve(
                text = prompt,
                commands = _state.value.serverCommands,
            )
        // The echo of a send that carries its id comes back under it. v2 commands take
        // no id, so their row keeps a local id and retires on text instead.
        val messageId =
            ClientMessageId.next().takeIf {
                intent !is ComposerSubmitIntent.ServerCommand || commandKeepsClientMessageId
            }
        launchSend(firstSend) {
            val display =
                withContext(ioDispatcher) {
                    messageRepository.prepareOptimisticUserMessage(
                        id = messageId ?: "pending-${UUID.randomUUID()}",
                        text = displayText,
                        attachments = attachments,
                    )
                }
            // Keep collapsed slash tokens as plain text so `[/name]` can use
            // syntax-type highlight instead of markdown paint.
            val optimisticMarkdown = display.renderedMarkdown.takeUnless { collapsedDisplay != null }
            val enriched =
                attachments.map(AttachmentPresentationMapper::toItem).let { attachmentItems ->
                    listOf(
                        SessionChatMessageItem(
                            id = display.id,
                            role = dev.opencode.mobile.domain.message.MessageRole.User,
                            text = display.text,
                            metadataLabel = composerMetadataLabel(composer),
                            sentAtEpochMs = System.currentTimeMillis(),
                            pendingDelivery =
                                composer.followUpDelivery.takeIf { supportsFollowUp && isSessionBusy },
                            isPending = true,
                            isStreaming = false,
                            renderedMarkdown = optimisticMarkdown,
                            attachments = attachmentItems,
                            blocks =
                                SessionChatTimelineBlocks.attachLimitedTextMarkdown(
                                    blocks =
                                        SessionChatTimelineBlocks.limitUserText(
                                            role = dev.opencode.mobile.domain.message.MessageRole.User,
                                            blocks =
                                                buildList {
                                                    if (display.text.isNotBlank()) {
                                                        add(
                                                            SessionChatTimelineBlock.Text(
                                                                blockID = PresentationBlockId.messageFallback(display.id),
                                                                text = display.text,
                                                                renderedMarkdown = optimisticMarkdown,
                                                            ),
                                                        )
                                                    }
                                                    addAll(SessionChatTimelineBlocks.attachmentBlocks(attachmentItems))
                                                },
                                        ),
                                    // The optimistic document is parsed from the same shown part (#1043).
                                    document = optimisticMarkdown,
                                    messageText = display.text,
                                ),
                        ),
                    )
                }
            clearAcceptedSubmission(
                textRevision = submittedDraftRevision,
                submittedAttachmentRevisions = submittedAttachmentRevisions,
            )
            _state.update {
                it.copy(
                    isSending = true,
                    sendProgressPercent = 0,
                    errorMessage = null,
                )
            }
            // A `/goal` kickoff without attachments, or a goal control, gets no user message to retire the bubble.
            val showsEcho =
                (intent as? ComposerSubmitIntent.ServerCommand)?.let { command ->
                    SessionGoalCommandEcho.shows(
                        command = command.command,
                        arguments = command.arguments,
                        carriesPromptParts = attachments.isNotEmpty() || skillsForSend.isNotEmpty(),
                    )
                } ?: true
            onOptimisticRows(if (showsEcho) enriched else emptyList())
            try {
                if (!holdUntil()) {
                    restoreFailedSubmission(
                        textRevision = submittedDraftRevision,
                        submittedText = submittedText,
                        submittedMentions = submittedMentions,
                        submittedFileMentions = submittedFileMentions,
                        submittedSkillMentions = submittedSkillMentions,
                        submittedAttachments = attachments,
                        submittedAttachmentRevisions = submittedAttachmentRevisions,
                    )
                    _state.update { it.copy(isSending = false, sendProgressPercent = null) }
                    firstSend?.settleFailed(sendJobActive = isActive)
                    onSendFailed(display.id, PENDING_SEND_TIMEOUT_ERROR, false)
                    return@launchSend
                }
                val hasAttachments = attachments.isNotEmpty()
                val progress =
                    PromptSendProgressReporter { sent, total ->
                        applySendProgress(sent = sent, total = total, hasAttachments = hasAttachments)
                    }
                withContext(NonCancellable + progress) {
                    suspend fun sendPrompt(
                        text: String,
                        skillMentions: List<SkillMention>,
                        mentions: List<dev.opencode.mobile.domain.agent.AgentMention>,
                        fileMentions: List<FileMention>,
                    ) {
                        beforePrompt()

                        suspend fun send(delivery: FollowUpDelivery) {
                            messageRepository.sendPromptAsync(
                                sessionId = sessionId,
                                options =
                                    PromptSendOptions(
                                        text = text,
                                        attachments = attachments,
                                        model =
                                            PromptModelSelection(
                                                selectedModel.option.providerId,
                                                selectedModel.wireModelId,
                                            ),
                                        variant = composer.selectedVariant,
                                        mode = composer.selectedMode,
                                        agentMentions = mentions,
                                        fileMentions = fileMentions,
                                        worktree = worktree,
                                        skillMentions = skillMentions,
                                        delivery = delivery,
                                        messageId = messageId,
                                    ),
                                directory = worktree,
                            )
                        }
                        try {
                            send(composer.followUpDelivery)
                        } catch (busy: CancellationException) {
                            throw busy
                        } catch (busy: Throwable) {
                            if (
                                supportsFollowUp &&
                                composer.followUpDelivery != FollowUpDelivery.Queue &&
                                isSessionBusy(busy)
                            ) {
                                send(FollowUpDelivery.Queue)
                            } else {
                                throw busy
                            }
                        }
                        if (mentions.isNotEmpty() || fileMentions.isNotEmpty() || skillMentions.isNotEmpty()) {
                            logI(
                                "prompt send agentParts=${mentions.size} fileParts=${fileMentions.size} " +
                                    "skillParts=${skillMentions.size}",
                            )
                        }
                    }
                    when (intent) {
                        is ComposerSubmitIntent.ServerCommand ->
                            commandRepository.runCommand(
                                sessionId = sessionId,
                                options =
                                    CommandRunOptions(
                                        command = intent.command,
                                        arguments = intent.arguments,
                                        attachments = attachments,
                                        model =
                                            PromptModelSelection(
                                                selectedModel.option.providerId,
                                                selectedModel.wireModelId,
                                            ),
                                        variant = composer.selectedVariant,
                                        mode = composer.selectedMode,
                                        delivery = composer.followUpDelivery,
                                        skillIds =
                                            ComposerMentionRouting
                                                .skillParts(prompt, skillsForSend)
                                                .map { it.skillId }
                                                .distinct(),
                                        messageId = messageId,
                                    ),
                                directory = worktree,
                            )
                        is ComposerSubmitIntent.Prompt ->
                            sendPrompt(
                                text = intent.text,
                                skillMentions = skillsForSend,
                                mentions = mentionsForSend,
                                fileMentions = filesForSend,
                            )
                    }
                    persistCurrentSelection(updatePreference = false)
                    _state.update { it.copy(sendProgressPercent = null) }
                    firstSend?.onDelivered?.invoke()
                    onSendAccepted()
                    discardStoredAttachments(attachments)
                }
            } catch (throwable: Throwable) {
                if (throwable is CancellationException && !(isActive && firstSend?.connectionLost?.invoke() == true)) {
                    throw throwable
                }
                if (isTransportFailure(throwable) && serverAlreadyAccepted()) {
                    logI("sendPrompt transport error ignored; server already accepted the send")
                    withContext(NonCancellable) {
                        persistCurrentSelection(updatePreference = false)
                        _state.update { it.copy(sendProgressPercent = null) }
                        firstSend?.onDelivered?.invoke()
                        onSendAccepted()
                        discardStoredAttachments(attachments)
                    }
                    return@launchSend
                }
                logSendFailure(throwable)
                restoreFailedSubmission(
                    textRevision = submittedDraftRevision,
                    submittedText = submittedText,
                    submittedMentions = submittedMentions,
                    submittedFileMentions = submittedFileMentions,
                    submittedSkillMentions = submittedSkillMentions,
                    submittedAttachments = attachments,
                    submittedAttachmentRevisions = submittedAttachmentRevisions,
                )
                _state.update { it.copy(isSending = false, sendProgressPercent = null) }
                firstSend?.settleFailed(sendJobActive = isActive)
                val revertFailure = (throwable as? SessionChatRevertCommitFailure)?.text
                onSendFailed(display.id, revertFailure ?: errorMessage(throwable), revertFailure != null)
            }
        }
        return true
    }

    /**
     * Runs a shell-mode draft (`!command`) instead of sending a prompt, like the TUI and web app.
     * The output arrives through the session's shell or message events, so there is no optimistic
     * row and no send progress: the server answers only when the command ends, and the composer stays
     * free meanwhile. Attachments stay in the composer because a command cannot carry them. A
     * failure restores the draft (unless it was edited since) and shows the error the way a
     * failed prompt does.
     */
    private fun runShellCommand(
        sessionId: String,
        worktree: String,
        isSessionBusy: Boolean,
        supportsFollowUp: Boolean,
        firstSend: PinnedFirstSend? = null,
    ): Boolean {
        val composer = _state.value.composer
        val command = ComposerShellCommand.command(composer.text) ?: return false
        if (OptimisticSessionCreate.isPlaceholder(sessionId)) return false
        if (_state.value.isSending || !composer.isModelSelectionReady) return false
        // Like the TUI and web app, a command runs now or not at all; it cannot wait in the queue.
        if (supportsFollowUp && isSessionBusy && composer.followUpDelivery == FollowUpDelivery.Queue) {
            _state.update { it.copy(errorMessage = SHELL_CANNOT_QUEUE_ERROR) }
            return false
        }
        val submittedText = composer.text
        val submittedMentions = composer.agentMentions
        val submittedFileMentions = composer.fileMentions
        val submittedSkillMentions = composer.skillMentions
        val submittedDraftRevision = draftRevision
        val options =
            ShellCommandOptions(
                command = command,
                agent = composer.selectedMode,
                model =
                    composer.selectedModel?.let {
                        PromptModelSelection(it.option.providerId, it.wireModelId)
                    },
            )
        clearAcceptedSubmission(textRevision = submittedDraftRevision, submittedAttachmentRevisions = emptyMap())
        _state.update { it.copy(errorMessage = null) }
        launchSend(firstSend) {
            try {
                withContext(NonCancellable) {
                    messageRepository.runShellCommand(sessionId = sessionId, options = options, directory = worktree)
                    firstSend?.onDelivered?.invoke()
                }
                logI("shell command accepted session=$sessionId")
            } catch (throwable: Throwable) {
                if (throwable is CancellationException && !(isActive && firstSend?.connectionLost?.invoke() == true)) {
                    throw throwable
                }
                firstSend?.settleFailed(sendJobActive = isActive)
                DiagnosticLog.error(DiagnosticLogArea.Chat, "runShellCommand failed", throwable)
                restoreFailedSubmission(
                    textRevision = submittedDraftRevision,
                    submittedText = submittedText,
                    submittedMentions = submittedMentions,
                    submittedFileMentions = submittedFileMentions,
                    submittedSkillMentions = submittedSkillMentions,
                    submittedAttachments = emptyList(),
                    submittedAttachmentRevisions = emptyMap(),
                )
                _state.update { it.copy(errorMessage = errorMessage(throwable)) }
            }
        }
        return true
    }

    /** A first send's draft comes back if its job ends unsettled, even cancelled before its body ran. */
    private fun launchSend(
        firstSend: PinnedFirstSend?,
        block: suspend CoroutineScope.() -> Unit,
    ) {
        val job = scope.launch(firstSend?.context ?: EmptyCoroutineContext, block = block)
        if (firstSend != null) job.invokeOnCompletion { firstSend.onKept() }
    }

    /** Leaves shell mode by dropping the leading `!`; the rest of the draft stays. */
    fun exitShellMode() {
        val composer = _state.value.composer
        if (!ComposerShellCommand.isShellMode(composer.text)) return
        updateComposerText(
            text = ComposerShellCommand.exitShellMode(composer.text),
            cursor = (composer.cursor - 1).coerceAtLeast(0),
        )
    }

    private fun clearAcceptedSubmission(
        textRevision: Int,
        submittedAttachmentRevisions: Map<String, Int>,
    ) {
        _state.update { state ->
            val keptAttachments =
                state.composer.attachments.filterNot { current ->
                    val submittedRevision = submittedAttachmentRevisions[current.id] ?: return@filterNot false
                    attachmentRevisions[current.id] == submittedRevision
                }
            submittedAttachmentRevisions.forEach { (id, revision) ->
                if (attachmentRevisions[id] == revision) {
                    attachmentRevisions.remove(id)
                }
            }
            val clearedText = if (draftRevision == textRevision) "" else state.composer.text
            val clearedMentions = if (draftRevision == textRevision) emptyList() else state.composer.agentMentions
            val clearedFiles = if (draftRevision == textRevision) emptyList() else state.composer.fileMentions
            val clearedSkills = if (draftRevision == textRevision) emptyList() else state.composer.skillMentions
            val clearedCursor = if (draftRevision == textRevision) 0 else state.composer.cursor
            state
                .copy(
                    composer =
                        state.composer.copy(
                            text = clearedText,
                            attachments = keptAttachments,
                            agentMentions = clearedMentions,
                            fileMentions = clearedFiles,
                            skillMentions = clearedSkills,
                            cursor = clearedCursor,
                            selectionRevision = state.composer.selectionRevision + 1,
                        ),
                ).withComposerSuggestions(
                    text = clearedText,
                    cursor = clearedCursor,
                    mentions = clearedMentions,
                    fileMentions = clearedFiles,
                    skillMentions = clearedSkills,
                )
        }
        persistDraftJob?.cancel()
        scope.launch { persistDraft(boundSessionId, boundWorktree, currentDraft(), chatIdentity()) }
    }

    private fun restoreFailedSubmission(
        textRevision: Int,
        submittedText: String,
        submittedMentions: List<dev.opencode.mobile.domain.agent.AgentMention>,
        submittedFileMentions: List<FileMention>,
        submittedSkillMentions: List<SkillMention>,
        submittedAttachments: List<Attachment>,
        submittedAttachmentRevisions: Map<String, Int>,
    ) {
        submittedAttachmentRevisions.forEach { (id, revision) ->
            if (attachmentRevisions[id] == null) {
                attachmentRevisions[id] = revision
            }
        }
        _state.update { state ->
            val restoreText = draftRevision == textRevision
            val text = if (restoreText) submittedText else state.composer.text
            val mentions = if (restoreText) submittedMentions else state.composer.agentMentions
            val files = if (restoreText) submittedFileMentions else state.composer.fileMentions
            val skills = if (restoreText) submittedSkillMentions else state.composer.skillMentions
            val cursor = if (restoreText) submittedText.length else state.composer.cursor
            val currentIds =
                state.composer.attachments
                    .map { it.id }
                    .toSet()
            val restoredAttachments =
                submittedAttachments.filter { it.id !in currentIds } + state.composer.attachments
            state
                .copy(
                    composer =
                        state.composer.copy(
                            text = text,
                            attachments = restoredAttachments,
                            agentMentions = mentions,
                            fileMentions = files,
                            skillMentions = skills,
                            cursor = cursor,
                            selectionRevision = state.composer.selectionRevision + 1,
                        ),
                ).withComposerSuggestions(
                    text = text,
                    cursor = cursor,
                    mentions = mentions,
                    fileMentions = files,
                    skillMentions = skills,
                )
        }
        persistDraftJob?.cancel()
        scope.launch { persistDraft(boundSessionId, boundWorktree, currentDraft(), chatIdentity()) }
    }

    fun flushDraft() {
        persistDraftJob?.cancel()
        persistDraftJob = null
        val sessionId = boundSessionId
        val worktree = boundWorktree
        if (sessionId == null || worktree == null) return
        val snapshot = currentDraft()
        if (OptimisticSessionCreate.isPlaceholder(sessionId)) return
        val identity = chatIdentity() ?: return
        // The screen is closing, so its scope is gone: the store finishes this write on its own.
        composerDraftStore.saveDetached(identity, worktree, sessionId, snapshot)
    }

    fun clearSending() {
        _state.update { it.copy(isSending = false, sendProgressPercent = null) }
    }

    private fun discardStoredAttachments(attachments: Collection<Attachment>) {
        attachments.forEach { AttachmentLimits.discard(it.localPath) }
    }

    private fun applySendProgress(
        sent: Long,
        total: Long,
        hasAttachments: Boolean,
    ) {
        if (!PromptSendProgress.shouldShow(total, hasAttachments)) return
        val percent = PromptSendProgress.percent(sent, total)
        val current = _state.value.sendProgressPercent
        if (current == percent) return
        _state.update { it.copy(sendProgressPercent = percent) }
    }

    fun clearTransientErrors() {
        _state.update { it.copy(errorMessage = null, abortErrorMessage = null) }
    }

    fun abort(onFinished: (success: Boolean) -> Unit = {}) {
        val sessionId = boundSessionId
        if (sessionId == null) {
            logW("abort skipped unbound")
            onFinished(false)
            return
        }
        val worktree = boundWorktree
        val extraIds = latestTimelineState?.knownChildSessionIds().orEmpty() - sessionId
        logI("abort start session=$sessionId children=${extraIds.joinToString(",")}")
        scope.launch {
            _state.update { it.copy(isAborting = true, abortErrorMessage = null) }
            val parentResult =
                runCatching {
                    sessionRepository.abortSession(sessionId, directory = worktree)
                }
            extraIds.forEach { childId ->
                runCatching {
                    sessionRepository.abortSession(childId, directory = worktree)
                }.onFailure { throwable ->
                    logW("abort child failed session=$sessionId child=$childId ${DiagnosticLogCause.summarize(throwable)}")
                }
            }
            parentResult
                .onFailure { throwable ->
                    logW("abort failed session=$sessionId ${DiagnosticLogCause.summarize(throwable)}")
                    if (boundSessionId == sessionId && boundWorktree == worktree) {
                        _state.update {
                            it.copy(
                                isAborting = false,
                                abortErrorMessage = errorMessage(throwable),
                            )
                        }
                    }
                    onFinished(false)
                }.onSuccess {
                    logI("abort success session=$sessionId")
                    if (boundSessionId == sessionId && boundWorktree == worktree) {
                        _state.update { it.copy(isAborting = false, abortErrorMessage = null) }
                    }
                    onFinished(true)
                }
        }
    }

    private fun currentDraft(): ComposerDraft {
        val composer = _state.value.composer
        return ComposerDraft(
            text = composer.text,
            agentMentions = composer.agentMentions,
            fileMentions = composer.fileMentions,
            skillMentions = composer.skillMentions,
        )
    }

    private fun applyDraft(draft: ComposerDraft) {
        _state.update { state ->
            state
                .copy(
                    composer =
                        state.composer.copy(
                            text = draft.text,
                            agentMentions = draft.agentMentions,
                            fileMentions = draft.fileMentions,
                            skillMentions = draft.skillMentions,
                            cursor = draft.text.length,
                            selectionRevision = state.composer.selectionRevision + 1,
                        ),
                ).withComposerSuggestions(
                    text = draft.text,
                    cursor = draft.text.length,
                    mentions = draft.agentMentions,
                    fileMentions = draft.fileMentions,
                    skillMentions = draft.skillMentions,
                )
        }
    }

    private fun applyOrLoadDraft(preserve: ComposerDraft?) {
        val sessionId = boundSessionId ?: return
        val worktree = boundWorktree ?: return
        if (OptimisticSessionCreate.isPlaceholder(sessionId)) return
        if (preserve != null && preserve.text.isNotBlank()) {
            applyDraft(preserve)
            draftRevision += 1
            schedulePersistDraft()
            return
        }
        val generation = ++draftLoadGeneration
        val identity = chatIdentity() ?: return
        scope.launch {
            val loaded =
                runCatching {
                    withContext(ioDispatcher) {
                        composerDraftStore.load(identity, worktree, sessionId)
                    }
                }.onFailure {
                    logW("loadComposerDraft failed ${DiagnosticLogCause.summarize(it)}")
                }.getOrNull()
            if (generation != draftLoadGeneration) return@launch
            if (draftRevision != 0) return@launch
            if (loaded != null && loaded.text.isNotBlank()) {
                applyDraft(loaded)
            }
        }
    }

    private fun schedulePersistDraft() {
        val sessionId = boundSessionId
        val worktree = boundWorktree
        if (sessionId == null || worktree == null) return
        val identity = chatIdentity()
        persistDraftJob?.cancel()
        persistDraftJob =
            scope.launch {
                delay(DRAFT_PERSIST_DEBOUNCE_MS)
                persistDraft(sessionId, worktree, currentDraft(), identity)
            }
    }

    private suspend fun persistDraft(
        sessionId: String?,
        worktree: String?,
        draft: ComposerDraft,
        identity: ModelSelectionConnectionIdentity?,
    ) {
        if (sessionId == null || worktree == null || identity == null) return
        if (OptimisticSessionCreate.isPlaceholder(sessionId)) return
        try {
            withContext(ioDispatcher) {
                if (draft.text.isBlank()) {
                    composerDraftStore.delete(identity, worktree, sessionId)
                } else {
                    composerDraftStore.save(identity, worktree, sessionId, draft)
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            logW("saveComposerDraft failed ${DiagnosticLogCause.summarize(error)}")
        }
    }

    private fun currentIdentity(): ModelSelectionConnectionIdentity? {
        val profile = connectionSessionCoordinator.currentProfile() ?: return null
        return profile.modelSelectionIdentity()
    }

    /** The bound connection; a chat bound before any profile loaded takes the first one it sees. */
    private fun chatIdentity(): ModelSelectionConnectionIdentity? = boundIdentity ?: currentIdentity()?.also { boundIdentity = it }

    private fun loadCachedSelection() {
        val sessionId = boundSessionId ?: return
        val worktree = boundWorktree ?: return
        val profile =
            connectionSessionCoordinator.currentProfile() ?: run {
                initialSelectionState = InitialSelectionState.WaitingForInputs
                applyInitialSelectionIfReady()
                return
            }
        val identity = profile.modelSelectionIdentity()
        // A draft has no saved session selection: its own pick lives in memory.
        val isDraft = OptimisticSessionCreate.isPlaceholder(sessionId)
        val draftPick = draftSelection
        scope.launch {
            val loaded =
                withContext(ioDispatcher) {
                    val session =
                        if (isDraft) {
                            Result.success(draftPick)
                        } else {
                            runCatching {
                                sessionModelSelectionStore.loadSession(identity, worktree, sessionId)
                            }
                        }
                    val preference =
                        runCatching {
                            sessionModelSelectionStore.loadNewSessionPreference(identity, worktree)
                        }
                    session.exceptionOrNull()?.let { logW("loadSessionSelection failed ${DiagnosticLogCause.summarize(it)}") }
                    preference.exceptionOrNull()?.let {
                        logW(
                            "loadNewSessionPreference failed ${DiagnosticLogCause.summarize(it)}",
                        )
                    }
                    LoadedSelections(
                        session = session.getOrNull(),
                        preference = preference.getOrNull(),
                        hadStorageFailure = session.isFailure || preference.isFailure,
                    )
                }
            if (!isCurrentBinding(sessionId, worktree)) return@launch
            // The in-memory selection is newer when its write is still in flight or failed.
            val remembered = if (isDraft) null else modelCatalogStore.lastSelection(worktree, sessionId)
            cachedSelection =
                listOfNotNull(loaded.session, remembered).maxByOrNull { it.savedAtEpochMs ?: Long.MIN_VALUE }
            newSessionPreference = loaded.preference
            initialSelectionState =
                if (loaded.hadStorageFailure) InitialSelectionState.WaitingForFallback else InitialSelectionState.WaitingForInputs
            applyInitialSelectionIfReady()
        }
    }

    private fun persistCurrentSelection(updatePreference: Boolean) {
        val sessionId = boundSessionId ?: return
        val worktree = boundWorktree ?: return
        val identity = chatIdentity() ?: return
        val selected = _state.value.composer.selectedModel ?: return
        val variant = _state.value.composer.selectedVariant
        val timestamp = maxOf(System.currentTimeMillis(), lastSelectionTimestamp + 1)
        lastSelectionTimestamp = timestamp
        // Only user picks and sends persist while the selection is provisional.
        if (provisionalSelection) pickedDuringProvisional = true
        val selection =
            SessionModelSelection(
                providerId = selected.option.providerId,
                modelId = selected.wireModelId,
                variant = variant,
                agentId = _state.value.composer.selectedMode,
                savedAtEpochMs = timestamp,
            )
        if (OptimisticSessionCreate.isPlaceholder(sessionId)) {
            // A draft keeps its pick in memory (the screen model copies it into the draft).
            cachedSelection = selection
            if (!updatePreference) return
            scope.launch {
                runCatching {
                    withContext(ioDispatcher) { sessionModelSelectionStore.saveNewSessionPreference(identity, worktree, selection) }
                }.onFailure { logW("saveNewSessionPreference failed ${DiagnosticLogCause.summarize(it)}") }
            }
            return
        }
        modelCatalogStore.rememberSelection(worktree, sessionId, selection)
        scope.launch {
            runCatching {
                withContext(ioDispatcher) {
                    sessionModelSelectionStore.saveSession(
                        connectionIdentity = identity,
                        worktree = worktree,
                        sessionId = sessionId,
                        selection = selection,
                    )
                    if (updatePreference) {
                        sessionModelSelectionStore.saveNewSessionPreference(identity, worktree, selection)
                    }
                }
            }.onFailure { logW("saveModelSelection failed ${DiagnosticLogCause.summarize(it)}") }
            cachedSelection = selection
        }
    }

    private data class LoadedSelections(
        val session: SessionModelSelection?,
        val preference: SessionModelSelection?,
        val hadStorageFailure: Boolean,
    )

    private enum class InitialSelectionState {
        LoadingCache,
        WaitingForInputs,
        WaitingForFallback,
        Resolved,
        FailedWithFallback,
    }

    private fun staleCachedSelection(): SessionModelSelection? {
        val cached = cachedSelection ?: return null
        val isAvailable =
            _state.value.composer.modelOptions.any {
                it.providerId == cached.providerId && it.modelId == cached.modelId
            }
        return if (isAvailable) null else cached
    }

    private fun isCurrentBinding(
        sessionId: String,
        worktree: String,
    ): Boolean = boundSessionId == sessionId && boundWorktree == worktree

    private fun applyCatalog(catalog: ModelSelectionCatalog) {
        if (_state.value.composer.isFolderMissing) updateComposer { it.copy(isFolderMissing = false) }
        if (catalog.options.isEmpty()) {
            updateComposer {
                it.copy(
                    isModelSelectionReady = false,
                    modelCatalogError = SessionChatModelNotice.noneUsable,
                    modelNotice = SessionChatModelNotice.noneUsable,
                )
            }
            return
        }
        loadedCatalog = catalog
        updateComposer { it.copy(modelOptions = catalog.options, modelCatalogError = null) }
        revalidateSelection(catalog)
        applyInitialSelectionIfReady()
    }

    /** A refreshed catalog that dropped the selected model falls back like a stale remembered one. */
    private fun revalidateSelection(catalog: ModelSelectionCatalog) {
        val selected = _state.value.composer.selectedModel ?: return
        val refreshed = catalog.option(selected.option.providerId, selected.option.modelId)
        // A speed the refreshed model no longer offers falls back to its standard speed.
        val refreshedSpeed = selected.speed?.let { speed -> refreshed?.speeds?.firstOrNull { it.id == speed.id } }
        if (refreshed == selected.option && refreshedSpeed == selected.speed) return
        val option = refreshed ?: catalog.serverDefault ?: catalog.options.first()
        val variant = resolvedVariant(_state.value.composer.selectedVariant, option)
        // Uploaded files go to the server as files, so any model takes them (as [selectModel]).
        val dropped =
            _state.value.composer.attachments
                .filterNot { !it.isInline || option.acceptsAttachmentKind(it.kind) }
        dropped.forEach { attachmentRevisions.remove(it.id) }
        updateComposer { composer ->
            composer.copy(
                selectedModel = ModelSelection(option, variant, if (refreshed != null) refreshedSpeed else null),
                selectedVariant = variant,
                attachments = composer.attachments.filter { !it.isInline || option.acceptsAttachmentKind(it.kind) },
                modelNotice =
                    if (refreshed == null) {
                        SessionChatModelNotice.modelUnavailable(option.modelLabel)
                    } else {
                        composer.modelNotice
                    },
            )
        }
        discardStoredAttachments(dropped)
        if (refreshed == null) logI("modelSelection unavailable after refresh; using ${option.modelLabel}")
    }

    private fun resolvedVariant(
        remembered: String?,
        option: ModelSelectionOption,
    ): String? = remembered?.takeIf { it.isNotBlank() && it in option.variants }

    /** Like [TimelineProjector.metadataLabel]: the view adds the sent time in the current locale. */
    private fun composerMetadataLabel(composer: SessionChatComposerState): String =
        listOfNotNull(
            composer.selectedModeLabel,
            composer.selectedModel?.modelLabel,
            composer.selectedVariant?.let(TitleCaseIdentifier::displayName),
        ).joinToString(" · ")

    private fun applySelectableAgents(agents: List<SelectableAgent>) {
        val catalog = agents.ifEmpty { SelectableAgent.Fallback }
        updateComposer { composer ->
            composer.copy(
                selectableAgents = catalog,
                selectedMode = resolveSelectedAgentId(composer.selectedMode, catalog),
            )
        }
        applyInitialSelectionIfReady()
    }

    private fun resolveSelectedAgentId(
        current: String,
        catalog: List<SelectableAgent>,
    ): String {
        catalog.firstOrNull { it.id.equals(current, ignoreCase = true) }?.let { return it.id }
        catalog.firstOrNull { it.id.equals(SelectableAgent.DefaultId, ignoreCase = true) }?.let { return it.id }
        return catalog.first().id
    }

    private fun updateComposer(transform: (SessionChatComposerState) -> SessionChatComposerState) {
        _state.update { state ->
            val composer = transform(state.composer)
            state.copy(composer = composer).withComposerSuggestions(
                text = composer.text,
                cursor = composer.cursor,
                mentions = composer.agentMentions,
                fileMentions = composer.fileMentions,
                skillMentions = composer.skillMentions,
            )
        }
        scheduleFileSearch()
    }

    private fun SessionChatComposerRegionState.withComposerSuggestions(
        text: String,
        cursor: Int,
        mentions: List<dev.opencode.mobile.domain.agent.AgentMention> = emptyList(),
        fileMentions: List<FileMention> = emptyList(),
        skillMentions: List<SkillMention> = emptyList(),
    ): SessionChatComposerRegionState =
        when (val mode = ComposerMentionRouting.suggestionMode(text, cursor, mentions, fileMentions, skillMentions)) {
            is ComposerSuggestionMode.At -> {
                val files = if (fileSuggestionQuery == mode.query) fileSuggestions else emptyList()
                copy(
                    atSuggestionsVisible = true,
                    atSuggestions =
                        ComposerMentionRouting
                            .filterAgents(mentionableAgents, mode.query)
                            .map { it.toAtSuggestion() } + files,
                    slashSuggestionsVisible = false,
                    slashSuggestions = emptyList(),
                )
            }
            is ComposerSuggestionMode.Slash -> {
                // Commands only make sense as a leading token; v2 skills go anywhere.
                // A skill already in the draft as a span is not offered again.
                val mentioned = skillMentions.map { it.skillId }.toSet()
                val offered =
                    serverCommands.filter { command ->
                        if (command.isV2Skill) command.skillId !in mentioned else mode.isLeading
                    }
                copy(
                    slashSuggestionsVisible = true,
                    slashSuggestions =
                        ComposerSubmitRouting
                            .filterCommands(offered, mode.query)
                            .map { it.toSlashSuggestion() },
                    atSuggestionsVisible = false,
                    atSuggestions = emptyList(),
                )
            }
            ComposerSuggestionMode.None ->
                copy(
                    slashSuggestionsVisible = false,
                    slashSuggestions = emptyList(),
                    atSuggestionsVisible = false,
                    atSuggestions = emptyList(),
                )
        }

    private fun scheduleFileSearch() {
        val composer = _state.value.composer
        val mode =
            ComposerMentionRouting.suggestionMode(
                text = composer.text,
                cursor = composer.cursor,
                mentions = composer.agentMentions,
                fileMentions = composer.fileMentions,
                skillMentions = composer.skillMentions,
            )
        val query = (mode as? ComposerSuggestionMode.At)?.query
        if (query == null) {
            fileSearchJob?.cancel()
            fileSearchGeneration += 1
            if (_state.value.fileSuggestionQuery != null || _state.value.fileSuggestions.isNotEmpty()) {
                _state.update { it.copy(fileSuggestions = emptyList(), fileSuggestionQuery = null) }
            }
            return
        }
        if (query == _state.value.fileSuggestionQuery && fileSearchJob?.isActive != true) return
        val repository = projectFilesRepository ?: return
        val worktree = boundWorktree ?: return
        fileSearchJob?.cancel()
        val generation = ++fileSearchGeneration
        fileSearchJob =
            scope.launch {
                if (fileSearchDelayMs > 0) delay(fileSearchDelayMs)
                val results =
                    try {
                        withContext(ioDispatcher) { repository.findFiles(worktree, query) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        emptyList()
                    }
                if (generation != fileSearchGeneration) return@launch
                _state.update { state ->
                    val current = state.composer
                    val currentMode =
                        ComposerMentionRouting.suggestionMode(
                            text = current.text,
                            cursor = current.cursor,
                            mentions = current.agentMentions,
                            fileMentions = current.fileMentions,
                            skillMentions = current.skillMentions,
                        )
                    if (currentMode !is ComposerSuggestionMode.At || currentMode.query != query) return@update state
                    state
                        .copy(
                            fileSuggestions = results.map { it.toFileSuggestion() },
                            fileSuggestionQuery = query,
                        ).withComposerSuggestions(
                            text = current.text,
                            cursor = current.cursor,
                            mentions = current.agentMentions,
                            fileMentions = current.fileMentions,
                            skillMentions = current.skillMentions,
                        )
                }
            }
    }

    /**
     * A hand-typed leading `/name` that names a v2 skill gets a synthesised span so it is
     * admitted like a picked one. Spans that already start at offset 0 win.
     */
    private fun withLeadingSkill(
        prompt: String,
        skillMentions: List<SkillMention>,
        commands: List<ServerCommand>,
    ): List<SkillMention> {
        if (skillMentions.any { it.start == 0 }) return skillMentions
        val skill = ComposerSubmitRouting.leadingSkill(prompt, commands) ?: return skillMentions
        val skillId = skill.skillId ?: return skillMentions
        val leading =
            SkillMention(
                id = UUID.randomUUID().toString(),
                skillId = skillId,
                name = skill.name,
                start = 0,
                end = skill.name.length + 1,
            )
        return (listOf(leading) + skillMentions).sortedBy { it.start }
    }

    private fun unsupportedAttachmentRejection(rejected: List<Attachment>): AttachmentRejection {
        val kinds = rejected.map { it.kind }.toSet()
        return when (kinds) {
            setOf(AttachmentKind.Image) -> AttachmentRejection.ModelWithoutImages
            setOf(AttachmentKind.Pdf) -> AttachmentRejection.ModelWithoutPdf
            setOf(AttachmentKind.File) -> AttachmentRejection.UnsupportedType
            else -> AttachmentRejection.ModelWithoutSome
        }
    }

    private fun isTransportFailure(throwable: Throwable): Boolean =
        throwable is MessageError.Transport || throwable is CommandError.Transport

    /** Server text stays verbatim; the app's own fallbacks are keyed. */
    private fun errorMessage(throwable: Throwable): UiText =
        when (throwable) {
            is MessageError.Http -> ServerErrorMessage.text(throwable) ?: serverOrRequestFailed(throwable.message)
            is CommandError.Http -> serverOrRequestFailed(throwable.message)
            is SessionError.Http -> ServerErrorMessage.text(throwable) ?: serverOrRequestFailed(throwable.message)
            is MessageError.Transport,
            is CommandError.Transport,
            is SessionError.Transport,
            -> UiText.resource(R.string.connection_error_unreachable)
            is MessageError.Decoding,
            is CommandError.Decoding,
            is SessionError.Decoding,
            -> UiText.resource(R.string.home_session_error_unreadable_response)
            else -> throwable.message?.let(UiText::verbatim) ?: UiText.resource(R.string.home_session_error_generic)
        }

    private fun serverOrRequestFailed(message: String?): UiText =
        message?.let(UiText::verbatim) ?: UiText.resource(R.string.session_chat_activity_request_failed)

    /** The server's busy reply: its typed reason, or a command error's own "Session is busy" text. */
    private fun isSessionBusy(throwable: Throwable): Boolean =
        when (throwable) {
            is MessageError.Http, is SessionError.Http -> ServerErrorMessage.from(throwable) == ServerErrorReason.SessionBusy
            is CommandError.Http -> throwable.message == SESSION_BUSY_SERVER_MESSAGE
            is MessageError, is CommandError, is SessionError -> false
            else -> throwable.message == SESSION_BUSY_SERVER_MESSAGE
        }

    private fun logSendFailure(throwable: Throwable) {
        DiagnosticLog.error(DiagnosticLogArea.Chat, "sendPromptAsync failed", throwable)
    }

    private fun logI(message: String) {
        DiagnosticLog.info(DiagnosticLogArea.Chat, message)
    }

    private fun logW(message: String) {
        DiagnosticLog.warning(DiagnosticLogArea.Chat, message)
    }

    companion object {
        val DEFAULT_CATALOG_RETRY_DELAYS_MS = listOf(1_000L, 2_000L, 4_000L)
        private const val DRAFT_PERSIST_DEBOUNCE_MS = 300L
        internal const val CATALOG_REFRESH_DEBOUNCE_MS = 300L
        const val ModelFilterThreshold = 10
        val PENDING_SEND_TIMEOUT_ERROR: UiText = UiText.resource(R.string.session_chat_send_timed_out)
        private const val SESSION_BUSY_SERVER_MESSAGE = "Session is busy"
        val SHELL_CANNOT_QUEUE_ERROR: UiText = UiText.resource(R.string.session_chat_shell_cannot_queue)
    }

    private sealed interface InitialSelection {
        val sourceName: String

        data class Cached(
            val value: SessionModelSelection,
        ) : InitialSelection {
            override val sourceName = "session-cache"
        }

        data class History(
            val value: LatestModelHint,
        ) : InitialSelection {
            override val sourceName =
                if (value.source == ModelSelectionHistorySource.User) "user-history" else "assistant-history"
        }

        data class Preference(
            val value: SessionModelSelection,
        ) : InitialSelection {
            override val sourceName = "new-session-preference"
        }
    }
}
