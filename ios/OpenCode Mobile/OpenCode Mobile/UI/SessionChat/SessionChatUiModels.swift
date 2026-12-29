import Foundation

struct SessionChatRow: Identifiable, Equatable {
    let id: String
    let role: MessageRole
    let text: String
    let metadataLabel: String
    let pendingDelivery: FollowUpDelivery?
    let isPending: Bool
    let isStreaming: Bool
    let renderedMarkdown: NativeMarkdownDocument?
    let blocks: [SessionChatTimelineBlock]
    let modelProviderID: String?
    let modelID: String?
    let contextInputTokens: Int64?
    /// When the message was sent; user bubbles reveal it on a drag.
    let sentAtEpochMs: Int64?
    /// Set on a prompt steered into a running turn, pending or delivered.
    let steer: SessionChatSteer?
    /// Working-row only: reserved list identity collapsed after the Idle hold.
    let isLayoutCollapsed: Bool

    init(
        id: String,
        role: MessageRole,
        text: String,
        metadataLabel: String,
        pendingDelivery: FollowUpDelivery? = nil,
        isPending: Bool = false,
        isStreaming: Bool = false,
        renderedMarkdown: NativeMarkdownDocument? = nil,
        blocks: [SessionChatTimelineBlock] = [],
        modelProviderID: String? = nil,
        modelID: String? = nil,
        contextInputTokens: Int64? = nil,
        sentAtEpochMs: Int64? = nil,
        steer: SessionChatSteer? = nil,
        isLayoutCollapsed: Bool = false
    ) {
        self.id = id
        self.role = role
        self.text = text
        self.metadataLabel = metadataLabel
        self.pendingDelivery = pendingDelivery
        self.isPending = isPending
        self.isStreaming = isStreaming
        self.renderedMarkdown = renderedMarkdown
        self.blocks = blocks
        self.modelProviderID = modelProviderID
        self.modelID = modelID
        self.contextInputTokens = contextInputTokens
        self.sentAtEpochMs = sentAtEpochMs
        self.steer = steer
        self.isLayoutCollapsed = isLayoutCollapsed
    }

    static func == (lhs: SessionChatRow, rhs: SessionChatRow) -> Bool {
        guard lhs.id == rhs.id,
              lhs.role == rhs.role,
              lhs.isPending == rhs.isPending,
              lhs.isStreaming == rhs.isStreaming,
              lhs.modelProviderID == rhs.modelProviderID,
              lhs.modelID == rhs.modelID,
              lhs.contextInputTokens == rhs.contextInputTokens,
              lhs.renderedMarkdown?.sourceHash == rhs.renderedMarkdown?.sourceHash,
              lhs.renderedMarkdown?.renderTreeVersion == rhs.renderedMarkdown?.renderTreeVersion,
              lhs.renderedMarkdown?.blocks.count == rhs.renderedMarkdown?.blocks.count,
              // UTF-8 length is O(1); a grapheme count walks the whole text (#1043).
              lhs.text.utf8.count == rhs.text.utf8.count,
              lhs.metadataLabel == rhs.metadataLabel,
              lhs.sentAtEpochMs == rhs.sentAtEpochMs,
              lhs.steer == rhs.steer,
              lhs.pendingDelivery == rhs.pendingDelivery,
              lhs.isLayoutCollapsed == rhs.isLayoutCollapsed,
              lhs.blocks.count == rhs.blocks.count
        else { return false }
        // Huge assistant replies: compare text only after cheap fields match.
        return lhs.text == rhs.text && lhs.blocks == rhs.blocks
    }
}

extension SessionChatRow: MessageListTimelineHeightEstimating {
    /// A folder move recorded as its own timeline row.
    var isLocationMove: Bool {
        blocks.contains { block in
            if case let .notice(_, notice) = block, case .moved = notice.kind { return true }
            return false
        }
    }

    var timelineRowHeightEstimate: CGFloat {
        let style: MessageListTimelineRowHeightEstimate.Style =
            switch role {
            case .user:
                .outgoing
            case .assistant:
                .assistant
            case .notice:
                .line
            case .tool, .command, .unknown:
                .compact
            }
        return MessageListTimelineRowHeightEstimate.fallback(
            characterCount: role == .user ? userCharacterCountEstimate : text.count,
            style: style
        )
    }
}

private extension SessionChatRow {
    /// A cut user message lays out only its shown part, plus the Show full message row.
    var userCharacterCountEstimate: Int {
        var limitedCount = 0
        var isLimited = false
        for case let .limitedText(_, text, _) in blocks {
            isLimited = true
            limitedCount += text.count + MessageTextLimit.charactersPerLine * 2
        }
        return isLimited ? limitedCount : text.count
    }
}

/// The composer's model notices (`session_chat.model_notice.*`, same keys on Android). Model
/// names come from the server and stay arguments.
nonisolated enum SessionChatModelNotice {
    static var loadFailed: LocalizedStringResource {
        LocalizedStringResource("session_chat.model_notice.load_failed", defaultValue: "Unable to load models. Tap Model to retry.")
    }

    /// The server no longer has the session's or draft's folder.
    static var folderMissing: LocalizedStringResource {
        LocalizedStringResource(
            "session_chat.folder_missing",
            defaultValue: "Folder not found on the server. It may have been moved or deleted."
        )
    }

    static var noneUsable: LocalizedStringResource {
        LocalizedStringResource(
            "session_chat.model_notice.none_usable",
            defaultValue: "No usable models are available. Tap Model to retry."
        )
    }

    static var variantUnavailable: LocalizedStringResource {
        LocalizedStringResource(
            "session_chat.model_notice.variant_unavailable",
            defaultValue: "Remembered Variant is unavailable. Using Default."
        )
    }

    static func modelUnavailable(using modelLabel: String) -> LocalizedStringResource {
        LocalizedStringResource(
            "session_chat.model_notice.model_unavailable",
            defaultValue: "Selected model is unavailable. Using \(modelLabel)."
        )
    }
}

/// A model variant as shown in the composer chip and picker: the server's variant name verbatim,
/// or the app's own "Default" (`session_chat.variant_default`, same key on Android).
enum SessionChatVariantText {
    static func label(_ variant: String?) -> OpenCodeText {
        guard let variant,
              variant.compare(ModelSelection.defaultVariantLabel, options: .caseInsensitive) != .orderedSame
        else { return OpenCodeText(LocalizedStringResource("session_chat.variant_default", defaultValue: "Default")) }
        return .verbatim(TitleCaseIdentifier.displayName(for: variant))
    }
}

