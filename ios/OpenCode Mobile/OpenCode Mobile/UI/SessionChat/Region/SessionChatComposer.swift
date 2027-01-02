import Foundation

@MainActor
final class SessionChatComposer {
    /// Backoff for refetching a catalog that came back empty (a server still loading providers).
    nonisolated static let defaultCatalogRetryDelaysMs = [1_000, 2_000, 4_000]

    var onChange: (() -> Void)?

    private(set) var state = SessionChatComposerRegionState()

    private var sessionID: String
    private var worktree: String
    private let messageRepository: any MessageRepository
    private let modelCatalogStore: ModelCatalogStore
    private let commandRepository: any CommandRepository
    private let agentRepository: any AgentRepository
    private let sessionRepository: any SessionRepository
    private let sessionModelSelectionStore: any SessionModelSelectionStore
    private let composerDraftStore: any ComposerDraftStore
    /// The server this chat opened on. Drafts and model picks always save under it, even when a
    /// debounced write lands after a profile switch.
    private var boundIdentity: ModelSelectionConnectionIdentity?
    private let catalogRefresh = CoalescedRefresh()
    private let projectFilesRepository: (any ProjectFilesRepository)?
    private let activeConnectionManager: ActiveConnectionManager
    private let attachmentUploadRepository: (any AttachmentUploadRepository)?
    /// Uploads in flight by attachment id; cancelling the task aborts the request.
    private var uploadTasks: [String: Task<Void, Never>] = [:]
    private var uploadFractions: [String: Double] = [:]
    private let foregroundEventStream: (any ForegroundEventStream)?
    /// Favorites, visibility and remembered speeds of this chat's profile.
    let modelPreferencesStore: ModelPreferencesStore
    private var loadedCatalog: ModelSelectionCatalog?
    /// The model the user picked (or the session's history chose) per agent, by lowercased
    /// agent id, so switching back to an agent brings its model back. This chat only.
    private var agentModelPicks: [String: SessionModelSelection] = [:]
    private var cachedSelection: SessionModelSelection?
    private var newSessionPreference: SessionModelSelection?
    /// A New session draft's explicit model, agent or variant pick (#1004); it outranks the
    /// new-session preference, also after the draft moves to another project.
    private(set) var draftModelSelection: SessionModelSelection?
    private var initialSelectionState: InitialSelectionState = .loadingCache
    /// A selection seeded from the shared catalog is shown; the history reconcile is pending.
    private var isSelectionProvisional = false
    private var latestTimelineState: SessionChatTimelineRegionState?
    private var latestHistoryHints: ModelSelectionHistoryHints?
    private var lastSelectionTimestamp: Int64 = 0
    private var draftRevision = 0
    private var draftLoadGeneration = 0
    private var persistDraftTask: Task<Void, Never>?
    private var attachmentRevision = 0
    private var attachmentRevisions: [String: Int] = [:]
    private var serverCommandsTask: Task<Void, Never>?
    private var mentionableAgentsTask: Task<Void, Never>?
    private var selectableAgentsTask: Task<Void, Never>?
    private var loadedSelectableAgents = false
    private var seededSelectableAgents = false
    private var catalogLoadGeneration = 0
    private var catalogEventTask: Task<Void, Never>?
    private var catalogRefreshTask: Task<Void, Never>?
    private var catalogRefreshBurstHasChange = false
    private var catalogRetryTask: Task<Void, Never>?
    private let catalogRetryDelaysMs: [Int]
    private var fileSearchTask: Task<Void, Never>?
    private var fileSearchGeneration = 0
    var fileSearchDelayMs = 200
    /// How long a prompt upload may go unanswered before "Still sending…" offers Retry (#1002).
    var sendStallDelayMs = 20_000
    private var sendControl: PromptSendControl?
    private var sendStallTask: Task<Void, Never>?
    private var sendStallSequence = 0

    init(
        sessionID: String,
        worktree: String,
        messageRepository: any MessageRepository,
        modelCatalogStore: ModelCatalogStore,
        commandRepository: any CommandRepository,
        agentRepository: any AgentRepository,
        sessionRepository: any SessionRepository,
        sessionModelSelectionStore: any SessionModelSelectionStore,
        composerDraftStore: any ComposerDraftStore,
        activeConnectionManager: ActiveConnectionManager,
        foregroundEventStream: (any ForegroundEventStream)? = nil,
        projectFilesRepository: (any ProjectFilesRepository)? = nil,
        attachmentUploadRepository: (any AttachmentUploadRepository)? = nil,
        catalogRetryDelaysMs: [Int] = SessionChatComposer.defaultCatalogRetryDelaysMs,
        draftModelSelection: SessionModelSelection? = nil,
        modelPreferencesStore: ModelPreferencesStore? = nil
    ) {
        self.modelPreferencesStore = modelPreferencesStore ?? .inMemory()
        self.sessionID = sessionID
        self.draftModelSelection = draftModelSelection
        self.worktree = worktree
        self.messageRepository = messageRepository
        self.modelCatalogStore = modelCatalogStore
        self.commandRepository = commandRepository
        self.agentRepository = agentRepository
        self.sessionRepository = sessionRepository
        self.sessionModelSelectionStore = sessionModelSelectionStore
        self.composerDraftStore = composerDraftStore
        self.boundIdentity = activeConnectionManager.currentProfile().map(ModelSelectionConnectionIdentity.init(profile:))
        self.projectFilesRepository = projectFilesRepository
        self.activeConnectionManager = activeConnectionManager
        self.attachmentUploadRepository = attachmentUploadRepository
        self.foregroundEventStream = foregroundEventStream
        self.catalogRetryDelaysMs = catalogRetryDelaysMs
        seedFromCatalogStore()
        Task {
            await self.loadCachedSelection()
            self.applyOrLoadDraft()
        }
    }

    // MARK: New session draft (#1004)

    /// Puts a kept draft back: text, mentions and attachments. Uploads that were still running
    /// when the draft was left start again.
    func restoreDraftContent(_ draft: ComposerDraft, attachments: [Attachment]) {
        guard OptimisticSessionCreate.isPlaceholder(sessionID) else { return }
        if !draft.text.isEmpty {
            applyDraft(draft)
            draftRevision += 1
        }
        guard !attachments.isEmpty else { return }
        for attachment in attachments {
            attachmentRevision += 1
            attachmentRevisions[attachment.id] = attachmentRevision
        }
        updateComposer { $0.attachments = attachments }
        attachments.filter(\.isUploadPending).forEach(startUpload)
    }

    /// What the draft holds right now.
    var draftContent: (composer: ComposerDraft, attachments: [Attachment]) {
        (currentDraft(), state.composer.attachments)
    }

    /// The draft moved to another project or worktree: commands, agents and models load for the
    /// new checkout; text, attachments and an explicit model pick stay.
    func retargetDraft(worktree: String) {
        guard OptimisticSessionCreate.isPlaceholder(sessionID), worktree != self.worktree else { return }
        self.worktree = worktree
        serverCommandsTask?.cancel()
        mentionableAgentsTask?.cancel()
        selectableAgentsTask?.cancel()
        fileSearchTask?.cancel()
        fileSearchTask = nil
        fileSearchGeneration += 1
        catalogLoadGeneration += 1
        catalogRetryTask?.cancel()
        catalogRetryTask = nil
        loadedCatalog = nil
        loadedSelectableAgents = false
        seededSelectableAgents = false
        cachedSelection = nil
        newSessionPreference = nil
        agentModelPicks = [:]
        initialSelectionState = .loadingCache
        isSelectionProvisional = false
        state.serverCommands = []
        state.mentionableAgents = []
        state.composer.isModelSelectionReady = false
        // The last checkout's models, and what went wrong with them, do not apply here.
        state.composer.modelOptions = []
        state.composer.modelCatalogError = nil
        state.composer.modelNotice = nil
        state.composer.isFolderMissing = false
        seedFromCatalogStore()
        notifyChange()
        Task {
            await self.loadCachedSelection()
        }
        loadServerCommands()
        loadMentionableAgents()
        loadSelectableAgents()
    }

    /// The first send created the session (in `worktree`). Everything typed and picked stays, so
    /// the prompt goes out exactly as drafted.
    func promoteDraft(sessionID: String, worktree: String) {
        guard OptimisticSessionCreate.isPlaceholder(self.sessionID) else { return }
        self.sessionID = sessionID
        self.worktree = worktree
        draftModelSelection = nil
        notifyChange()
    }

    /// The normal sending state while the first send creates the worktree and session.
    func setDraftSending(_ sending: Bool) {
        state.isSending = sending
        if sending { state.errorMessage = nil }
        notifyChange()
    }

    /// The model, agent and variant shown now, as a selection to seed a new session with.
    var currentModelSelection: SessionModelSelection? {
        guard let selectedModel = state.composer.selectedModel else { return nil }
        return SessionModelSelection(
            providerID: selectedModel.option.providerID,
            modelID: selectedModel.option.modelID,
            variant: state.composer.selectedVariant,
            agentID: state.composer.selectedMode,
            savedAtEpochMs: Int64(Date().timeIntervalSince1970 * 1_000)
        )
    }

    private func markDraftSelection() {
        guard OptimisticSessionCreate.isPlaceholder(sessionID) else { return }
        draftModelSelection = currentModelSelection
        notifyChange()
    }

    func startCatalogLoads() {
        Task { await refreshUploadAvailability() }
        loadServerCommands()
        loadMentionableAgents()
        loadSelectableAgents()
        startCatalogEventRefresh()
    }

    func stopCatalogEventRefresh() {
        catalogEventTask?.cancel()
        catalogEventTask = nil
        catalogRefresh.cancel()
        catalogRefreshBurstHasChange = false
        catalogRefreshTask?.cancel()
        catalogRefreshTask = nil
        catalogRetryTask?.cancel()
        catalogRetryTask = nil
    }

    /// Refetches the model catalog when the server announces a provider or model change, or
    /// when the stream reconnects (the server may have restarted and announced its catalog
    /// while the stream was down), so an empty answer recovers without a manual retry.
    private func startCatalogEventRefresh() {
        guard let foregroundEventStream, catalogEventTask == nil else { return }
        catalogEventTask = Task { [weak self] in
            for await event in foregroundEventStream.events() {
                if Task.isCancelled { return }
                guard event.triggersModelCatalogRefresh else { continue }
                self?.refreshCatalogAfterServerUpdate(reason: event.type, isCatalogChange: !event.isStreamReconnect)
            }
        }
    }

    private func refreshCatalogAfterServerUpdate(reason: String, isCatalogChange: Bool) {
        // Any catalog change in a coalesced burst forces the reload.
        if isCatalogChange { catalogRefreshBurstHasChange = true }
        // A provider change announces many `model.updated` events: one reload covers the burst.
        catalogRefresh.request { [weak self] in
            guard let self else { return }
            let force = self.catalogRefreshBurstHasChange
            self.catalogRefreshBurstHasChange = false
            OpenCodeLog.sessionChat.info("model catalog refresh reason=\(reason) force=\(force)")
            self.catalogRefreshTask?.cancel()
            // A reconnect only needs an answer, so it joins a fetch already running (the bind's
            // own load); a catalog change needs one newer than it.
            self.catalogRefreshTask = Task { [weak self] in
                await self?.loadCatalog(force: force, emptyRetryAttempt: 0)
            }
        }
    }

