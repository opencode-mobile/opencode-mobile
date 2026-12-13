package dev.opencode.mobile.ui.sessionchat

import androidx.annotation.StringRes
import dev.opencode.mobile.ui.components.BadgeSubject
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.agent.AgentMention
import dev.opencode.mobile.domain.agent.FileMention
import dev.opencode.mobile.domain.agent.MentionableAgent
import dev.opencode.mobile.domain.agent.SelectableAgent
import dev.opencode.mobile.domain.agent.SkillMention
import dev.opencode.mobile.domain.command.ClientSlashAction
import dev.opencode.mobile.domain.command.ComposerShellCommand
import dev.opencode.mobile.domain.command.ServerCommand
import dev.opencode.mobile.domain.command.ServerCommandSource
import dev.opencode.mobile.domain.event.LiveUpdatesLabel
import dev.opencode.mobile.domain.mcp.McpServer
import dev.opencode.mobile.domain.mcp.McpServerSummary
import dev.opencode.mobile.domain.message.Attachment
import dev.opencode.mobile.domain.message.FollowUpDelivery
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.domain.message.TimelineNotice
import dev.opencode.mobile.domain.message.ToolStatus
import dev.opencode.mobile.domain.model.ModelPreferences
import dev.opencode.mobile.domain.model.ModelSelection
import dev.opencode.mobile.domain.model.ModelSelectionOption
import dev.opencode.mobile.domain.preferences.SessionChatTimelineStyle
import dev.opencode.mobile.domain.session.FileDiff
import dev.opencode.mobile.domain.session.PermissionRequest
import dev.opencode.mobile.domain.session.QuestionRequest
import dev.opencode.mobile.domain.session.Session
import dev.opencode.mobile.domain.session.SessionRetryCard
import dev.opencode.mobile.domain.session.SessionTodo
import dev.opencode.mobile.domain.session.VcsFileStatus
import dev.opencode.mobile.domain.shell.AgentShell
import dev.opencode.mobile.domain.text.TitleCaseIdentifier
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.markdown.MarkdownDocument
import dev.opencode.mobile.ui.changes.ChangeSource
import dev.opencode.mobile.ui.components.OpenCodeAttachmentImageSource
import dev.opencode.mobile.ui.components.OpenCodeAttachmentVariant
import dev.opencode.mobile.ui.components.OpenCodeComposerSuggestionLeadingIcon
import dev.opencode.mobile.ui.components.OpenCodeSessionBranchChangedFile
import dev.opencode.mobile.ui.components.OpenCodeSessionBranchSummary
import dev.opencode.mobile.ui.icons.OpenCodeFileIconKind
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.main.AddProjectSheetUi
import dev.opencode.mobile.ui.sessionchat.region.SessionChatShellOutputUiState
import dev.opencode.mobile.ui.sessionchat.region.SessionChatSideQuestionsUiState
import dev.opencode.mobile.ui.sessionchat.region.SessionChatWorktreeMoveUiState

/**
 * A model variant as shown in the composer chip and picker: the server's variant name verbatim,
 * or the app's own "Default" (`session_chat_variant_default`, same key on iOS).
 */
object SessionChatVariantText {
    fun label(variant: String?): UiText =
        if (variant == null || variant.equals(ModelSelection.DefaultVariantLabel, ignoreCase = true)) {
            UiText.resource(R.string.session_chat_variant_default)
        } else {
            UiText.verbatim(TitleCaseIdentifier.displayName(variant))
        }
}

/** The composer's model notices; model names come from the server and stay arguments. */
object SessionChatModelNotice {
    val loadFailed: UiText get() = UiText.resource(R.string.session_chat_model_notice_load_failed)
    val noneUsable: UiText get() = UiText.resource(R.string.session_chat_model_notice_none_usable)
    val variantUnavailable: UiText get() = UiText.resource(R.string.session_chat_model_notice_variant_unavailable)

    fun modelUnavailable(modelLabel: String): UiText =
        UiText.resource(R.string.session_chat_model_notice_model_unavailable, UiText.verbatim(modelLabel))
}

