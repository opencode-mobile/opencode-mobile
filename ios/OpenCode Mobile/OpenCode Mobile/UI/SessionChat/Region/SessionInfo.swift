import Foundation

@MainActor
final class SessionInfo {
    var onChange: (() -> Void)?

    private(set) var state = SessionInfoRegionState()

    private var worktree: String
    private let sessionRepository: any SessionRepository
    private let sessionStatusLiveStore: any SessionStatusLiveStore
    private let foregroundEventStream: any ForegroundEventStream
    private let liveUpdates: any LiveUpdates
    private var observationTask: Task<Void, Never>?
    private var eventFanoutTask: Task<Void, Never>?
    private var renameTask: Task<Void, Never>?
    /// Bumped by every archive change, so a session read that started earlier cannot undo it.
    private var archiveStateGeneration = 0

    init(
        worktree: String,
        sessionRepository: any SessionRepository,
        sessionStatusLiveStore: any SessionStatusLiveStore,
        foregroundEventStream: any ForegroundEventStream,
        liveUpdates: any LiveUpdates = FixedLiveUpdates()
    ) {
        self.worktree = worktree
        self.sessionRepository = sessionRepository
        self.sessionStatusLiveStore = sessionStatusLiveStore
        self.foregroundEventStream = foregroundEventStream
        self.liveUpdates = liveUpdates
    }

    func bind(sessionID: String, sessionTitle: String) {
        // Session identity is the id; ignore stale title rebinds after rename / session.updated.
        guard state.sessionID != sessionID else { return }
        renameTask?.cancel()
        renameTask = nil
        state.sessionID = sessionID
        state.sessionTitle = sessionTitle
        state.connectionStatus = SessionConnectionStatus(label: liveUpdates.chrome.label)
        state.canMutate = liveUpdates.chrome.canMutate
        state.composerEnabled = liveUpdates.chrome.composerEnabled
        state.rename = SessionRenameUiState()
        state.archivedAtEpochMs = nil
        notifyChange()
    }

    /// A draft moved, or its first send created the session in another checkout.
    func retarget(worktree: String) {
        self.worktree = worktree
    }

    /// A draft (#1004) has no session to watch, only the connection that gates its composer.
    func startObservingConnection() {
        stopObserving()
        observationTask = Task { [weak self] in
            await self?.observeConnectionState()
        }
    }

    func requestLeaveSession() {
        state.shouldLeaveSession = true
        notifyChange()
    }

    func startObserving() {
        stopObserving()
        OpenCodeLog.sessionChat.info("session info observing session=\(self.state.sessionID)")
        let boundSessionID = state.sessionID
        let eventStream = foregroundEventStream
        let info = self
        eventFanoutTask = Task.detached { [weak info] in
            for await event in eventStream.events() {
                if Task.isCancelled { return }
                let scope: String =
                    if event.sessionID == boundSessionID {
                        "bound"
                    } else if event.sessionID == nil {
                        "global"
                    } else {
                        "other"
                    }
                if !event.isMessagePartDelta {
                    OpenCodeLog.sessionChat.debug(
                        "SSE event observed session=\(boundSessionID) type=\(event.type) eventSession=\(event.sessionID ?? "-") scope=\(scope)"
                    )
                }
                let boundError =
                    event.sessionID == boundSessionID && !event.isUserAbortSessionError
                        ? event.sessionErrorMessage
                        : nil
                let hasTitleUpdate = event.sessionTitleUpdate != nil
                // Another client deleted the open session: leave instead of showing a dead chat.
                let boundDeleted = event.sessionDeletedID == boundSessionID
                // Archived or restored anywhere: the event decides; a read right after it can lag.
                let archiveChange = event.sessionID == boundSessionID ? event.sessionArchiveChange : nil
                guard boundError != nil || hasTitleUpdate || boundDeleted || archiveChange != nil else { continue }
                await MainActor.run {
                    guard !Task.isCancelled, let sessionInfo = info else { return }
                    if let archiveChange {
                        sessionInfo.applyArchiveChange(archiveChange)
                    }
                    if boundDeleted {
                        OpenCodeLog.sessionChat.info("session deleted elsewhere session=\(boundSessionID); leaving")
                        sessionInfo.requestLeaveSession()
                        return
                    }
                    if let boundError {
                        sessionInfo.state.errorMessage = boundError.isEmpty
                            ? String(localized: "timeline.failure.session_work_failed", defaultValue: "Session work failed")
                            : boundError
                        sessionInfo.notifyChange()
                    }
                    if hasTitleUpdate {
                        sessionInfo.applySessionUpdatedTitle(event)
                    }
                }
            }
        }
        loadArchiveState()
        // Home usually observes this directory already. Show a running turn on the first frame:
        // waiting for the stream paints it as idle, and the live card then moves the timeline.
        if let snapshot = sessionStatusLiveStore.currentActivity(directory: worktree), snapshot.seeded {
            applyActivitySnapshot(snapshot)
            notifyChange()
        }
        observationTask = Task {
            async let statusLoop: Void = info.observeActivity()
            async let connectionLoop: Void = info.observeConnectionState()
            _ = await (statusLoop, connectionLoop)
        }
    }