    func reset() {
        catalogRetryTask?.cancel()
        catalogRetryTask = nil
        loadedCatalog = nil
        loadedSelectableAgents = false
        seededSelectableAgents = false
        cachedSelection = nil
        newSessionPreference = nil
        agentModelPicks = [:]
        initialSelectionState = .loadingCache
        isSelectionProvisional = false
        latestTimelineState = nil
        latestHistoryHints = nil
        draftRevision = 0
        attachmentRevision = 0
        attachmentRevisions = [:]
        cancelAllUploads()
        discardStoredAttachments(state.composer.attachments)
        state = SessionChatComposerRegionState()
        state.composer.followUpDelivery = SessionChatDisplayPreferences.shared.followUpDelivery
        notifyChange()
    }

    /// `force` asks the shared catalog for a fresh answer instead of joining one in flight.
    func loadCatalog(force: Bool = false) async {
        await loadCatalog(force: force, emptyRetryAttempt: 0)
    }

    /// `emptyRetryAttempt` is non-zero only for a backoff retry of an empty answer.
    private func loadCatalog(force: Bool, emptyRetryAttempt: Int) async {
        catalogLoadGeneration += 1
        let generation = catalogLoadGeneration
        let requestedWorktree = worktree
        let started = ContinuousClock.now
        if emptyRetryAttempt == 0 {
            catalogRetryTask?.cancel()
            catalogRetryTask = nil
        }
        do {
            let catalog = try await modelCatalogStore.refreshCatalog(worktree: requestedWorktree, force: force)
            let elapsedMs = Self.milliseconds(since: started)
            guard generation == catalogLoadGeneration else {
                // An older request must not overwrite the answer to a newer one, but while the
                // chip still waits it is the best answer there is; the newer one replaces it.
                if requestedWorktree == worktree, !catalog.options.isEmpty, loadedCatalog == nil {
                    OpenCodeLog.sessionChat.info(
                        "loadCatalog superseded answer applied options=\(catalog.options.count) ms=\(elapsedMs)"
                    )
                    applyCatalog(catalog)
                }
                return
            }
            OpenCodeLog.sessionChat.info(
                "loadCatalog options=\(catalog.options.count) default=\(catalog.serverDefault?.modelLabel ?? "-") ms=\(elapsedMs)"
            )
            if catalog.options.isEmpty {
                scheduleEmptyCatalogRetry(attempt: emptyRetryAttempt)
                // A server still loading must not hide a catalog this session already has.
                if loadedCatalog?.options.isEmpty == false { return }
            }
            applyCatalog(catalog)
        } catch {
            // A superseded refresh is cancelled; its failure is not the catalog's state.
            guard generation == catalogLoadGeneration, !Task.isCancelled else { return }
            let isFolderMissing = MissingFolderError.matches(error)
            OpenCodeLog.sessionChat.warning(
                "loadCatalog failed \(DiagnosticLogCause.summarize(error)) ms=\(Self.milliseconds(since: started))"
                    + (isFolderMissing ? " reason=folder-missing" : "")
            )
            if isFolderMissing {
                // Asking again does not bring the folder back; the notice names the real problem.
                let hasCatalog = loadedCatalog?.options.isEmpty == false
                updateComposer {
                    $0.isFolderMissing = true
                    if !hasCatalog {
                        $0.isModelSelectionReady = false
                        $0.modelCatalogError = SessionChatModelNotice.folderMissing
                        $0.modelNotice = nil
                    }
                }
                return
            }
            if emptyRetryAttempt > 0 || Self.isServerStarting(error) {
                scheduleEmptyCatalogRetry(attempt: emptyRetryAttempt)
            }
            // A failed refresh keeps the catalog and selection already shown.
            if loadedCatalog?.options.isEmpty == false { return }
            updateComposer {
                $0.isModelSelectionReady = false
                $0.modelCatalogError = SessionChatModelNotice.loadFailed
                $0.modelNotice = SessionChatModelNotice.loadFailed
            }
        }
    }

    /// v2 answers 503 while the folder's plugins still load.
    private static func isServerStarting(_ error: Error) -> Bool {
        if case ModelSelectionError.http(503, _) = error { return true }
        return false
    }

    var missingFolderDirectories: Set<String> { modelCatalogStore.missingFolders.directories }

    private static func milliseconds(since start: ContinuousClock.Instant) -> Int {
        Int(start.duration(to: .now) / .milliseconds(1))
    }

    private func scheduleEmptyCatalogRetry(attempt: Int) {
        guard attempt < catalogRetryDelaysMs.count else { return }
        let delayMs = catalogRetryDelaysMs[attempt]
        OpenCodeLog.sessionChat.info("model catalog empty; retry attempt=\(attempt + 1) delayMs=\(delayMs)")
        catalogRetryTask = Task { [weak self] in
            try? await Task.sleep(for: .milliseconds(delayMs))
            guard !Task.isCancelled else { return }
            await self?.loadCatalog(force: true, emptyRetryAttempt: attempt + 1)
        }
    }

    func loadServerCommands(force: Bool = false) {
        if !force, !state.serverCommands.isEmpty { return }
        serverCommandsTask?.cancel()
        serverCommandsTask = Task {
            do {
                let commands = try await commandRepository.listCommands(directory: worktree)
                guard !Task.isCancelled else { return }
                state.serverCommands = commands
                refreshComposerSuggestions(for: state.composer.text, cursor: state.composer.cursor)
                notifyChange()
            } catch {
                guard !Task.isCancelled else { return }
                OpenCodeLog.sessionChat.warning(
                    "server command catalog failed \(DiagnosticLogCause.summarize(error))"
                )
                // Keep any previously loaded catalog on transient refresh failures.
                refreshComposerSuggestions(for: state.composer.text, cursor: state.composer.cursor)
                notifyChange()
            }
        }
    }

    func loadSelectableAgents(force: Bool = false) {
        if !force, loadedSelectableAgents { return }
        selectableAgentsTask?.cancel()
        selectableAgentsTask = Task {
            do {
                let agents = try await modelCatalogStore.refreshSelectableAgents(worktree: worktree, force: force)
                guard !Task.isCancelled else { return }
                loadedSelectableAgents = true
                applySelectableAgents(agents)
            } catch {
                guard !Task.isCancelled else { return }
                OpenCodeLog.sessionChat.warning(
                    "selectable agent catalog failed \(DiagnosticLogCause.summarize(error))"
                )
                loadedSelectableAgents = true
                applyInitialSelectionIfReady()
            }
        }
    }

    func loadMentionableAgents(force: Bool = false) {
        if !force, !state.mentionableAgents.isEmpty { return }
        mentionableAgentsTask?.cancel()
        mentionableAgentsTask = Task {
            do {
                let agents = try await agentRepository.listMentionableAgents(directory: worktree)
                guard !Task.isCancelled else { return }
                state.mentionableAgents = agents
                refreshComposerSuggestions(for: state.composer.text, cursor: state.composer.cursor)
                notifyChange()
            } catch {
                guard !Task.isCancelled else { return }
                OpenCodeLog.sessionChat.warning(
                    "mentionable agent catalog failed \(DiagnosticLogCause.summarize(error))"
                )
                // Keep any previously loaded catalog on transient refresh failures.
                refreshComposerSuggestions(for: state.composer.text, cursor: state.composer.cursor)
                notifyChange()
            }
        }
    }

    func tryApplyInitialSelection(
        timelineState: SessionChatTimelineRegionState,
        historyHints: ModelSelectionHistoryHints
    ) {
        latestTimelineState = timelineState
        latestHistoryHints = historyHints
        applyInitialSelectionIfReady()
    }

    private func applyInitialSelectionIfReady() {
        guard initialSelectionState != .resolved, initialSelectionState != .failedWithFallback else { return }
        guard initialSelectionState != .loadingCache else { return }
        guard loadedSelectableAgents || seededSelectableAgents else { return }
        guard let catalog = loadedCatalog, !catalog.options.isEmpty else { return }
        guard let timelineState = latestTimelineState else { return }

        switch timelineState.timeline {
        case .creating, .loading:
            return
        case .error, .empty, .ready:
            guard let historyHints = latestHistoryHints else { return }
            resolveAndPublishInitialSelection(catalog: catalog, historyHints: historyHints)
        }
    }

    private func resolveAndPublishInitialSelection(
        catalog: ModelSelectionCatalog,
        historyHints: ModelSelectionHistoryHints
    ) {
        let staleCached = staleCachedSelection()
        let validCached = staleCached == nil ? cachedSelection : nil
        let validUserHint = historyHints.user.flatMap { hint in
            catalog.option(providerID: hint.providerID, modelID: hint.modelID) == nil ? nil : hint
        }
        let validAssistantHint = historyHints.assistant.flatMap { hint in
            catalog.option(providerID: hint.providerID, modelID: hint.modelID) == nil ? nil : hint
        }
        let validPreference = newSessionPreference.flatMap { value in
            catalog.option(providerID: value.providerID, modelID: value.modelID) == nil ? nil : value
        }
        let agentID = resolveSelectedAgentID(
            chooseInitialAgent(
                cached: validCached?.agentID,
                cachedAt: validCached?.savedAtEpochMs,
                userHint: historyHints.userAgent,
                assistantHint: historyHints.assistantAgent
            ) ?? state.composer.selectedMode,
            in: state.composer.selectableAgents
        )
        // Session pick, then the agent's configured model, then the new-session preference, then
        // the server default (which on both protocols follows the config's `model`).
        let sessionPick = chooseInitialSelection(
            cached: validCached,
            userHint: validUserHint,
            assistantHint: validAssistantHint,
            preference: nil
        )
        let agentDefault = sessionPick == nil ? agentModel(agentID: agentID, in: catalog) : nil
        let chosen = sessionPick ?? (agentDefault == nil ? validPreference.map(InitialSelection.preference) : nil)
        let chosenOption: ModelSelectionOption?
        let rememberedVariant: String?
        switch chosen {
        case let .cached(value):
            chosenOption = catalog.option(providerID: value.providerID, modelID: value.modelID)
            rememberedVariant = value.variant
        case let .history(value):
            chosenOption = catalog.option(providerID: value.providerID, modelID: value.modelID)
            rememberedVariant = value.variant
        case let .preference(value):
            chosenOption = catalog.option(providerID: value.providerID, modelID: value.modelID)
            rememberedVariant = value.variant
        case nil:
            chosenOption = agentDefault?.option
            rememberedVariant = agentDefault?.variant
        }
        let option = chosenOption ?? catalog.serverDefault ?? catalog.options[0]
        let variant = resolvedVariant(remembered: rememberedVariant, for: option)
        let variantNotice = rememberedVariant.flatMap {
            !ModelVariants.isDefault($0, available: option.variants) && !option.variants.contains($0)
                ? SessionChatModelNotice.variantUnavailable
                : nil
        }
        initialSelectionState = initialSelectionState == .waitingForFallback ? .failedWithFallback : .resolved
        let wasProvisional = isSelectionProvisional
        isSelectionProvisional = false
        let droppedForModel = state.composer.attachments.filter { !option.accepts($0) }
        for attachment in droppedForModel {
            attachmentRevisions[attachment.id] = nil
        }
        updateComposer {
            $0.attachments.removeAll { !option.accepts($0) }
            $0.modelOptions = catalog.options
            $0.selectedModel = ModelSelection(option: option, selectedVariant: variant)
            $0.selectedVariant = variant
            $0.selectedMode = agentID
            $0.isModelSelectionReady = true
            $0.modelCatalogError = nil
            if staleCached != nil {
                $0.modelNotice = SessionChatModelNotice.modelUnavailable(using: option.modelLabel)
            } else {
                $0.modelNotice = variantNotice
            }
        }
        discardStoredAttachments(droppedForModel)
        let source = chosen?.sourceName
            ?? (agentDefault != nil ? "agent-default" : catalog.serverDefault == nil ? "first-usable" : "server-default")
        OpenCodeLog.sessionChat.info("modelSelection source=\(source) reconciled=\(wasProvisional)")
        if sessionPick != nil {
            recordAgentPick()
        }
        if case let .cached(value)? = chosen {
            // Keep the original timestamp when the session cache wins.
            recordLastSelection(value)
        } else if staleCached == nil {
            persistCurrentSelection(updatePreference: false)
        }
    }