data class SessionChatComposerState(
    val text: String = "",
    val attachments: List<Attachment> = emptyList(),
    val selectedModel: ModelSelection? = null,
    val modelOptions: List<ModelSelectionOption> = emptyList(),
    val selectedMode: String = SelectableAgent.DefaultId,
    val selectableAgents: List<SelectableAgent> = SelectableAgent.Fallback,
    val selectedVariant: String? = null,
    val modelNotice: UiText? = null,
    val isModelSelectionReady: Boolean = false,
    val modelCatalogError: UiText? = null,
    val agentMentions: List<AgentMention> = emptyList(),
    val fileMentions: List<FileMention> = emptyList(),
    val skillMentions: List<SkillMention> = emptyList(),
    val cursor: Int = 0,
    val selectionRevision: Int = 0,
    val followUpDelivery: FollowUpDelivery = FollowUpDelivery.Steer,
    val supportsFollowUpDelivery: Boolean = false,
    /** The server takes streamed uploads, so any file type or size can be attached. */
    val attachmentUploadAvailable: Boolean = false,
    /** This Connection Profile's favorites, visibility overrides and speeds (#1278). */
    val modelPreferences: ModelPreferences = ModelPreferences(),
) {
    /** An attachment is still streaming to the server; sending waits for it. */
    val hasPendingUploads: Boolean
        get() = attachments.any { it.isUploading }

    val selectedModeLabel: String
        get() =
            selectableAgents.firstOrNull { it.id.equals(selectedMode, ignoreCase = true) }?.displayName
                ?: SelectableAgent.displayNameFor(selectedMode)

    /** The model chip: the server's model name, or app text while none is chosen or it loads. */
    val selectedModelLabel: UiText
        get() =
            when {
                !isModelSelectionReady -> UiText.resource(R.string.session_chat_model_chip_loading)
                else -> selectedModel?.modelLabel?.let(UiText::verbatim) ?: UiText.resource(R.string.session_chat_model_chip_placeholder)
            }

    /** The server's variant name, or the app's own "Default". */
    val selectedVariantLabel: UiText
        get() = SessionChatVariantText.label(selectedVariant)

    val variantOptions: List<String>
        get() = listOf(ModelSelection.DefaultVariantLabel) + selectedModel?.option?.variants.orEmpty()

    /** The effort chip opens Model options: effort, and Fast for a model that has it. */
    val canSelectVariant: Boolean
        get() = selectedModel?.option?.let { it.supportsVariants || it.fastSpeed != null } == true

    /** A leading `!` makes Send run the draft as a shell command; see [ComposerShellCommand]. */
    val isShellMode: Boolean
        get() = ComposerShellCommand.isShellMode(text)

    val canSend: Boolean
        get() =
            if (isShellMode) {
                ComposerShellCommand.command(text) != null
            } else {
                (text.isNotBlank() || attachments.isNotEmpty()) && !hasPendingUploads
            }

    val canAttach: Boolean
        get() = selectedModel?.option?.canAttach == true || attachmentUploadAvailable

    val mentionRanges: List<IntRange>
        get() =
            (
                agentMentions.map { it.start until it.end } +
                    fileMentions.map { it.start until it.end } +
                    skillMentions.map { it.start until it.end }
            ).sortedBy { it.first }

    val canAttachPhotos: Boolean
        get() = selectedModel?.option?.canAttachPhotos == true || (attachmentUploadAvailable && selectedModel != null)

    val canAttachFiles: Boolean
        get() = selectedModel?.option?.canAttachFiles == true || (attachmentUploadAvailable && selectedModel != null)

    val attachmentSources: ComposerAttachmentSources
        get() =
            ComposerAttachmentSources(
                photos = canAttachPhotos,
                files = canAttachFiles,
                logFile = true,
                acceptsAnyType = attachmentUploadAvailable,
            )
}

data class ComposerAttachmentSources(
    val photos: Boolean,
    val files: Boolean,
    val logFile: Boolean,
    /** Streamed uploads take any file, so the gallery offers videos too and Files takes every type. */
    val acceptsAnyType: Boolean = false,
) {
    val isAttachEnabled: Boolean
        get() = photos || files || logFile

    val showsSourceSheet: Boolean
        get() = logFile || (photos && files)
}

data class SessionRenameUiState(
    val isDialogVisible: Boolean = false,
    val draftTitle: String = "",
    val isSubmitting: Boolean = false,
    val errorMessage: UiText? = null,
)

enum class SessionChatSnackbarTone {
    Default,
    Error,
}

/** A button on a Session Chat snackbar. */
sealed interface SessionChatSnackbarAction {
    val label: String

    /** Ask a failed `/btw` question again. */
    data class RetrySideQuestion(
        val id: String,
    ) : SessionChatSnackbarAction {
        override val label: String get() = "Retry"
    }

    /** Send the New session draft again after its first send failed; reuses what it already created. */
    data object RetryNewSessionDraft : SessionChatSnackbarAction {
        override val label: String get() = "Retry"
    }
}

data class SessionChatSnackbar(
    /** App text, or a server error shown as is. */
    val message: UiText,
    val tone: SessionChatSnackbarTone,
    val id: Long,
    val action: SessionChatSnackbarAction? = null,
)

enum class ComposerDictationPhase {
    Listening,

    /** The recognizer stopped on its own; the transcript is ready to insert. */
    Stopped,
    Finishing,
    PermissionDenied,
    ModelNotInstalled,
    ModelDownloading,
    ModelDownloadQueued,
    ModelDownloadFailed,
    RecognizerError,
    ;

    /** A card about the on-device speech model; download updates may replace it. */
    val isModelPhase: Boolean
        get() =
            this == ModelNotInstalled ||
                this == ModelDownloading ||
                this == ModelDownloadQueued ||
                this == ModelDownloadFailed

    /** Phases that open the card without listening. */
    val isUnavailable: Boolean
        get() = this == PermissionDenied || this == RecognizerError || isModelPhase
}

data class ComposerDictationUiState(
    val phase: ComposerDictationPhase,
    val committed: String = "",
    val volatile: String = "",
    val level: Float = 0f,
    val languageLabel: String = "",
    val onDevice: Boolean = true,
    val startedAtEpochMs: Long = 0L,
    val errorMessage: UiText? = null,
    /** Model download progress, 0..1, while [phase] is ModelDownloading; null when unknown. */
    val downloadProgress: Float? = null,
)