    func stopObserving() {
        observationTask?.cancel()
        observationTask = nil
        eventFanoutTask?.cancel()
        eventFanoutTask = nil
    }

    func openRenameSession() {
        state.rename = SessionRenameUiState(
            isDialogVisible: true,
            draftTitle: state.sessionTitle
        )
        notifyChange()
    }

    func cancelRenameSession() {
        renameTask?.cancel()
        renameTask = nil
        state.rename = SessionRenameUiState()
        notifyChange()
    }

    func updateRenameDraft(_ text: String) {
        state.rename.draftTitle = text
        state.rename.errorMessage = nil
        notifyChange()
    }

    func confirmRenameSession() async {
        guard !state.sessionID.isEmpty, !state.rename.isSubmitting else { return }

        let trimmed = state.rename.draftTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty {
            state.rename.errorMessage = Self.emptyTitleError
            notifyChange()
            return
        }
        if trimmed == state.sessionTitle {
            cancelRenameSession()
            return
        }

        let sessionID = state.sessionID
        state.rename.isSubmitting = true
        state.rename.errorMessage = nil
        notifyChange()
        OpenCodeLog.sessionChat.info("rename submit session=\(sessionID)")

        renameTask?.cancel()
        renameTask = Task {
            do {
                let session = try await sessionRepository.updateSession(
                    id: sessionID,
                    title: trimmed,
                    directory: worktree
                )
                guard !Task.isCancelled, state.sessionID == sessionID else { return }
                state.sessionTitle = session.title
                state.rename = SessionRenameUiState()
                notifyChange()
                OpenCodeLog.sessionChat.info("rename success session=\(sessionID)")
            } catch {
                guard !Task.isCancelled, state.sessionID == sessionID else { return }
                OpenCodeLog.sessionChat.error(
                    "rename failed session=\(sessionID) \(DiagnosticLogCause.summarize(error))"
                )
                state.rename.isSubmitting = false
                state.rename.errorMessage = renameErrorMessage(error)
                notifyChange()
            }
        }
        await renameTask?.value
    }

    func setOptimisticActivity(_ activity: SessionActivity, ttlMs: Int64 = SessionActivityPolicy.optimisticTtlMs) {
        guard !state.sessionID.isEmpty else { return }
        sessionStatusLiveStore.setOptimistic(
            directory: worktree,
            sessionID: state.sessionID,
            activity: activity,
            ttlMs: ttlMs
        )
    }

    func archiveSession() {
        guard !state.sessionID.isEmpty,
              !OptimisticSessionCreate.isPlaceholder(state.sessionID),
              !state.isLifecycleActionInFlight else { return }
        let sessionID = state.sessionID
        state.isLifecycleActionInFlight = true
        state.lifecycleErrorMessage = nil
        notifyChange()
        OpenCodeLog.sessionChat.info("archive start session=\(sessionID)")
        Task {
            do {
                _ = try await sessionRepository.archiveSession(id: sessionID, directory: worktree)
                guard state.sessionID == sessionID else { return }
                OpenCodeLog.sessionChat.info("archive success session=\(sessionID)")
                state.isLifecycleActionInFlight = false
                state.shouldLeaveSession = true
                notifyChange()
            } catch {
                guard state.sessionID == sessionID else { return }
                OpenCodeLog.sessionChat.info(
                    "archive failure session=\(sessionID) \(DiagnosticLogCause.summarize(error))"
                )
                state.isLifecycleActionInFlight = false
                state.lifecycleErrorMessage = Self.archiveError
                notifyChange()
            }
        }
    }

