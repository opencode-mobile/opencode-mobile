import Foundation

nonisolated extension SessionChatTimelineStyle {
    /// How this style draws a run of steps; only read while `activityCardTimeline` is on.
    var activityCardStyle: SessionChatActivityCardStyle {
        self == .minimal ? .minimal : .card
    }
}

/// Minimal timeline (#1403): what the muted line of one run says, derived from the same card
/// block, footer hold and child observation as the Activity Card. Matches Android's
/// `SessionChatMinimalLine`.
struct SessionChatMinimalLine: Equatable {
    /// The run's own line. Nil while there is nothing to say: only child sessions run, or no
    /// step has finished and none can be named.
    let run: Run?
    /// One line for each child session still running, in order.
    let children: [Child]

    /// The step running now, `Running ./gradlew test`, or what the run did,
    /// `Edited 2 files · Ran 2 commands`, with how many steps failed.
    struct Run: Equatable {
        let text: TimelineText
        let state: OpenCodeActivityLineState
    }

    struct Child: Equatable, Identifiable {
        /// Part id of the child session's step.
        let id: String
        let text: TimelineText
        let startedAtMs: Int64?
    }

    init(
        card: SessionChatActivityCardBlock,
        childActions: [String: String] = [:],
        footer: SessionChatActivityFooter? = nil
    ) {
        // Outside a live turn a step still marked running is stale: it joins the summary.
        let running = card.isLive ? card.runningChildren : []
        children = running.map { step in
            Child(
                id: step.id,
                text: Self.childText(step, childActions: childActions),
                startedAtMs: ToolStartTime.normalizeEpochMs(step.startedAtMs)
            )
        }
        let runningIDs = Set(running.map(\.id))
        let steps = card.steps.filter { !runningIDs.contains($0.id) }
        guard !steps.isEmpty else {
            run = nil
            return
        }
        guard card.isLive else {
            run = Self.finished(steps)
            return
        }
        let finished = steps.filter { !$0.status.isInFlight }
        run = Self.current(card: card, footer: footer, hasFinished: !finished.isEmpty)
            ?? (finished.isEmpty ? nil : Self.finished(finished))
    }

    private static func finished(_ steps: [SessionChatStep]) -> Run {
        Run(text: summary(steps), state: .finished(failedCount: failedCount(steps)))
    }

    private static func running(_ title: TimelineText, startedAtMs: Int64?) -> Run {
        Run(text: title, state: .running(startedAtMs: ToolStartTime.normalizeEpochMs(startedAtMs)))
    }

    /// The footer hold decides which running step shows, as on the Activity Card. A run that has
    /// finished nothing yet has no summary to show, so it names its running step at once.
    private static func current(
        card: SessionChatActivityCardBlock,
        footer: SessionChatActivityFooter?,
        hasFinished: Bool
    ) -> Run? {
        // The shared rule also takes a thought in flight, which has nothing to name.
        let tools = SessionChatActivityCardBlock(id: card.id, steps: card.steps.filter { $0.kind == .tool })
        if case .tool(let tool) = footer, tool.running, tools.steps.contains(where: { $0.id == tool.stepID }) {
            return running(tool.title, startedAtMs: tool.startedAtMs)
        }
        guard footer == nil || !hasFinished, let latest = tools.latestRunningTool else { return nil }
        return running(latest.runningTitle, startedAtMs: latest.startedAtMs)
    }

    /// `Explore: Searching roundTotal`, or the agent name alone when nothing is known.
    private static func childText(_ step: SessionChatStep, childActions: [String: String]) -> TimelineText {
        let name = step.agentDisplayName
        let action = step.childSession?.childSessionId.flatMap { childActions[$0] } ?? step.childSession?.description
        guard let action, !action.isEmpty else { return .verbatim(name) }
        return .app("timeline.minimal.child_running", "\(name): \(action)")
    }

    // MARK: - Summary

    /// Steps that failed for real; ones the user stopped or declined do not count.
    static func failedCount(_ steps: [SessionChatStep]) -> Int {
        steps.count { $0.status == .failed && !$0.isInterrupted }
    }