    private func chooseInitialSelection(
        cached: SessionModelSelection?,
        userHint: LatestModelHint?,
        assistantHint: LatestModelHint?,
        preference: SessionModelSelection?
    ) -> InitialSelection? {
        if let userHint {
            guard let cached else { return .history(userHint) }
            guard let savedAt = cached.savedAtEpochMs else { return .history(userHint) }
            guard let historyTime = userHint.sentAtEpochMs else { return .cached(cached) }
            return historyTime > savedAt ? .history(userHint) : .cached(cached)
        }
        if let cached { return .cached(cached) }
        return assistantHint.map(InitialSelection.history) ?? preference.map(InitialSelection.preference)
    }

    private func chooseInitialAgent(
        cached: String?,
        cachedAt: Int64?,
        userHint: LatestAgentHint?,
        assistantHint: LatestAgentHint?
    ) -> String? {
        if let userHint {
            guard let cached, let cachedAt else { return userHint.mode }
            guard let historyTime = userHint.sentAtEpochMs else { return cached }
            return historyTime > cachedAt ? userHint.mode : cached
        }
        if let cached { return cached }
        return assistantHint?.mode
    }

    func updateComposerText(_ text: String, cursor: Int? = nil) {
        let cursor = cursor ?? text.count
        let previous = state.composer
        if text == previous.text {
            ensureSuggestionCatalogLoaded(
                for: ComposerMentionRouting.suggestionMode(
                    text: text,
                    cursor: cursor,
                    mentions: previous.agentMentions,
                    fileMentions: previous.fileMentions,
                    skillMentions: previous.skillMentions
                )
            )
            let clampedCursor = max(0, min(cursor, text.count))
            state.composer.cursor = clampedCursor
            refreshComposerSuggestions(
                for: text,
                cursor: clampedCursor,
                mentions: previous.agentMentions,
                fileMentions: previous.fileMentions,
                skillMentions: previous.skillMentions
            )
            notifyChange()
            scheduleFileSearch()
            return
        }

        draftRevision += 1
        let reconciled = ComposerMentionRouting.reconcileAfterEdit(
            previousText: previous.text,
            previousMentions: previous.agentMentions,
            proposedText: text,
            proposedCursor: cursor,
            previousFileMentions: previous.fileMentions,
            previousSkillMentions: previous.skillMentions
        )
        ensureSuggestionCatalogLoaded(
            for: ComposerMentionRouting.suggestionMode(
                text: reconciled.text,
                cursor: reconciled.cursor,
                mentions: reconciled.mentions,
                fileMentions: reconciled.fileMentions,
                skillMentions: reconciled.skillMentions
            )
        )
        let selectionChanged = reconciled.text != text || reconciled.cursor != cursor
        state.composer.text = reconciled.text
        state.composer.agentMentions = reconciled.mentions
        state.composer.fileMentions = reconciled.fileMentions
        state.composer.skillMentions = reconciled.skillMentions
        state.composer.cursor = reconciled.cursor
        if selectionChanged {
            state.composer.selectionRevision += 1
        }
        refreshComposerSuggestions(
            for: reconciled.text,
            cursor: reconciled.cursor,
            mentions: reconciled.mentions,
            fileMentions: reconciled.fileMentions,
            skillMentions: reconciled.skillMentions
        )
        notifyChange()
        scheduleFileSearch()
        schedulePersistDraft()
    }

    /// Inserts the pick at the caret, keeping the rest of the draft: a v2 skill becomes a `/name`
    /// span, a command becomes the leading `/name ` token. A draft without an open `/` query
    /// (the Commands sheet) gets the pick at the caret too.
    func selectSlashSuggestion(commandName: String) {
        let composer = state.composer
        let command = state.serverCommands.first { $0.name == commandName }
        var text = composer.text
        var cursor = max(0, min(composer.cursor, text.count))
        if ComposerMentionRouting.slashSuggestionQuery(
            text,
            cursor: cursor,
            mentions: composer.agentMentions,
            fileMentions: composer.fileMentions,
            skillMentions: composer.skillMentions
        ) == nil {
            // No open query at the caret: open one so the insert replaces only itself.
            let needsSpace = cursor > 0 && !text[text.index(text.startIndex, offsetBy: cursor - 1)].isWhitespace
            let opener = needsSpace ? " /" : "/"
            text.insert(contentsOf: opener, at: text.index(text.startIndex, offsetBy: cursor))
            cursor += opener.count
        }
        let result: MentionInsertResult
        if let command, ComposerSubmitRouting.isPromptSkill(command), let skillID = command.skillID {
            result = ComposerMentionRouting.insertSkillMention(
                text: text,
                cursor: cursor,
                skillID: skillID,
                name: command.name,
                mentionID: UUID().uuidString,
                existingMentions: composer.agentMentions,
                existingFileMentions: composer.fileMentions,
                existingSkillMentions: composer.skillMentions
            )
        } else {
            result = ComposerMentionRouting.insertCommandSelection(
                text: text,
                cursor: cursor,
                commandName: commandName,
                existingMentions: composer.agentMentions,
                existingFileMentions: composer.fileMentions,
                existingSkillMentions: composer.skillMentions
            )
        }
        applyInsert(result)
    }

    private func applyInsert(_ result: MentionInsertResult) {
        draftRevision += 1
        fileSearchTask?.cancel()
        fileSearchGeneration += 1
        fileSearchTask = nil
        state.composer.text = result.text
        state.composer.agentMentions = result.mentions
        state.composer.fileMentions = result.fileMentions
        state.composer.skillMentions = result.skillMentions
        state.composer.cursor = result.cursor
        state.composer.selectionRevision += 1
        // Close after select; the inserted token would otherwise still match the trigger.
        state.atSuggestionsVisible = false
        state.atSuggestions = []
        state.slashSuggestionsVisible = false
        state.slashSuggestions = []
        state.fileSuggestions = []
        state.fileSuggestionQuery = nil
        notifyChange()
        schedulePersistDraft()
    }

    func selectAtSuggestion(agentName: String) {
        let composer = state.composer
        let suggestion = state.atSuggestions.first { $0.id == agentName || $0.agentName == agentName }
        let result: MentionInsertResult
        if let filePath = suggestion?.filePath {
            result = ComposerMentionRouting.insertFileMention(
                text: composer.text,
                cursor: composer.cursor,
                path: filePath,
                mentionID: UUID().uuidString,
                existingMentions: composer.agentMentions,
                existingFileMentions: composer.fileMentions,
                existingSkillMentions: composer.skillMentions
            )
        } else {
            result = ComposerMentionRouting.insertMention(
                text: composer.text,
                cursor: composer.cursor,
                agentName: suggestion?.agentName ?? agentName,
                mentionID: UUID().uuidString,
                existingMentions: composer.agentMentions,
                existingFileMentions: composer.fileMentions,
                existingSkillMentions: composer.skillMentions
            )
        }
        applyInsert(result)
    }

    func dismissSuggestions() {
        state.slashSuggestionsVisible = false
        state.slashSuggestions = []
        state.atSuggestionsVisible = false
        state.atSuggestions = []
        notifyChange()
    }

    private func ensureSuggestionCatalogLoaded(for mode: ComposerSuggestionMode) {
        switch mode {
        case .at:
            if state.mentionableAgents.isEmpty { loadMentionableAgents(force: true) }
        case .slash:
            if state.serverCommands.isEmpty { loadServerCommands(force: true) }
        case .none:
            break
        }
    }

    func addAttachments(_ attachments: [Attachment]) {
        guard !attachments.isEmpty else { return }
        let option = state.composer.selectedModel?.option
        var candidates: [Attachment] = []
        var duplicates: [Attachment] = []
        for attachment in attachments {
            // Same name and size as a file already in the draft, pending or uploaded.
            let draft = state.composer.attachments.filter { $0.id != attachment.id } + candidates
            if AttachmentDuplicate.isDuplicate(filename: attachment.filename, byteCount: attachment.byteCount, in: draft) {
                duplicates.append(attachment)
            } else {
                candidates.append(attachment)
            }
        }
        let accepted = candidates.filter { option?.accepts($0) != false }
        let rejected = candidates.filter { option?.accepts($0) == false }
        if !accepted.isEmpty {
            updateComposer { composer in
                var ordered = composer.attachments
                for attachment in accepted {
                    attachmentRevision += 1
                    attachmentRevisions[attachment.id] = attachmentRevision
                    if let index = ordered.firstIndex(where: { $0.id == attachment.id }) {
                        ordered[index] = attachment
                    } else {
                        ordered.append(attachment)
                    }
                }
                composer.attachments = ordered
            }
            accepted.filter(\.isUploadPending).forEach(startUpload)
        }
        if !duplicates.isEmpty {
            discardStoredAttachments(duplicates)
            setAttachmentError(.duplicate)
        } else if !rejected.isEmpty {
            discardStoredAttachments(rejected)
            setAttachmentError(Self.unsupportedAttachmentRejection(for: rejected))
        } else if !accepted.isEmpty {
            state.errorMessage = nil
            notifyChange()
        }
    }

    func removeAttachment(id: String) {
        cancelUpload(id: id)
        let removed = state.composer.attachments.filter { $0.id == id }
        attachmentRevisions[id] = nil
        updateComposer { $0.attachments.removeAll { $0.id == id } }
        discardStoredAttachments(removed)
    }

    func removeAllAttachments() {
        let ids = state.composer.attachments.map(\.id)
        OpenCodeLog.sessionChat.info("attachments remove all start count=\(ids.count)")
        ids.forEach { removeAttachment(id: $0) }
        OpenCodeLog.sessionChat.info("attachments remove all success count=\(ids.count)")
    }

    func addAttachmentData(_ data: Data, filename: String, declaredMime: String?) {
        do {
            let destination = uploadDestination()
            let attachment = try AttachmentLoader().prepare(
                data: data,
                filename: filename,
                declaredMime: declaredMime,
                destination: destination
            )
            addAttachments([attachment])
            if state.composer.attachments.contains(where: { $0.id == attachment.id }) {
                OpenCodeLog.sessionChat.info("attachment accepted mime=\(attachment.mime) bytes=\(data.count) count=1")
            }
        } catch {
            setAttachmentError(error.attachmentRejection)
        }
    }

    func reportAttachmentReadFailure() {
        setAttachmentError(.unreadable)
    }

    func addAttachmentFiles(_ urls: [URL]) async {
        guard !urls.isEmpty else { return }
        await refreshUploadAvailability()
        let destination = uploadDestination()
        let result = await Task.detached(priority: .userInitiated) {
            urls.map { url -> Result<Attachment, Error> in
                Result { try AttachmentLoader().prepare(fileURL: url, destination: destination) }
            }
        }.value
        let attachments = result.compactMap { try? $0.get() }
        addAttachments(attachments)
        let failures = result.compactMap { result -> Error? in
            guard case let .failure(error) = result else { return nil }
            return error
        }
        if let failure = failures.first, state.errorMessage == nil {
            setAttachmentError(failure.attachmentRejection)
        }
        OpenCodeLog.sessionChat.info("attachments selected accepted=\(attachments.count) rejected=\(result.count - attachments.count)")
    }