    /// Reads whether the bound session is archived (the archived banner).
    func loadArchiveState() {
        let sessionID = state.sessionID
        guard !sessionID.isEmpty, !OptimisticSessionCreate.isPlaceholder(sessionID) else { return }
        let generation = archiveStateGeneration
        Task {
            guard let session = try? await sessionRepository.getSession(id: sessionID, directory: worktree),
                  state.sessionID == sessionID,
                  // An archive change since the read started wins over what the read saw.
                  generation == archiveStateGeneration
            else { return }
            state.archivedAtEpochMs = session.archivedAtEpochMs
            notifyChange()
        }
    }

    /// `session.archived` / `session.unarchived` for the bound session.
    func applyArchiveChange(_ change: SessionArchiveChange) {
        archiveStateGeneration += 1
        if change == .unarchived {
            state.archivedAtEpochMs = nil
            notifyChange()
            return
        }
        let sessionID = state.sessionID
        let generation = archiveStateGeneration
        Task {
            let read = try? await sessionRepository.getSession(id: sessionID, directory: worktree)
            guard state.sessionID == sessionID, generation == archiveStateGeneration else { return }
            // Now, while the read still lags behind the event.
            state.archivedAtEpochMs = read?.archivedAtEpochMs ?? Int64(Date().timeIntervalSince1970 * 1000)
            notifyChange()
        }
    }

    /// Restores the open archived session; the banner leaves on success.
    func unarchiveSession() {
        guard !state.sessionID.isEmpty,
              !OptimisticSessionCreate.isPlaceholder(state.sessionID),
              !state.isLifecycleActionInFlight,
              state.archivedAtEpochMs != nil else { return }
        let sessionID = state.sessionID
        state.isLifecycleActionInFlight = true
        state.lifecycleErrorMessage = nil
        notifyChange()
        OpenCodeLog.sessionChat.info("unarchive start session=\(sessionID)")
        Task {
            do {
                _ = try await sessionRepository.unarchiveSession(id: sessionID, directory: worktree)
                guard state.sessionID == sessionID else { return }
                OpenCodeLog.sessionChat.info("unarchive success session=\(sessionID)")
                state.isLifecycleActionInFlight = false
                archiveStateGeneration += 1
                state.archivedAtEpochMs = nil
                notifyChange()
            } catch {
                guard state.sessionID == sessionID else { return }
                OpenCodeLog.sessionChat.info(
                    "unarchive failure session=\(sessionID) \(DiagnosticLogCause.summarize(error))"
                )
                state.isLifecycleActionInFlight = false
                state.lifecycleErrorMessage = String(
                    localized: "archived_sessions.unarchive_failed",
                    defaultValue: "Couldn't unarchive session."
                )
                notifyChange()
            }
        }
    }

    func deleteSession() {
        guard !state.sessionID.isEmpty,
              !OptimisticSessionCreate.isPlaceholder(state.sessionID),
              !state.isLifecycleActionInFlight else { return }
        let sessionID = state.sessionID
        state.isLifecycleActionInFlight = true
        state.lifecycleErrorMessage = nil
        notifyChange()
        OpenCodeLog.sessionChat.info("delete start session=\(sessionID)")
        Task {
            do {
                let deleted = try await sessionRepository.deleteSession(id: sessionID, directory: worktree)
                guard state.sessionID == sessionID else { return }
                state.isLifecycleActionInFlight = false
                if deleted {
                    OpenCodeLog.sessionChat.info("delete success session=\(sessionID)")
                    state.shouldLeaveSession = true
                } else {
                    OpenCodeLog.sessionChat.info("delete rejected session=\(sessionID)")
                    state.lifecycleErrorMessage = Self.deleteError
                }
                notifyChange()
            } catch {
                guard state.sessionID == sessionID else { return }
                OpenCodeLog.sessionChat.info(
                    "delete failure session=\(sessionID) \(DiagnosticLogCause.summarize(error))"
                )
                state.isLifecycleActionInFlight = false
                state.lifecycleErrorMessage = Self.deleteError
                notifyChange()
            }
        }
    }

