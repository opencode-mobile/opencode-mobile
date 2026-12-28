package dev.opencode.mobile.ui.sessionchat

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.preferences.SessionChatTimelineStyle
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.OpenCodeActivityLineState

/** How this style draws a run of steps; only read while `activityCardTimeline` is on. */
val SessionChatTimelineStyle.activityCardStyle: SessionChatActivityCardStyle
    get() =
        if (this == SessionChatTimelineStyle.Minimal) {
            SessionChatActivityCardStyle.Minimal
        } else {
            SessionChatActivityCardStyle.Card
        }

/**
 * Minimal timeline (#1403): what the muted line of one run says, derived from the same card
 * block, footer hold and child observation as the Activity Card. Matches iOS's
 * `SessionChatMinimalLine`.
 */
data class SessionChatMinimalLine(
    /**
     * The run's own line. Null while there is nothing to say: only child sessions run, or no
     * step has finished and none can be named.
     */
    val run: Run?,
    /** One line for each child session still running, in order. */
    val children: List<Child>,
) {
    /**
     * The step running now, `Running ./gradlew test`, or what the run did,
     * `Edited 2 files · Ran 2 commands`, with how many steps failed.
     */
    data class Run(
        val text: UiText,
        val state: OpenCodeActivityLineState,
    )

    data class Child(
        /** Part id of the child session's step. */
        val id: String,
        val text: UiText,
        val startedAtMs: Long?,
    )

    companion object {
        fun of(
            card: SessionChatTimelineBlock.ActivityCard,
            childActivity: Map<String, SessionChatChildActivity> = emptyMap(),
            footer: SessionChatActivityFooter? = null,
        ): SessionChatMinimalLine {
            // Outside a live turn a step still marked running is stale: it joins the summary.
            val (running, steps) =
                card.steps.partition {
                    card.isLive && it.kind == SessionChatStepKind.ChildSession && it.status.isInFlight
                }
            val children = running.map { Child(id = it.id, text = childText(it, childActivity), startedAtMs = it.startedAtMs) }
            val run =
                when {
                    steps.isEmpty() -> null
                    card.isLive -> {
                        val done = steps.filterNot { it.status.isInFlight }
                        current(steps, footer, hasFinished = done.isNotEmpty())
                            ?: done.takeIf { it.isNotEmpty() }?.let(::finished)
                    }
                    else -> finished(steps)
                }
            return SessionChatMinimalLine(run = run, children = children)
        }

        private fun finished(steps: List<SessionChatStep>): Run =
            Run(text = summary(steps), state = OpenCodeActivityLineState.Finished(failedCount = failedCount(steps)))

        /**
         * The footer hold decides which running step shows, as on the Activity Card. A run that has
         * finished nothing yet has no summary to show, so it names its running step at once.
         */
        private fun current(
            steps: List<SessionChatStep>,
            footer: SessionChatActivityFooter?,
            hasFinished: Boolean,
        ): Run? {
            if (footer is SessionChatActivityFooter.Tool && footer.running) {
                return Run(text = footer.title, state = OpenCodeActivityLineState.Running(footer.startedAtMs))
            }
            if (footer != null && hasFinished) return null
            val latest = SessionChatActivityCard.latestRunning(steps) ?: return null
            return Run(text = latest.runningTitle, state = OpenCodeActivityLineState.Running(latest.startedAtMs))
        }

        /** `Explore: Searching roundTotal`, or the agent name alone when nothing is known. */
        private fun childText(
            step: SessionChatStep,
            childActivity: Map<String, SessionChatChildActivity>,
        ): UiText {
            val child = step.childSession
            val name = SessionChatActivityCard.agentName(step)
            val action =
                child?.childSessionId?.let(childActivity::get)?.currentAction
                    ?: TimelineText.verbatim(child?.description?.takeIf { it.isNotEmpty() })
                    ?: return UiText.verbatim(name)
            return UiText.resource(R.string.timeline_minimal_child_running, name, action)
        }

        /** Steps that failed for real; ones the user stopped or declined do not count. */
        fun failedCount(steps: List<SessionChatStep>): Int = steps.count { it.status == SessionChatStepStatus.Failed && !it.isInterrupted }

        /**
         * `Edited 2 files · Ran 2 commands · Read orders.json`: edits, commands, agents, reads,
         * searches, fetches, then other tools. One item shows its name, several their count.
         * Thoughts only show when there is nothing else.
         */
        fun summary(steps: List<SessionChatStep>): UiText {
            val groups = steps.filter { it.kind != SessionChatStepKind.Thought }.groupBy(::groupOf)
            val parts = Group.entries.mapNotNull { group -> groups[group]?.let { phrase(group, it) } }
            return TimelineText.joined(parts) ?: UiText.resource(R.string.tool_title_thought)
        }

        /** The groups of a summary, in the order they read. */
        private enum class Group { Edit, Command, Agent, Read, Search, Fetch, Other }

        /** By tool, not by [SessionChatStepFamily]: there every unknown tool counts as a command. */
        private fun groupOf(step: SessionChatStep): Group {
            if (step.kind == SessionChatStepKind.ChildSession) return Group.Agent
            return when (step.card?.toolName?.lowercase()) {
                "edit", "write", "apply_patch", "patch" -> Group.Edit
                "bash", "shell" -> Group.Command
                "read", "list", "ls" -> Group.Read
                "grep", "glob", "websearch", "codesearch" -> Group.Search
                "webfetch" -> Group.Fetch
                else -> Group.Other
            }
        }

        private fun phrase(
            group: Group,
            steps: List<SessionChatStep>,
        ): UiText =
            when (group) {
                Group.Edit -> files(steps, R.string.timeline_minimal_edited_named, R.plurals.timeline_minimal_edited_count)
                Group.Read -> files(steps, R.string.timeline_minimal_read_named, R.plurals.timeline_minimal_read_count)
                // A command's settled title already reads "Ran ./gradlew test".
                Group.Command ->
                    steps.singleOrNull()?.settledTitle ?: UiText.plural(R.plurals.timeline_minimal_ran_count, steps.size)
                Group.Agent ->
                    steps.singleOrNull()?.let {
                        UiText.resource(R.string.timeline_minimal_used_named, SessionChatActivityCard.agentName(it))
                    } ?: UiText.plural(R.plurals.timeline_minimal_used_agents_count, steps.size)
                Group.Search -> named(steps, R.string.timeline_minimal_searched_named, R.plurals.timeline_minimal_searched_count)
                Group.Fetch -> named(steps, R.string.timeline_minimal_fetched_named, R.plurals.timeline_minimal_fetched_count)
                // A skill, a question or an MCP tool: its own title says what it was.
                Group.Other ->
                    steps.singleOrNull()?.settledTitle ?: UiText.plural(R.plurals.timeline_minimal_used_tools_count, steps.size)
            }

        /** The pattern or host of a lone step; the count for several, or when the server sent none. */
        private fun named(
            steps: List<SessionChatStep>,
            named: Int,
            count: Int,
        ): UiText {
            val name = (steps.singleOrNull()?.settledTitle as? UiText.Verbatim)?.value ?: return UiText.plural(count, steps.size)
            return UiText.resource(named, name)
        }

        /** Counts the different files a group touched. A step whose files are unknown counts as one. */
        private fun files(
            steps: List<SessionChatStep>,
            named: Int,
            count: Int,
        ): UiText {
            val paths = steps.flatMap { it.filePaths }.toSet()
            val total = paths.size + steps.count { it.filePaths.isEmpty() }
            val only = paths.singleOrNull()?.takeIf { total == 1 } ?: return UiText.plural(count, total)
            return UiText.resource(named, SessionChatTimelineBlocks.lastPathComponent(only))
        }
    }
}