    /// Pasted or dropped items (#870), already copied to readable files: attached like files from
    /// the Files picker. Items that never became a file (a folder, an unreadable provider) show
    /// their error only when ingestion left nothing else to say. Returns whether a chip was added.
    func addPastedOrDroppedFiles(_ urls: [URL], skippedFolders: Int, unreadable: Int) async -> Bool {
        let before = state.composer.attachments.count
        let errorBefore = state.errorMessage
        await addAttachmentFiles(urls)
        let quiet = state.errorMessage == nil || state.errorMessage == errorBefore
        if quiet, unreadable > 0 {
            setAttachmentError(.unreadable)
        } else if quiet, skippedFolders > 0 {
            setAttachmentError(.folder)
        }
        return state.composer.attachments.count > before
    }

    // MARK: Streamed uploads (#644)

    /// Reads whether the server streams uploads. The first read probes the API contract.
    func refreshUploadAvailability() async {
        let available = await attachmentUploadRepository?.isAvailable() ?? false
        guard state.composer.streamedUploadAvailable != available else { return }
        state.composer.streamedUploadAvailable = available
        notifyChange()
    }

    private func uploadDestination() -> @Sendable (String, Int64) -> AttachmentDestination {
        let option = state.composer.selectedModel?.option
        let available = state.composer.streamedUploadAvailable
        return { mime, byteCount in
            AttachmentUploadPolicy.destination(
                mime: mime,
                byteCount: byteCount,
                model: option,
                uploadAvailable: available
            )
        }
    }

    private func startUpload(_ attachment: Attachment) {
        guard let repository = attachmentUploadRepository, let fileURL = attachment.fileURL else {
            removeFailedUpload(id: attachment.id, rejection: .uploadFailed)
            return
        }
        let id = attachment.id
        let filename = attachment.filename
        let directory = worktree
        uploadTasks[id] = Task { [weak self] in
            do {
                let uploaded = try await repository.upload(
                    fileURL: fileURL,
                    filename: filename,
                    directory: directory
                ) { fraction in
                    Task { @MainActor in self?.setUploadFraction(fraction, id: id) }
                }
                self?.finishUpload(id: id, serverPath: uploaded.serverPath)
            } catch let error as AttachmentUploadError {
                await self?.endUpload(id: id, error: error)
            } catch {
                await self?.endUpload(id: id, error: .failed)
            }
        }
    }

    private func setUploadFraction(_ fraction: Double, id: String) {
        guard let index = state.composer.attachments.firstIndex(where: { $0.id == id }),
              state.composer.attachments[index].isUploadPending
        else { return }
        // Coalesce: a chip repaint per percent is plenty.
        guard fraction - (uploadFractions[id] ?? -1) >= 0.01 else { return }
        uploadFractions[id] = fraction
        state.composer.attachments[index] = state.composer.attachments[index].withUpload(.uploading(fraction: fraction))
        notifyChange()
    }

    private func finishUpload(id: String, serverPath: String) {
        uploadTasks[id] = nil
        uploadFractions[id] = nil
        guard let index = state.composer.attachments.firstIndex(where: { $0.id == id }) else { return }
        state.composer.attachments[index] = state.composer.attachments[index].withUpload(.uploaded(serverPath: serverPath))
        OpenCodeLog.sessionChat.info("attachment uploaded bytes=\(state.composer.attachments[index].byteCount)")
        notifyChange()
    }

    private func endUpload(id: String, error: AttachmentUploadError) async {
        uploadTasks[id] = nil
        uploadFractions[id] = nil
        guard let attachment = state.composer.attachments.first(where: { $0.id == id }) else { return }
        switch error {
        case .cancelled:
            removeFailedUpload(id: id, rejection: nil)
        case .failed:
            removeFailedUpload(id: id, rejection: .uploadFailed)
        case .contractMiss:
            // The route no longer matches: send this file the old way, with its old errors.
            state.composer.streamedUploadAvailable = false
            await sendInline(replacing: attachment)
        }
    }

    private func sendInline(replacing attachment: Attachment) async {
        guard let fileURL = attachment.fileURL else {
            removeFailedUpload(id: attachment.id, rejection: .unreadable)
            return
        }
        let name = attachment.filename
        // The same destination decision as the add path; the contract miss already cleared the
        // availability flag, so it answers inline for every file.
        let destination = uploadDestination()
        let loaded = await Task.detached(priority: .userInitiated) {
            Result { try AttachmentLoader().prepare(fileURL: fileURL, destination: destination) }
        }.value
        guard state.composer.attachments.contains(where: { $0.id == attachment.id }) else {
            if case let .success(file) = loaded { AttachmentLimits.discard(file.fileURL) }
            return
        }
        switch loaded {
        case let .success(file):
            let inline = Attachment(
                id: attachment.id,
                filename: name,
                mime: file.mime,
                kind: file.kind,
                dataURL: file.dataURL,
                fileURL: file.fileURL,
                byteCount: file.byteCount,
                previewData: file.previewData
            )
            addAttachments([inline])
            if state.composer.attachments.contains(where: { $0.id == attachment.id && $0.upload == .inline }) {
                AttachmentLimits.discard(attachment.fileURL)
            } else {
                // Refused (for example a model without image input; the error is already shown).
                AttachmentLimits.discard(file.fileURL)
                removeFailedUpload(id: attachment.id, rejection: nil)
            }
        case let .failure(failure):
            removeFailedUpload(id: attachment.id, rejection: failure.attachmentRejection)
        }
    }

    private func removeFailedUpload(id: String, rejection: AttachmentRejection?) {
        let removed = state.composer.attachments.filter { $0.id == id }
        attachmentRevisions[id] = nil
        updateComposer { $0.attachments.removeAll { $0.id == id } }
        discardStoredAttachments(removed)
        if let rejection { setAttachmentError(rejection) }
    }

    private func cancelUpload(id: String) {
        uploadTasks[id]?.cancel()
        uploadTasks[id] = nil
        uploadFractions[id] = nil
    }

    private func cancelAllUploads() {
        uploadTasks.values.forEach { $0.cancel() }
        uploadTasks = [:]
        uploadFractions = [:]
    }

    /// The composer's error snackbar carries plain strings; the rejection's keyed text is
    /// resolved from the String Catalog here.
    private func setAttachmentError(_ rejection: AttachmentRejection) {
        state.errorMessage = String(localized: rejection.text)
        OpenCodeLog.sessionChat.warning("attachment rejected error=\(rejection.logMessage)")
        notifyChange()
    }

    private static func unsupportedAttachmentRejection(for rejected: [Attachment]) -> AttachmentRejection {
        let kinds = Set(rejected.map(\.kind))
        if kinds == [.image] { return .modelWithoutImages }
        if kinds == [.pdf] { return .modelWithoutPDF }
        return .modelWithoutSome
    }

    /// A model picked from the sheet. Its standard row runs at the speed last chosen for it.
    func selectModel(_ option: ModelSelectionOption) {
        settleProvisionalSelection()
        let resolved = withRememberedSpeed(option)
        let previousVariant = state.composer.selectedVariant
        applyModel(resolved, variant: previousVariant.flatMap { resolved.variants.contains($0) ? $0 : nil })
        recordAgentPick()
        persistCurrentSelection(updatePreference: true)
        markDraftSelection()
    }

    /// The user switched agent. The agent gets back the model it last had in this chat, else its
    /// own configured model, else the server default (#1278); the agent it leaves keeps the model
    /// it showed for when it is picked again.
    func selectMode(_ mode: String) {
        guard let match = state.composer.selectableAgents.first(where: {
            $0.id.compare(mode, options: .caseInsensitive) == .orderedSame
        }) else {
            DiagnosticLog.info(.chat, "agent.model.select skipped agent=\(mode) reason=unknown-agent")
            return
        }
        settleProvisionalSelection()
        guard state.composer.selectedMode.compare(match.id, options: .caseInsensitive) != .orderedSame else {
            DiagnosticLog.info(.chat, "agent.model.select skipped agent=\(match.id) reason=same-agent")
            return
        }
        recordAgentPick()
        updateComposer { $0.selectedMode = match.id }
        applyModelForAgent(match)
        persistCurrentSelection(updatePreference: false)
        markDraftSelection()
    }

    func selectVariant(_ variant: String) {
        settleProvisionalSelection()
        updateComposer { composer in
            if variant == ModelSelection.defaultVariantLabel {
                composer.selectedVariant = nil
                composer.selectedModel = composer.selectedModel.map { ModelSelection(option: $0.option, selectedVariant: nil) }
                return
            }
            guard composer.selectedModel?.option.variants.contains(variant) == true else { return }
            composer.selectedVariant = variant
            composer.selectedModel = composer.selectedModel.map { ModelSelection(option: $0.option, selectedVariant: variant) }
        }
        recordAgentPick()
        persistCurrentSelection(updatePreference: true)
        markDraftSelection()
    }

    /// Done in Model options: the effort and, for a model with a fast speed, the speed, together.
    /// The speed is remembered for the model on this profile; the effort stays with the session.
    func applyModelOptions(variant: String, fast: Bool) {
        guard let selected = state.composer.selectedModel else {
            DiagnosticLog.info(.chat, "model.speed skipped reason=no-model")
            return
        }
        settleProvisionalSelection()
        let catalog = currentCatalog
        let standard = catalog.standardOption(for: selected.option)
        let model = "provider=\(standard.providerID) model=\(standard.modelID)"
        var target = selected.option
        if let fastOption = catalog.fastOption(for: standard) {
            target = fast ? fastOption : standard
            let speedID = fast ? fastOption.speed?.id : nil
            DiagnosticLog.info(.chat, "model.speed start \(model) speed=\(speedID ?? "standard")")
            if let identity = currentIdentity() {
                modelPreferencesStore.setSpeed(speedID, key: standard.preferenceKey, identity: identity)
                DiagnosticLog.info(.chat, "model.speed success \(model) speed=\(speedID ?? "standard")")
            } else {
                DiagnosticLog.info(.chat, "model.speed skipped \(model) reason=no-profile")
            }
        } else if fast {
            DiagnosticLog.info(.chat, "model.speed skipped \(model) reason=unsupported")
        }
        let chosenVariant: String? = variant == ModelSelection.defaultVariantLabel || !target.variants.contains(variant)
            ? nil
            : variant
        applyModel(target, variant: chosenVariant)
        recordAgentPick()
        persistCurrentSelection(updatePreference: true)
        markDraftSelection()
    }

    /// This chat's profile preferences; read through the observed store so views follow edits.
    var modelPreferences: ModelPreferences {
        guard let identity = currentIdentity() else { return ModelPreferences() }
        return modelPreferencesStore.preferences(for: identity)
    }

    func toggleFavorite(_ option: ModelSelectionOption) {
        let standard = currentCatalog.standardOption(for: option)
        let action = modelPreferences.isFavorite(standard.preferenceKey) ? "remove" : "add"
        let detail = "action=\(action) provider=\(standard.providerID) model=\(standard.modelID)"
        guard let identity = currentIdentity() else {
            DiagnosticLog.info(.chat, "model.favorite skipped \(detail) reason=no-profile")
            return
        }
        DiagnosticLog.info(.chat, "model.favorite start \(detail)")
        modelPreferencesStore.toggleFavorite(standard.preferenceKey, identity: identity)
        DiagnosticLog.info(.chat, "model.favorite success \(detail)")
    }

    /// Manage models: shows or hides one model.
    func setModelVisible(_ option: ModelSelectionOption, visible: Bool) {
        let standard = currentCatalog.standardOption(for: option)
        let detail = "provider=\(standard.providerID) model=\(standard.modelID) visible=\(visible ? 1 : 0) "
            + "default=\(standard.hiddenByDefault ? "hidden" : "shown")"
        editVisibility(detail: detail) { store, identity in
            store.setVisible(visible, options: [standard], identity: identity)
        }
    }