    func contextUsageFraction(
        messages: [SessionChatRow],
        modelOptions: [ModelSelectionOption],
        selectedModel: ModelSelection?
    ) -> Double? {
        guard let latest = messages.reversed().first(where: { $0.role == .assistant && $0.contextInputTokens != nil }),
              let inputTokens = latest.contextInputTokens
        else { return nil }
        let messageHasModel = latest.modelProviderID != nil && latest.modelID != nil
        let messageLimit = modelOptions.first {
            $0.providerID == latest.modelProviderID && $0.modelID == latest.modelID
        }?.contextLimitTokens
        guard let contextLimit = messageLimit ?? (messageHasModel ? nil : selectedModel?.option.contextLimitTokens),
              contextLimit > 0
        else { return nil }
        return min(max(Double(inputTokens) / Double(contextLimit), 0), 1)
    }

    private static let statusResubscribeLimit = 16

    private func observeActivity() async {
        for _ in 0...Self.statusResubscribeLimit {
            for await snapshot in sessionStatusLiveStore.observeActivity(directory: worktree) {
                applyActivitySnapshot(snapshot)
                notifyChange()
            }
            if Task.isCancelled { return }
            await Task.yield()
        }
        DiagnosticLog.warning(
            .session,
            "live status gave up resubscribing session=\(state.sessionID) after \(Self.statusResubscribeLimit) rounds"
        )
    }

    private func applyActivitySnapshot(_ snapshot: SessionActivitySnapshot) {
        let activity = snapshot.entries[state.sessionID]?.activity
        OpenCodeLog.sessionChat.debug(
            "live status session=\(self.state.sessionID) seeded=\(snapshot.seeded) activity=\(activity?.logName ?? "-")"
        )
        DiagnosticLog.debug(
            .session,
            "live status session=\(state.sessionID) seeded=\(snapshot.seeded)"
        )
        let card = snapshot.seeded ? activity?.retryCard : nil
        var isRetrying = false
        if snapshot.seeded, case .retrying = activity { isRetrying = true }
        state.applyStatus(
            authoritative: snapshot.chatStatus(for: state.sessionID),
            hasResolved: snapshot.seeded,
            retryCard: card,
            isRetrying: isRetrying
        )
        state.busySessionIDs = Set(snapshot.entries.keys.filter { snapshot.isBusy(for: $0) })
    }

    private func observeConnectionState() async {
        applyComposedConnectionStatus()
        for await _ in liveUpdates.updates() {
            applyComposedConnectionStatus()
        }
    }

    private func applyComposedConnectionStatus() {
        let chrome = liveUpdates.chrome
        OpenCodeLog.sessionChat.debug(
            "live connection session=\(self.state.sessionID) label=\(chrome.label.rawValue) canMutate=\(chrome.canMutate)"
        )
        DiagnosticLog.debug(
            .session,
            "live connection session=\(state.sessionID) label=\(chrome.label.rawValue) canMutate=\(chrome.canMutate)"
        )
        state.connectionStatus = SessionConnectionStatus(label: chrome.label)
        state.canMutate = chrome.canMutate
        state.composerEnabled = chrome.composerEnabled
        notifyChange()
    }

    private func applySessionUpdatedTitle(_ event: OpencodeEvent) {
        guard let update = event.sessionTitleUpdate,
              update.sessionID == state.sessionID,
              update.title != state.sessionTitle
        else { return }
        state.sessionTitle = update.title
        notifyChange()
        OpenCodeLog.sessionChat.info(
            "session.updated title session=\(self.state.sessionID) chars=\(update.title.count)"
        )
        DiagnosticLog.info(.session, "session.updated title session=\(state.sessionID)")
    }

    /// Server and system text stays verbatim; the app's own fallbacks are keyed (same keys as Home).
    private func renameErrorMessage(_ error: Error) -> OpenCodeText {
        guard let sessionError = error as? SessionError else { return .verbatim(error.localizedDescription) }
        switch sessionError {
        case let .http(_, message):
            return OpenCodeText.verbatim(ifPresent: message) ?? "home.session_error.request_failed"
        case .transport:
            return "connection.error.unreachable"
        case .decoding:
            return "home.session_error.unreadable_response"
        }
    }

    func clearTransientErrors() {
        state.errorMessage = nil
        state.lifecycleErrorMessage = nil
        notifyChange()
    }

    private func notifyChange() {
        onChange?()
    }

    private static let emptyTitleError: OpenCodeText = "home.session_error.empty_title"
    private static var archiveError: String {
        String(localized: "session_chat.archive_failed", defaultValue: "Couldn't archive session.")
    }
    private static var deleteError: String {
        String(localized: "session_chat.delete_failed", defaultValue: "Couldn't delete session.")
    }
}
