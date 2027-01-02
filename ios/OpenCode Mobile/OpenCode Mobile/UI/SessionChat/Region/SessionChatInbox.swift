import Foundation

@MainActor
final class SessionChatInbox {
    var onChange: (() -> Void)?

    private(set) var state = SessionChatInboxRegionState()

    private var sessionID: String
    private var worktree: String
    private let sessionRepository: any SessionRepository
    private let permissionLiveStore: any PermissionLiveStore
    private let questionLiveStore: any QuestionLiveStore
    private let sessionTodoLiveStore: any SessionTodoLiveStore
    private let canMutate: () -> Bool
    private let loadedMessages: () -> [Message]

    private var questionDraftRequestID: String?
    /// Wizard progress of question requests paged away from, restored when paged back.
    private var parkedQuestionDrafts: [String: (index: Int, drafts: [Int: QuestionAnswerDraft])] = [:]
    private var permissionTask: Task<Void, Never>?
    private var questionTask: Task<Void, Never>?
    private var todoTask: Task<Void, Never>?
    private var lastTodoLive: Bool?

    init(
        sessionID: String,
        worktree: String,
        sessionRepository: any SessionRepository,
        permissionLiveStore: any PermissionLiveStore,
        questionLiveStore: any QuestionLiveStore,
        sessionTodoLiveStore: any SessionTodoLiveStore,
        canMutate: @escaping () -> Bool,
        loadedMessages: @escaping () -> [Message]
    ) {
        self.sessionID = sessionID
        self.worktree = worktree
        self.sessionRepository = sessionRepository
        self.permissionLiveStore = permissionLiveStore
        self.questionLiveStore = questionLiveStore
        self.sessionTodoLiveStore = sessionTodoLiveStore
        self.canMutate = canMutate
        self.loadedMessages = loadedMessages
        state.rootSessionID = sessionID
    }

    func retarget(worktree: String) {
        self.worktree = worktree
    }

    func bind(sessionID: String) {
        if self.sessionID == sessionID {
            startObserving()
            return
        }
        stop()
        self.sessionID = sessionID
        questionDraftRequestID = nil
        parkedQuestionDrafts = [:]
        lastTodoLive = nil
        state = SessionChatInboxRegionState(rootSessionID: sessionID)
        startObserving()
        notifyChange()
    }

    func startObserving() {
        applyCurrentRequests()
        permissionTask?.cancel()
        permissionTask = Task {
            for await requests in permissionLiveStore.observePermissions(directory: worktree) {
                await applyPermissionSnapshot(requests)
            }
        }
        questionTask?.cancel()
        questionTask = Task {
            for await requests in questionLiveStore.observeQuestions(directory: worktree) {
                await applyQuestionSnapshot(requests)
            }
        }
        todoTask?.cancel()
        todoTask = Task { [sessionID] in
            for await todos in sessionTodoLiveStore.observeTodos(sessionID: sessionID, directory: worktree) {
                state.sessionTodos = todos
                notifyChange()
            }
        }
    }

    /// Shows the requests a live store already holds on the first frame. Waiting for the
    /// streams paints the composer first, and the prompt then pushes the timeline up. A
    /// subagent's request is left out until its session is known; the streams fetch that.
    private func applyCurrentRequests() {
        let permissions = permissionLiveStore.currentPermissions(directory: worktree)
        let questions = questionLiveStore.currentQuestions(directory: worktree)
        if let permissions { showPermissions(permissions) }
        if let questions { showQuestions(questions) }
        if permissions != nil || questions != nil { notifyChange() }
    }

    func stop() {
        permissionTask?.cancel()
        questionTask?.cancel()
        todoTask?.cancel()
        permissionTask = nil
        questionTask = nil
        todoTask = nil
        sessionTodoLiveStore.setLive(false, sessionID: sessionID, directory: worktree)
        lastTodoLive = false
    }

    func setLive(_ isLive: Bool) {
        guard lastTodoLive != isLive else { return }
        lastTodoLive = isLive
        sessionTodoLiveStore.setLive(isLive, sessionID: sessionID, directory: worktree)
    }

