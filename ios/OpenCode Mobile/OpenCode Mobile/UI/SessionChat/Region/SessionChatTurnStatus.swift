import Foundation

/// What the open session's turn shows, resolved inside the Screen Model's publish.
struct SessionChatTurnStatusResolution {
    var workingIndicatorLabel: SessionTurnLabel?
    var workingIndicatorFading: Bool
    /// The turn is running and not waiting on the user: what makes a rail or card live.
    var isTurnWorking: Bool
    var pendingPrompts: [PendingPrompt]
    var subagents: [SessionChatSubagent]
    var backgroundWorkDoneUnseen: Bool
}

/// What publish hands `SessionChatTurnStatus.resolve`: other regions' states and the
/// values publish already derived from them.
struct SessionChatTurnStatusInputs {
    /// The status shown in the header: the compact label while compacting.
    var sessionStatusLabel: SessionTurnLabel?
    var isCompacting: Bool
    var isSessionBound: Bool
    var messages: [SessionChatRow]
    var sendProgressPercent: Int?
    /// Server inbox rows and unmerged optimistic busy sends (`SessionChatViewModel.pendingPrompts`).
    var pendingPrompts: [PendingPrompt]
    /// The subagent rows published last.
    var previousSubagents: [SessionChatSubagent]
    var inboxState: SessionChatInboxRegionState
    var infoState: SessionInfoRegionState
    /// Sessions below the open one that count as running (#1353).
    var runningSubagents: [SessionChatRunningSubagent] = []
}

/// The open session's turn: the working footer (label, collapse, fade, hold and its wake), the
/// pending-prompts strip (gate, wake, and the steer / queue / cancel calls), and the background
/// work rows (subagent finish times, Done-tab seen ids).
@MainActor
final class SessionChatTurnStatus {
    enum PendingPromptAction {
        case steer
        case queue
        case cancel
    }

    /// A footer hold or pending-prompts wake is due: the Screen Model republishes.
    var onWake: (() -> Void)?

    private let sessionRepository: any SessionRepository
    private let clock: any SyncClock
    private let loadedMessages: () -> [Message]
    private let childSessions: () -> [SessionChatChildSessionCandidate]
    private let applyOptimistic: (String, PendingPromptAction) -> Void
    private let reportError: (String) -> Void

    private var loggedWorkingLamp = false
    private var lastWorkingLamp: String?
    private var workingChrome = WorkingTurnIndicator.Chrome.unmounted
    private var workingHold: WorkingTurnIndicator.Hold?
    /// When the connection last became live; nil while it is not.
    private var turnLiveSinceMs: Int64?
    /// This turn was on screen while the connection was down, so its end may have been missed.
    private var turnSpansConnectionGap = false
    /// The server's status confirmed this turn, so a cached busy or stale request shows no Done.
    private var turnStatusConfirmed = false
    /// Done rows of the background work panel the user has seen (#966); nil until the first
    /// rows of the open session, which count as seen.
    private var seenDoneSubagentIDs: Set<String>?
    /// The background work panel shows its Done tab, so finishes are seen as they land.
    private var backgroundWorkDoneVisible = false
    /// When subagents seen working finished live, keyed by tool part id, for rows with no server time.
    private var subagentFinishTimes: [String: Int64] = [:]
    /// When the connection last became live; nil while it is not. Rows published before it
    /// were seen before a gap, so a finish found after it is not stamped locally.
    private var subagentLiveSinceMs: Int64?
    /// When the published subagent rows were computed.
    private var subagentsSeenAtMs: Int64?
    private var workingHoldTask: Task<Void, Never>?
    private var pendingPromptsGate = PendingPromptsStripGate()
    private var pendingPromptsWakeTask: Task<Void, Never>?

    init(
        sessionRepository: any SessionRepository,
        clock: any SyncClock,
        loadedMessages: @escaping () -> [Message],
        childSessions: @escaping () -> [SessionChatChildSessionCandidate],
        applyOptimistic: @escaping (String, PendingPromptAction) -> Void,
        reportError: @escaping (String) -> Void
    ) {
        self.sessionRepository = sessionRepository
        self.clock = clock
        self.loadedMessages = loadedMessages
        self.childSessions = childSessions
        self.applyOptimistic = applyOptimistic
        self.reportError = reportError
    }