    /// `Edited 2 files · Ran 1 command · Thought 3 times`: edits, commands, agents, reads,
    /// searches, fetches, other tools, then thoughts. A run that did several things counts each,
    /// so one long command cannot push the rest off the line. A run that did one thing names it,
    /// `Read orders.json`, and leaves its thoughts out.
    static func summary(_ steps: [SessionChatStep]) -> TimelineText {
        let groups = Dictionary(grouping: steps.filter { $0.kind != .thought }, by: Group.init)
        let thoughts = steps.count { $0.kind == .thought }
        if groups.count == 1, let (group, only) = groups.first, let name = group.name(only) { return name }
        var parts = Group.allCases.compactMap { group in groups[group].map(group.count) }
        if parts.isEmpty, thoughts <= 1 { return .app("tool.title.thought", "Thought") }
        if thoughts > 0 { parts.append(.app("timeline.minimal.thought_count", "Thought \(thoughts) times")) }
        return TimelineText.joined(parts) ?? .app("tool.title.thought", "Thought")
    }

    /// The groups of a summary, in the order they read.
    private enum Group: CaseIterable {
        case edit, command, agent, read, search, fetch, other

        init(_ step: SessionChatStep) {
            self = switch step.family {
            case .edit: .edit
            case .command: .command
            case .agent: .agent
            case .read: .read
            case .search: .search
            case .fetch: .fetch
            case .thought, nil: .other
            }
        }

        /// What the group did by name, `Read orders.json`; nil when it did several things, or the
        /// server sent no name.
        func name(_ steps: [SessionChatStep]) -> TimelineText? {
            switch self {
            case .edit:
                return Files(steps).onlyName.map { .app("timeline.minimal.edited_named", "Edited \($0)") }
            case .read:
                return Files(steps).onlyName.map { .app("timeline.minimal.read_named", "Read \($0)") }
            case .command, .other:
                // The settled title already says it: "Ran ./gradlew test", "Skill feature".
                return steps.count == 1 ? steps[0].settledTitle : nil
            case .agent:
                guard steps.count == 1 else { return nil }
                let name = steps[0].agentDisplayName
                return .app("timeline.minimal.used_named", "Used \(name)")
            case .search:
                return Self.onlyName(steps).map { .app("timeline.minimal.searched_named", "Searched \($0)") }
            case .fetch:
                return Self.onlyName(steps).map { .app("timeline.minimal.fetched_named", "Fetched \($0)") }
            }
        }

        /// How much the group did: `Read 3 files`.
        func count(_ steps: [SessionChatStep]) -> TimelineText {
            switch self {
            case .edit: .app("timeline.minimal.edited_count", "Edited \(Files(steps).count) files")
            case .command: .app("timeline.minimal.ran_count", "Ran \(steps.count) commands")
            case .agent: .app("timeline.minimal.used_agents_count", "Used \(steps.count) agents")
            case .read: .app("timeline.minimal.read_count", "Read \(Files(steps).count) files")
            case .search: .app("timeline.minimal.searched_count", "Searched \(steps.count) times")
            case .fetch: .app("timeline.minimal.fetched_count", "Fetched \(steps.count) pages")
            case .other: .app("timeline.minimal.used_tools_count", "Used \(steps.count) tools")
            }
        }

        /// The pattern or host of a lone step; nil for several, or when the server sent none.
        private static func onlyName(_ steps: [SessionChatStep]) -> String? {
            steps.count == 1 ? steps[0].settledTitle.verbatimValue : nil
        }
    }

    /// The different files a group touched. A step whose files are unknown counts as one.
    private struct Files {
        let count: Int
        let onlyName: String?

        init(_ steps: [SessionChatStep]) {
            let paths = Set(steps.flatMap(\.filePaths))
            count = paths.count + steps.count { $0.filePaths.isEmpty }
            onlyName = count == 1 ? paths.first.map(SessionChatTimelineBlocks.lastPathComponent) : nil
        }
    }
}