data class SessionChatUiState(
    val sessionId: String,
    val sessionTitle: String,
    val timeline: SessionChatTimelineState,
    val messages: List<SessionChatMessageItem> = emptyList(),
    val pendingPrompts: List<PendingPrompt> = emptyList(),
    /** Last projected timeline frame; reused when only non-timeline regions republish. */
    val timelineFrame: TimelineFrame? = null,
    val composer: SessionChatComposerState = SessionChatComposerState(),
    val isSending: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasOlder: Boolean = false,
    val isLoadingOlder: Boolean = false,
    val isAborting: Boolean = false,
    val sessionStatusLabel: UiText? = null,
    /** The turn pill's active label (Working, Retrying, Compacting…, Sending), or Idle for Done. */
    val workingIndicatorLabel: UiText? = null,
    /** Live rate-limit countdown. Hidden for content-filter retries. */
    val retryCard: SessionRetryCard? = null,
    /** The session is in `retry` status: the composer owns the countdown, failure marks show none. */
    val isRetrying: Boolean = false,
    /** True while the turn pill fades out; the timeline gives its row back. */
    val workingIndicatorFading: Boolean = false,
    /**
     * The thought streaming at the end of the working turn. The turn pill reads Thinking and
     * opens it (#1118).
     */
    val liveThoughtPartId: String? = null,
    /**
     * The thought sheet opened from the turn pill, resolved again on every publish so it streams
     * and then settles in place.
     */
    val presentedThought: SessionChatThoughtSheetState? = null,
    /** Top Syncing pill label while cached or catching-up messages wait for network confirmation. */
    val syncingIndicatorLabel: UiText? = null,
    val sessionTodos: List<SessionTodo> = emptyList(),
    val sessionTodosVisible: Boolean = false,
    val sessionTodosFinished: Boolean = false,
    val sessionTodoActivePreview: SessionTodo? = null,
    val sessionTodoCompletedCount: Int = 0,
    val sessionTodoTotalCount: Int = 0,
    /** Subagents this session started, in background work panel order. */
    val subagents: List<SessionChatSubagent> = emptyList(),
    /** Running agent shells of this session, in background work panel order (#907). */
    val shells: List<AgentShell> = emptyList(),
    /** The shell output sheet; null while it is closed. */
    val shellOutput: SessionChatShellOutputUiState? = null,
    /** The background work pill; null when no subagent or shell works or waits. */
    val backgroundWorkPill: SessionChatBackgroundWorkPill? = null,
    /** A subagent finished since the background work panel's Done tab was last viewed (#966). */
    val backgroundWorkDoneUnseen: Boolean = false,
    val connectionStatus: SessionConnectionStatus = SessionConnectionStatus.Offline,
    val canMutate: Boolean = false,
    val composerEnabled: Boolean = false,
    val pendingSend: PendingSend? = null,
    val messagesFromCache: Boolean = false,
    val contextUsageFraction: Float? = null,
    val errorMessage: UiText? = null,
    val snackbar: SessionChatSnackbar? = null,
    val isLifecycleActionInFlight: Boolean = false,
    val shouldLeaveSession: Boolean = false,
    val permissionRequest: PermissionRequest? = null,
    /** 1-based position of [permissionRequest] among the waiting permissions. */
    val permissionQueuePosition: Int = 1,
    val permissionQueueCount: Int = 0,
    /** The subagent asking for [permissionRequest]; null for the session's own requests. */
    val permissionAttribution: InboxRequestAttribution? = null,
    /** The permission dock is collapsed to a "Review permission" pill above the composer. */
    val permissionDockHidden: Boolean = false,
    val permissionSubmitting: Boolean = false,
    val permissionErrorMessage: UiText? = null,
    /** "Deny with a note" draft for [permissionRequest]; non-null shows the note step. */
    val permissionNote: PermissionNoteDraft? = null,
    /** Other waiting permission requests of [permissionRequest]'s session, which a deny also rejects. */
    val permissionOtherPendingInSession: Int = 0,
    val questionRequest: QuestionRequest? = null,
    /** 1-based position of [questionRequest] among the waiting question requests. */
    val questionQueuePosition: Int = 1,
    val questionQueueCount: Int = 0,
    /** The subagent asking [questionRequest]; null for the session's own questions. */
    val questionAttribution: InboxRequestAttribution? = null,
    /** The question panel is collapsed to an "Answer question" pill above the composer. */
    val questionDockHidden: Boolean = false,
    /** Bumped each time a pill opens the permission or question panel; the panel pulses on change. */
    val inboxPanelPulse: Int = 0,
    val questionWizardIndex: Int = 0,
    val questionSelectedLabels: List<String> = emptyList(),
    val questionCustomText: String = "",
    val questionCustomSelected: Boolean = false,
    val questionSubmitting: Boolean = false,
    val questionErrorMessage: UiText? = null,
    val reviewChangesMessageId: String? = null,
    val reviewChangesSummary: ReviewChangesSummary? = null,
    /** Parent of the loaded session; a child opened without a navigation parent still locks the composer. */
    val sessionParentId: String? = null,
    val sessionBranchPill: SessionBranchPillUiState? = null,
    /** The session's `/goal` (#1007); null without one, on v1, and in subagent sessions. */
    val goal: SessionChatGoalUiState? = null,
    /** The server offers the `/goal` command, so a `/goal …` draft is checked against its limit. */
    val goalCommandAvailable: Boolean = false,
    val supportsSessionMessageDiff: Boolean = true,
    val supportsSessionArchive: Boolean = true,
    /** When the open session was archived; Session Chat shows the archived banner while set. */
    val archivedAtEpochMs: Long? = null,
    /** The archived banner offers Unarchive (servers that can restore archived sessions). */
    val supportsArchivedSessions: Boolean = false,
    val rename: SessionRenameUiState = SessionRenameUiState(),
    val slashSuggestionsVisible: Boolean = false,
    val slashSuggestions: List<SessionChatSlashSuggestion> = emptyList(),
    val atSuggestionsVisible: Boolean = false,
    val atSuggestions: List<SessionChatAtSuggestion> = emptyList(),
    val commandsSheetVisible: Boolean = false,
    val visibleClientSlashActions: List<ClientSlashAction> =
        listOf(ClientSlashAction.New, ClientSlashAction.Terminal, ClientSlashAction.Files, ClientSlashAction.Mcp),
    val mcpPageVisible: Boolean = false,
    val mcpServers: List<McpServer> = emptyList(),
    val mcpLoading: Boolean = false,
    val mcpErrorMessage: UiText? = null,
    val mcpSummary: McpServerSummary = McpServerSummary.Empty,
    val forkDialogVisible: Boolean = false,
    val forkDraftTitle: String = "",
    val forkSubmitting: Boolean = false,
    val forkErrorMessage: UiText? = null,
    val forkResultVisible: Boolean = false,
    val forkedSessionTitle: String = "",
    val pendingSessionReplace: ChildSessionNavigationTarget? = null,
    /** "Move to worktree…": entry availability, the sheet, and its rows. */
    val moveToWorktree: SessionChatWorktreeMoveUiState = SessionChatWorktreeMoveUiState(),
    val pendingTerminalOpen: PendingTerminalOpen? = null,
    /** Worktree to open in the File Browser; consumed by the screen once it navigates. */
    val pendingFilesOpen: String? = null,
    val hasPendingRevert: Boolean = false,
    /** Smart project label for top-bar chrome; null when worktree missing. */
    val projectLabel: String? = null,
    /** Project badge beside [projectLabel]; null for a worktree checkout or no worktree. */
    val projectBadge: BadgeSubject? = null,
    /** True when the subtitle is a worktree checkout name instead of the project letter. */
    val worktreeCheckout: Boolean = false,
    /** Step rails unfolded past their `N earlier steps` row, by rail id (#779). */
    val unfoldedStepRails: Set<String> = emptySet(),
    /** Timeline gallery open in the full-screen image viewer, and its page (#898). */
    val imageViewer: SessionChatImageViewerState? = null,
    /** Activity card whose live sheet is open, by block id (#779). */
    val presentedActivityCard: String? = null,
    /** Step of [presentedActivityCard] whose detail the sheet shows in place of its list (#779). */
    val activityCardDetailStepId: String? = null,
    /** What running child sessions on activity cards are doing, by child session id (#779). */
    val activityCardChildren: Map<String, SessionChatChildActivity> = emptyMap(),
    /** What each live activity card's footer band shows after the footer hold, by block id (#779). */
    val activityCardFooters: Map<String, SessionChatActivityFooter> = emptyMap(),
    /** In-flight steps not rendered yet: seen running for less than the entry debounce (#779). */
    val debouncedStepIds: Set<String> = emptySet(),
    /** One-time Timeline Style picker sheet (#805). */
    val timelineStylePickerVisible: Boolean = false,
    /** Styles the Timeline Style picker offers, with their tags; empty until it first shows. */
    val timelineStylePickerOptions: List<SessionChatTimelineStyleOption> = emptyList(),
    /** Null while idle. A value shows the dictation card in place of prompt entry. */
    val dictation: ComposerDictationUiState? = null,
    /** Directory the session runs in now; differs from the route's after `session.moved`. Empty until bound. */
    val worktree: String = "",
    /** `/btw` side questions: composer mode, chips above the composer and the answer sheet. */
    val sideQuestions: SessionChatSideQuestionsUiState = SessionChatSideQuestionsUiState(),
    /** New session before its first send (#1004); null once the session exists. */
    val newSessionDraft: NewSessionDraftUiState? = null,
    /** The draft's Add project sheet (#1021); null when closed. */
    val newSessionAddProjectSheet: AddProjectSheetUi? = null,
) {
    /**
     * A permission, question, or Screen Model-owned sheet or dialog would sit under a one-time
     * sheet such as the Timeline Style picker or a side-question answer.
     */
    fun blocksOneTimeSheet(): Boolean =
        permissionRequest != null ||
            questionRequest != null ||
            commandsSheetVisible ||
            mcpPageVisible ||
            forkDialogVisible ||
            forkResultVisible ||
            rename.isDialogVisible

    val latestCompletedUserMessageId: String?
        get() {
            var latest: String? = null
            var candidate: SessionChatMessageItem? = null
            messages.forEach { message ->
                if (message.role == MessageRole.User) {
                    candidate = message.takeUnless { it.isPending || it.isStreaming }
                } else if (message.role != MessageRole.Notice &&
                    candidate != null &&
                    !message.isPending &&
                    !message.isStreaming
                ) {
                    latest = candidate?.id
                }
            }
            return latest
        }

    /**
     * The server rejects a last-turn diff when a folder move sits between assistant steps of
     * that turn. Snapshots from the two folders cannot be compared, so callers should not open
     * Changes. The span ends at the next prompt: a steered follow-up in the same server turn
     * is not visible here, and the Changes screen still explains that rejection.
     */
    fun lastTurnSpansLocationChange(messageId: String): Boolean {
        val start = messages.indexOfFirst { it.id == messageId && it.role == MessageRole.User }
        if (start < 0) return false
        var sawAssistant = false
        var sawMoveAfterAssistant = false
        for (message in messages.drop(start + 1)) {
            if (message.role == MessageRole.User) break
            if (message.isLocationMove) {
                if (sawAssistant) sawMoveAfterAssistant = true
                continue
            }
            if (message.role == MessageRole.Assistant) {
                if (sawMoveAfterAssistant) return true
                sawAssistant = true
            }
        }
        return false
    }

    fun changesNavigationTarget(worktree: String) =
        ChangesNavigationTarget(
            sessionId = sessionId,
            worktree = worktree,
            messageId = latestCompletedUserMessageId,
            initialSource = ChangeSource.WorkingTree,
        )

    fun reviewChangesNavigationTarget(worktree: String): ChangesNavigationTarget? {
        if (!supportsSessionMessageDiff) return null
        val messageId = reviewChangesMessageId ?: return null
        if ((reviewChangesSummary?.fileCount ?: 0) <= 0) return null
        return ChangesNavigationTarget(
            sessionId = sessionId,
            worktree = worktree,
            messageId = messageId,
            initialSource = ChangeSource.LastTurn,
        )
    }

    fun owningTurnMessageId(assistantMessageId: String): String? {
        var candidate: String? = null
        for (message in messages) {
            if (message.id == assistantMessageId) {
                return candidate
            }
            if (message.role == MessageRole.User && !message.isPending && !message.isStreaming) {
                candidate = message.id
            }
        }
        return null
    }

    fun fileChangeNavigationTarget(
        worktree: String,
        assistantMessageId: String,
        initialFilePath: String?,
    ): ChangesNavigationTarget? {
        if (!supportsSessionMessageDiff) return null
        val messageId = owningTurnMessageId(assistantMessageId) ?: return null
        return ChangesNavigationTarget(
            sessionId = sessionId,
            worktree = worktree,
            messageId = messageId,
            initialSource = ChangeSource.LastTurn,
            initialFilePath = initialFilePath,
        )
    }

    companion object {
        fun initial(
            sessionId: String,
            sessionTitle: String,
            timeline: SessionChatTimelineState = SessionChatTimelineState.Loading,
        ): SessionChatUiState =
            SessionChatUiState(
                sessionId = sessionId,
                sessionTitle = sessionTitle,
                timeline = timeline,
            )
    }
}