    /// Called from the Screen Model's publish: never notifies; only its wake tasks call `onWake`.
    func resolve(_ inputs: SessionChatTurnStatusInputs) -> SessionChatTurnStatusResolution {
        let inboxState = inputs.inboxState
        let awaitingUser = !inboxState.permissionRequests.isEmpty || !inboxState.questionRequests.isEmpty
        let nowMs = clock.nowMs()
        let activeWorkingLabel = WorkingTurnIndicator.labelForActiveTurn(
            statusLabel: inputs.sessionStatusLabel,
            isCompacting: inputs.isCompacting,
            isRetrying: inputs.infoState.isRetrying,
            isAwaitingUser: awaitingUser,
            sendProgressPercent: inputs.sendProgressPercent
        )
        let isLive = inputs.infoState.connectionStatus == .live
        let endedAcrossGap = trackConnectionGap(isLive: isLive, isActive: activeWorkingLabel != nil, nowMs: nowMs)
        if inputs.infoState.hasResolvedSessionStatus, inputs.sessionStatusLabel != nil || inputs.isCompacting {
            turnStatusConfirmed = true
        }
        let ending: WorkingTurnIndicator.Ending =
            if SessionChatPillSlots.latestFailure(in: inputs.messages, isRetrying: inputs.infoState.isRetrying) != nil {
                .failed
            } else if endedAcrossGap || !turnStatusConfirmed
                || WorkingTurnIndicator.lastTurnInterrupted(loadedMessages()) {
                .quiet
            } else {
                .completed
            }
        let workingResolution = WorkingTurnIndicator.resolveFooter(
            activeLabel: activeWorkingLabel,
            ending: ending,
            // Only a connection lost during this turn holds it; first connecting is not a loss.
            connectionLost: !isLive && turnSpansConnectionGap,
            hideImmediately: !inputs.isSessionBound,
            previous: workingChrome,
            hold: workingHold,
            nowMs: nowMs
        )
        workingChrome = workingResolution.chrome
        workingHold = workingResolution.hold
        if workingChrome.label == nil {
            turnSpansConnectionGap = false
            turnStatusConfirmed = false
        }
        scheduleWorkingFooterWake(workingResolution.wakeAfterMs)
        let workingIndicatorLabel = workingResolution.chrome.label
        let workingIndicatorFading = workingResolution.chrome.fading
        let workingLampKey =
            "\(workingIndicatorLabel?.text ?? "none"):\(workingIndicatorFading ? 1 : 0):\(workingHold != nil ? 1 : 0)"
        if !loggedWorkingLamp || lastWorkingLamp != workingLampKey {
            loggedWorkingLamp = true
            lastWorkingLamp = workingLampKey
            OpenCodeLog.sessionChat.info(
                "workingLamp label=\(workingIndicatorLabel?.logName ?? "none") fading=\(workingIndicatorFading ? 1 : 0) hold=\(self.workingHold != nil ? 1 : 0) status=\(inputs.sessionStatusLabel?.logName ?? "none") awaitingUser=\(awaitingUser ? 1 : 0) ending=\(String(describing: ending))"
            )
        }
        let pendingResolution = pendingPromptsGate.resolve(inputs.pendingPrompts, nowMs: clock.nowMs())
        schedulePendingPromptsWake(pendingResolution.wakeAfterMs)
        let subagents = resolveSubagents(
            inboxState: inboxState,
            infoState: inputs.infoState,
            runningSubagents: inputs.runningSubagents,
            previous: inputs.previousSubagents
        )
        let seenDone = SessionChatBackgroundWork.seenDoneIDs(
            previous: seenDoneSubagentIDs,
            subagents: subagents,
            viewingDone: backgroundWorkDoneVisible
        )
        seenDoneSubagentIDs = seenDone
        return SessionChatTurnStatusResolution(
            workingIndicatorLabel: workingIndicatorLabel,
            workingIndicatorFading: workingIndicatorFading,
            isTurnWorking: inputs.isSessionBound && !awaitingUser && activeWorkingLabel != nil,
            pendingPrompts: pendingResolution.prompts,
            subagents: subagents,
            backgroundWorkDoneUnseen: SessionChatBackgroundWork.hasUnseenDone(subagents, seenDoneIDs: seenDone)
        )
    }

    /// The background work panel shows (or stops showing) its Done tab (#966). True when the
    /// Screen Model should republish: while it shows, every finished row counts as seen.
    func setDoneVisible(_ visible: Bool) -> Bool {
        guard backgroundWorkDoneVisible != visible else { return false }
        backgroundWorkDoneVisible = visible
        return visible
    }

    /// Drops the working footer's hold and the pending-prompts gate, with their wakes.
    func reset() {
        workingHoldTask?.cancel()
        workingHoldTask = nil
        workingHold = nil
        workingChrome = .unmounted
        turnLiveSinceMs = nil
        turnSpansConnectionGap = false
        turnStatusConfirmed = false
        pendingPromptsWakeTask?.cancel()
        pendingPromptsWakeTask = nil
        pendingPromptsGate = PendingPromptsStripGate()
    }

    /// Steer, queue, or cancel one pending prompt of `sessionID`. A success applies the change
    /// to the timeline at once; a refusal or failure reports the action error.
    func updatePendingPrompt(_ action: PendingPromptAction, id: String, sessionID: String) {
        let sessionRepository = sessionRepository
        Task {
            do {
                let ok: Bool =
                    switch action {
                    case .steer: try await sessionRepository.steerPendingPrompt(sessionID: sessionID, inboxID: id)
                    case .queue: try await sessionRepository.queuePendingPrompt(sessionID: sessionID, inboxID: id)
                    case .cancel: try await sessionRepository.cancelPendingPrompt(sessionID: sessionID, inboxID: id)
                    }
                if ok {
                    applyOptimistic(id, action)
                } else {
                    reportError(Self.pendingPromptFailure)
                }
            } catch is CancellationError {
                return
            } catch {
                DiagnosticLog.warning(.chat, "pending prompt update failed session=\(sessionID) \(DiagnosticLogCause.summarize(error))")
                reportError(Self.pendingPromptFailure)
            }
        }
    }