    func clearTopologyErrors() {
        state.permissionTopologyError = nil
        state.questionTopologyError = nil
        notifyChange()
    }

    func refilterOrphans() {
        let filtered = dropOrphanQuestionRequests(state.questionRequests, messages: loadedMessages())
        guard filtered != state.questionRequests else { return }
        state.questionRequests = filtered
        syncQuestionDraftState()
        if let submitting = state.questionSubmittingID, !state.questionRequests.contains(where: { $0.id == submitting }) {
            state.questionSubmittingID = nil
            state.questionError = nil
        }
    }

    func allowPermissionOnce(requestID: String, sessionID: String) async {
        await respondToPermission(requestID: requestID, sessionID: sessionID, decision: .allowOnce)
    }

    func denyPermission(requestID: String, sessionID: String) async {
        await respondToPermission(requestID: requestID, sessionID: sessionID, decision: .deny)
    }

    func alwaysAllowPermission(requestID: String, sessionID: String) async {
        await respondToPermission(requestID: requestID, sessionID: sessionID, decision: .alwaysAllow)
    }

    /// Shows the "Deny with a note" step for the shown request. Keeps a draft already open for it.
    func openPermissionNote(requestID: String, sessionID: String) {
        guard canMutate() else { return }
        guard let request = state.visiblePermissionRequest,
              request.id == requestID, request.sessionID == sessionID,
              state.permissionSubmittingID == nil,
              state.permissionNote?.requestID != requestID
        else { return }
        state.permissionNote = PermissionNoteDraft(requestID: requestID)
        state.permissionHiddenID = nil
        notifyChange()
    }

    func updatePermissionNote(requestID: String, text: String) {
        guard state.permissionNote?.requestID == requestID,
              state.permissionSubmittingID == nil,
              state.permissionNote?.text != text
        else { return }
        state.permissionNote?.text = text
        notifyChange()
    }

    /// Back to the prompt without answering; the draft is dropped.
    func cancelPermissionNote(requestID: String) {
        guard state.permissionNote?.requestID == requestID, state.permissionSubmittingID == nil else { return }
        state.permissionNote = nil
        state.permissionError = nil
        notifyChange()
    }

    /// Denies the request with the note. Ignored while the note is blank or a reply is in flight;
    /// on failure the note step stays with its text.
    func sendPermissionNote(requestID: String, sessionID: String) async {
        guard let note = state.permissionNote, note.requestID == requestID, note.canSend else { return }
        await respondToPermission(
            requestID: requestID,
            sessionID: sessionID,
            decision: .deny,
            message: note.trimmedText
        )
    }

    func hidePermissionDock(requestID: String) {
        guard state.permissionRequests.contains(where: { $0.id == requestID }) else { return }
        state.permissionHiddenID = requestID
        notifyChange()
    }

    func showPermissionDock() {
        state.permissionHiddenID = nil
        state.panelPulse += 1
        notifyChange()
    }

    /// Opens the panel on `target`, expanding it if collapsed, and pulses it.
    /// Stays on the current page while a reply is in flight.
    func focus(_ target: SessionChatInboxTarget) {
        switch target {
        case let .permission(requestID):
            guard state.permissionRequests.contains(where: { $0.id == requestID }) else { return }
            if state.permissionSubmittingID == nil, state.visiblePermissionRequest?.id != requestID {
                state.permissionSelectedID = requestID
                state.permissionError = nil
                syncPermissionNote()
            }
            state.permissionHiddenID = nil
        case let .question(requestID):
            guard state.questionRequests.contains(where: { $0.id == requestID }) else { return }
            if state.questionSubmittingID == nil, state.selectedQuestionRequest?.id != requestID {
                state.questionSelectedID = requestID
                state.questionError = nil
                syncQuestionDraftState()
            }
            state.questionHiddenID = nil
        }
        state.panelPulse += 1
        notifyChange()
    }