enum class SessionChatComposerKind {
    Permission,
    Question,
    ChildLockout,
    Prompt,
    ;

    companion object {
        fun resolve(
            isChildSession: Boolean,
            hasPermission: Boolean,
            hasQuestion: Boolean,
        ): SessionChatComposerKind =
            when {
                hasPermission -> Permission
                hasQuestion -> Question
                isChildSession -> ChildLockout
                else -> Prompt
            }
    }
}

object ReviewChangesPillVisibility {
    fun shouldShow(summary: ReviewChangesSummary?): Boolean = (summary?.fileCount ?: 0) > 0
}

object SessionBranchPillVisibility {
    fun shouldShow(
        pill: SessionBranchPillUiState?,
        hideFloatStack: Boolean,
    ): Boolean = !hideFloatStack && !pill?.branch.isNullOrEmpty()
}

/** Timing of the Syncing pill in the bottom-left activity slot. */
object SessionChatSyncingPillTiming {
    /** Syncing waits this long before it shows, so a fast catch-up does not flash. */
    const val SHOW_DELAY_MS = 400L

    /** Once shown, Syncing stays at least this long. */
    const val MINIMUM_VISIBLE_MS = 600L
}

data class ReviewChangesSummary(
    val fileCount: Int,
    val additions: Int,
    val deletions: Int,
    val messageId: String? = null,
) {
    companion object {
        fun from(
            files: List<FileDiff>,
            messageId: String? = null,
        ): ReviewChangesSummary? =
            files.takeIf { it.isNotEmpty() }?.let {
                ReviewChangesSummary(
                    fileCount = it.size,
                    additions = it.sumOf(FileDiff::additions),
                    deletions = it.sumOf(FileDiff::deletions),
                    messageId = messageId,
                )
            }
    }
}