    /// Remembers that the turn on screen lived through a connection gap. True while an idle
    /// status may only mean the turn ended unseen: during the gap, and for
    /// `reconnectConfirmMilliseconds` after it. A turn still active past that window was
    /// confirmed by the reconnect refresh, so its later end shows Done as usual.
    private func trackConnectionGap(isLive: Bool, isActive: Bool, nowMs: Int64) -> Bool {
        guard isLive else {
            // Still connecting for the first time is not a lost connection.
            let wasLive = turnLiveSinceMs != nil
            turnLiveSinceMs = nil
            if wasLive, isActive || (workingChrome.label != nil && workingHold == nil) {
                turnSpansConnectionGap = true
            }
            return turnSpansConnectionGap
        }
        let liveSince = turnLiveSinceMs ?? nowMs
        turnLiveSinceMs = liveSince
        // Not during a settle: an idle seen inside the window stays "ended while disconnected"
        // even though the settle runs past the window's end.
        if workingHold == nil, nowMs - liveSince > WorkingTurnIndicator.reconnectConfirmMilliseconds {
            turnSpansConnectionGap = false
        }
        return turnSpansConnectionGap
    }

    /// Subagent rows from the linked timeline, live session activity and the pending
    /// requests of the session tree; remembers when rows seen working finish.
    private func resolveSubagents(
        inboxState: SessionChatInboxRegionState,
        infoState: SessionInfoRegionState,
        runningSubagents: [SessionChatRunningSubagent],
        previous: [SessionChatSubagent]
    ) -> [SessionChatSubagent] {
        let nowMs = clock.nowMs()
        let isLive = infoState.connectionStatus == .live
        if !isLive {
            subagentLiveSinceMs = nil
        } else if subagentLiveSinceMs == nil {
            subagentLiveSinceMs = nowMs
        }
        let seenLive = isLive
            && subagentsSeenAtMs.map { seen in subagentLiveSinceMs.map { seen >= $0 } ?? false } == true
        subagentsSeenAtMs = nowMs
        // A running child links its call too, so a call the server has not named a child for
        // and the child's own row do not both show.
        let linkable = childSessions()
        let linkableIDs = Set(linkable.map(\.id))
        let runningChildren = runningSubagents
            .filter { $0.parentID == infoState.sessionID && !linkableIDs.contains($0.sessionID) }
            .map { SessionChatChildSessionCandidate(id: $0.sessionID, title: $0.title ?? "", createdAtEpochMs: $0.startedAtMs) }
        let messages = SessionChatChildSessionLinker.link(loadedMessages(), children: linkable + runningChildren)
        func rows(_ finishTimes: [String: Int64]) -> [SessionChatSubagent] {
            SessionChatBackgroundWork.subagents(
                messages: messages,
                sessions: inboxState.permissionSessions + inboxState.questionSessions,
                busySessionIDs: infoState.busySessionIDs,
                requestSessionIDs: inboxState.permissionRequests.map(\.sessionID)
                    + inboxState.questionRequests.map(\.sessionID),
                localFinishedAtMs: finishTimes,
                running: runningSubagents
            )
        }
        let current = rows(subagentFinishTimes)
        let finishTimes = SessionChatBackgroundWork.finishTimes(
            previous: previous,
            current: current,
            known: subagentFinishTimes,
            nowMs: nowMs,
            seenLive: seenLive
        )
        guard finishTimes != subagentFinishTimes else { return current }
        subagentFinishTimes = finishTimes
        return rows(finishTimes)
    }

    private func schedulePendingPromptsWake(_ wakeAfterMs: Int64?) {
        pendingPromptsWakeTask?.cancel()
        pendingPromptsWakeTask = nil
        guard let wakeAfterMs else { return }
        pendingPromptsWakeTask = Task { [clock] in
            await clock.sleep(milliseconds: Int(wakeAfterMs))
            guard !Task.isCancelled else { return }
            onWake?()
        }
    }

    private func scheduleWorkingFooterWake(_ wakeAfterMs: Int64?) {
        workingHoldTask?.cancel()
        workingHoldTask = nil
        guard let wakeAfterMs else { return }
        workingHoldTask = Task { [clock] in
            await clock.sleep(milliseconds: Int(wakeAfterMs))
            guard !Task.isCancelled else { return }
            onWake?()
        }
    }

    private static var pendingPromptFailure: String {
        String(localized: "session_chat.pending_prompt.update_failed", defaultValue: "Couldn't update pending prompt")
    }
}