    /// Pages the permission panel `delta` requests forward (negative goes back), clamped to the ends.
    func pagePermission(by delta: Int) {
        guard state.permissionSubmittingID == nil,
              let target = InboxRequestPaging.pagedID(
                  ids: state.permissionRequests.map(\.id), selectedID: state.permissionSelectedID, delta: delta
              ),
              target != state.visiblePermissionRequest?.id
        else { return }
        state.permissionSelectedID = target
        state.permissionError = nil
        syncPermissionNote()
        notifyChange()
    }

    /// Pages the question panel `delta` requests forward; each request keeps its own answers.
    func pageQuestion(by delta: Int) {
        guard state.questionSubmittingID == nil,
              let target = InboxRequestPaging.pagedID(
                  ids: state.questionRequests.map(\.id), selectedID: state.questionSelectedID, delta: delta
              ),
              target != state.selectedQuestionRequest?.id
        else { return }
        state.questionSelectedID = target
        state.questionError = nil
        syncQuestionDraftState()
        notifyChange()
    }

    func hideQuestionDock(requestID: String) {
        guard state.visibleQuestionRequest?.id == requestID else { return }
        state.questionHiddenID = requestID
        notifyChange()
    }

    func showQuestionDock() {
        state.questionHiddenID = nil
        state.panelPulse += 1
        notifyChange()
    }

    func toggleQuestionOption(requestID: String, sessionID: String, label: String) {
        guard let request = state.visibleQuestionRequest,
              request.id == requestID, request.sessionID == sessionID, state.questionSubmittingID == nil,
              request.questions.indices.contains(state.questionWizardIndex)
        else { return }
        let question = request.questions[state.questionWizardIndex]
        let draft = state.questionDraft
        let selected = toggledQuestionSelection(question: question, selected: draft.selectedLabels, label: label)
        state.questionDrafts[state.questionWizardIndex] = QuestionAnswerDraft(
            selectedLabels: selected, customText: draft.customText, customSelected: false
        )
        notifyChange()
    }

    func toggleQuestionCustom(requestID: String, sessionID: String) {
        guard let request = state.visibleQuestionRequest,
              request.id == requestID, request.sessionID == sessionID, state.questionSubmittingID == nil,
              request.questions.indices.contains(state.questionWizardIndex),
              request.questions[state.questionWizardIndex].custom
        else { return }
        var draft = state.questionDraft
        draft.customSelected.toggle()
        if draft.customSelected { draft.selectedLabels = [] }
        state.questionDrafts[state.questionWizardIndex] = draft
        notifyChange()
    }

    func updateQuestionCustomText(requestID: String, sessionID: String, text: String) {
        guard let request = state.visibleQuestionRequest,
              request.id == requestID, request.sessionID == sessionID, state.questionSubmittingID == nil
        else { return }
        state.questionDrafts[state.questionWizardIndex] = QuestionAnswerDraft(
            selectedLabels: [], customText: text, customSelected: true
        )
        notifyChange()
    }

    func questionBack(requestID: String, sessionID: String) {
        guard state.visibleQuestionRequest?.id == requestID,
              state.visibleQuestionRequest?.sessionID == sessionID,
              state.questionSubmittingID == nil, state.questionWizardIndex > 0 else { return }
        state.questionWizardIndex -= 1
        notifyChange()
    }

    func questionNext(requestID: String, sessionID: String) {
        guard let request = state.visibleQuestionRequest,
              request.id == requestID, request.sessionID == sessionID,
              state.questionSubmittingID == nil,
              request.questions.indices.contains(state.questionWizardIndex),
              isQuestionAnswerValid(
                  question: request.questions[state.questionWizardIndex],
                  draft: state.questionDraft
              ),
              state.questionWizardIndex < request.questions.count - 1
        else { return }
        state.questionWizardIndex += 1
        notifyChange()
    }

    func submitQuestion(requestID: String, sessionID: String) async {
        guard canMutate() else { return }
        guard let request = state.questionRequests.first(where: { $0.id == requestID && $0.sessionID == sessionID }),
              state.questionSubmittingID == nil,
              let answers = buildQuestionAnswers(questions: request.questions, drafts: state.questionDrafts)
        else { return }
        state.questionSubmittingID = request.id
        state.questionError = nil
        OpenCodeLog.sessionChat.info("question reply request=\(request.id) session=\(request.sessionID)")
        notifyChange()
        do {
            _ = try await sessionRepository.replyToQuestion(
                questionID: request.id,
                answers: answers,
                directory: worktree,
                sessionID: request.sessionID,
                questions: request.questions
            )
        } catch {
            await handleQuestionMutationFailure(requestID: request.id, error: error, dismiss: false)
        }
    }

