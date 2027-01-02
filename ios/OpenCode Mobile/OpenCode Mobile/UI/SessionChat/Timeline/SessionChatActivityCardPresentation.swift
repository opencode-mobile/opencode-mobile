import Foundation

/// Activity card (#779): what `OpenCodeActivityCard` shows for one card block,
/// derived from product types only, so it can be tested without a view.
struct SessionChatActivityCardPresentation: Equatable {
    let state: OpenCodeActivityCardState
    let summary: String
    let agents: [OpenCodeActivityAgentRow]
    let current: OpenCodeActivityCurrentRow?
    let idleText: String?

    /// `childActions`: current action of running child sessions by child session id.
    /// `footer`: what the Screen Model's footer hold shows on the live card's
    /// band; nil derives the band from the steps as they are.
    init(
        card: SessionChatActivityCardBlock,
        childActions: [String: String],
        awaitingUser: Bool,
        footer: SessionChatActivityFooter? = nil
    ) {
        guard card.isLive else {
            state = .settled(
                worstStatus: card.worstStatus == .failed ? .failed : .completed,
                stepCount: card.steps.count
            )
            summary = SessionChatActivityCardBlock.usedToolNamesText(card.steps).resolved
            agents = card.childSteps.map(Self.finishedAgentRow)
            current = nil
            idleText = nil
            return
        }
        state = .live(startedAtMs: ToolStartTime.normalizeEpochMs(card.startedAtMs))
        summary = SessionChatActivityCardBlock.summary(card.steps).resolved
        let runningChildren = card.runningChildren
        // Finished children stay listed: dropping each one as it ended shrank the card under the
        // reader, and it grew back when the run settled.
        agents = card.childSteps.map { step in
            guard step.status.isInFlight else { return Self.finishedAgentRow(step) }
            let childID = step.childSession?.childSessionId
            let detail: String? = step.detail?.resolved
            return OpenCodeActivityAgentRow(
                id: step.id,
                agentName: step.agentDisplayName,
                action: childID.flatMap { childActions[$0] } ?? step.childSession?.description ?? detail,
                startedAtMs: ToolStartTime.normalizeEpochMs(step.startedAtMs)
            )
        }
        switch footer {
        case .tool(let tool):
            current = OpenCodeActivityCurrentRow(
                icon: tool.icon,
                title: tool.title.resolved,
                extraRunning: tool.extraRunning,
                startedAtMs: tool.running ? ToolStartTime.normalizeEpochMs(tool.startedAtMs) : nil,
                running: tool.running,
                stepID: tool.stepID
            )
            idleText = nil
            return
        case .idle(let text):
            current = nil
            // "Waiting for you" is render-time state; the hold only knows Thinking and Waiting for agents.
            let shown: TimelineText = awaitingUser && text == SessionChatActivityFooter.thinking
                ? SessionChatActivityCardBlock.idleText(hasRunningChildren: false, awaitingUser: true)
                : text
            idleText = shown.resolved
            return
        case nil:
            break
        }
        if let latest = card.latestRunningTool {
            current = OpenCodeActivityCurrentRow(
                icon: latest.activityIcon,
                title: latest.runningTitle.resolved,
                extraRunning: card.runningTools.count - 1,
                startedAtMs: ToolStartTime.normalizeEpochMs(latest.startedAtMs),
                stepID: latest.id
            )
            idleText = nil
        } else {
            current = nil
            idleText = SessionChatActivityCardBlock.idleText(
                hasRunningChildren: !runningChildren.isEmpty,
                awaitingUser: awaitingUser
            ).resolved
        }
    }

    /// A finished child: its result line, else its description, with no elapsed time.
    private static func finishedAgentRow(_ step: SessionChatStep) -> OpenCodeActivityAgentRow {
        let detail: String? = step.detail?.resolved
        return OpenCodeActivityAgentRow(
            id: step.id,
            agentName: step.agentDisplayName,
            action: step.childSession?.result ?? step.childSession?.description ?? detail,
            startedAtMs: nil
        )
    }

    /// The card the activity sheet shows: looked up by id in the current rows
    /// on every render, so the sheet follows the card while it streams and
    /// closes when it is gone. Returns the card and the id of its row.
    static func card(id: String, in rows: [SessionChatRow]) -> (card: SessionChatActivityCardBlock, rowID: String)? {
        for row in rows.reversed() where row.role == .assistant {
            for case .activityCard(_, let card) in row.blocks where card.id == id {
                return (card, row.id)
            }
        }
        return nil
    }

    /// The step detail the activity sheet shows for `stepID`: the step and
    /// its detail when the step is on the card and its tap shows a detail
    /// (thought, tool output); nil for a navigating step or a step that left.
    static func detail(
        stepID: String?,
        in card: SessionChatActivityCardBlock,
        supportsSessionMessageDiff: Bool
    ) -> (step: SessionChatStep, target: SessionChatToolDetailTarget)? {
        guard let stepID, let step = card.steps.first(where: { $0.id == stepID }),
              let target = SessionChatStepTapActions.detailTarget(
                  for: step,
                  supportsSessionMessageDiff: supportsSessionMessageDiff
              )
        else { return nil }
        return (step, target)
    }

    /// Current actions of the running child sessions on the live card, for the
    /// rows that need to repaint when one changes.
    static func childActions(
        in rows: [SessionChatRow],
        liveCardID: String?,
        activities: [String: SessionChatChildActivity]
    ) -> [String: String] {
        guard let liveCardID, !activities.isEmpty, let live = card(id: liveCardID, in: rows) else { return [:] }
        var actions: [String: String] = [:]
        for step in live.card.runningChildren {
            guard let id = step.childSession?.childSessionId,
                  let action = activities[id]?.currentAction
            else { continue }
            actions[id] = action.resolved
        }
        return actions
    }
}

extension SessionChatStep {
    /// The agent name with its first letter upper-cased (`explore` reads `Explore`).
    var agentDisplayName: String {
        let name = childSession?.agent ?? title.resolved
        guard let first = name.first else { return name }
        return first.uppercased() + name.dropFirst()
    }

    var activityIcon: OpenCodeActivityLineIcon {
        switch family {
        case .read: .read
        case .search: .search
        case .fetch: .fetch
        case .edit: .edit
        case .command: .command
        case .thought: .thought
        case .agent: .agent
        case nil: card?.toolName.lowercased() == "skill" ? .skill : .other
        }
    }

    var activityStatus: OpenCodeActivityLineStatus {
        switch status {
        case .pending: .pending
        case .running: .running
        case .completed: .completed
        case .failed: isInterrupted ? .interrupted : .failed
        }
    }
}