data class ChangesNavigationTarget(
    val sessionId: String,
    val worktree: String,
    val messageId: String?,
    val initialSource: ChangeSource = ChangeSource.WorkingTree,
    val initialFilePath: String? = null,
)

data class ChildSessionNavigationTarget(
    val sessionId: String,
    val sessionTitle: String,
    val worktree: String,
    val optimisticNavigationInstanceId: String? = null,
)

data class PendingTerminalOpen(
    val worktree: String,
    val projectTitle: String,
)

data class SessionChatTimelineRegionState(
    val timeline: SessionChatTimelineState = SessionChatTimelineState.Loading,
    val messages: List<SessionChatMessageItem> = emptyList(),
    val timelineFrame: TimelineFrame? = null,
    val isRefreshing: Boolean = false,
    val messagesFromCache: Boolean = false,
    val isSyncingMessages: Boolean = false,
    val hasOlder: Boolean = false,
    val isLoadingOlder: Boolean = false,
    val errorMessage: UiText? = null,
)

/** Child session ids visible in the timeline (running subagent/task rows). */
fun SessionChatTimelineRegionState.knownChildSessionIds(): Set<String> =
    messages
        .flatMap { message ->
            message.blocks.flatMap { block ->
                when (block) {
                    is SessionChatTimelineBlock.ChildSessionRow -> listOfNotNull(block.childSessionId)
                    is SessionChatTimelineBlock.ToolCard -> listOfNotNull(block.liveChildSessionId())
                    else -> emptyList()
                }
            }
        }.toSet()

private fun SessionChatTimelineBlock.ToolCard.liveChildSessionId(): String? =
    childSessionId?.takeIf { status == ToolStatus.Pending || status == ToolStatus.Running }

data class SessionChatSlashSuggestion(
    val id: String,
    val title: String,
    val subtitle: String?,
    /** Source kind (skill or MCP); the view resolves it. */
    val badge: UiText?,
    val commandName: String,
)

data class SessionChatAtSuggestion(
    val id: String,
    val title: String,
    val subtitle: String?,
    val agentName: String? = null,
    val filePath: String? = null,
    val isDirectory: Boolean = false,
) {
    /** File suggestions show their file-type icon; agent suggestions show the agent glyph. */
    val leadingIcon: OpenCodeComposerSuggestionLeadingIcon?
        get() =
            when {
                filePath != null ->
                    OpenCodeComposerSuggestionLeadingIcon.File(
                        path = filePath,
                        kind = if (isDirectory) OpenCodeFileIconKind.Directory else OpenCodeFileIconKind.File,
                    )
                agentName != null -> OpenCodeComposerSuggestionLeadingIcon.Icon(OpenCodeIcons.Agent)
                else -> null
            }
}

data class SessionChatComposerRegionState(
    val composer: SessionChatComposerState = SessionChatComposerState(),
    val isSending: Boolean = false,
    val sendProgressPercent: Int? = null,
    val isAborting: Boolean = false,
    /** Attachment rejections are keyed text; send and command failures are the server's words. */
    val errorMessage: UiText? = null,
    val abortErrorMessage: UiText? = null,
    val serverCommands: List<ServerCommand> = emptyList(),
    val mentionableAgents: List<MentionableAgent> = emptyList(),
    val slashSuggestionsVisible: Boolean = false,
    val slashSuggestions: List<SessionChatSlashSuggestion> = emptyList(),
    val atSuggestionsVisible: Boolean = false,
    val atSuggestions: List<SessionChatAtSuggestion> = emptyList(),
    val fileSuggestions: List<SessionChatAtSuggestion> = emptyList(),
    val fileSuggestionQuery: String? = null,
    val followUpNotice: UiText? = null,
)