    func dismissQuestion(requestID: String, sessionID: String) async {
        guard canMutate() else { return }
        guard let request = state.questionRequests.first(where: { $0.id == requestID && $0.sessionID == sessionID }),
              state.questionSubmittingID == nil else { return }
        state.questionSubmittingID = request.id
        state.questionError = nil
        OpenCodeLog.sessionChat.info("question dismiss request=\(request.id) session=\(request.sessionID)")
        notifyChange()
        do {
            _ = try await sessionRepository.rejectQuestion(
                questionID: request.id,
                directory: worktree,
                sessionID: request.sessionID
            )
        } catch {
            await handleQuestionMutationFailure(requestID: request.id, error: error, dismiss: true)
        }
    }

    var usedCustomQuestionAnswer: Bool {
        state.questionDrafts.values.contains { $0.customSelected }
    }

    private func respondToPermission(
        requestID: String,
        sessionID: String,
        decision: PermissionDecision,
        message: String? = nil
    ) async {
        guard canMutate() else { return }
        guard let request = state.permissionRequests.first(where: { $0.id == requestID && $0.sessionID == sessionID }),
              state.permissionSubmittingID == nil else { return }
        state.permissionSubmittingID = request.id
        state.permissionError = nil
        notifyChange()
        do {
            _ = try await sessionRepository.respondToPermission(
                sessionID: request.sessionID,
                permissionID: request.id,
                decision: decision,
                directory: worktree,
                message: message
            )
        } catch {
            state.permissionSubmittingID = nil
            if case let .http(statusCode, _) = error as? SessionError, statusCode == 404 {
                let refreshed = await refreshPermissionSnapshot()
                if refreshed, !state.permissionRequests.contains(where: { $0.id == request.id }) {
                    state.permissionError = nil
                    notifyChange()
                    return
                }
                state.permissionError = String(localized: "session_chat.permission_unavailable", defaultValue: "Permission request is no longer available")
            } else {
                OpenCodeLog.sessionChat.warning(
                    "permission reply failed request=\(request.id) decision=\(decision) \(DiagnosticLogCause.summarize(error))"
                )
                state.permissionError = InteractionReplyError.permissionReply.message(for: error)
            }
            notifyChange()
        }
    }

    private func refreshPermissionSnapshot() async -> Bool {
        do {
            let requests = try await sessionRepository.listPendingPermissions(directory: worktree)
            await applyPermissionSnapshot(requests)
            return true
        } catch {
            return false
        }
    }

    private func refreshQuestionSnapshot() async -> Bool {
        do {
            await applyQuestionSnapshot(try await sessionRepository.listPendingQuestions(directory: worktree))
            return true
        } catch {
            return false
        }
    }

    private func applyPermissionSnapshot(_ requests: [PermissionRequest]) async {
        let needsSessionFetch = requests.contains { request in
            request.sessionID != sessionID
                && !state.permissionSessions.contains { $0.id == request.sessionID }
        }
        if needsSessionFetch {
            do {
                state.permissionSessions = try await sessionRepository.listSessions(directory: worktree)
                state.permissionTopologyError = nil
            } catch {
                state.permissionSessions = []
                state.permissionTopologyError = String(localized: "session_chat.permission_tree_failed", defaultValue: "Unable to refresh permission session tree")
            }
        } else {
            state.permissionTopologyError = nil
        }
        showPermissions(requests)
        notifyChange()
    }

    private func showPermissions(_ requests: [PermissionRequest]) {
        state.permissionRequests = SessionChatViewModel.orderedPermissionRequests(
            rootSessionID: sessionID,
            sessions: state.permissionSessions,
            requests: requests
        )
        syncPermissionNote()
        if let submitting = state.permissionSubmittingID,
           !state.permissionRequests.contains(where: { $0.id == submitting }) {
            state.permissionSubmittingID = nil
            state.permissionError = nil
        }
    }