struct SessionChatComposerState: Equatable {
    var text: String
    var attachments: [Attachment] = []
    var selectedModel: ModelSelection?
    var modelOptions: [ModelSelectionOption]
    var selectedMode: String
    var selectableAgents: [SelectableAgent] = SelectableAgent.fallback
    var selectedVariant: String?
    var modelNotice: LocalizedStringResource?
    var isModelSelectionReady = false
    var modelCatalogError: LocalizedStringResource?
    /// The server no longer has the folder this chat runs in; shown instead of `modelNotice`.
    var isFolderMissing = false
    var agentMentions: [AgentMention] = []
    var fileMentions: [FileMention] = []
    var skillMentions: [SkillMention] = []
    var cursor: Int = 0
    var selectionRevision: Int = 0
    var followUpDelivery: FollowUpDelivery = .steer
    var supportsFollowUpDelivery = false
    /// The server streams uploads (`POST /api/experimental/fs/write`), so any file can attach.
    var streamedUploadAvailable = false

    /// Send waits for every upload in flight (#644).
    var hasPendingUploads: Bool { attachments.contains(where: \.isUploadPending) }

    var selectedModeLabel: String {
        selectableAgents.first { $0.id.compare(selectedMode, options: .caseInsensitive) == .orderedSame }?.displayName
            ?? SelectableAgent.displayName(for: selectedMode)
    }

    /// The model chip: the server's model name, or app text while none is chosen, it loads, or
    /// loading failed.
    var selectedModelLabel: OpenCodeText {
        guard isModelSelectionReady || modelCatalogError != nil else {
            return OpenCodeText(LocalizedStringResource("session_chat.model_chip.loading", defaultValue: "Loading model\u{2026}"))
        }
        // A speed variant shows as its standard model: speed lives in Model options only.
        guard isModelSelectionReady, let label = selectedStandardOption?.modelLabel else {
            return OpenCodeText(LocalizedStringResource("session_chat.model_chip.placeholder", defaultValue: "Model"))
        }
        return .verbatim(label)
    }

    var selectedVariantLabel: OpenCodeText {
        SessionChatVariantText.label(selectedVariant)
    }

    var variantOptions: [String] {
        [ModelSelection.defaultVariantLabel] + (selectedModel?.option.variants ?? [])
    }

    /// The effort chip opens Model options: shown when the model has efforts or a fast speed.
    var canSelectVariant: Bool {
        selectedModel?.option.supportsVariants == true || selectedFastOption != nil
    }

    private var catalog: ModelSelectionCatalog {
        ModelSelectionCatalog(options: modelOptions, serverDefault: nil)
    }

    /// The selected model at standard speed.
    var selectedStandardOption: ModelSelectionOption? {
        selectedModel.map { catalog.standardOption(for: $0.option) }
    }

    /// The fast speed the Model options switch runs, when the selected model has one.
    var selectedFastOption: ModelSelectionOption? {
        selectedStandardOption.flatMap { catalog.fastOption(for: $0) }
    }

    /// The selected model runs at its fast speed.
    var isFastSelected: Bool {
        guard let selected = selectedModel?.option, let fast = selectedFastOption else { return false }
        return selected.modelID == fast.modelID
    }

    /// Efforts Model options lists for the staged speed.
    func modelOptionsVariants(fast: Bool) -> [String] {
        let option = fast ? selectedFastOption : selectedStandardOption
        return [ModelSelection.defaultVariantLabel] + (option?.variants ?? [])
    }

    /// How much the fast speed costs against standard, from input prices; nil when unknown.
    var fastPriceFactor: Double? {
        guard let standard = selectedStandardOption?.inputCostPerMillion, standard > 0,
              let fast = selectedFastOption?.inputCostPerMillion, fast > 0
        else { return nil }
        return fast / standard
    }

    var mentionRanges: [Range<Int>] {
        (agentMentions.map { $0.start ..< $0.end }
            + fileMentions.map { $0.start ..< $0.end }
            + skillMentions.map { $0.start ..< $0.end })
            .sorted { $0.lowerBound < $1.lowerBound }
    }

    /// A leading `!` makes Send run the draft as a shell command; see `ComposerShellCommand`.
    var isShellMode: Bool {
        ComposerShellCommand.isShellMode(text)
    }

    var hasSendableContent: Bool {
        if isShellMode {
            return ComposerShellCommand.command(text) != nil
        }
        return !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || !attachments.isEmpty
    }

    var canAttach: Bool {
        selectedModel?.option.canAttach == true || (selectedModel != nil && streamedUploadAvailable)
    }

    var canAttachPhotos: Bool {
        selectedModel?.option.canAttachPhotos == true || (selectedModel != nil && streamedUploadAvailable)
    }

    var canAttachFiles: Bool {
        selectedModel?.option.canAttachFiles == true || (selectedModel != nil && streamedUploadAvailable)
    }

    var attachmentSources: ComposerAttachmentSources {
        ComposerAttachmentSources(
            photos: canAttachPhotos,
            files: canAttachFiles,
            logFile: true,
            acceptsAnyType: streamedUploadAvailable
        )
    }
}

struct ComposerAttachmentSources: Equatable {
    let photos: Bool
    let files: Bool
    let logFile: Bool
    /// Streamed uploads take any file, so the gallery offers videos too and Files takes every type.
    var acceptsAnyType = false

    var isAttachEnabled: Bool { photos || files || logFile }
    var showsSourceSheet: Bool { logFile || (photos && files) }
}

enum SessionChatTimelineState: Equatable {
    case creating
    case loading
    case empty
    case ready
    case error
}

struct SessionRenameUiState: Equatable {
    var isDialogVisible = false
    var draftTitle = ""
    var isSubmitting = false
    var errorMessage: OpenCodeText?
}

enum SessionChatSnackbarTone: Equatable {
    case `default`
    case error
}

/// A button on a Session Chat snackbar.
enum SessionChatSnackbarAction: Equatable {
    /// Ask a failed `/btw` question again.
    case retrySideQuestion(UUID)
    /// Run a New session draft's failed first send again (#1004).
    case retryNewSession
    /// Send a prompt the server has not answered again.
    case retryStalledSend