fun ServerCommand.toSlashSuggestion(): SessionChatSlashSuggestion =
    SessionChatSlashSuggestion(
        id = name,
        title = slashCommandToken(name),
        subtitle = description,
        badge =
            when (source) {
                ServerCommandSource.Skill -> UiText.resource(R.string.session_chat_suggestion_badge_skill)
                ServerCommandSource.Mcp -> UiText.resource(R.string.session_chat_suggestion_badge_mcp)
                ServerCommandSource.Command -> null
            },
        commandName = name,
    )

fun MentionableAgent.toAtSuggestion(): SessionChatAtSuggestion =
    SessionChatAtSuggestion(
        id = name,
        title = agentMentionToken(name),
        subtitle = description,
        agentName = name,
    )

fun dev.opencode.mobile.domain.filesystem.ProjectEntry.toFileSuggestion(): SessionChatAtSuggestion =
    SessionChatAtSuggestion(
        id = "file:$relativePath",
        title = relativePath,
        // The view labels file rows ("File"), so the label follows the app language.
        subtitle = null,
        filePath = relativePath,
        isDirectory = isDirectory,
    )

/** What the user types for a command: `/name`. Syntax, never translated. */
private fun slashCommandToken(name: String): String = "/" + name

/** What the user types to mention an agent: `@name`. Syntax, never translated. */
private fun agentMentionToken(name: String): String = "@" + name

data class PendingSend(
    val queuedAtMs: Long,
)

data class SessionInfoRegionState(
    val sessionId: String = "",
    val sessionTitle: String = "",
    /** The loaded session's parent; set even when navigation did not say it is a child. */
    val parentId: String? = null,
    /** Working or Retrying while the session is busy; null while it is idle. */
    val sessionStatusLabel: UiText? = null,
    val retryCard: SessionRetryCard? = null,
    val isRetrying: Boolean = false,
    val hasResolvedSessionStatus: Boolean = false,
    /** Sessions in this directory the server reports running, so subagent rows follow their child sessions. */
    val busySessionIds: Set<String> = emptySet(),
    val connectionStatus: SessionConnectionStatus = SessionConnectionStatus.Offline,
    val canMutate: Boolean = false,
    val composerEnabled: Boolean = false,
    val rename: SessionRenameUiState = SessionRenameUiState(),
    val isLifecycleActionInFlight: Boolean = false,
    val lifecycleErrorMessage: UiText? = null,
    val shouldLeaveSession: Boolean = false,
    val errorMessage: String? = null,
    /** When the open session was archived; null while it is not (or not loaded yet). */
    val archivedAtEpochMs: Long? = null,
    /** The last Unarchive from the archived banner failed. */
    val unarchiveFailed: Boolean = false,
)

fun SessionInfoRegionState.withStatus(
    authoritative: UiText?,
    hasResolved: Boolean = true,
    retryCard: SessionRetryCard? = null,
    isRetrying: Boolean = false,
): SessionInfoRegionState =
    copy(
        sessionStatusLabel = authoritative,
        hasResolvedSessionStatus = hasResolved,
        retryCard = retryCard,
        isRetrying = isRetrying,
    )

data class SessionChatReviewChangesRegionState(
    val messageId: String? = null,
    val summary: ReviewChangesSummary? = null,
)

data class SessionChatRepoStripRegionState(
    /** False until the server reports a current branch for the worktree. */
    val isAvailable: Boolean = false,
    val branch: String = "",
    val defaultBranch: String? = null,
    val files: List<VcsFileStatus> = emptyList(),
    val isExpanded: Boolean = false,
)

/** Floating session branch pill. Null when the worktree branch is unknown. */
data class SessionBranchPillUiState(
    val summary: OpenCodeSessionBranchSummary,
) {
    val branch: String get() = summary.branch
    val additions: Int get() = summary.additions
    val deletions: Int get() = summary.deletions
}

/** [isWorktree] is the worktree-checkout mark the title chrome already uses. */
fun SessionChatRepoStripRegionState.toSessionBranchPill(isWorktree: Boolean = false): SessionBranchPillUiState? {
    if (!isAvailable || branch.isEmpty()) return null
    return SessionBranchPillUiState(
        OpenCodeSessionBranchSummary(
            branch = branch,
            baseBranch = defaultBranch,
            isWorktree = isWorktree,
            files =
                files.map {
                    OpenCodeSessionBranchChangedFile(
                        path = it.path,
                        additions = it.additions.coerceAtLeast(0),
                        deletions = it.deletions.coerceAtLeast(0),
                    )
                },
        ),
    )
}