    /// Manage models: Show all, Hide all or Reset to default for one provider.
    func setProviderVisibility(_ providerID: String, action: ProviderVisibilityAction) {
        let options = currentCatalog.standardOptions.filter { $0.providerID == providerID }
        guard !options.isEmpty else {
            DiagnosticLog.info(.chat, "model.visibility skipped provider=\(providerID) action=\(action.rawValue) reason=no-models")
            return
        }
        let detail = "provider=\(providerID) action=\(action.rawValue) models=\(options.count)"
        editVisibility(detail: detail) { store, identity in
            if let visible = action.visible {
                store.setVisible(visible, options: options, identity: identity)
            } else {
                store.setVisibility(nil, keys: options.map(\.preferenceKey), identity: identity)
            }
        }
    }

    private func editVisibility(
        detail: String,
        _ edit: (ModelPreferencesStore, ModelSelectionConnectionIdentity) -> Void
    ) {
        guard let identity = currentIdentity() else {
            DiagnosticLog.info(.chat, "model.visibility skipped \(detail) reason=no-profile")
            return
        }
        DiagnosticLog.info(.chat, "model.visibility start \(detail)")
        edit(modelPreferencesStore, identity)
        DiagnosticLog.info(.chat, "model.visibility success \(detail)")
    }

    /// The catalog this chat shows: the loaded one, else the options in the composer.
    private var currentCatalog: ModelSelectionCatalog {
        loadedCatalog ?? ModelSelectionCatalog(options: state.composer.modelOptions, serverDefault: nil)
    }

    /// `option` at the speed remembered for its standard model, when the server still offers it.
    private func withRememberedSpeed(_ option: ModelSelectionOption) -> ModelSelectionOption {
        guard option.speed == nil, let identity = currentIdentity() else { return option }
        guard let speedID = modelPreferencesStore.preferences(for: identity).speeds[option.preferenceKey] else { return option }
        return currentCatalog.option(for: option, speedID: speedID) ?? option
    }

    /// Shows `option` with `variant`, dropping attachments the model cannot take.
    private func applyModel(_ option: ModelSelectionOption, variant: String?) {
        let dropped = state.composer.attachments.filter { !option.accepts($0) }
        for attachment in dropped {
            attachmentRevisions[attachment.id] = nil
        }
        updateComposer { composer in
            composer.attachments.removeAll { !option.accepts($0) }
            composer.selectedModel = ModelSelection(option: option, selectedVariant: variant)
            composer.selectedVariant = variant
            composer.modelNotice = nil
        }
        discardStoredAttachments(dropped)
    }

    /// Remembers the shown model as the current agent's model in this chat.
    private func recordAgentPick() {
        guard let selection = currentModelSelection else { return }
        agentModelPicks[state.composer.selectedMode.lowercased()] = selection
    }

    /// The agent's configured model and variant, when the catalog lists it.
    private func agentModel(
        agentID: String,
        in catalog: ModelSelectionCatalog
    ) -> (option: ModelSelectionOption, variant: String?)? {
        guard let reference = state.composer.selectableAgents.first(where: {
            $0.id.compare(agentID, options: .caseInsensitive) == .orderedSame
        })?.model else { return nil }
        guard let option = catalog.option(providerID: reference.providerID, modelID: reference.modelID) else {
            DiagnosticLog.info(
                .chat,
                "agent.model.select unavailable agent=\(agentID) provider=\(reference.providerID) model=\(reference.modelID)"
            )
            return nil
        }
        return (option, reference.variant.flatMap { option.variants.contains($0) ? $0 : nil })
    }

    /// After an agent switch: this chat's model for the agent, else the agent's configured model,
    /// else the server default (the config's `model` first, at its remembered speed). Keeps the
    /// model when none applies.
    private func applyModelForAgent(_ agent: SelectableAgent) {
        let catalog = currentCatalog
        let current = state.composer.selectedModel
        let target: (option: ModelSelectionOption, variant: String?)?
        let source: String
        if let pick = agentModelPicks[agent.id.lowercased()],
           let option = catalog.option(providerID: pick.providerID, modelID: pick.modelID)
        {
            target = (option, pick.variant.flatMap { option.variants.contains($0) ? $0 : nil })
            source = "session"
        } else if let configured = agentModel(agentID: agent.id, in: catalog) {
            target = configured
            source = "agent"
        } else if current != nil, let fallback = catalog.serverDefault {
            target = (withRememberedSpeed(fallback), nil)
            source = "server-default"
        } else {
            target = nil
            source = "unchanged"
        }
        let switched = target.map { $0.option != current?.option || $0.variant != state.composer.selectedVariant } ?? false
        if let target, switched {
            applyModel(target.option, variant: target.variant)
        }
        let model = target.map { " provider=\($0.option.providerID) model=\($0.option.modelID)" } ?? ""
        DiagnosticLog.info(.chat, "agent.model.select agent=\(agent.id) source=\(source) switched=\(switched ? 1 : 0)\(model)")
    }

    func restoreComposerText(_ text: String) {
        draftRevision += 1
        updateComposer {
            $0.text = text
            $0.agentMentions = []
            $0.fileMentions = []
            $0.skillMentions = []
            $0.cursor = text.count
            $0.selectionRevision += 1
        }
        schedulePersistDraft()
    }

    /// The default mode changed in View options; no snackbar, unlike the long-press switch.
    func applyFollowUpDelivery(_ mode: FollowUpDelivery) {
        guard state.composer.followUpDelivery != mode else { return }
        state.composer.followUpDelivery = mode
        notifyChange()
    }