    var label: String {
        switch self {
        case .retrySideQuestion, .retryNewSession, .retryStalledSend: "Retry"
        }
    }
}

struct SessionChatSnackbar: Equatable, Identifiable {
    let id: UInt64
    let message: String
    let tone: SessionChatSnackbarTone
    var action: SessionChatSnackbarAction? = nil
}

/// One finished stretch of dictation; a dictation is an ordered list of them.
struct DictationRecording: Equatable, Identifiable {
    let id: Int
    var text: String
    var durationSeconds: Double
}

/// Why the dictation card cannot record; each reason keeps its own copy and recovery action.
enum ComposerDictationUnavailable: Equatable {
    case permissionDenied
    case modelNotInstalled
    /// The system is fetching the speech model; 0...1, or nil before it reports any.
    case modelDownloading(progress: Double?)
    case modelDownloadFailed
    /// The recogniser stopped; nil uses the generic "Dictation stopped".
    case recognizerError(message: String?)

    /// A card about the on-device speech model; download updates may replace it.
    var isModel: Bool {
        switch self {
        case .modelNotInstalled, .modelDownloading, .modelDownloadFailed: true
        case .permissionDenied, .recognizerError: false
        }
    }
}

enum ComposerDictationPhase: Equatable {
    /// A take is listening.
    case recording
    /// Done was tapped: the session is delivering the take's final text.
    case transcribing
    /// The recordings wait to be inserted, edited, or discarded.
    case review
    case unavailable(ComposerDictationUnavailable)
}

/// One stretch of listening that becomes a recording when it finishes.
struct DictationTake: Equatable {
    let id: Int
    /// nil means review. An empty preview still requests the whole final transcript.
    var sendPreview: String?
    /// Re-record: the recording this take replaces in place.
    var replacesId: Int?
    var committed: String = ""
    var volatile: String = ""
    var level: Double = 0
    var startedAt: Date
    /// Set when Done stops the clock.
    var durationSeconds: Double?