data class SessionChatInboxRegionState(
    /** The session the inbox is bound to; requests from any other session are a subagent's. */
    val rootSessionId: String = "",
    val permissionRequests: List<PermissionRequest> = emptyList(),
    /** The permission request the panel pages to; null or gone means the first one. */
    val permissionSelectedId: String? = null,
    /** The pending permission the user tucked away to reach the composer (never rejects it). */
    val permissionHiddenId: String? = null,
    val permissionSubmittingId: String? = null,
    val permissionError: UiText? = null,
    val permissionTopologyError: UiText? = null,
    /**
     * The note the user is writing to deny a permission request with ("Deny with a note").
     * Non-null swaps that request's prompt for the note step; paging, the request going away,
     * or another session clears it.
     */
    val permissionNote: PermissionNoteDraft? = null,
    /** Sessions loaded to place descendant permission requests; also names the asking subagent. */
    val permissionSessions: List<Session> = emptyList(),
    val questionRequests: List<QuestionRequest> = emptyList(),
    /** The question request the panel pages to; null or gone means the first one. */
    val questionSelectedId: String? = null,
    /** The pending question the user collapsed to an "Answer question" pill (never dismisses it). */
    val questionHiddenId: String? = null,
    val questionSubmittingId: String? = null,
    val questionError: UiText? = null,
    val questionTopologyError: UiText? = null,
    val questionSessions: List<Session> = emptyList(),
    val questionWizardIndex: Int = 0,
    val questionDrafts: Map<Int, QuestionAnswerDraft> = emptyMap(),
    /** The question request [questionWizardIndex] and [questionDrafts] belong to. */
    val questionDraftRequestId: String? = null,
    /** Answers of question requests paged away from, restored when paged back. */
    val keptQuestionDrafts: Map<String, KeptQuestionDraft> = emptyMap(),
    val sessionTodos: List<SessionTodo> = emptyList(),
    /** Bumped each time a pill opens the permission or question panel, so the panel pulses. */
    val panelPulse: Int = 0,
) {
    val permissionPageIndex: Int
        get() = InboxRequestPaging.index(permissionRequests.map { it.id }, permissionSelectedId)

    val visiblePermissionRequest: PermissionRequest?
        get() = permissionRequests.getOrNull(permissionPageIndex)

    /** The note draft of the shown permission request, or null when its prompt shows the buttons. */
    val visiblePermissionNote: PermissionNoteDraft?
        get() = permissionNote?.takeIf { it.requestId == visiblePermissionRequest?.id }

    /** Other waiting permission requests of the shown request's session; a deny rejects them too. */
    val otherPendingPermissionsInVisibleSession: Int
        get() {
            val visible = visiblePermissionRequest ?: return 0
            return permissionRequests.count { it.sessionId == visible.sessionId && it.id != visible.id }
        }

    val questionPageIndex: Int
        get() = InboxRequestPaging.index(questionRequests.map { it.id }, questionSelectedId)

    /** The question request the panel pages to, regardless of a waiting permission. */
    val selectedQuestionRequest: QuestionRequest?
        get() = questionRequests.getOrNull(questionPageIndex)

    val visibleQuestionRequest: QuestionRequest?
        get() = if (permissionRequests.isNotEmpty()) null else selectedQuestionRequest

    /** True while the shown permission is the one the user hid; paging or a new request shows again. */
    val isPermissionDockHidden: Boolean
        get() = permissionHiddenId != null && visiblePermissionRequest?.id == permissionHiddenId

    /** True while the shown question is the one the user collapsed. */
    val isQuestionDockHidden: Boolean
        get() = questionHiddenId != null && visibleQuestionRequest?.id == questionHiddenId

    val visiblePermissionAttribution: InboxRequestAttribution?
        get() =
            visiblePermissionRequest?.let {
                InboxRequestAttribution.resolve(it.sessionId, rootSessionId, permissionSessions)
            }

    val visibleQuestionAttribution: InboxRequestAttribution?
        get() =
            visibleQuestionRequest?.let {
                InboxRequestAttribution.resolve(it.sessionId, rootSessionId, questionSessions)
            }

    val questionDraft: QuestionAnswerDraft
        get() = questionDrafts[questionWizardIndex] ?: QuestionAnswerDraft()
}

/** The note of "Deny with a note" for the permission request [requestId]. */
data class PermissionNoteDraft(
    val requestId: String,
    val text: String = "",
) {
    /** The note as sent: trimmed; Send stays disabled while it is empty. */
    val trimmedText: String
        get() = text.trim()
}

data class KeptQuestionDraft(
    val wizardIndex: Int,
    val drafts: Map<Int, QuestionAnswerDraft>,
)

/**
 * Points the question wizard at the selected question request: keeps the answers of the request
 * paged away from and restores the selected one's. Pure, so a `MutableStateFlow.update` that
 * re-runs it on a concurrent write cannot mix two requests' answers.
 */
internal fun syncedQuestionDrafts(current: SessionChatInboxRegionState): SessionChatInboxRegionState {
    val pendingIds = current.questionRequests.mapTo(mutableSetOf()) { it.id }
    val kept = current.keptQuestionDrafts.filterKeys { it in pendingIds }
    val visible =
        current.selectedQuestionRequest
            ?: return current.copy(
                questionWizardIndex = 0,
                questionDrafts = emptyMap(),
                questionDraftRequestId = null,
                keptQuestionDrafts = kept,
            )
    val lastIndex = (visible.questions.size - 1).coerceAtLeast(0)
    if (current.questionDraftRequestId == visible.id) {
        return current.copy(
            questionWizardIndex = current.questionWizardIndex.coerceIn(0, lastIndex),
            keptQuestionDrafts = kept,
        )
    }
    val previous = current.questionDraftRequestId
    val withPrevious =
        if (previous != null && previous in pendingIds) {
            kept + (previous to KeptQuestionDraft(current.questionWizardIndex, current.questionDrafts))
        } else {
            kept
        }
    val restored = withPrevious[visible.id]
    return current.copy(
        questionWizardIndex = (restored?.wizardIndex ?: 0).coerceIn(0, lastIndex),
        questionDrafts = restored?.drafts.orEmpty(),
        questionDraftRequestId = visible.id,
        keptQuestionDrafts = withPrevious - visible.id,
    )
}

data class SessionChatCommandsRegionState(
    val commandsSheetVisible: Boolean = false,
    val visibleActions: List<ClientSlashAction> =
        listOf(ClientSlashAction.New, ClientSlashAction.Terminal, ClientSlashAction.Files, ClientSlashAction.Mcp),
    val mcpPageVisible: Boolean = false,
    val mcpServers: List<McpServer> = emptyList(),
    val mcpLoading: Boolean = false,
    val mcpErrorMessage: UiText? = null,
    val mcpSummary: McpServerSummary = McpServerSummary.Empty,
    val hasPendingRevert: Boolean = false,
    /** First reverted message while a revert is pending; the timeline hides it and later turns. */
    val revertMessageId: String? = null,
    val forkDialogVisible: Boolean = false,
    val forkDraftTitle: String = "",
    val forkSubmitting: Boolean = false,
    val forkErrorMessage: UiText? = null,
    val forkResultVisible: Boolean = false,
    val forkedSessionTitle: String = "",
    val isCompacting: Boolean = false,
    val actionErrorMessage: UiText? = null,
    val actionSuccessMessage: UiText? = null,
    val pendingSessionReplace: ChildSessionNavigationTarget? = null,
    val pendingTerminalOpen: PendingTerminalOpen? = null,
    /** Worktree to open in the File Browser; consumed by the screen once it navigates. */
    val pendingFilesOpen: String? = null,
)