    @discardableResult
    func toggleFollowUp() -> FollowUpDelivery {
        let next = state.composer.followUpDelivery.toggled
        state.composer.followUpDelivery = next
        state.followUpNotice = next.switchedSnackbar
        notifyChange()
        Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(2200))
            if state.followUpNotice == next.switchedSnackbar {
                state.followUpNotice = nil
                notifyChange()
            }
        }
        return next
    }

    func sendPrompt(
        sessionID: String,
        pin: PinnedServerConnection? = nil,
        onOptimisticRows: ([SessionChatRow]) async -> Void,
        onSendAccepted: () async -> Void,
        onSendFailed: (String, String) -> Void,
        isSessionBusy: Bool,
        supportsFollowUp: Bool,
        commandKeepsClientMessageID: Bool = false,
        waitToSend: (() async -> Bool)? = nil,
        serverAlreadyAccepted: () -> Bool = { false },
        beforePrompt: () async throws -> Void = {}
    ) async {
        if ComposerShellCommand.isShellMode(state.composer.text) {
            runShellCommand(
                sessionID: sessionID,
                pin: pin,
                isSessionBusy: isSessionBusy,
                supportsFollowUp: supportsFollowUp
            )
            return
        }
        guard !state.composer.hasPendingUploads else { return }
        let submittedText = state.composer.text
        let submittedMentions = state.composer.agentMentions
        let submittedFileMentions = state.composer.fileMentions
        let submittedSkillMentions = state.composer.skillMentions
        let trimmedPrompt = ComposerMentionRouting.trimForSend(
            text: submittedText,
            mentions: state.composer.agentMentions,
            fileMentions: state.composer.fileMentions,
            skillMentions: state.composer.skillMentions
        )
        let trimmed = trimmedPrompt.text
        let mentionsForSend = trimmedPrompt.agentMentions
        let filesForSend = trimmedPrompt.fileMentions
        let skillsForSend = Self.admitLeadingSkill(
            text: trimmed,
            skillMentions: trimmedPrompt.skillMentions,
            commands: state.serverCommands
        )
        let submittedAttachments = state.composer.attachments
        let submittedDraftRevision = draftRevision
        let submittedAttachmentRevisions = Dictionary(
            uniqueKeysWithValues: submittedAttachments.compactMap { attachment in
                attachmentRevisions[attachment.id].map { (attachment.id, $0) }
            }
        )
        guard !OptimisticSessionCreate.isPlaceholder(sessionID) else { return }
        guard (!trimmed.isEmpty || !submittedAttachments.isEmpty),
              let selectedModel = state.composer.selectedModel,
              state.composer.isModelSelectionReady,
              !state.isSending
        else { return }

        let composer = state.composer

        let attachmentBlocks = SessionChatTimelineBlocks.userAttachmentBlocks(
            submittedAttachments.map { attachment in
                FilePart(
                    id: attachment.id,
                    filename: attachment.filename,
                    mime: attachment.mime,
                    kind: attachment.kind,
                    dataURL: "",
                    previewData: attachment.previewData,
                    serverPath: attachment.uploadedServerPath
                )
            }
        )
        let collapsedDisplay =
            CommandInvocationCollapser.collapseSkillMentions(text: trimmed, skillMentions: skillsForSend)
                ?? CommandInvocationCollapser.collapse(text: trimmed, commands: state.serverCommands)
        let displayText = collapsedDisplay?.text ?? trimmed
        let intent = ComposerSubmitRouting.resolve(
            text: trimmed,
            commands: state.serverCommands
        )
        // The echo of a send that carries its id comes back under it. v2 commands take
        // no id, so their row keeps a local id and retires on text instead.
        let messageID: String? = {
            if case .serverCommand = intent, !commandKeepsClientMessageID { return nil }
            return ClientMessageID.next()
        }()
        let optimisticBlocks = SessionChatTimelineBlocks.limitUserText(
            role: .user,
            blocks: (displayText.isEmpty
                ? []
                : [
                    SessionChatTimelineBlock.text(
                        blockID: PresentationBlockId.direct("optimistic-text"),
                        text: displayText,
                        renderedMarkdown: nil
                    ),
                ]) + attachmentBlocks
        )

        let optimistic = SessionChatRow(
            id: messageID ?? "pending-\(UUID().uuidString)",
            role: .user,
            text: displayText,
            metadataLabel: metadataLabel(
                mode: composer.selectedModeLabel,
                model: composer.selectedModel?.modelLabel,
                variant: composer.selectedVariant
            ),
            pendingDelivery: (supportsFollowUp && isSessionBusy) ? composer.followUpDelivery : nil,
            isPending: true,
            isStreaming: false,
            renderedMarkdown: nil,
            blocks: optimisticBlocks,
            modelProviderID: nil,
            modelID: nil,
            contextInputTokens: nil,
            sentAtEpochMs: Int64(Date().timeIntervalSince1970 * 1_000)
        )

        let prepared = await messageRepository.prepareOptimisticUserMessage(id: optimistic.id, text: displayText)
        // Keep collapsed slash tokens as plain text so `[/name]` can use
        // syntax-type highlight instead of markdown paint.
        let enriched = [
            row(
                from: prepared,
                optimistic: optimistic,
                preferPlainCommandHighlight: collapsedDisplay != nil
            ),
        ]
        clearAcceptedSubmission(
            textRevision: submittedDraftRevision,
            attachmentRevisions: submittedAttachmentRevisions
        )
        state.isSending = true
        state.errorMessage = nil
        notifyChange()
        await onOptimisticRows(enriched)

        if let waitToSend {
            let proceed = await waitToSend()
            if !proceed {
                restoreFailedSubmission(
                    textRevision: submittedDraftRevision,
                    submittedText: submittedText,
                    submittedMentions: submittedMentions,
                    submittedFileMentions: submittedFileMentions,
                    submittedSkillMentions: submittedSkillMentions,
                    submittedAttachments: submittedAttachments,
                    submittedAttachmentRevisions: submittedAttachmentRevisions
                )
                let message = String(
                    localized: "session_chat.send_failed_offline",
                    defaultValue: "Couldn't send. Retry when the connection is live."
                )
                setSendError(message)
                onSendFailed(optimistic.id, message)
                return
            }
        }

        let sendControl = PromptSendControl()
        beginSendWatch(sendControl)
        defer { endSendWatch(sendControl) }
        let hasAttachments = !submittedAttachments.isEmpty
        let progressHandler: @Sendable (Int64, Int64) -> Void = { [weak self] sent, total in
            Task { @MainActor in
                self?.applySendProgress(sent: sent, total: total, hasAttachments: hasAttachments)
            }
        }
        do {
            try await PromptSendControl.$current.withValue(sendControl) {
                try await PromptSendProgressReporting.$handler.withValue(progressHandler) {
                    @MainActor
                    func sendPrompt(
                        text: String,
                        skillMentions: [SkillMention],
                        mentions: [AgentMention],
                        fileMentions: [FileMention],
                        sessionID: String,
                        attachments: [Attachment],
                        model: ModelSelection,
                        worktree: String?
                    ) async throws {
                        try await beforePrompt()
                        func send(delivery: FollowUpDelivery) async throws {
                            try await Self.runPinned(pin, manager: activeConnectionManager) {
                                try await messageRepository.sendPromptAsync(
                                    sessionID: sessionID,
                                    options: PromptSendOptions(
                                        text: text,
                                        attachments: attachments,
                                        model: PromptModelSelection(
                                            providerID: model.option.providerID,
                                            modelID: model.option.modelID
                                        ),
                                        variant: composer.selectedVariant,
                                        mode: composer.selectedMode,
                                        agentMentions: mentions,
                                        fileMentions: fileMentions,
                                        worktree: worktree,
                                        skillMentions: skillMentions,
                                        delivery: delivery,
                                        messageID: messageID
                                    ),
                                    directory: worktree
                                )
                            }
                        }
                        do {
                            try await send(delivery: composer.followUpDelivery)
                        } catch {
                            if supportsFollowUp,
                               composer.followUpDelivery != .queue,
                               Self.isSessionBusy(error)
                            {
                                try await send(delivery: .queue)
                            } else {
                                throw error
                            }
                        }
                        if !mentions.isEmpty || !fileMentions.isEmpty || !skillMentions.isEmpty {
                            OpenCodeLog.sessionChat.info(
                                "prompt send agentParts=\(mentions.count) fileParts=\(fileMentions.count) skills=\(skillMentions.count)"
                            )
                        }
                    }
                    switch intent {
                    case let .serverCommand(command, arguments):
                        try await Self.runPinned(pin, manager: activeConnectionManager) {
                            try await commandRepository.runCommand(
                                sessionID: sessionID,
                                options: CommandRunOptions(
                                    command: command,
                                    arguments: arguments,
                                    attachments: submittedAttachments,
                                    model: PromptModelSelection(
                                        providerID: selectedModel.option.providerID,
                                        modelID: selectedModel.option.modelID
                                    ),
                                    variant: composer.selectedVariant,
                                    mode: composer.selectedMode,
                                    delivery: composer.followUpDelivery,
                                    skillIDs: ComposerMentionRouting.skillParts(text: trimmed, mentions: skillsForSend).map(\.skillID),
                                    messageID: messageID
                                ),
                                directory: worktree
                            )
                        }
                    case let .prompt(text):
                        try await sendPrompt(
                            text: text,
                            skillMentions: skillsForSend,
                            mentions: mentionsForSend,
                            fileMentions: filesForSend,
                            sessionID: sessionID,
                            attachments: submittedAttachments,
                            model: selectedModel,
                            worktree: worktree
                        )
                    }
                }
            }
            endSendWatch(sendControl)
            persistCurrentSelection(updatePreference: false)
            state.sendProgressPercent = nil
            notifyChange()
            await onSendAccepted()
            discardStoredAttachments(submittedAttachments)
        } catch {
            if isTransportFailure(error), serverAlreadyAccepted() {
                OpenCodeLog.sessionChat.info(
                    "sendPrompt transport error ignored; server already accepted the send"
                )
                persistCurrentSelection(updatePreference: false)
                state.sendProgressPercent = nil
                notifyChange()
                await onSendAccepted()
                discardStoredAttachments(submittedAttachments)
                return
            }
            restoreFailedSubmission(
                textRevision: submittedDraftRevision,
                submittedText: submittedText,
                submittedMentions: submittedMentions,
                submittedFileMentions: submittedFileMentions,
                submittedSkillMentions: submittedSkillMentions,
                submittedAttachments: submittedAttachments,
                submittedAttachmentRevisions: submittedAttachmentRevisions
            )
            DiagnosticLog.warning(.chat, "sendPrompt failed", error: error)
            let message = errorMessage(error)
            setSendError(message)
            onSendFailed(optimistic.id, message)
        }
    }

    /// Runs a shell-mode draft (`!command`) instead of sending a prompt, like the TUI and web app.
    /// The output arrives through the session's shell or message events, so there is no optimistic
    /// row and no send progress: the server answers only when the command ends, so the request runs in its
    /// own task and the composer stays free meanwhile. Attachments stay in the composer because a
    /// command cannot carry them. A failure restores the draft (unless it was edited since) and
    /// shows the error the way a failed prompt does.
    /// Runs one request on `pin`'s server, or fails if the active connection already moved.
    private static func runPinned(
        _ pin: PinnedServerConnection?,
        manager: ActiveConnectionManager,
        _ request: () async throws -> Void
    ) async throws {
        guard let pin else {
            try await request()
            return
        }
        guard manager.isCurrent(pin) else { throw ServerConnectionChangedError() }
        try await RequestConnectionPin.$current.withValue(pin.connection) {
            try await request()
        }
    }

    private func runShellCommand(
        sessionID: String,
        pin: PinnedServerConnection?,
        isSessionBusy: Bool,
        supportsFollowUp: Bool
    ) {
        let composer = state.composer
        guard let command = ComposerShellCommand.command(composer.text),
              !OptimisticSessionCreate.isPlaceholder(sessionID),
              composer.isModelSelectionReady,
              !state.isSending
        else { return }
        // Like the TUI and web app, a command runs now or not at all; it cannot wait in the queue.
        if supportsFollowUp, isSessionBusy, composer.followUpDelivery == .queue {
            state.errorMessage = Self.shellCannotQueueError
            notifyChange()
            return
        }
        let submittedText = composer.text
        let submittedMentions = composer.agentMentions
        let submittedFileMentions = composer.fileMentions
        let submittedSkillMentions = composer.skillMentions
        let submittedDraftRevision = draftRevision
        let options = ShellCommandOptions(
            command: command,
            agent: composer.selectedMode,
            model: composer.selectedModel.map {
                PromptModelSelection(providerID: $0.option.providerID, modelID: $0.option.modelID)
            }
        )
        clearAcceptedSubmission(textRevision: submittedDraftRevision, attachmentRevisions: [:])
        state.errorMessage = nil
        notifyChange()
        let messageRepository = messageRepository
        let worktree = worktree
        let manager = activeConnectionManager
        Task { [weak self] in
            do {
                try await Self.runPinned(pin, manager: manager) {
                    try await messageRepository.runShellCommand(sessionID: sessionID, options: options, directory: worktree)
                }
                DiagnosticLog.info(.chat, "shell command accepted session=\(sessionID)")
            } catch {
                DiagnosticLog.warning(.chat, "runShellCommand failed", error: error)
                guard let self else { return }
                self.restoreFailedSubmission(
                    textRevision: submittedDraftRevision,
                    submittedText: submittedText,
                    submittedMentions: submittedMentions,
                    submittedFileMentions: submittedFileMentions,
                    submittedSkillMentions: submittedSkillMentions,
                    submittedAttachments: [],
                    submittedAttachmentRevisions: [:]
                )
                self.state.errorMessage = self.errorMessage(error)
                self.notifyChange()
            }
        }
    }

    /// Leaves shell mode by dropping the leading `!`; the rest of the draft stays.
    func exitShellMode() {
        let composer = state.composer
        guard ComposerShellCommand.isShellMode(composer.text) else { return }
        updateComposerText(ComposerShellCommand.exitShellMode(composer.text), cursor: max(0, composer.cursor - 1))
    }

    /// Watches a prompt upload so a send the server never answers turns into "Still sending…"
    /// with Retry instead of a silent wait with Send disabled (#1002).
    private func beginSendWatch(_ control: PromptSendControl) {
        sendControl = control
        scheduleSendStallCheck()
    }

    private func scheduleSendStallCheck() {
        sendStallTask?.cancel()
        let delay = sendStallDelayMs
        sendStallTask = Task { [weak self] in
            try? await Task.sleep(for: .milliseconds(delay))
            guard !Task.isCancelled else { return }
            self?.sendStalled()
        }
    }

    private func sendStalled() {
        guard state.isSending, let control = sendControl else { return }
        // Only a send the uploader can retry offers Retry; check again later either way.
        if control.canRetry {
            sendStallSequence += 1
            state.sendStallNotice = sendStallSequence
            DiagnosticLog.warning(.chat, "sendPrompt stalled notice=\(sendStallSequence)")
            notifyChange()
        }
        scheduleSendStallCheck()
    }

    /// Sends the stuck prompt again on a new connection; the same message id keeps it from doubling.
    func retryStalledSend() {
        state.sendStallNotice = nil
        notifyChange()
        guard state.isSending, let control = sendControl, control.canRetry else { return }
        DiagnosticLog.info(.chat, "sendPrompt retry")
        control.retry()
        scheduleSendStallCheck()
    }

    private func endSendWatch(_ control: PromptSendControl) {
        guard sendControl === control else { return }
        sendControl = nil
        sendStallTask?.cancel()
        sendStallTask = nil
        if state.sendStallNotice != nil {
            state.sendStallNotice = nil
            notifyChange()
        }
    }

    func clearSending() {
        state.isSending = false
        state.sendProgressPercent = nil
        notifyChange()
    }

    func clearTransientErrors() {
        state.errorMessage = nil
        state.abortErrorMessage = nil
        notifyChange()
    }

    func setSendError(_ error: String) {
        state.isSending = false
        state.sendProgressPercent = nil
        state.errorMessage = error
        notifyChange()
    }

    private func discardStoredAttachments(_ attachments: [Attachment]) {
        attachments.forEach { AttachmentLimits.discard($0.fileURL) }
    }

    private func applySendProgress(sent: Int64, total: Int64, hasAttachments: Bool) {
        guard PromptSendProgress.shouldShow(bytesTotal: total, hasAttachments: hasAttachments) else { return }
        let percent = PromptSendProgress.percent(bytesSent: sent, bytesTotal: total)
        guard state.sendProgressPercent != percent else { return }
        state.sendProgressPercent = percent
        notifyChange()
    }

    func abortSession(timelineIsReady: Bool) async {
        state.isAborting = true
        state.abortErrorMessage = nil
        notifyChange()
        let extraIDs = latestTimelineState?.knownChildSessionIDs.subtracting([sessionID]) ?? []
        OpenCodeLog.sessionChat.info(
            "abort start session=\(self.sessionID) children=\(extraIDs.sorted().joined(separator: ","))"
        )
        do {
            _ = try await sessionRepository.abortSession(id: sessionID, directory: worktree)
            for childID in extraIDs {
                do {
                    _ = try await sessionRepository.abortSession(id: childID, directory: worktree)
                } catch {
                    OpenCodeLog.sessionChat.error(
                        "abort child failed session=\(self.sessionID) child=\(childID) \(DiagnosticLogCause.summarize(error))"
                    )
                }
            }
            state.isAborting = false
            state.abortErrorMessage = nil
            OpenCodeLog.sessionChat.info("abort success session=\(self.sessionID)")
        } catch {
            OpenCodeLog.sessionChat.error(
                "abort failed session=\(self.sessionID) \(DiagnosticLogCause.summarize(error))"
            )
            state.isAborting = false
            if timelineIsReady {
                state.abortErrorMessage = errorMessage(error)
            }
        }
        notifyChange()
    }

    private func currentDraft() -> ComposerDraft {
        ComposerDraft(
            text: state.composer.text,
            agentMentions: state.composer.agentMentions,
            fileMentions: state.composer.fileMentions,
            skillMentions: state.composer.skillMentions
        )
    }

    private func applyDraft(_ draft: ComposerDraft) {
        state.composer.text = draft.text
        state.composer.agentMentions = draft.agentMentions
        state.composer.fileMentions = draft.fileMentions
        state.composer.skillMentions = draft.skillMentions
        state.composer.cursor = draft.text.count
        state.composer.selectionRevision += 1
        refreshComposerSuggestions(
            for: draft.text,
            cursor: draft.text.count,
            mentions: draft.agentMentions,
            fileMentions: draft.fileMentions,
            skillMentions: draft.skillMentions
        )
        notifyChange()
        scheduleFileSearch()
    }

    private func applyOrLoadDraft() {
        if OptimisticSessionCreate.isPlaceholder(sessionID) { return }
        draftLoadGeneration += 1
        let generation = draftLoadGeneration
        guard let identity = currentIdentity() else { return }
        let loaded = composerDraftStore.load(
            connectionIdentity: identity,
            worktree: worktree,
            sessionID: sessionID
        )
        guard generation == draftLoadGeneration, draftRevision == 0 else { return }
        if let loaded, !loaded.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            applyDraft(loaded)
        }
    }

    private func schedulePersistDraft() {
        persistDraftTask?.cancel()
        let sessionID = sessionID
        persistDraftTask = Task {
            try? await Task.sleep(for: .milliseconds(Self.draftPersistDebounceMs))
            guard !Task.isCancelled else { return }
            persistDraft(sessionID: sessionID, draft: currentDraft())
        }
    }

    private func persistDraft(sessionID: String, draft: ComposerDraft) {
        if OptimisticSessionCreate.isPlaceholder(sessionID) { return }
        guard let identity = currentIdentity() else { return }
        if draft.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            composerDraftStore.delete(
                connectionIdentity: identity,
                worktree: worktree,
                sessionID: sessionID
            )
        } else {
            composerDraftStore.save(
                connectionIdentity: identity,
                worktree: worktree,
                sessionID: sessionID,
                draft: draft
            )
        }
    }

    private func currentIdentity() -> ModelSelectionConnectionIdentity? {
        if let boundIdentity { return boundIdentity }
        guard let profile = activeConnectionManager.currentProfile() else { return nil }
        let identity = ModelSelectionConnectionIdentity(profile: profile)
        boundIdentity = identity
        return identity
    }

    private func loadCachedSelection() async {
        if let identity = currentIdentity() {
            async let session = sessionModelSelectionStore.loadSession(
                connectionIdentity: identity,
                worktree: worktree,
                sessionID: sessionID
            )
            async let preference = sessionModelSelectionStore.loadNewSessionPreference(
                connectionIdentity: identity,
                worktree: worktree
            )
            let persisted = await session
            newSessionPreference = await preference
            // A pick made on the provisional selection already settled this session.
            guard initialSelectionState == .loadingCache else { return }
            // A draft's own pick lives in the draft, never under the placeholder id.
            cachedSelection = OptimisticSessionCreate.isPlaceholder(sessionID)
                ? draftModelSelection
                : newerSelection(
                    persisted,
                    modelCatalogStore.lastSelection(worktree: worktree, sessionID: sessionID)
                )
        }
        guard initialSelectionState == .loadingCache else { return }
        initialSelectionState = .waitingForInputs
        applyInitialSelectionIfReady()
        notifyChange()
    }

    private func newerSelection(
        _ first: SessionModelSelection?,
        _ second: SessionModelSelection?
    ) -> SessionModelSelection? {
        guard let first else { return second }
        guard let second else { return first }
        return (second.savedAtEpochMs ?? .min) > (first.savedAtEpochMs ?? .min) ? second : first
    }

    /// Seeds the catalog and agents from the shared catalog, plus a provisional selection when
    /// this session has one of its own, so a reopened session never shows "Loading model…".
    /// A session opened for the first time waits for history instead of flashing a default.
    /// The network refresh and the history reconcile follow quietly.
    private func seedFromCatalogStore() {
        guard let entry = modelCatalogStore.peek(worktree: worktree) else { return }
        if let agents = entry.selectableAgents {
            seededSelectableAgents = true
            let catalog = agents.isEmpty ? SelectableAgent.fallback : agents
            state.composer.selectableAgents = catalog
            state.composer.selectedMode = resolveSelectedAgentID(state.composer.selectedMode, in: catalog)
        }
        guard let catalog = entry.catalog, !catalog.options.isEmpty else { return }
        loadedCatalog = catalog
        state.composer.modelOptions = catalog.options
        let identity = currentIdentity()
        // A draft has no history; its own pick, else the default the create resolver seeds.
        let isOptimistic = OptimisticSessionCreate.isPlaceholder(sessionID)
        let remembered = isOptimistic ? draftModelSelection : modelCatalogStore.lastSelection(worktree: worktree, sessionID: sessionID)
        let persisted = isOptimistic ? nil : identity.flatMap {
            sessionModelSelectionStore.peekSession(connectionIdentity: $0, worktree: worktree, sessionID: sessionID)
        }
        let preference = isOptimistic ? identity.flatMap {
            sessionModelSelectionStore.peekNewSessionPreference(connectionIdentity: $0, worktree: worktree)
        } : nil
        let candidate = [remembered, persisted, preference].compactMap { $0 }.first {
            catalog.option(providerID: $0.providerID, modelID: $0.modelID) != nil
        }
        guard candidate != nil || isOptimistic else { return }
        let option = candidate.flatMap { catalog.option(providerID: $0.providerID, modelID: $0.modelID) }
            ?? catalog.serverDefault
            ?? catalog.options[0]
        let variant = resolvedVariant(remembered: candidate?.variant, for: option)
        let agentID = (remembered ?? persisted)?.agentID
        isSelectionProvisional = true
        state.composer.selectedModel = ModelSelection(option: option, selectedVariant: variant)
        state.composer.selectedVariant = variant
        state.composer.selectedMode = resolveSelectedAgentID(
            agentID ?? state.composer.selectedMode,
            in: state.composer.selectableAgents
        )
        state.composer.isModelSelectionReady = true
        state.composer.modelCatalogError = nil
        let source = if candidate == nil {
            catalog.serverDefault == nil ? "first-usable" : "server-default"
        } else if candidate == remembered {
            "last-selection"
        } else if candidate == persisted {
            "session-cache"
        } else {
            "new-session-preference"
        }
        OpenCodeLog.sessionChat.info("modelSelection provisional source=\(source)")
    }

    /// An explicit pick on the provisional selection wins over the pending history reconcile.
    private func settleProvisionalSelection() {
        guard isSelectionProvisional else { return }
        isSelectionProvisional = false
        initialSelectionState = .resolved
    }

    private func recordLastSelection(_ selection: SessionModelSelection) {
        guard !OptimisticSessionCreate.isPlaceholder(sessionID) else { return }
        modelCatalogStore.recordSelection(selection, worktree: worktree, sessionID: sessionID)
    }

    private func persistCurrentSelection(updatePreference: Bool) {
        guard let identity = currentIdentity(),
              let selectedModel = state.composer.selectedModel
        else { return }
        let timestamp = max(Int64(Date().timeIntervalSince1970 * 1_000), lastSelectionTimestamp + 1)
        lastSelectionTimestamp = timestamp
        let selection = SessionModelSelection(
            providerID: selectedModel.option.providerID,
            modelID: selectedModel.option.modelID,
            variant: state.composer.selectedVariant,
            agentID: state.composer.selectedMode,
            savedAtEpochMs: timestamp
        )
        cachedSelection = selection
        recordLastSelection(selection)
        let sessionID = sessionID
        let worktree = worktree
        Task {
            if !OptimisticSessionCreate.isPlaceholder(sessionID) {
                await sessionModelSelectionStore.saveSession(
                    connectionIdentity: identity,
                    worktree: worktree,
                    sessionID: sessionID,
                    selection: selection
                )
            }
            if updatePreference {
                await sessionModelSelectionStore.saveNewSessionPreference(
                    connectionIdentity: identity,
                    worktree: worktree,
                    selection: selection
                )
            }
        }
    }

    private func staleCachedSelection() -> SessionModelSelection? {
        guard let cachedSelection else { return nil }
        let isAvailable = state.composer.modelOptions.contains {
            $0.providerID == cachedSelection.providerID && $0.modelID == cachedSelection.modelID
        }
        return isAvailable ? nil : cachedSelection
    }

    private func applyCatalog(_ catalog: ModelSelectionCatalog) {
        if state.composer.isFolderMissing { updateComposer { $0.isFolderMissing = false } }
        guard !catalog.options.isEmpty else {
            updateComposer {
                $0.isModelSelectionReady = false
                $0.modelCatalogError = SessionChatModelNotice.noneUsable
                $0.modelNotice = SessionChatModelNotice.noneUsable
            }
            return
        }
        loadedCatalog = catalog
        updateComposer {
            $0.modelOptions = catalog.options
            $0.modelCatalogError = nil
        }
        revalidateSelectedModel(in: catalog)
        applyInitialSelectionIfReady()
    }

    /// A refreshed catalog replaces the shown option and falls back when it dropped the model.
    private func revalidateSelectedModel(in catalog: ModelSelectionCatalog) {
        guard let selected = state.composer.selectedModel else { return }
        if let refreshed = catalog.option(providerID: selected.option.providerID, modelID: selected.option.modelID) {
            guard refreshed != selected.option else { return }
            let variant = resolvedVariant(remembered: state.composer.selectedVariant, for: refreshed)
            updateComposer {
                $0.selectedModel = ModelSelection(option: refreshed, selectedVariant: variant)
                $0.selectedVariant = variant
            }
            return
        }
        let fallback = catalog.serverDefault ?? catalog.options[0]
        OpenCodeLog.sessionChat.info("modelSelection refreshed catalog dropped selected model")
        let dropped = state.composer.attachments.filter { !fallback.accepts($0) }
        for attachment in dropped {
            attachmentRevisions[attachment.id] = nil
        }
        updateComposer {
            $0.attachments.removeAll { !fallback.accepts($0) }
            $0.selectedModel = ModelSelection(option: fallback, selectedVariant: nil)
            $0.selectedVariant = nil
            $0.modelNotice = SessionChatModelNotice.modelUnavailable(using: fallback.modelLabel)
        }
        discardStoredAttachments(dropped)
    }

    private func resolvedVariant(remembered: String?, for option: ModelSelectionOption) -> String? {
        guard let remembered, !remembered.isEmpty else { return nil }
        return option.variants.contains(remembered) ? remembered : nil
    }

    private enum InitialSelectionState {
        case loadingCache
        case waitingForInputs
        case waitingForFallback
        case resolved
        case failedWithFallback
    }

    /// Like `SessionChatTimelineProjector.metadataLabel`: the view adds the sent time in the reader's locale.
    private func metadataLabel(mode: String, model: String?, variant: String?) -> String {
        [
            TitleCaseIdentifier.displayName(for: mode),
            model.map { TitleCaseIdentifier.displayName(for: $0) },
            variant.map { TitleCaseIdentifier.displayName(for: $0) },
        ].compactMap { $0 }.joined(separator: " · ")
    }

    private func applySelectableAgents(_ agents: [SelectableAgent]) {
        let catalog = agents.isEmpty ? SelectableAgent.fallback : agents
        updateComposer { composer in
            composer.selectableAgents = catalog
            composer.selectedMode = resolveSelectedAgentID(composer.selectedMode, in: catalog)
        }
        applyInitialSelectionIfReady()
    }

    private func resolveSelectedAgentID(_ current: String, in catalog: [SelectableAgent]) -> String {
        if let match = catalog.first(where: { $0.id.compare(current, options: .caseInsensitive) == .orderedSame }) {
            return match.id
        }
        if let build = catalog.first(where: { $0.id.compare(SelectableAgent.defaultID, options: .caseInsensitive) == .orderedSame }) {
            return build.id
        }
        return catalog[0].id
    }

    private func updateComposer(_ update: (inout SessionChatComposerState) -> Void) {
        var composer = state.composer
        update(&composer)
        state.composer = composer
        refreshComposerSuggestions(
            for: composer.text,
            cursor: composer.cursor,
            mentions: composer.agentMentions,
            fileMentions: composer.fileMentions,
            skillMentions: composer.skillMentions
        )
        notifyChange()
        scheduleFileSearch()
    }

    private func refreshComposerSuggestions(
        for text: String,
        cursor: Int,
        mentions: [AgentMention]? = nil,
        fileMentions: [FileMention]? = nil,
        skillMentions: [SkillMention]? = nil
    ) {
        let mentions = mentions ?? state.composer.agentMentions
        let fileMentions = fileMentions ?? state.composer.fileMentions
        let skillMentions = skillMentions ?? state.composer.skillMentions
        switch ComposerMentionRouting.suggestionMode(
            text: text,
            cursor: cursor,
            mentions: mentions,
            fileMentions: fileMentions,
            skillMentions: skillMentions
        ) {
        case let .at(query):
            let files = state.fileSuggestionQuery == query ? state.fileSuggestions : []
            state.atSuggestionsVisible = true
            state.atSuggestions = ComposerMentionRouting
                .filterAgents(state.mentionableAgents, query: query)
                .map { $0.toAtSuggestion() } + files
            state.slashSuggestionsVisible = false
            state.slashSuggestions = []
        case let .slash(query):
            state.slashSuggestionsVisible = true
            state.slashSuggestions = ComposerSubmitRouting
                .slashSuggestions(
                    state.serverCommands,
                    query: query,
                    isLeading: ComposerMentionRouting.slashQueryIsLeading(text, cursor: cursor),
                    skillMentions: skillMentions
                )
                .map { $0.toSlashSuggestion() }
            state.atSuggestionsVisible = false
            state.atSuggestions = []
        case .none:
            state.slashSuggestionsVisible = false
            state.slashSuggestions = []
            state.atSuggestionsVisible = false
            state.atSuggestions = []
        }
    }

    private func scheduleFileSearch() {
        let composer = state.composer
        let mode = ComposerMentionRouting.suggestionMode(
            text: composer.text,
            cursor: composer.cursor,
            mentions: composer.agentMentions,
            fileMentions: composer.fileMentions,
            skillMentions: composer.skillMentions
        )
        let query: String?
        if case let .at(value) = mode {
            query = value
        } else {
            query = nil
        }
        guard let query else {
            fileSearchTask?.cancel()
            fileSearchGeneration += 1
            fileSearchTask = nil
            if state.fileSuggestionQuery != nil || !state.fileSuggestions.isEmpty {
                state.fileSuggestions = []
                state.fileSuggestionQuery = nil
            }
            return
        }
        if query == state.fileSuggestionQuery, fileSearchTask == nil {
            return
        }
        guard let repository = projectFilesRepository else { return }
        let worktree = worktree
        fileSearchTask?.cancel()
        fileSearchGeneration += 1
        let generation = fileSearchGeneration
        let delay = fileSearchDelayMs
        fileSearchTask = Task { @MainActor [weak self] in
            if delay > 0 {
                try? await Task.sleep(for: .milliseconds(delay))
            }
            guard let self, !Task.isCancelled, generation == self.fileSearchGeneration else { return }
            let results: [ProjectEntry]
            do {
                results = try await repository.findFiles(
                    worktree: worktree,
                    query: query,
                    limit: ProjectFileLimits.findLimit
                )
            } catch is CancellationError {
                return
            } catch {
                results = []
            }
            guard generation == self.fileSearchGeneration else { return }
            let current = self.state.composer
            let currentMode = ComposerMentionRouting.suggestionMode(
                text: current.text,
                cursor: current.cursor,
                mentions: current.agentMentions,
                fileMentions: current.fileMentions,
                skillMentions: current.skillMentions
            )
            guard case let .at(currentQuery) = currentMode, currentQuery == query else { return }
            self.state.fileSuggestions = results.map { $0.toFileSuggestion() }
            self.state.fileSuggestionQuery = query
            self.refreshComposerSuggestions(
                for: current.text,
                cursor: current.cursor,
                mentions: current.agentMentions,
                fileMentions: current.fileMentions,
                skillMentions: current.skillMentions
            )
            self.notifyChange()
            if generation == self.fileSearchGeneration {
                self.fileSearchTask = nil
            }
        }
    }

    private func clearAcceptedSubmission(
        textRevision: Int,
        attachmentRevisions submittedAttachmentRevisions: [String: Int]
    ) {
        var composer = state.composer
        if draftRevision == textRevision {
            composer.text = ""
            composer.agentMentions = []
            composer.fileMentions = []
            composer.skillMentions = []
            composer.cursor = 0
            composer.selectionRevision += 1
        }
        composer.attachments.removeAll { attachment in
            guard let submittedRevision = submittedAttachmentRevisions[attachment.id] else { return false }
            return attachmentRevisions[attachment.id] == submittedRevision
        }
        for (id, revision) in submittedAttachmentRevisions where attachmentRevisions[id] == revision {
            attachmentRevisions[id] = nil
        }
        state.composer = composer
        refreshComposerSuggestions(
            for: composer.text,
            cursor: composer.cursor,
            mentions: composer.agentMentions,
            fileMentions: composer.fileMentions,
            skillMentions: composer.skillMentions
        )
        notifyChange()
        scheduleFileSearch()
        persistDraftTask?.cancel()
        persistDraft(sessionID: sessionID, draft: currentDraft())
    }

    private func restoreFailedSubmission(
        textRevision: Int,
        submittedText: String,
        submittedMentions: [AgentMention],
        submittedFileMentions: [FileMention],
        submittedSkillMentions: [SkillMention] = [],
        submittedAttachments: [Attachment],
        submittedAttachmentRevisions: [String: Int]
    ) {
        for (id, revision) in submittedAttachmentRevisions where attachmentRevisions[id] == nil {
            attachmentRevisions[id] = revision
        }
        var composer = state.composer
        if draftRevision == textRevision {
            composer.text = submittedText
            composer.agentMentions = submittedMentions
            composer.fileMentions = submittedFileMentions
            composer.skillMentions = submittedSkillMentions
            composer.cursor = submittedText.count
            composer.selectionRevision += 1
        }
        let currentIDs = Set(composer.attachments.map(\.id))
        composer.attachments = submittedAttachments.filter { !currentIDs.contains($0.id) } + composer.attachments
        state.composer = composer
        refreshComposerSuggestions(
            for: composer.text,
            cursor: composer.cursor,
            mentions: composer.agentMentions,
            fileMentions: composer.fileMentions,
            skillMentions: composer.skillMentions
        )
        notifyChange()
        scheduleFileSearch()
        persistDraftTask?.cancel()
        persistDraft(sessionID: sessionID, draft: currentDraft())
    }

    func flushDraft() {
        persistDraftTask?.cancel()
        persistDraftTask = nil
        persistDraft(sessionID: sessionID, draft: currentDraft())
    }

    private func isTransportFailure(_ error: Error) -> Bool {
        if let messageError = error as? MessageError, case .transport = messageError {
            return true
        }
        if let commandError = error as? CommandError, case .transport = commandError {
            return true
        }
        return false
    }

    /// Server text stays verbatim; the app's own fallbacks are keyed.
    private func errorMessage(_ error: Error) -> String {
        if let messageError = error as? MessageError {
            return messageError.displayMessage
        }
        if let commandError = error as? CommandError {
            switch commandError {
            case let .http(_, message):
                return message ?? MessageError.requestFailedText
            case .transport:
                return String(localized: "connection.error.unreachable", defaultValue: "Unable to reach the server")
            case .decoding:
                return String(localized: "home.session_error.unreadable_response", defaultValue: "Unable to read server response")
            }
        }
        if let sessionError = error as? SessionError {
            switch sessionError {
            case let .http(_, message):
                return message ?? MessageError.requestFailedText
            case .transport:
                return String(localized: "connection.error.unreachable", defaultValue: "Unable to reach the server")
            case .decoding:
                return String(localized: "home.session_error.unreadable_response", defaultValue: "Unable to read server response")
            }
        }
        return error.localizedDescription
    }

    /// The server's busy reply, matched on the server's mapped text (never on keyed app copy).
    private static func isSessionBusy(_ error: Error) -> Bool {
        let message: String? = switch error {
        case let MessageError.http(_, message): message
        case let CommandError.http(_, message): message
        case let SessionError.http(_, message): message
        case is MessageError, is CommandError, is SessionError: nil
        default: error.localizedDescription
        }
        return message == ServerErrorMessage.sessionBusy
    }

    private func notifyChange() {
        onChange?()
    }

    /// A hand-typed leading `/name` that names a v2 skill is admitted as a span when no span
    /// already starts the draft, so the old single-token form still sends the skill.
    static func admitLeadingSkill(
        text: String,
        skillMentions: [SkillMention],
        commands: [ServerCommand]
    ) -> [SkillMention] {
        guard !skillMentions.contains(where: { $0.start == 0 }),
              let skill = ComposerSubmitRouting.leadingSkill(text: text, commands: commands),
              let skillID = skill.skillID
        else { return skillMentions }
        let token = "/\(skill.name)"
        let leading = SkillMention(id: "leading-skill", skillID: skillID, name: skill.name, start: 0, end: token.count)
        return ([leading] + skillMentions).sorted { $0.start < $1.start }
    }

    private func row(
        from prepared: DisplayMessage,
        optimistic: SessionChatRow,
        preferPlainCommandHighlight: Bool = false
    ) -> SessionChatRow {
        SessionChatRow(
            id: optimistic.id,
            role: optimistic.role,
            text: optimistic.text,
            metadataLabel: optimistic.metadataLabel,
            pendingDelivery: optimistic.pendingDelivery,
            isPending: optimistic.isPending,
            isStreaming: optimistic.isStreaming,
            renderedMarkdown: preferPlainCommandHighlight ? nil : prepared.renderedMarkdown,
            blocks: optimistic.blocks,
            modelProviderID: optimistic.modelProviderID,
            modelID: optimistic.modelID,
            contextInputTokens: optimistic.contextInputTokens,
            sentAtEpochMs: optimistic.sentAtEpochMs
        )
    }

    private static let draftPersistDebounceMs = 300
    static var shellCannotQueueError: String {
        String(localized: "session_chat.shell_cannot_queue", defaultValue: "Shell commands can't be queued. Switch to Steer to run it now.")
    }

    private enum InitialSelection {
        case cached(SessionModelSelection)
        case history(LatestModelHint)
        case preference(SessionModelSelection)

        var sourceName: String {
            switch self {
            case .cached: "session-cache"
            case let .history(value): value.source == .user ? "user-history" : "assistant-history"
            case .preference: "new-session-preference"
            }
        }
    }
}