    /// The text heard so far, without surrounding space.
    var heard: String {
        (committed + volatile).trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

enum DictationNoticeKind: Equatable {
    case cleared
    case deleted
    case discarded
    case originalKept
    case noSpeech
}

/// The second line of a notice.
enum DictationNoticeDetail: Equatable {
    case recordingCount(Int)
    /// The deleted recording's text.
    case text(String)
    case originalKept
}

/// A short-lived message about the last dictation change, with Undo where it can be undone.
struct DictationNotice: Equatable, Identifiable {
    let id: Int
    let kind: DictationNoticeKind
    var detail: DictationNoticeDetail?
    var canUndo: Bool
}

/// What the dictation session should be doing for the card's current state.
enum DictationSessionDemand: Equatable {
    case idle
    case listen(takeID: Int)
    case finish(takeID: Int)
}

struct ComposerDictationUiState: Equatable {
    var phase: ComposerDictationPhase
    var warning: DictationReviewWarning?
    var recordings: [DictationRecording] = []
    /// The recording tapped in Review.
    var selectedId: Int?
    /// Set while recording or transcribing.
    var take: DictationTake?
    var languageLabel: String = ""
    var onDevice: Bool = true
    /// False when the engine writes text only after Done.
    var textAtPauses = true

    var sessionDemand: DictationSessionDemand {
        guard let take else { return .idle }
        switch phase {
        case .recording: return .listen(takeID: take.id)
        case .transcribing: return .finish(takeID: take.id)
        case .review, .unavailable: return .idle
        }
    }

    var isCapturing: Bool {
        phase == .recording || phase == .transcribing
    }
}

extension DictationSessionDemand {
    init(_ state: ComposerDictationUiState?) {
        self = state?.sessionDemand ?? .idle
    }
}

struct SessionChatUiState: Equatable {
    var sessionID: String
    var sessionTitle: String
    /// Smart project label for top-bar chrome; nil when worktree missing.
    var projectLabel: String? = nil
    /// The project badge, resolved while drawing so a changed icon shows at once.
    var projectBadge: BadgeSubject? = nil
    /// True when the subtitle is a worktree checkout name instead of the project letter.
    var worktreeCheckout: Bool = false
    var sessionBranchPill: SessionChatBranchPillUiState? = nil
    var timeline: SessionChatTimelineState
    var messages: [SessionChatRow]
    var pendingPrompts: [PendingPrompt] = []
    /// Projected timeline frame with declared ID sets. Reused when only
    /// composer / session-info / review / command republish.
    var timelineFrame: TimelineFrame = .empty
    var composer: SessionChatComposerState
    var isSending: Bool = false
    var isRefreshing: Bool = false
    var hasOlder: Bool = false
    var isLoadingOlder: Bool = false
    var isAborting: Bool = false
    var sessionStatusLabel: SessionTurnLabel?
    /// The turn pill's Working/Retrying/Compacting label; `.idle` (shown as Done) after the turn ends.
    var workingIndicatorLabel: SessionTurnLabel? = nil
    /// Live rate-limit countdown. Hidden for content-filter retries.
    var retryCard: SessionRetryCard? = nil
    /// The session is in `retry` status: the composer owns the countdown, failure marks show none.
    var isRetrying: Bool = false
    /// True while the turn pill fades out.
    var workingIndicatorFading: Bool = false
    /// The turn is running and not waiting on the user: what makes a rail or card live.
    var isTurnWorking: Bool = false
    /// The thought streaming at the end of the working turn. The turn pill reads Thinking and
    /// opens it (#1118).
    var liveThoughtPartID: String? = nil
    /// The thought sheet opened from the turn pill, resolved again on every publish so it
    /// streams and then settles in place.
    var presentedThought: SessionChatThoughtSheetState? = nil
    /// Bottom-right Syncing pill label while cached or catching-up messages wait for network confirmation.
    var syncingIndicatorLabel: String? = nil
    var sessionTodos: [SessionTodo] = []
    var sessionTodosVisible: Bool = false
    var sessionTodosFinished: Bool = false
    var sessionTodoActivePreview: SessionTodo?
    var sessionTodoCompletedCount: Int = 0
    var sessionTodoTotalCount: Int = 0
    /// Subagents this session started, in background work panel order.
    var subagents: [SessionChatSubagent] = []
    /// The background work pill; nil when no subagent or shell works or waits.
    var backgroundWorkPill: SessionChatBackgroundWorkPill? = nil
    /// A subagent finished since the background work panel's Done tab was last viewed (#966).
    var backgroundWorkDoneUnseen: Bool = false
    /// Running shells of this session, in start order: the panel's Shells section.
    var shells: [AgentShell] = []
    /// The open shell output sheet; nil when closed.
    var shellOutput: SessionChatShellOutputState? = nil
    var connectionStatus: SessionConnectionStatus = .offline
    var canMutate = false
    var composerEnabled = false
    var pendingSend: PendingSend? = nil
    var messagesFromCache: Bool = false
    var contextUsageFraction: Double?
    var errorMessage: String?
    var snackbar: SessionChatSnackbar?
    var isLifecycleActionInFlight: Bool = false
    var shouldLeaveSession: Bool = false
    var permissionRequest: PermissionRequest?
    /// 1-based position of `permissionRequest` among the waiting permissions.
    var permissionQueuePosition: Int = 1
    var permissionQueueCount: Int = 0
    /// The subagent asking for `permissionRequest`; nil for the session's own requests.
    var permissionAttribution: InboxRequestAttribution?
    /// The permission dock is collapsed to a "Review permission" pill above the composer.
    var permissionDockHidden: Bool = false
    var permissionSubmitting: Bool = false
    var permissionErrorMessage: String?
    /// "Deny with a note" draft for `permissionRequest`; non-nil shows the note step.
    var permissionNote: PermissionNoteDraft?
    /// Other waiting permission requests in `permissionRequest`'s session, which a deny also rejects.
    var permissionOtherPendingInSessionCount: Int = 0
    var questionRequest: QuestionRequest?
    /// 1-based position of `questionRequest` among the waiting question requests.
    var questionQueuePosition: Int = 1
    var questionQueueCount: Int = 0
    /// The subagent asking `questionRequest`; nil for the session's own questions.
    var questionAttribution: InboxRequestAttribution?
    /// The question panel is collapsed to an "Answer question" pill above the composer.
    var questionDockHidden: Bool = false
    /// Bumped each time a pill opens the permission or question panel; the panel pulses on change.
    var inboxPanelPulse = 0
    var questionWizardIndex: Int = 0
    var questionSelectedLabels: [String] = []
    var questionCustomText = ""
    var questionCustomSelected = false
    var questionSubmitting = false
    var questionErrorMessage: String?
    var reviewChangesMessageID: String?
    var reviewChangesSummary: ReviewChangesSummary?
    var supportsSessionMessageDiff: Bool = true
    var supportsSessionArchive: Bool = true
    /// When the open session was archived; Session Chat shows the archived banner while set.
    var archivedAtEpochMs: Int64?
    /// The archived banner offers Unarchive (servers that can restore archived sessions).
    var supportsArchivedSessions: Bool = false
    /// Move to worktree is a v2 server feature.
    var supportsSessionMove: Bool = false
    var moveSheetVisible = false
    var moveInFlight = false
    /// Where the server moved this session (`session.moved`); the screen rebinds to it.
    var movedDirectory: String?
    var rename = SessionRenameUiState()
    var slashSuggestionsVisible = false
    var slashSuggestions: [SessionChatSlashSuggestion] = []
    var atSuggestionsVisible = false
    var atSuggestions: [SessionChatAtSuggestion] = []
    var commandsSheetVisible = false
    var visibleClientSlashActions: [ClientSlashAction] = []
    var mcpPageVisible = false
    var mcpServers: [McpServer] = []
    var mcpLoading = false
    var mcpErrorMessage: String?
    var mcpSummary: McpServerSummary = .empty
    var forkDialogVisible = false
    var forkDraftTitle = ""
    var forkSubmitting = false
    var forkErrorMessage: String?
    var forkResultVisible = false
    var forkedSessionTitle = ""
    var pendingSessionReplace: ChildSessionNavigationTarget?
    var pendingTerminalOpen: PendingTerminalOpen?
    var pendingFilesOpen: PendingFilesOpen?
    var hasPendingRevert = false
    /// Step rails (`SessionChatStepRailBlock.id`) the user unfolded (#779).
    var unfoldedStepRails: Set<String> = []
    /// The activity card (`SessionChatActivityCardBlock.id`) whose live sheet is open (#779).
    var presentedActivityCard: String?
    /// The step (`SessionChatStep.id`) of the presented card whose detail the sheet shows; nil shows the list.
    var activityCardDetailStepId: String?
    /// What each running child session on a live activity card is doing, by child session id.
    var childActivities: [String: SessionChatChildActivity] = [:]
    /// What the trailing activity card's footer band shows after the footer hold, by card id (#779).
    var activityCardFooters: [String: SessionChatActivityFooter] = [:]
    /// In-flight steps not rendered yet: seen running for less than the entry debounce (#779).
    var debouncedStepIDs: Set<String> = []
    /// The image viewer open over a gallery: its images and the shown page (#898).
    var imageViewer: SessionChatImageViewerState?
    /// One-time Timeline Style picker for updated installs (#805).
    var timelineStylePickerVisible = false
    var dictation: ComposerDictationUiState? = nil
    var dictationNotice: DictationNotice? = nil
    /// `/btw` side questions: composer mode, chips above the composer and the answer sheet.
    var sideQuestions = SessionChatSideQuestionsUiState()
    /// Set while the screen is a New session draft (#1004): nothing exists on the server yet.
    var draft: SessionChatDraftUiState? = nil
    /// The checkout the screen is bound to. A draft moves it; its first send may create it.
    var directory: String = ""
    /// The session's `/goal`; nil when it has none, on v1, or without the goal plugin.
    var goal: SessionChatGoalUiState? = nil
    /// The server lists a `goal` command, so a `/goal …` draft gets its hint and limit.
    var goalCommandAvailable = false

    /// A permission, question, or Screen Model-owned sheet or dialog would sit under the
    /// Timeline Style picker.
    var blocksTimelineStylePicker: Bool {
        permissionRequest != nil
            || questionRequest != nil
            || commandsSheetVisible
            || presentedActivityCard != nil
            || imageViewer != nil
            || mcpPageVisible
            || forkDialogVisible
            || forkResultVisible
            || rename.isDialogVisible
    }

    var latestCompletedUserMessageID: String? {
        var latest: String?
        var candidate: SessionChatRow?
        for message in messages {
            if message.role == .user {
                candidate = message.isPending || message.isStreaming ? nil : message
            } else if message.role != .notice, let candidate, !message.isPending, !message.isStreaming {
                latest = candidate.id
            }
        }
        return latest
    }

    /// The server rejects a last-turn diff when a folder move sits between assistant steps of
    /// that turn. Snapshots from the two folders cannot be compared, so callers should not open
    /// Changes. The span ends at the next prompt: a steered follow-up in the same server turn
    /// is not visible here, and the Changes screen still explains that rejection.
    func lastTurnSpansLocationChange(messageID: String) -> Bool {
        guard let start = messages.firstIndex(where: { $0.id == messageID && $0.role == .user }) else { return false }
        let rest = messages.index(after: start)
        guard rest < messages.endIndex else { return false }
        var sawAssistant = false
        var sawMoveAfterAssistant = false
        for message in messages[rest...] {
            if message.role == .user { break }
            if message.isLocationMove {
                if sawAssistant { sawMoveAfterAssistant = true }
                continue
            }
            if message.role == .assistant {
                if sawMoveAfterAssistant { return true }
                sawAssistant = true
            }
        }
        return false
    }

    func changesNavigationTarget(worktree: String) -> ChangesNavigationTarget {
        ChangesNavigationTarget(
            sessionID: sessionID,
            worktree: worktree,
            messageID: latestCompletedUserMessageID,
            initialSource: .workingTree
        )
    }

    func reviewChangesNavigationTarget(worktree: String) -> ChangesNavigationTarget? {
        guard supportsSessionMessageDiff,
              reviewChangesSummary?.fileCount ?? 0 > 0,
              let messageID = reviewChangesMessageID else { return nil }
        return ChangesNavigationTarget(
            sessionID: sessionID,
            worktree: worktree,
            messageID: messageID,
            initialSource: .lastTurn
        )
    }

    func owningTurnMessageID(assistantMessageID: String) -> String? {
        var candidate: String?
        for message in messages {
            if message.id == assistantMessageID {
                return candidate
            }
            if message.role == .user, !message.isPending, !message.isStreaming {
                candidate = message.id
            }
        }
        return nil
    }

    func fileChangeNavigationTarget(
        worktree: String,
        assistantMessageID: String,
        initialFilePath: String?
    ) -> ChangesNavigationTarget? {
        guard supportsSessionMessageDiff,
              let messageID = owningTurnMessageID(assistantMessageID: assistantMessageID) else { return nil }
        return ChangesNavigationTarget(
            sessionID: sessionID,
            worktree: worktree,
            messageID: messageID,
            initialSource: .lastTurn,
            initialFilePath: initialFilePath
        )
    }

    static func initial(
        sessionID: String,
        sessionTitle: String,
        timeline: SessionChatTimelineState = .loading
    ) -> SessionChatUiState {
        SessionChatUiState(
            sessionID: sessionID,
            sessionTitle: sessionTitle,
            timeline: timeline,
            messages: [],
            timelineFrame: .empty,
            composer: SessionChatComposerState(
                text: "",
                selectedModel: nil,
                modelOptions: [],
                selectedMode: SelectableAgent.defaultID,
                selectedVariant: nil,
                modelNotice: nil
            )
        )
    }
}

enum SessionChatComposerKind: Equatable {
    case permission
    case question
    case childLockout
    case prompt

    static func resolve(isChildSession: Bool, hasPermission: Bool, hasQuestion: Bool) -> SessionChatComposerKind {
        if hasPermission { return .permission }
        if hasQuestion { return .question }
        if isChildSession { return .childLockout }
        return .prompt
    }

    /// What the composer shows now: an open (not collapsed) request panel wins over the prompt.
    static func resolve(isChildSession: Bool, uiState: SessionChatUiState) -> SessionChatComposerKind {
        resolve(
            isChildSession: isChildSession,
            hasPermission: uiState.permissionRequest != nil && !uiState.permissionDockHidden,
            hasQuestion: uiState.questionRequest != nil && !uiState.questionDockHidden
        )
    }
}

enum ReviewChangesPillVisibility {
    static func shouldShow(summary: ReviewChangesSummary?) -> Bool {
        (summary?.fileCount ?? 0) > 0
    }
}

enum SessionBranchPillVisibility {
    static func shouldShow(pill: SessionChatBranchPillUiState?, hideFloatStack: Bool) -> Bool {
        pill != nil && !hideFloatStack
    }
}

/// Timing of the Syncing pill in the bottom-right slot.
enum SessionChatSyncingPillTiming {
    /// Syncing waits this long before it shows, so a fast catch-up does not flash.
    static let showDelay: Duration = .milliseconds(400)
    /// Once shown, Syncing stays at least this long.
    static let minimumVisible: Duration = .milliseconds(600)
}

struct ReviewChangesSummary: Equatable {
    let fileCount: Int
    let additions: Int
    let deletions: Int
    let messageID: String?

    init(fileCount: Int, additions: Int, deletions: Int, messageID: String? = nil) {
        self.fileCount = fileCount
        self.additions = additions
        self.deletions = deletions
        self.messageID = messageID
    }

    init?(files: [FileDiff], messageID: String? = nil) {
        guard !files.isEmpty else { return nil }
        self.init(
            fileCount: files.count,
            additions: files.reduce(0) { $0 + $1.additions },
            deletions: files.reduce(0) { $0 + $1.deletions },
            messageID: messageID
        )
    }
}

/// Copy for a last-turn diff the server will not build because the turn moved folders.
enum TurnDiffUnavailable {
    static var message: String {
        String(localized: "changes.error.turn_moved_folders", defaultValue: "This turn moved folders, so its changes can't be shown together.")
    }
    private static let serverMarker = "Turn range spans a location change"

    static func userFacing(_ error: Error) -> String? {
        let text: String?
        if case let .http(_, message) = error as? SessionError {
            text = message
        } else {
            text = error.localizedDescription
        }
        guard let text, text.contains(serverMarker) else { return nil }
        return message
    }
}

struct ChangesNavigationTarget: Hashable {
    let sessionID: String
    let worktree: String
    let messageID: String?
    let initialSource: ChangeSource
    let initialFilePath: String?

    init(
        sessionID: String,
        worktree: String,
        messageID: String?,
        initialSource: ChangeSource = .workingTree,
        initialFilePath: String? = nil
    ) {
        self.sessionID = sessionID
        self.worktree = worktree
        self.messageID = messageID
        self.initialSource = initialSource
        self.initialFilePath = initialFilePath
    }
}

/// A session Session Chat pushes: a child (subagent) session, a fork, or a new session.
/// Only a child carries `parentID`; forks and new sessions are top-level and promptable.
struct ChildSessionNavigationTarget: Hashable {
    let sessionID: String
    let sessionTitle: String
    let worktree: String
    let optimisticNavigationInstanceID: UUID?
    let parentID: String?

    init(
        sessionID: String,
        sessionTitle: String,
        worktree: String,
        optimisticNavigationInstanceID: UUID?,
        parentID: String? = nil
    ) {
        self.sessionID = sessionID
        self.sessionTitle = sessionTitle
        self.worktree = worktree
        self.optimisticNavigationInstanceID = optimisticNavigationInstanceID
        self.parentID = parentID
    }

    var sessionListItem: SessionListItem {
        SessionListItem(
            id: sessionID,
            title: sessionTitle,
            worktree: worktree,
            optimisticNavigationInstanceID: optimisticNavigationInstanceID,
            parentID: parentID
        )
    }
}

/// The full picture of one viewer page. A page opens on its thumbnail; one without the full
/// picture loads it (`loading`) and then shows it (`full`) or stays on the thumbnail (`failed`).
enum SessionChatFullImageState: Equatable {
    case thumbnail
    case loading
    case full
    case failed
}

/// The image viewer over one gallery: every image of the group and the page shown.
struct SessionChatImageViewerState: Equatable {
    /// In gallery order. An image is replaced by its full copy once that arrives.
    private(set) var images: [FilePart]
    var index: Int
    /// The message each image came from, when the gallery knows it.
    let messageID: String?
    private(set) var fullImages: [String: SessionChatFullImageState]

    init(images: [FilePart], index: Int, messageID: String? = nil) {
        self.images = images
        self.index = index
        self.messageID = messageID
        self.fullImages = Dictionary(
            images.map { ($0.id, MessageImageLoader.isFull($0) ? SessionChatFullImageState.full : .thumbnail) },
            uniquingKeysWith: { first, _ in first }
        )
    }

    var currentImage: FilePart? { images.indices.contains(index) ? images[index] : nil }

    func fullState(of imageID: String) -> SessionChatFullImageState {
        fullImages[imageID] ?? .thumbnail
    }

    mutating func setLoading(_ imageID: String) {
        fullImages[imageID] = .loading
    }

    mutating func setFailed(_ imageID: String) {
        fullImages[imageID] = .failed
    }

    /// Swaps in the full copy; keeps the thumbnail the gallery already had.
    mutating func setFull(_ image: FilePart) {
        guard let position = images.firstIndex(where: { $0.id == image.id }) else { return }
        images[position] = MessageMedia.merge(prior: images[position], next: image)
        fullImages[image.id] = .full
    }
}

struct SessionChatTimelineRegionState: Equatable {
    var timeline: SessionChatTimelineState = .loading
    var messages: [SessionChatRow] = []
    var isRefreshing: Bool = false
    var messagesFromCache: Bool = false
    var isSyncingMessages: Bool = false
    var hasOlder: Bool = false
    var isLoadingOlder: Bool = false
    var errorMessage: String?
    /// Step rails whose earlier settled steps are shown instead of folded (#779).
    var unfoldedStepRails: Set<String> = []
    /// The activity card whose live sheet is open; resolved from `messages` by id (#779).
    var presentedActivityCard: String?
    /// The presented card's step whose detail the sheet shows instead of the list.
    var activityCardDetailStepId: String?
    /// Observed activity of running child sessions on activity cards, by child session id.
    var childActivities: [String: SessionChatChildActivity] = [:]
    /// What the trailing activity card's footer band shows after the footer hold, by card id (#779).
    var activityCardFooters: [String: SessionChatActivityFooter] = [:]
    /// In-flight steps not rendered yet: seen running for less than the entry debounce (#779).
    var debouncedStepIDs: Set<String> = []
    /// The image viewer open over a gallery (#898).
    var imageViewer: SessionChatImageViewerState?

    var knownChildSessionIDs: Set<String> {
        Set(
            messages.flatMap { message in
                message.blocks.flatMap { block -> [String] in
                    switch block {
                    case .childSessionRow(_, let row):
                        [row.childSessionId].compactMap { $0 }
                    case .toolCard(_, let card):
                        if card.status == .pending || card.status == .running {
                            [card.childSessionId].compactMap { $0 }
                        } else {
                            []
                        }
                    case .stepRail(_, let rail):
                        // Same set as the standard timeline: child sessions that did not fail.
                        rail.steps.compactMap { step in
                            step.status == .failed ? nil : step.childSession?.childSessionId
                        }
                    case .activityCard(_, let card):
                        card.steps.compactMap { step in
                            step.status == .failed ? nil : step.childSession?.childSessionId
                        }
                    default:
                        []
                    }
                }
            }
        )
    }
}

struct SessionChatSlashSuggestion: Equatable, Identifiable {
    let id: String
    let title: String
    let subtitle: String?
    let badge: String?
    let commandName: String
}

struct SessionChatAtSuggestion: Equatable, Identifiable {
    let id: String
    let title: String
    let subtitle: String?
    let agentName: String?
    let filePath: String?
    let isDirectory: Bool

    init(
        id: String,
        title: String,
        subtitle: String?,
        agentName: String? = nil,
        filePath: String? = nil,
        isDirectory: Bool = false
    ) {
        self.id = id
        self.title = title
        self.subtitle = subtitle
        self.agentName = agentName
        self.filePath = filePath
        self.isDirectory = isDirectory
    }
}

extension SessionChatAtSuggestion {
    /// File suggestions show their file-type icon; agent suggestions show the agent glyph.
    var leadingIcon: OpenCodeComposerSuggestionItem.LeadingIcon? {
        if let filePath {
            return .file(path: filePath, kind: isDirectory ? .directory : .file)
        }
        return agentName == nil ? nil : .icon(.agent)
    }
}

struct SessionChatComposerRegionState: Equatable {
    var composer: SessionChatComposerState = SessionChatComposerState(
        text: "",
        selectedModel: nil,
        modelOptions: [],
        selectedMode: SelectableAgent.defaultID,
        selectedVariant: nil,
        modelNotice: nil
    )
    var isSending: Bool = false
    var sendProgressPercent: Int? = nil
    /// Set while a prompt upload has gone unanswered; each new value shows "Still sending…" again.
    var sendStallNotice: Int? = nil
    var isAborting: Bool = false
    var errorMessage: String?
    var abortErrorMessage: String?
    var serverCommands: [ServerCommand] = []
    var mentionableAgents: [MentionableAgent] = []
    var slashSuggestionsVisible = false
    var slashSuggestions: [SessionChatSlashSuggestion] = []
    var atSuggestionsVisible = false
    var atSuggestions: [SessionChatAtSuggestion] = []
    var fileSuggestions: [SessionChatAtSuggestion] = []
    var fileSuggestionQuery: String?
    var followUpNotice: String?
}

extension ServerCommand {
    func toSlashSuggestion() -> SessionChatSlashSuggestion {
        SessionChatSlashSuggestion(
            id: name,
            title: Self.commandToken(name),
            subtitle: description,
            badge: { () -> String? in
                switch source {
                case .skill: String(localized: "session_chat.suggestion.badge_skill", defaultValue: "skill")
                case .mcp: String(localized: "session_chat.suggestion.badge_mcp", defaultValue: "mcp")
                case .command: nil
                }
            }(),
            commandName: name
        )
    }

    /// What the user types for a command: `/name`. Syntax, never translated.
    private static func commandToken(_ name: String) -> String { "/" + name }
}

extension MentionableAgent {
    func toAtSuggestion() -> SessionChatAtSuggestion {
        SessionChatAtSuggestion(
            id: name,
            title: Self.mentionToken(name),
            subtitle: description,
            agentName: name
        )
    }

    /// What the user types to mention an agent: `@name`. Syntax, never translated.
    private static func mentionToken(_ name: String) -> String { "@" + name }
}

extension ProjectEntry {
    func toFileSuggestion() -> SessionChatAtSuggestion {
        SessionChatAtSuggestion(
            id: "file:\(relativePath)",
            title: relativePath,
            subtitle: String(localized: "session_chat.suggestion.file", defaultValue: "File"),
            filePath: relativePath,
            isDirectory: isDirectory
        )
    }
}

struct SessionInfoRegionState: Equatable {
    var sessionID: String = ""
    var sessionTitle: String = ""
    var sessionStatusLabel: SessionTurnLabel?
    var retryCard: SessionRetryCard?
    var isRetrying = false
    var hasResolvedSessionStatus = false
    /// Sessions in this directory the server reports running, so subagent rows follow their child sessions.
    var busySessionIDs: Set<String> = []
    var connectionStatus: SessionConnectionStatus = .offline
    var canMutate = false
    var composerEnabled = false
    var rename = SessionRenameUiState()
    var isLifecycleActionInFlight = false
    var lifecycleErrorMessage: String?
    var shouldLeaveSession = false
    var errorMessage: String?
    /// When the open session was archived; nil while it is not (or not loaded yet).
    var archivedAtEpochMs: Int64?

    mutating func applyStatus(
        authoritative: SessionTurnLabel?,
        hasResolved: Bool = true,
        retryCard: SessionRetryCard? = nil,
        isRetrying: Bool = false
    ) {
        sessionStatusLabel = authoritative
        hasResolvedSessionStatus = hasResolved
        self.retryCard = retryCard
        self.isRetrying = isRetrying
    }
}

struct PendingSend: Equatable {
    let queuedAtMs: Int64
}

/// The note typed in "Deny with a note" for one permission request. While it exists for the
/// shown request, the permission prompt shows the note step instead of its actions.
struct PermissionNoteDraft: Equatable {
    let requestID: String
    var text: String = ""

    /// What Send sends: the note without surrounding whitespace.
    var trimmedText: String {
        text.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    var canSend: Bool { !trimmedText.isEmpty }
}

struct SessionChatInboxRegionState: Equatable {
    /// The session the inbox is bound to; requests from any other session are a subagent's.
    var rootSessionID = ""
    var permissionRequests: [PermissionRequest] = []
    /// The permission request the panel pages to; nil or gone means the first one.
    var permissionSelectedID: String?
    /// The pending permission the user tucked away to reach the composer (never rejects it).
    var permissionHiddenID: String?
    var permissionSubmittingID: String?
    var permissionError: String?
    var permissionTopologyError: String?
    /// "Deny with a note" draft; only ever for the shown request (paging or the request
    /// going away clears it).
    var permissionNote: PermissionNoteDraft?
    /// Sessions loaded to place descendant permission requests; also names the asking subagent.
    var permissionSessions: [Session] = []
    var questionRequests: [QuestionRequest] = []
    /// The question request the panel pages to; nil or gone means the first one.
    var questionSelectedID: String?
    /// The pending question the user collapsed to an "Answer question" pill (never dismisses it).
    var questionHiddenID: String?
    var questionSubmittingID: String?
    var questionError: String?
    var questionTopologyError: String?
    var questionSessions: [Session] = []
    var questionWizardIndex = 0
    var questionDrafts: [Int: QuestionAnswerDraft] = [:]
    var sessionTodos: [SessionTodo] = []
    /// Bumped each time a pill opens the permission or question panel, so the panel pulses.
    var panelPulse = 0

    var permissionPageIndex: Int {
        InboxRequestPaging.index(ids: permissionRequests.map(\.id), selectedID: permissionSelectedID)
    }

    var visiblePermissionRequest: PermissionRequest? {
        permissionRequests.isEmpty ? nil : permissionRequests[permissionPageIndex]
    }

    /// The question request the panel pages to, regardless of a waiting permission.
    var selectedQuestionRequest: QuestionRequest? {
        guard !questionRequests.isEmpty else { return nil }
        return questionRequests[questionPageIndex]
    }

    var questionPageIndex: Int {
        InboxRequestPaging.index(ids: questionRequests.map(\.id), selectedID: questionSelectedID)
    }

    var visibleQuestionRequest: QuestionRequest? {
        permissionRequests.isEmpty ? selectedQuestionRequest : nil
    }

    /// True while the shown permission is the one the user hid; paging or a new request shows again.
    var isPermissionDockHidden: Bool {
        permissionHiddenID != nil && visiblePermissionRequest?.id == permissionHiddenID
    }

    /// True while the shown question is the one the user collapsed.
    var isQuestionDockHidden: Bool {
        questionHiddenID != nil && visibleQuestionRequest?.id == questionHiddenID
    }

    /// Other waiting permission requests of the shown request's session; a deny rejects them too.
    var otherPendingPermissionsInVisibleSession: Int {
        guard let visible = visiblePermissionRequest else { return 0 }
        return permissionRequests.filter { $0.sessionID == visible.sessionID && $0.id != visible.id }.count
    }

    var visiblePermissionAttribution: InboxRequestAttribution? {
        visiblePermissionRequest.flatMap {
            InboxRequestAttribution.resolve(
                requestSessionID: $0.sessionID, rootSessionID: rootSessionID, sessions: permissionSessions
            )
        }
    }

    var visibleQuestionAttribution: InboxRequestAttribution? {
        visibleQuestionRequest.flatMap {
            InboxRequestAttribution.resolve(
                requestSessionID: $0.sessionID, rootSessionID: rootSessionID, sessions: questionSessions
            )
        }
    }

    var questionDraft: QuestionAnswerDraft {
        questionDrafts[questionWizardIndex] ?? QuestionAnswerDraft()
    }
}

struct SessionChatReviewChangesRegionState: Equatable {
    var messageID: String?
    var summary: ReviewChangesSummary?
}

struct SessionChatRepoStripRegionState: Equatable {
    /// False until the server reports a current branch for the worktree.
    var isAvailable = false
    var branch = ""
    var defaultBranch: String?
    var files: [VcsFileStatus] = []
    var isExpanded = false
}

/// Floating session branch pill. Nil when the worktree branch is unknown.
struct SessionChatBranchPillUiState: Equatable {
    let summary: OpenCodeSessionBranchSummary

    var branch: String { summary.branch }
    var additions: Int { summary.additions }
    var deletions: Int { summary.deletions }

    /// `isWorktree` is the worktree-checkout mark the title chrome already uses.
    static func resolved(
        from region: SessionChatRepoStripRegionState,
        isWorktree: Bool = false
    ) -> SessionChatBranchPillUiState? {
        guard region.isAvailable, !region.branch.isEmpty else { return nil }
        return SessionChatBranchPillUiState(summary: OpenCodeSessionBranchSummary(
            branch: region.branch,
            baseBranch: region.defaultBranch,
            isWorktree: isWorktree,
            files: region.files.map {
                OpenCodeSessionBranchChangedFile(path: $0.path, additions: max(0, $0.additions), deletions: max(0, $0.deletions))
            }
        ))
    }
}

struct SessionChatCommandsRegionState: Equatable {
    var commandsSheetVisible = false
    var visibleActions: [ClientSlashAction] = []
    var mcpPageVisible = false
    var mcpServers: [McpServer] = []
    var mcpLoading = false
    var mcpErrorMessage: String?
    var mcpSummary: McpServerSummary = .empty
    var forkDialogVisible = false
    var forkDraftTitle = ""
    var forkSubmitting = false
    var forkErrorMessage: String?
    var forkResultVisible = false
    var forkedSessionTitle = ""
    var isCompacting = false
    var actionErrorMessage: String?
    var actionSuccessMessage: String?
    var pendingSessionReplace: ChildSessionNavigationTarget?
    var pendingTerminalOpen: PendingTerminalOpen?
    var pendingFilesOpen: PendingFilesOpen?
    var hasPendingRevert = false
}

struct PendingTerminalOpen: Equatable {
    let worktree: String
    let projectTitle: String
}

/// Files opened from the Commands sheet, rooted at the Session Chat worktree.
struct PendingFilesOpen: Equatable {
    let worktree: String
}

struct LatestModelHint: Equatable {
    let providerID: String
    let modelID: String
    let variant: String?
    let sentAtEpochMs: Int64?
    let source: ModelSelectionHistorySource
}

struct LatestAgentHint: Equatable {
    let mode: String
    let sentAtEpochMs: Int64?
}

struct ModelSelectionHistoryHints: Equatable {
    let user: LatestModelHint?
    let assistant: LatestModelHint?
    let userAgent: LatestAgentHint?
    let assistantAgent: LatestAgentHint?
}

enum ModelSelectionHistorySource: Equatable {
    case user
    case assistant
}

enum SessionConnectionStatus: String, Equatable, Sendable {
    case live
    case connecting
    case offline
    case authFailed

    init(label: LiveUpdatesLabel) {
        switch label {
        case .live:
            self = .live
        case .connecting:
            self = .connecting
        case .offline:
            self = .offline
        case .authFailed:
            self = .authFailed
        }
    }

    var openCodeStatus: OpenCodeSessionConnectionStatus {
        switch self {
        case .live:
            .live
        case .connecting:
            .connecting
        case .offline:
            .offline
        case .authFailed:
            .authFailed
        }
    }
}

enum SessionChatPickers {
    static let modelFilterThreshold = 10
}

struct PendingPrompt: Equatable, Identifiable, Sendable {
    let id: String
    let text: String
    let delivery: FollowUpDelivery
    var isSettling: Bool = false
}

extension SessionChatRow {
    func withSteer(_ steer: SessionChatSteer?) -> SessionChatRow {
        guard steer != self.steer else { return self }
        return SessionChatRow(
            id: id,
            role: role,
            text: text,
            metadataLabel: metadataLabel,
            pendingDelivery: pendingDelivery,
            isPending: isPending,
            isStreaming: isStreaming,
            renderedMarkdown: renderedMarkdown,
            blocks: blocks,
            modelProviderID: modelProviderID,
            modelID: modelID,
            contextInputTokens: contextInputTokens,
            sentAtEpochMs: sentAtEpochMs,
            steer: steer,
            isLayoutCollapsed: isLayoutCollapsed
        )
    }

    func withRenderedMarkdown(_ document: NativeMarkdownDocument?) -> SessionChatRow {
        SessionChatRow(
            id: id,
            role: role,
            text: text,
            metadataLabel: metadataLabel,
            pendingDelivery: pendingDelivery,
            isPending: isPending,
            isStreaming: isStreaming,
            renderedMarkdown: document,
            blocks: blocks,
            modelProviderID: modelProviderID,
            modelID: modelID,
            contextInputTokens: contextInputTokens,
            sentAtEpochMs: sentAtEpochMs,
            steer: steer
        )
    }
}