    private func applyQuestionSnapshot(_ requests: [QuestionRequest]) async {
        let needsSessionFetch = requests.contains { request in
            request.sessionID != sessionID
                && !state.questionSessions.contains { $0.id == request.sessionID }
        }
        if needsSessionFetch {
            do {
                state.questionSessions = try await sessionRepository.listSessions(directory: worktree)
                state.questionTopologyError = nil
            } catch {
                state.questionSessions = []
                state.questionTopologyError = String(localized: "session_chat.question_tree_failed", defaultValue: "Unable to refresh question session tree")
            }
        } else {
            state.questionTopologyError = nil
        }
        showQuestions(requests)
        notifyChange()
    }

    private func showQuestions(_ requests: [QuestionRequest]) {
        let previousVisibleID = state.selectedQuestionRequest?.id
        state.questionRequests = dropOrphanQuestionRequests(
            orderedQuestionRequests(rootSessionID: sessionID, sessions: state.questionSessions, requests: requests),
            messages: loadedMessages()
        )
        syncQuestionDraftState()
        if let submitting = state.questionSubmittingID,
           !state.questionRequests.contains(where: { $0.id == submitting }) {
            state.questionSubmittingID = nil
            state.questionError = nil
        }
        let visibleID = state.selectedQuestionRequest?.id
        if visibleID != previousVisibleID {
            OpenCodeLog.sessionChat.info("question visible=\(visibleID ?? "none") queue=\(self.state.questionRequests.count)")
        }
    }

    private func handleQuestionMutationFailure(requestID: String, error: Error, dismiss: Bool) async {
        if state.questionSubmittingID == requestID {
            state.questionSubmittingID = nil
        }
        if case let .http(statusCode, _) = error as? SessionError, statusCode == 404 {
            if await refreshQuestionSnapshot(), !state.questionRequests.contains(where: { $0.id == requestID }) {
                state.questionError = nil
                notifyChange()
                return
            }
            if state.visibleQuestionRequest?.id == requestID {
                state.questionError = String(localized: "session_chat.question_unavailable", defaultValue: "Question request is no longer available")
            }
        } else {
            OpenCodeLog.sessionChat.warning(
                "question \(dismiss ? "dismiss" : "reply") failed request=\(requestID) \(DiagnosticLogCause.summarize(error))"
            )
            if state.visibleQuestionRequest?.id == requestID {
                let failure: InteractionReplyError = dismiss ? .questionDismiss : .questionReply
                state.questionError = failure.message(for: error)
            }
        }
        notifyChange()
    }

    /// A note draft belongs to the shown request only: paging away or the request going away drops it.
    private func syncPermissionNote() {
        guard let note = state.permissionNote else { return }
        if state.visiblePermissionRequest?.id != note.requestID {
            state.permissionNote = nil
        }
    }

    private func syncQuestionDraftState() {
        let pendingIDs = Set(state.questionRequests.map(\.id))
        parkedQuestionDrafts = parkedQuestionDrafts.filter { pendingIDs.contains($0.key) }
        guard let visible = state.selectedQuestionRequest else {
            questionDraftRequestID = nil
            state.questionWizardIndex = 0
            state.questionDrafts.removeAll()
            return
        }
        if questionDraftRequestID != visible.id {
            if let previous = questionDraftRequestID, pendingIDs.contains(previous) {
                parkedQuestionDrafts[previous] = (state.questionWizardIndex, state.questionDrafts)
            }
            questionDraftRequestID = visible.id
            let parked = parkedQuestionDrafts.removeValue(forKey: visible.id)
            state.questionWizardIndex = min(parked?.index ?? 0, max(0, visible.questions.count - 1))
            state.questionDrafts = parked?.drafts ?? [:]
        } else {
            state.questionWizardIndex = min(max(state.questionWizardIndex, 0), max(0, visible.questions.count - 1))
        }
    }

    private func notifyChange() {
        onChange?()
    }
}