data class LatestModelHint(
    val providerId: String,
    val modelId: String,
    val variant: String?,
    val sentAtEpochMs: Long?,
    val source: ModelSelectionHistorySource,
)

data class LatestAgentHint(
    val mode: String,
    val sentAtEpochMs: Long?,
)

data class ModelSelectionHistoryHints(
    val user: LatestModelHint?,
    val assistant: LatestModelHint?,
    val userAgent: LatestAgentHint? = null,
    val assistantAgent: LatestAgentHint? = null,
)

enum class ModelSelectionHistorySource {
    User,
    Assistant,
}

enum class SessionConnectionStatus(
    val label: String,
) {
    Live("live"),
    Connecting("connecting"),
    Offline("offline"),
    AuthFailed("Authentication failed"),
}

fun LiveUpdatesLabel.toSessionConnectionStatus(): SessionConnectionStatus =
    when (this) {
        LiveUpdatesLabel.Live -> SessionConnectionStatus.Live
        LiveUpdatesLabel.Connecting -> SessionConnectionStatus.Connecting
        LiveUpdatesLabel.Offline -> SessionConnectionStatus.Offline
        LiveUpdatesLabel.AuthFailed -> SessionConnectionStatus.AuthFailed
    }

/** One entry of the one-time Timeline Style picker (#805). */
data class SessionChatTimelineStyleOption(
    val style: SessionChatTimelineStyle,
    /** [RECOMMENDED_TAG] on Activity Card; [CURRENT_TAG] on the current style when it is not Activity Card. */
    val tag: String? = null,
) {
    companion object {
        const val RECOMMENDED_TAG = "Recommended"
        const val CURRENT_TAG = "Current"

        /** The picker starts on, and recommends, Activity Card. */
        val INITIAL_SELECTION = SessionChatTimelineStyle.ActivityCard

        /**
         * Picker entries: Activity Card first (preselected and recommended, so it stays above
         * the fold), then the other offered styles in their usual order.
         */
        fun pickerOptions(
            available: List<SessionChatTimelineStyle>,
            current: SessionChatTimelineStyle,
        ): List<SessionChatTimelineStyleOption> =
            available.sortedBy { it != INITIAL_SELECTION }.map { style ->
                SessionChatTimelineStyleOption(
                    style = style,
                    tag =
                        when (style) {
                            SessionChatTimelineStyle.ActivityCard -> RECOMMENDED_TAG
                            current -> CURRENT_TAG
                            else -> null
                        },
                )
            }
    }
}

enum class SessionChatTimelineState {
    /** New session before its first send: nothing on the server yet. */
    Draft,
    Loading,
    Empty,
    Ready,
    Error,
}

data class PendingPrompt(
    val id: String,
    val text: String,
    val delivery: FollowUpDelivery,
    val isSettling: Boolean = false,
)

private val SessionChatMessageItem.isLocationMove: Boolean
    get() = blocks.any { block ->
        block is SessionChatTimelineBlock.Notice && block.notice is TimelineNotice.Moved
    }

data class SessionChatMessageItem(
    val id: String,
    val role: MessageRole,
    val text: String,
    val metadataLabel: String,
    val pendingDelivery: FollowUpDelivery? = null,
    val isPending: Boolean = false,
    val isStreaming: Boolean = false,
    val renderedMarkdown: MarkdownDocument? = null,
    val blocks: List<SessionChatTimelineBlock> = emptyList(),
    val attachments: List<SessionChatAttachmentItem> = emptyList(),
    val modelProviderId: String? = null,
    val modelId: String? = null,
    val contextInputTokens: Long? = null,
    /** When the message was sent; user bubbles reveal it on a drag. */
    val sentAtEpochMs: Long? = null,
    /** Set on a prompt steered into a running turn, pending or delivered. */
    val steer: SessionChatSteer? = null,
    /** A `/goal` kickoff sent as the user's prompt: the bubble is labelled Goal (#1007). */
    val goalKickoffId: String? = null,
)

data class SessionChatAttachmentItem(
    val id: String,
    val filename: String,
    val variant: OpenCodeAttachmentVariant,
    val signature: String,
    val imageBytes: ByteArray? = null,
    val imageSource: OpenCodeAttachmentImageSource? = null,
    /** On-device thumbnail of a tool image restored from the session cache (no data URL in memory). */
    val thumbnailPath: String? = null,
) {
    /** An image the timeline can draw (a preview, a source, or a saved thumbnail), so it can join a gallery. */
    val isGalleryImage: Boolean
        get() = variant == OpenCodeAttachmentVariant.Image && (imageBytes != null || imageSource != null || thumbnailPath != null)

    override fun equals(other: Any?): Boolean =
        other is SessionChatAttachmentItem &&
            id == other.id &&
            filename == other.filename &&
            variant == other.variant &&
            signature == other.signature &&
            imageBytes.contentEquals(other.imageBytes) &&
            imageSource == other.imageSource &&
            thumbnailPath == other.thumbnailPath

    override fun hashCode(): Int =
        31 * (
            31 * (
                31 * (31 * (31 * (31 * id.hashCode() + filename.hashCode()) + variant.hashCode()) + signature.hashCode()) +
                    imageBytes.contentHashCode()
            ) + imageSource.hashCode()
        ) + thumbnailPath.hashCode()
}

@StringRes
fun MessageRole.displayLabelRes(): Int =
    when (this) {
        MessageRole.User -> R.string.timeline_role_you
        MessageRole.Assistant -> R.string.timeline_role_assistant
        MessageRole.Command -> R.string.timeline_role_command
        MessageRole.Tool -> R.string.timeline_role_tool
        MessageRole.Notice -> R.string.timeline_role_notice
        MessageRole.Unknown -> R.string.timeline_role_message
    }
