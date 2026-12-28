package dev.opencode.mobile.ui.sessionchat

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.agent.SkillMention
import dev.opencode.mobile.domain.command.CommandInvocationCollapser
import dev.opencode.mobile.domain.command.ServerCommand
import dev.opencode.mobile.domain.message.FailureAction
import dev.opencode.mobile.domain.message.Message
import dev.opencode.mobile.domain.message.MessagePart
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.domain.message.MessageTextLimit
import dev.opencode.mobile.domain.message.PresentationBlockId
import dev.opencode.mobile.domain.message.TimelineSegment
import dev.opencode.mobile.domain.message.TimelineSegments
import dev.opencode.mobile.domain.message.PromptSkill
import dev.opencode.mobile.domain.message.MessageStopReason
import dev.opencode.mobile.domain.message.ThoughtPartChrome
import dev.opencode.mobile.domain.message.TimelineNotice
import dev.opencode.mobile.domain.message.ToolArgumentsPreview
import dev.opencode.mobile.domain.message.ToolPartIdentity
import dev.opencode.mobile.domain.message.ToolStatus
import dev.opencode.mobile.domain.message.childSessionId
import dev.opencode.mobile.domain.message.executeCallPreviews
import dev.opencode.mobile.domain.message.exitCode
import dev.opencode.mobile.domain.message.fileExisted
import dev.opencode.mobile.domain.message.filediffAdditions
import dev.opencode.mobile.domain.message.filediffDeletions
import dev.opencode.mobile.domain.message.filediffPath
import dev.opencode.mobile.domain.message.globFileCount
import dev.opencode.mobile.domain.message.grepMatchCount
import dev.opencode.mobile.domain.message.inputAgent
import dev.opencode.mobile.domain.message.inputCommand
import dev.opencode.mobile.domain.message.inputLine
import dev.opencode.mobile.domain.message.inputOperation
import dev.opencode.mobile.domain.message.inputPattern
import dev.opencode.mobile.domain.message.inputPreview
import dev.opencode.mobile.domain.message.inputQuery
import dev.opencode.mobile.domain.message.inputQuestionPrompt
import dev.opencode.mobile.domain.message.inputQuestions
import dev.opencode.mobile.domain.message.inputReadPath
import dev.opencode.mobile.domain.message.inputSearchPath
import dev.opencode.mobile.domain.message.inputSkillId
import dev.opencode.mobile.domain.message.inputTargetPath
import dev.opencode.mobile.domain.message.inputTaskBrief
import dev.opencode.mobile.domain.message.inputUrl
import dev.opencode.mobile.domain.message.isBackground
import dev.opencode.mobile.domain.message.metadataAgent
import dev.opencode.mobile.domain.message.patchFileCount
import dev.opencode.mobile.domain.message.patchFiles
import dev.opencode.mobile.domain.message.questionAnswers
import dev.opencode.mobile.domain.message.skillName
import dev.opencode.mobile.domain.message.summaryCallCount
import dev.opencode.mobile.domain.message.writeContent
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.text.UiTextLookup
import dev.opencode.mobile.domain.text.resolve
import dev.opencode.mobile.markdown.MarkdownDocument

/** How much of a limited user message the timeline shows. */
data class SessionChatTextLimit(
    val shownCharacters: Int,
    val totalCharacters: Int,
)

/**
 * Session Chat presentation units inside one message timeline item.
 * Built from structured parts with hide rules and lightweight tool chrome.
 * Every block carries a stable [blockID] derived from server part IDs.
 */
sealed class SessionChatTimelineBlock {
    abstract val blockID: String

    data class Text(
        override val blockID: String,
        val text: String,
        val renderedMarkdown: MarkdownDocument? = null,
        /**
         * Set on a user's own message too long to lay out in full (#1043): [text] is the shown
         * part, and the message keeps the whole text for copy and Select text.
         */
        val limit: SessionChatTextLimit? = null,
    ) : SessionChatTimelineBlock()

    data class Attachment(
        override val blockID: String,
        val attachment: SessionChatAttachmentItem,
    ) : SessionChatTimelineBlock()

    data class ToolCard(
        override val blockID: String,
        val toolName: String,
        val status: ToolStatus,
        /** App text (`Shell`, `Explored — 1 read`) or server content (agent name, tool name). */
        val title: UiText,
        val subtitle: UiText? = null,
        val errorText: UiText? = null,
        val additions: Int? = null,
        val deletions: Int? = null,
        /**
         * Non-null when the card opens a Bottom Sheet with this body: a compaction summary. A tool
         * card leaves it null and sets [opensToolDetail]; its detail is built from the tool part
         * when it opens ([SessionChatTimelineBlocks.toolDetail]).
         */
        val detailText: String? = null,
        /** True when [detailText] is markdown (a compaction summary), not tool output. */
        val detailIsMarkdown: Boolean = false,
        /**
         * Tapping opens the tool detail sheet for this tool part (#1033). The card keeps only what
         * its collapsed row draws; the output and its per-line presentation are built on open.
         */
        val opensToolDetail: Boolean = false,
        /**
         * Changes when the tool's detail would (the lengths of its output, error and written
         * content): a cheap stand-in for the output the card no longer carries, so a detail shown
         * live (the activity sheet) is built again as a running tool's output grows.
         */
        val detailRevision: Int = 0,
        /** Non-null when tap should open this child session's Session Chat. */
        val childSessionId: String? = null,
        /** When true, tap opens owning-turn Changes (optional File Viewer path). */
        val opensChangesReview: Boolean = false,
        val changesInitialFilePath: String? = null,
        /** [status] is Error because the user stopped or declined it; render neutral. */
        val isInterrupted: Boolean = false,
        /** "Your note: …" under a call the user denied with a note; muted, under [errorText]. */
        val noteText: UiText? = null,
        val isMalformed: Boolean = false,
        /**
         * v2 is still streaming this tool's arguments: [subtitle] is the value
         * read so far from the partial input, or a placeholder until one appears.
         */
        val isReceivingArguments: Boolean = false,
        /** Images the tool returned; the Standard timeline shows them in an [ImageGallery] under the card. */
        val images: List<SessionChatAttachmentItem> = emptyList(),
    ) : SessionChatTimelineBlock()

    /** Persistent note that the reply ended early (cut off or interrupted). */
    data class StopNote(
        override val blockID: String,
        val reason: MessageStopReason,
    ) : SessionChatTimelineBlock()

    /**
     * A failed run under the reply. A provider body or an action opens the
     * detail sheet. [isNeutral] is a permission rejection. [coveredByLiveRetry]
     * is a rate-limit or quota the composer status already shows.
     * [retryAtEpochMs] is when the provider said to try again.
     * [isUsageLimit] is a model out of its usage allowance. [repeat] is set when
     * the same failure ended several runs in a row ([SessionChatFailureRuns]).
     */
    data class FailureLine(
        override val blockID: String,
        /** The caption: the server's failure message, or app text when it sent none. */
        val text: UiText,
        val providerBody: String? = null,
        val isNeutral: Boolean = false,
        val action: FailureAction? = null,
        val actionLabel: UiText? = null,
        val coveredByLiveRetry: Boolean = false,
        val retryAtEpochMs: Long? = null,
        val isUsageLimit: Boolean = false,
        val repeat: SessionChatFailureRepeat? = null,
    ) : SessionChatTimelineBlock()

    /**
     * A v2 timeline notice (moved, agent, model, instructions, restart): its own
     * quiet row, never merged into a reply. Copy comes from [SessionChatNoticeCopy].
     */
    data class Notice(
        override val blockID: String,
        val notice: TimelineNotice,
    ) : SessionChatTimelineBlock()

    /**
     * A paused or met goal's status row (#1007). It is built from the goal state, not a
     * message ([SessionChatGoalTimeline]); the row reads the goal from Session Chat.
     */
    data class GoalStatus(
        override val blockID: String,
    ) : SessionChatTimelineBlock()

    data class ToolGroup(
        override val blockID: String,
        val count: Int,
        val status: ToolStatus,
        val title: UiText,
        val subtitle: UiText? = null,
        val errorText: UiText? = null,
        val members: List<ToolCard>,
    ) : SessionChatTimelineBlock() {
        /** Every member's images, in call order. */
        val images: List<SessionChatAttachmentItem>
            get() = members.flatMap { it.images }
    }

    /**
     * Consecutive images from one source, drawn as a mosaic that opens the paged viewer:
     * under the tool card or group that returned them ([fromTool]), or two or more images
     * sent or attached together in a message. A lone message image stays an [Attachment].
     */
    data class ImageGallery(
        override val blockID: String,
        val images: List<SessionChatAttachmentItem>,
        val fromTool: Boolean,
    ) : SessionChatTimelineBlock()

    data class ChildSessionRow(
        override val blockID: String,
        val agentName: String,
        val letter: String,
        val isBackground: Boolean,
        val secondLine: String? = null,
        val timeStartEpochMs: Long? = null,
        val childSessionId: String? = null,
    ) : SessionChatTimelineBlock()

    data class Reasoning(
        override val blockID: String,
        val text: String,
        val isStreaming: Boolean,
        val durationMs: Long? = null,
    ) : SessionChatTimelineBlock()

    /**
     * Step rail timeline (#779): a maximal run of consecutive non-text visible
     * parts (tools, child sessions, settled thoughts), one [SessionChatStep]
     * per part. [blockID] is `sr:` plus the first member part id, so the rail
     * keeps its identity while later steps stream in. [isLive] and [thinking]
     * are set by the Screen Model for the trailing rail of a working turn.
     */
    data class StepRail(
        override val blockID: String,
        val steps: List<SessionChatStep>,
        val isLive: Boolean = false,
        /** Live with nothing running: the rail ends with a Thinking… step. */
        val thinking: Boolean = false,
    ) : SessionChatTimelineBlock() {
        /** Failed if any step failed, else completed. */
        val worstStatus: SessionChatStepStatus
            get() = SessionChatStepRail.worstStatus(steps)
    }

    /**
     * Activity card timeline (#779): the same runs of steps as [StepRail], shown
     * as one card per segment. [blockID] is `ac:` plus the first member part
     * id, so the card keeps its identity while later steps join. [isLive] and
     * [thinking] are set by the Screen Model for the trailing card of a
     * working turn.
     */
    data class ActivityCard(
        override val blockID: String,
        val steps: List<SessionChatStep>,
        val isLive: Boolean = false,
        /** Live with nothing running: the card shows a Thinking… line. */
        val thinking: Boolean = false,
        val style: SessionChatActivityCardStyle = SessionChatActivityCardStyle.Card,
    ) : SessionChatTimelineBlock() {
        /** Failed if any step failed, else completed. */
        val worstStatus: SessionChatStepStatus
            get() = SessionChatStepRail.worstStatus(steps)
    }

    /**
     * False for blocks the timeline paints as nothing (a live thought is footer
     * chrome). Rows must not render empty: see AssistantMessageContent fallback.
     */
    val paintsInTimeline: Boolean
        get() =
            when (this) {
                is Reasoning -> !isStreaming
                else -> true
            }

    /**
     * Narration a block carries for message-level markdown. A cut user text has none, so the
     * row keeps the whole message text and no markdown.
     */
    val markdownText: String?
        get() =
            when (this) {
                is Text -> text.takeIf { limit == null }
                else -> null
            }

    val decoratedMarkdown: MarkdownDocument?
        get() =
            when (this) {
                is Text -> renderedMarkdown
                else -> null
            }

    /** Copy with markdown attached; only [Text] carries one. */
    fun withRenderedMarkdown(document: MarkdownDocument?): SessionChatTimelineBlock =
        when (this) {
            is Text -> copy(renderedMarkdown = document)
            else -> this
        }
}

enum class SessionChatStepKind { Tool, ChildSession, Thought }

/** What a step did, for the activity card's counts (`3 reads · 1 search`). */
enum class SessionChatStepFamily { Read, Search, Fetch, Edit, Command, Skill, Thought, Agent }

enum class SessionChatStepStatus {
    Pending,
    Running,
    Completed,
    Failed,
    ;

    val isInFlight: Boolean
        get() = this == Pending || this == Running
}

/** The child session a [SessionChatStepKind.ChildSession] step started. */
data class SessionChatStepChildSession(
    val agent: String,
    val description: String?,
    val childSessionId: String?,
    val toolsSoFar: Int? = null,
    /** First line of a finished child's result, when the server returned one. */
    val result: String? = null,
)

/**
 * One line on a [SessionChatTimelineBlock.StepRail] or
 * [SessionChatTimelineBlock.ActivityCard]. [id] is the part id. [title] is
 * [runningTitle] while in flight and [settledTitle] once settled.
 * [card] is the standard tool card for the same part, so a tap opens what the
 * standard timeline opens; null for a thought, whose body is [thoughtText].
 * [isBranch] marks a running step that follows another running step (parallel).
 * [isInterrupted] is a failure the user caused (stopped or declined); it
 * renders neutral.
 */
data class SessionChatStep(
    val id: String,
    val kind: SessionChatStepKind,
    val status: SessionChatStepStatus,
    val title: UiText,
    val runningTitle: UiText = title,
    val settledTitle: UiText = title,
    val family: SessionChatStepFamily? = null,
    val detail: UiText? = null,
    val additions: Int? = null,
    val deletions: Int? = null,
    val startedAtMs: Long? = null,
    val endedAtMs: Long? = null,
    val isBranch: Boolean = false,
    val isInterrupted: Boolean = false,
    val childSession: SessionChatStepChildSession? = null,
    val card: SessionChatTimelineBlock.ToolCard? = null,
    val thoughtText: String? = null,
    /** Files a read or edit step touched, for the Minimal line's file counts; empty when unknown. */
    val filePaths: List<String> = emptyList(),
)

/** How a run of steps on a [SessionChatTimelineBlock.ActivityCard] is drawn. */
enum class SessionChatActivityCardStyle {
    /** Activity Card (#779): a live card that settles into a summary. */
    Card,

    /** Minimal (#1403): one muted line, also for a run with one step. */
    Minimal,
}

object SessionChatTimelineBlocks {
    /**
     * Neutral copy for a tool the user stopped or declined (never the raw abort text). [declined]
     * is the domain's permission-denied flag; v2 sends the deny note, not a "rejected" text.
     */
    internal fun interruptedToolText(
        error: String?,
        declined: Boolean = false,
    ): UiText {
        val text = error.orEmpty()
        return if (declined || text.contains("declined", ignoreCase = true) || text.contains("rejected", ignoreCase = true)) {
            UiText.resource(R.string.tool_status_declined)
        } else {
            UiText.resource(R.string.tool_status_stopped)
        }
    }

    /** Caption under a failed reply: the server message, or app text when it sent none. */
    internal fun failureLineText(failure: dev.opencode.mobile.domain.message.SessionFailure): UiText {
        val shown =
            failure.message
                .takeIf { it.isNotBlank() }
                ?.let(UiText::verbatim)
                ?: UiText.resource(R.string.timeline_failure_session_work_failed)
        val status = failure.shownStatus ?: return shown
        return UiText.resource(R.string.timeline_failure_http_status, status, shown)
    }

    /** The failure sheet's action button; Rate-limit and quota use the composer status instead. */
    internal fun failureActionLabel(action: FailureAction?): UiText? =
        when (action) {
            FailureAction.PickModel -> UiText.resource(R.string.timeline_failure_pick_model)
            FailureAction.Compact -> UiText.resource(R.string.timeline_failure_compact)
            FailureAction.Copy -> UiText.resource(R.string.timeline_failure_copy)
            null -> null
        }

    /**
     * Blocks for files sent or attached together: each run of two or more images becomes one
     * [SessionChatTimelineBlock.ImageGallery]; a lone image and every other file stay an attachment.
     */
    fun attachmentBlocks(items: List<SessionChatAttachmentItem>): List<SessionChatTimelineBlock> {
        val blocks = mutableListOf<SessionChatTimelineBlock>()
        val images = mutableListOf<SessionChatAttachmentItem>()

        fun flushImages() {
            when (images.size) {
                0 -> Unit
                1 -> blocks += SessionChatTimelineBlock.Attachment(PresentationBlockId.direct(images[0].id), images[0])
                else ->
                    blocks +=
                        SessionChatTimelineBlock.ImageGallery(
                            blockID = PresentationBlockId.imageGallery(PresentationBlockId.direct(images[0].id)),
                            images = distinctGalleryImages(images),
                            fromTool = false,
                        )
            }
            images.clear()
        }
        items.forEach { item ->
            if (item.isGalleryImage) {
                images += item
            } else {
                flushImages()
                blocks += SessionChatTimelineBlock.Attachment(PresentationBlockId.direct(item.id), item)
            }
        }
        flushImages()
        return blocks
    }

    /**
     * The gallery under a tool card or group that returned images. Keyed on the first member,
     * so a card that grows into a group keeps its gallery (and an open viewer) in place.
     */
    private fun toolGallery(block: SessionChatTimelineBlock): SessionChatTimelineBlock.ImageGallery? {
        val (sourceId, images) =
            when (block) {
                is SessionChatTimelineBlock.ToolCard -> block.blockID to block.images
                is SessionChatTimelineBlock.ToolGroup -> block.members.first().blockID to block.images
                else -> return null
            }
        return toolGallery(sourceId, images)
    }

    private fun toolGallery(
        sourceId: String,
        images: List<SessionChatAttachmentItem>,
    ): SessionChatTimelineBlock.ImageGallery? {
        if (images.isEmpty()) return null
        return SessionChatTimelineBlock.ImageGallery(
            blockID = PresentationBlockId.imageGallery(sourceId),
            images = distinctGalleryImages(images),
            fromTool = true,
        )
    }

    /**
     * [images] with each id once, first one kept. Tool image ids come from the provider's call
     * id, which can repeat across the assistant messages a group, step rail or activity card
     * merges. The loader, thumbnails and the viewer all find a picture by id, so a repeat could
     * only show the first picture again, and a repeated viewer page key crashes Compose.
     */
    internal fun distinctGalleryImages(images: List<SessionChatAttachmentItem>): List<SessionChatAttachmentItem> =
        images.distinctBy { it.id }

    fun build(
        role: MessageRole,
        parts: List<MessagePart>,
        collapseConsecutiveToolCalls: Boolean = false,
        stepRail: Boolean = false,
        activityCard: Boolean = false,
        activityCardStyle: SessionChatActivityCardStyle = SessionChatActivityCardStyle.Card,
        messageStarts: Set<Int> = emptySet(),
    ): SessionChatTimelineBlocksResult {
        if (parts.isEmpty()) return SessionChatTimelineBlocksResult.Ok(emptyList())
        if (stepRail && role == MessageRole.Assistant) {
            return buildStepSegments(parts, messageStarts) { steps ->
                SessionChatTimelineBlock.StepRail(
                    blockID = PresentationBlockId.stepRail(steps.first().id),
                    steps = SessionChatStepRail.withBranches(steps),
                )
            }
        }
        if (activityCard && role == MessageRole.Assistant) {
            return buildStepSegments(parts, messageStarts) { steps ->
                SessionChatTimelineBlock.ActivityCard(
                    blockID = PresentationBlockId.activityCard(steps.first().id),
                    steps = steps,
                    style = activityCardStyle,
                )
            }
        }

        val segments =
            TimelineSegments.segments(role, parts, collapseConsecutiveToolCalls)
                ?: return SessionChatTimelineBlocksResult.MissingPartIds
        val blocks = mutableListOf<SessionChatTimelineBlock>()
        for (segment in segments) {
            when (segment) {
                is TimelineSegment.Text ->
                    blocks += SessionChatTimelineBlock.Text(blockID = segment.blockId, text = segment.text)
                is TimelineSegment.ToolGroup -> {
                    val group = toToolGroup(segment.tools) ?: return SessionChatTimelineBlocksResult.MissingPartIds
                    blocks += group
                    toolGallery(group)?.let { blocks += it }
                }
                is TimelineSegment.Tool -> {
                    val block = toToolBlock(segment.tool) ?: return SessionChatTimelineBlocksResult.MissingPartIds
                    blocks += block
                    toolGallery(block)?.let { blocks += it }
                }
                is TimelineSegment.Files ->
                    blocks += attachmentBlocks(segment.files.map(AttachmentPresentationMapper::from))
                is TimelineSegment.Reasoning -> {
                    val part = segment.part
                    blocks +=
                        SessionChatTimelineBlock.Reasoning(
                            blockID = PresentationBlockId.direct(segment.partId),
                            text = ThoughtPartChrome.displayText(part),
                            isStreaming = part.isStreaming,
                            durationMs = thoughtDurationMs(part.timeStartEpochMs, part.timeEndEpochMs),
                        )
                }
                is TimelineSegment.Compaction ->
                    blocks += compactionCard(segment.part) ?: return SessionChatTimelineBlocksResult.MissingPartIds
                is TimelineSegment.Notice -> blocks += noticeBlock(segment.part)
            }
        }
        return SessionChatTimelineBlocksResult.Ok(blocks)
    }

    /**
     * Step rail and activity card walk: text and attachments become blocks as
     * in the standard timeline; every maximal run of visible tools and settled
     * thoughts in between becomes one [segmentBlock] (a rail or a card).
     * Hidden parts (hidden tools, live thoughts, empty or non-display text)
     * are see-through and do not split a run.
     *
     * [messageStarts] are the indexes in [parts] where a merged message begins. Text never
     * joins across one: each message's text keeps the block id, and so the markdown, it was
     * prepared under (#1267). Tool runs still join across messages.
     */
    private fun buildStepSegments(
        parts: List<MessagePart>,
        messageStarts: Set<Int>,
        segmentBlock: (steps: List<SessionChatStep>) -> SessionChatTimelineBlock,
    ): SessionChatTimelineBlocksResult {
        val blocks = mutableListOf<SessionChatTimelineBlock>()
        val pendingText = mutableListOf<Pair<String, String>>()
        val pendingSteps = mutableListOf<SessionChatStep>()
        val pendingImages = mutableListOf<SessionChatAttachmentItem>()

        fun flushText() {
            if (pendingText.isEmpty()) return
            val merged = pendingText.joinToString("\n") { it.second }
            blocks +=
                SessionChatTimelineBlock.Text(
                    blockID = PresentationBlockId.mergedText(pendingText.map { it.first }),
                    text = merged,
                )
            pendingText.clear()
        }

        fun flushSegment() {
            if (pendingSteps.isEmpty()) return
            val segment = segmentBlock(pendingSteps.toList())
            blocks += segment
            // One gallery under the run, keyed on its stable id, so it stays put as steps join.
            toolGallery(segment.blockID, pendingImages.toList())?.let { blocks += it }
            pendingSteps.clear()
            pendingImages.clear()
        }

        for ((index, part) in parts.withIndex()) {
            if (index in messageStarts) flushText()
            when (part) {
                is MessagePart.Text -> {
                    if (!part.isDisplayable) continue
                    val trimmed = part.text.trim()
                    if (trimmed.isEmpty()) continue
                    val partId = part.id ?: return SessionChatTimelineBlocksResult.MissingPartIds
                    flushSegment()
                    pendingText += partId to trimmed
                }
                is MessagePart.Tool -> {
                    if (!isVisibleTool(part)) continue
                    val step = toStep(part) ?: return SessionChatTimelineBlocksResult.MissingPartIds
                    flushText()
                    pendingSteps += step
                    pendingImages += part.images.map(AttachmentPresentationMapper::from)
                }
                is MessagePart.Reasoning -> {
                    // A live thought is not a step; the rail's Thinking… row covers it.
                    if (!ThoughtPartChrome.isVisible(part) || part.isStreaming) continue
                    val partId = part.id ?: return SessionChatTimelineBlocksResult.MissingPartIds
                    flushText()
                    pendingSteps += thoughtStep(partId, part)
                }
                is MessagePart.File -> {
                    flushText()
                    flushSegment()
                    blocks +=
                        SessionChatTimelineBlock.Attachment(
                            blockID = PresentationBlockId.direct(part.id),
                            attachment = AttachmentPresentationMapper.from(part),
                        )
                }
                is MessagePart.Compaction -> {
                    flushText()
                    flushSegment()
                    blocks += compactionCard(part) ?: return SessionChatTimelineBlocksResult.MissingPartIds
                }
                is MessagePart.Notice -> {
                    flushText()
                    flushSegment()
                    blocks += noticeBlock(part)
                }
            }
        }
        flushText()
        flushSegment()
        return SessionChatTimelineBlocksResult.Ok(blocks)
    }

    /**
     * What a settled activity card (#779) paints as: a segment with exactly one
     * tool or thought step is the standard tool card or reasoning row for that
     * part, as the Standard timeline shows it; anything else (two or more
     * steps, a lone child session, or a step still in flight) stays the card. Liveness is only known
     * after the build, so the Screen Model's live pass
     * ([SessionChatStepRail.markLive]) applies this to every card it leaves
     * settled; a live card always stays a card. Minimal draws every run as its line.
     */
    fun settledActivityBlock(card: SessionChatTimelineBlock.ActivityCard): SessionChatTimelineBlock {
        if (card.isLive || card.style == SessionChatActivityCardStyle.Minimal) return card
        val step = card.steps.singleOrNull() ?: return card
        // A step still in flight outside a live turn (a stale running tool) keeps the card.
        if (step.status.isInFlight) return card
        return when (step.kind) {
            SessionChatStepKind.Tool -> step.card ?: card
            SessionChatStepKind.Thought ->
                SessionChatTimelineBlock.Reasoning(
                    blockID = PresentationBlockId.direct(step.id),
                    text = step.thoughtText.orEmpty(),
                    isStreaming = false,
                    durationMs = thoughtDurationMs(step.startedAtMs, step.endedAtMs),
                )
            SessionChatStepKind.ChildSession -> card
        }
    }

    /**
     * Visible tool steps of [messages] in order, for what a child session is
     * doing on an activity card (#779). Same steps the rail and card build.
     */
    fun toolSteps(messages: List<Message>): List<SessionChatStep> =
        messages
            .filter { it.role == MessageRole.Assistant }
            .flatMap { it.parts }
            .filterIsInstance<MessagePart.Tool>()
            .filter(::isVisibleTool)
            .mapNotNull(::toStep)

    private fun thoughtStep(
        partId: String,
        part: MessagePart.Reasoning,
    ): SessionChatStep {
        val duration = thoughtDuration(thoughtDurationMs(part.timeStartEpochMs, part.timeEndEpochMs))
        return SessionChatStep(
            id = partId,
            kind = SessionChatStepKind.Thought,
            status = SessionChatStepStatus.Completed,
            family = SessionChatStepFamily.Thought,
            title =
                if (duration != null) {
                    UiText.resource(R.string.timeline_step_thought_duration, duration)
                } else {
                    UiText.resource(R.string.tool_title_thought)
                },
            startedAtMs = part.timeStartEpochMs,
            endedAtMs = part.timeEndEpochMs,
            thoughtText = ThoughtPartChrome.displayText(part).takeIf { it.isNotBlank() },
        )
    }

    private fun toStep(tool: MessagePart.Tool): SessionChatStep? {
        val partId = tool.id ?: return null
        val card = toToolCard(tool) ?: return null
        val name = tool.toolName.lowercase()
        val status =
            when (card.status) {
                ToolStatus.Pending -> SessionChatStepStatus.Pending
                ToolStatus.Running -> SessionChatStepStatus.Running
                ToolStatus.Completed -> SessionChatStepStatus.Completed
                ToolStatus.Error -> SessionChatStepStatus.Failed
            }
        if (isChildSessionTool(name)) {
            val agent = taskAgentName(tool)
            val description = taskBrief(tool)
            val toolsSoFar = tool.summaryCallCount
            val detail =
                when {
                    status == SessionChatStepStatus.Failed -> failedStepDetail(card) ?: TimelineText.verbatim(description)
                    status.isInFlight && toolsSoFar != null ->
                        TimelineText.joined(
                            listOfNotNull(
                                TimelineText.verbatim(description),
                                UiText.plural(R.plurals.session_chat_sheet_activity_tools_so_far, toolsSoFar),
                            ),
                        )
                    else -> TimelineText.verbatim(description)
                }
            return SessionChatStep(
                id = partId,
                kind = SessionChatStepKind.ChildSession,
                status = status,
                title = UiText.verbatim(agent),
                family = SessionChatStepFamily.Agent,
                detail = detail,
                startedAtMs = tool.timeStartEpochMs,
                isInterrupted = card.isInterrupted,
                childSession =
                    SessionChatStepChildSession(
                        agent = agent,
                        description = description,
                        childSessionId = childSessionId(tool),
                        toolsSoFar = toolsSoFar,
                        result = SessionChatSubagentResult.firstLine(tool.output).takeIf { status == SessionChatStepStatus.Completed },
                    ),
                card = card,
            )
        }
        val isChange = isChangeTool(name)
        return SessionChatStep(
            id = partId,
            kind = SessionChatStepKind.Tool,
            status = status,
            title = stepTitle(name, tool, card, running = status.isInFlight),
            runningTitle = stepTitle(name, tool, card, running = true),
            settledTitle = stepTitle(name, tool, card, running = false),
            family = stepFamily(name, tool),
            detail = stepDetail(name, tool, card, status),
            additions = card.additions.takeIf { isChange },
            deletions = card.deletions.takeIf { isChange },
            startedAtMs = tool.timeStartEpochMs,
            isInterrupted = card.isInterrupted,
            card = card,
            filePaths = stepFilePaths(name, tool, card),
        )
    }

    /** The files a read or edit touched: every file of a patch, else the card's one path. */
    private fun stepFilePaths(
        name: String,
        tool: MessagePart.Tool,
        card: SessionChatTimelineBlock.ToolCard,
    ): List<String> {
        val path =
            when (name) {
                "read" -> readPath(tool)
                "list", "ls" -> tool.inputSearchPath
                "edit", "write", "apply_patch", "patch" -> {
                    if ((tool.patchFileCount ?: 0) > 1) return tool.patchFiles.map { it.path }
                    (card.subtitle as? UiText.Verbatim)?.value.takeUnless { card.isReceivingArguments }
                }
                else -> null
            }
        return listOfNotNull(path?.takeIf { it.isNotEmpty() })
    }

    /** Null for a question: it asks the user rather than doing work, so it is not counted. */
    private fun stepFamily(
        name: String,
        tool: MessagePart.Tool,
    ): SessionChatStepFamily? =
        when (name) {
            "read", "list", "ls" -> SessionChatStepFamily.Read
            "glob", "grep", "websearch" -> SessionChatStepFamily.Search
            "webfetch" -> SessionChatStepFamily.Fetch
            "edit", "write", "apply_patch", "patch" -> SessionChatStepFamily.Edit
            "skill" -> SessionChatStepFamily.Skill
            else -> if (isQuestionTool(tool)) null else SessionChatStepFamily.Command
        }

    /**
     * Product words for a step: `Reading <file>` while running, `<file>` once
     * settled. Shell commands keep a verb when settled (`Ran <command>`).
     */
    private fun stepTitle(
        name: String,
        tool: MessagePart.Tool,
        card: SessionChatTimelineBlock.ToolCard,
        running: Boolean,
    ): UiText {
        // While arguments stream in nothing can be read yet; the card's placeholder covers it.
        val placeholder = card.subtitle.takeIf { card.isReceivingArguments }

        fun verbed(
            verb: Int,
            verbNamed: Int,
            argument: String?,
        ): UiText =
            when {
                argument == null -> placeholder ?: UiText.resource(verb)
                running -> UiText.resource(verbNamed, argument)
                else -> UiText.verbatim(argument)
            }
        return when (name) {
            "read" ->
                verbed(R.string.timeline_step_reading, R.string.timeline_step_reading_named, readPath(tool)?.let(::lastPathComponent))
            "glob", "grep" ->
                verbed(
                    R.string.timeline_step_searching,
                    R.string.timeline_step_searching_named,
                    tool.inputPattern ?: tool.inputSearchPath,
                )
            "websearch" ->
                verbed(R.string.timeline_step_searching, R.string.timeline_step_searching_named, tool.inputQuery)
            "list", "ls" ->
                verbed(
                    R.string.timeline_step_listing,
                    R.string.timeline_step_listing_named,
                    tool.inputSearchPath?.let(::lastPathComponent) ?: ".",
                )
            "edit", "apply_patch", "patch" ->
                verbed(R.string.timeline_step_editing, R.string.timeline_step_editing_named, changedFile(card))
            "write" -> verbed(R.string.timeline_step_writing, R.string.timeline_step_writing_named, changedFile(card))
            "bash", "shell" -> {
                val command = shellCommand(tool)?.let(::shortCommand)
                when {
                    command == null ->
                        placeholder
                            ?: UiText.resource(if (running) R.string.timeline_step_running else R.string.timeline_step_ran_command)
                    running -> UiText.resource(R.string.timeline_step_running_named, command)
                    else -> UiText.resource(R.string.timeline_step_ran_named, command)
                }
            }
            "webfetch" ->
                verbed(
                    R.string.timeline_step_fetching,
                    R.string.timeline_step_fetching_named,
                    tool.inputUrl?.let(::urlHost),
                )
            "skill" -> {
                val skill = skillName(tool)
                when {
                    skill == null -> UiText.resource(if (running) R.string.timeline_step_loading_skill else R.string.tool_title_skill)
                    running -> UiText.resource(R.string.timeline_step_loading_skill_named, skill)
                    else -> UiText.resource(R.string.timeline_step_skill_named, skill)
                }
            }
            else ->
                when {
                    isQuestionTool(tool) -> card.title
                    else ->
                        UiText.verbatim(
                            tool.title?.trim()?.takeIf { it.isNotEmpty() }
                                ?: tool.toolName.replaceFirstChar { it.uppercase() },
                        )
                }
        }
    }

    /** One short line under a step: the failure, or a match count once settled. */
    private fun stepDetail(
        name: String,
        tool: MessagePart.Tool,
        card: SessionChatTimelineBlock.ToolCard,
        status: SessionChatStepStatus,
    ): UiText? {
        if (status == SessionChatStepStatus.Failed) {
            if (card.isMalformed) return UiText.resource(R.string.tool_error_malformed)
            return failedStepDetail(card)
        }
        if (status != SessionChatStepStatus.Completed) return null
        return when (name) {
            "grep" -> (tool.grepMatchCount ?: return null)?.let { UiText.plural(R.plurals.tool_count_match, it) }
            "glob" -> (tool.globFileCount ?: return null)?.let { UiText.plural(R.plurals.tool_count_file, it) }
            else -> null
        }
    }

    /** The edited file, from a card subtitle that is server content (a path). */
    private fun changedFile(card: SessionChatTimelineBlock.ToolCard): String? =
        (card.subtitle as? UiText.Verbatim)
            ?.value
            ?.takeUnless { card.isReceivingArguments }
            ?.let(::lastPathComponent)

    private fun shortCommand(command: String): String {
        val line =
            command
                .trim()
                .lineSequence()
                .firstOrNull()
                ?.trim()
                .orEmpty()
        return if (line.length > STEP_COMMAND_MAX_CHARS) line.take(STEP_COMMAND_MAX_CHARS).trimEnd() + "\u2026" else line
    }

    private fun firstLine(text: String): String? =
        text
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }

    /** A failed step's one line: the error, then "Your note: …" when the user denied it with one. */
    private fun failedStepDetail(card: SessionChatTimelineBlock.ToolCard): UiText? =
        TimelineText.joined(listOfNotNull(card.errorText?.let(::firstLine), card.noteText?.let(::firstLine)))

    /** First line of server text; app text is already one line. */
    private fun firstLine(text: UiText): UiText? =
        when (text) {
            is UiText.Verbatim -> firstLine(text.value)?.let(UiText::verbatim)
            else -> text
        }

    private const val STEP_COMMAND_MAX_CHARS = 40

    /**
     * The compaction marker: a card that opens the summary in the tool detail
     * sheet, so the summary never reads as reply text.
     */
    private fun compactionCard(part: MessagePart.Compaction): SessionChatTimelineBlock.ToolCard? {
        val partId = part.id ?: return null
        return SessionChatTimelineBlock.ToolCard(
            blockID = PresentationBlockId.direct(partId),
            toolName = SessionCompactChrome.MARKER_TOOL_NAME,
            status = if (part.completed) ToolStatus.Completed else ToolStatus.Running,
            title = if (part.completed) SessionCompactChrome.markerTitle else SessionCompactChrome.statusLabel,
            subtitle = if (part.auto) SessionCompactChrome.markerAutoSubtitle else null,
            detailText = part.summary?.takeIf { it.isNotBlank() },
            detailIsMarkdown = true,
        )
    }

    private fun noticeBlock(part: MessagePart.Notice): SessionChatTimelineBlock.Notice =
        SessionChatTimelineBlock.Notice(blockID = PresentationBlockId.direct(part.id), notice = part.notice)

    /** A message that carries a compaction marker stays its own row. */
    private fun isCompactionBody(body: DisplayMessageBody): Boolean = body.message.parts.any { it is MessagePart.Compaction }

    /**
     * Skill name: the settled server output names it in metadata; before that
     * the request carries the skill id (older servers sent `name`).
     */
    private fun skillName(tool: MessagePart.Tool): String? = tool.skillName ?: tool.inputSkillId

    /** Tool names in first-encounter order, with how often each ran. */
    private fun countsByToolName(tools: List<MessagePart.Tool>): Pair<List<String>, Map<String, Int>> {
        val order = mutableListOf<String>()
        val counts = mutableMapOf<String, Int>()
        for (tool in tools) {
            val key = tool.toolName.lowercase()
            if (key !in counts) order += key
            counts[key] = (counts[key] ?: 0) + 1
        }
        return order to counts
    }

    private fun isChangeTool(name: String): Boolean = name == "edit" || name == "write" || name == "apply_patch" || name == "patch"

    /** A child-session tool's brief: the first line of its description, or the child's title. */
    private fun taskBrief(tool: MessagePart.Tool): String? =
        (tool.inputTaskBrief ?: childSessionTitle(tool))
            ?.lineSequence()
            ?.firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    internal fun lastPathComponent(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }

    private fun urlHost(url: String): String =
        runCatching { java.net.URI(url).host }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: url

    /** Convenience for call sites that fall back when identity is incomplete. */
    fun buildOrFallback(
        role: MessageRole,
        parts: List<MessagePart>,
        messageId: String,
        fallbackText: String,
        collapseConsecutiveToolCalls: Boolean = false,
        stepRail: Boolean = false,
        activityCard: Boolean = false,
        activityCardStyle: SessionChatActivityCardStyle = SessionChatActivityCardStyle.Card,
    ): List<SessionChatTimelineBlock> {
        fun fallbackBlocks(): List<SessionChatTimelineBlock> =
            if (fallbackText.isNotBlank()) {
                listOf(
                    SessionChatTimelineBlock.Text(
                        blockID = PresentationBlockId.messageFallback(messageId),
                        text = fallbackText,
                    ),
                )
            } else {
                emptyList()
            }

        return when (val result = build(role, parts, collapseConsecutiveToolCalls, stepRail, activityCard, activityCardStyle)) {
            is SessionChatTimelineBlocksResult.Ok ->
                result.blocks.ifEmpty { fallbackBlocks() }
            SessionChatTimelineBlocksResult.MissingPartIds -> fallbackBlocks()
        }
    }

    /**
     * TUI starts a fragment on `session.text.started` before any delta. Keep a
     * stable row so an empty streaming assistant does not vanish from the timeline.
     * Hidden-tool-only messages stay omitted.
     */
    fun ensureLiveRow(
        message: Message,
        isStreaming: Boolean,
        blocks: List<SessionChatTimelineBlock>,
    ): List<SessionChatTimelineBlock> {
        if (blocks.isNotEmpty()) return blocks
        if (!isStreaming) return emptyList()
        return listOf(
            SessionChatTimelineBlock.Text(
                blockID = PresentationBlockId.messageFallback(message.id),
                text = message.text,
            ),
        )
    }

    /** Newest rate-limit or quota body, for the composer status to open. */
    fun newestLiveRetryProviderBody(messages: List<SessionChatMessageItem>): String? =
        messages.asReversed().firstNotNullOfOrNull { message ->
            message.blocks.firstNotNullOfOrNull { block ->
                (block as? SessionChatTimelineBlock.FailureLine)
                    ?.takeIf { it.coveredByLiveRetry }
                    ?.providerBody
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            }
        }

    /**
     * The failure mark that may count down to its retry time: only on the last
     * turn, so a user message after it means the countdown no longer applies.
     */
    fun retryCountdownBlockId(messages: List<SessionChatMessageItem>): String? {
        for (message in messages.asReversed()) {
            if (message.role == MessageRole.User) return null
            val line =
                message.blocks.lastOrNull { it is SessionChatTimelineBlock.FailureLine && it.retryAtEpochMs != null }
            if (line != null) return line.blockID
        }
        return null
    }

    /**
     * Rows never render empty: drop blocks the timeline paints as nothing
     * (live thought is footer chrome) and fall back to the live placeholder.
     */
    fun paintedBlocks(message: SessionChatMessageItem): List<SessionChatTimelineBlock> {
        val painted = message.blocks.filter { it.paintsInTimeline }
        if (painted.isEmpty()) {
            return listOf(
                SessionChatTimelineBlock.Text(
                    blockID = PresentationBlockId.messageFallback(message.id),
                    text = message.text,
                ),
            )
        }
        return painted
    }

    /**
     * When collapse is on, consecutive assistant messages whose visible blocks
     * are only groupable tools become one tool group. OpenCode emits each
     * sequential tool step as its own assistant message; grouping only inside
     * one message would leave a stack of Shell cards. Visible text, attachments,
     * and `task` tools still break a run.
     */
    fun mergeConsecutiveToolOnlyAssistantBodies(
        bodies: List<DisplayMessageBody>,
        collapseConsecutiveToolCalls: Boolean,
        stepRail: Boolean = false,
        activityCard: Boolean = false,
        activityCardStyle: SessionChatActivityCardStyle = SessionChatActivityCardStyle.Card,
    ): List<DisplayMessageBody> =
        SessionChatFailureRuns.fold(
            mergeBodies(bodies, collapseConsecutiveToolCalls, stepRail, activityCard, activityCardStyle).map(::withStopNote),
        )

    /** An assistant reply that ended early keeps a note under its last block, then any failure caption. */
    private fun withStopNote(body: DisplayMessageBody): DisplayMessageBody {
        var blocks = body.blocks
        val reason = body.message.stopReason
        if (reason != null &&
            body.message.role == MessageRole.Assistant &&
            blocks.none { it is SessionChatTimelineBlock.StopNote }
        ) {
            blocks =
                blocks +
                SessionChatTimelineBlock.StopNote(
                    blockID = "${body.message.id}:stop-note",
                    reason = reason,
                )
        }
        val failure = body.message.failure
        if (failure != null && failure.type?.startsWith("compaction.") == true) {
            blocks =
                blocks.map { block ->
                    if (block is SessionChatTimelineBlock.ToolCard &&
                        block.toolName == SessionCompactChrome.MARKER_TOOL_NAME
                    ) {
                        block.copy(status = ToolStatus.Error, errorText = failureLineText(failure))
                    } else {
                        block
                    }
                }
        }
        val compactionInline =
            failure?.type?.startsWith("compaction.") == true &&
                blocks.any {
                    it is SessionChatTimelineBlock.ToolCard &&
                        it.toolName == SessionCompactChrome.MARKER_TOOL_NAME
                }
        if (failure != null && !compactionInline && blocks.none { it is SessionChatTimelineBlock.FailureLine }) {
            blocks =
                blocks +
                SessionChatTimelineBlock.FailureLine(
                    blockID = "${body.message.id}:failure",
                    text = failureLineText(failure),
                    providerBody = failure.providerBody,
                    isNeutral = failure.isNeutral,
                    action = failure.action(),
                    actionLabel = failureActionLabel(failure.action()),
                    coveredByLiveRetry = failure.coversLiveRetry(),
                    retryAtEpochMs = failure.retryAtEpochMs(),
                    isUsageLimit = failure.isUsageLimit,
                )
        }
        return if (blocks === body.blocks) body else body.copy(blocks = blocks)
    }

    private fun mergeBodies(
        bodies: List<DisplayMessageBody>,
        collapseConsecutiveToolCalls: Boolean,
        stepRail: Boolean,
        activityCard: Boolean,
        activityCardStyle: SessionChatActivityCardStyle,
    ): List<DisplayMessageBody> {
        if (stepRail || activityCard) {
            return mergeConsecutiveAssistantBodies(
                bodies,
                collapseConsecutiveToolCalls,
                stepRail = stepRail,
                activityCard = activityCard,
                activityCardStyle = activityCardStyle,
            )
        }
        if (!collapseConsecutiveToolCalls || bodies.size < 2) return bodies
        val merged = mutableListOf<DisplayMessageBody>()
        var index = 0
        while (index < bodies.size) {
            if (!isMergeableToolOnlyAssistant(bodies[index])) {
                merged += bodies[index]
                index += 1
                continue
            }
            var end = index + 1
            while (end < bodies.size && isMergeableToolOnlyAssistant(bodies[end])) {
                end += 1
            }
            if (end == index + 1) {
                merged += bodies[index]
                index += 1
                continue
            }
            val run = bodies.subList(index, end)
            val parts = run.flatMap { it.message.parts }
            val first = bodies[index]
            val blocks =
                buildOrFallback(
                    role = MessageRole.Assistant,
                    parts = parts,
                    messageId = first.message.id,
                    fallbackText = "",
                    collapseConsecutiveToolCalls = true,
                )
            merged +=
                DisplayMessageBody(
                    message =
                        first.message.copy(
                            text = mergedText(run),
                            stopReason = run.last().message.stopReason,
                            failure = run.lastOrNull { it.message.failure != null }?.message?.failure,
                        ),
                    blocks = blocks,
                    failedAtEpochMs = failedAt(run),
                )
            index = end
        }
        return merged
    }

    /**
     * Step rail and activity card timelines: v1 emits each model step as its own assistant
     * message, so every run of consecutive assistant bodies (text included) becomes one body,
     * one turn is one row, and tool-only messages join one rail ([stepRail]) or card
     * ([activityCard]). A run whose parts lack stable ids is left unmerged rather than dropped.
     */
    private fun mergeConsecutiveAssistantBodies(
        bodies: List<DisplayMessageBody>,
        collapseConsecutiveToolCalls: Boolean,
        stepRail: Boolean,
        activityCard: Boolean,
        activityCardStyle: SessionChatActivityCardStyle,
    ): List<DisplayMessageBody> {
        if (bodies.size < 2) return bodies
        val merged = mutableListOf<DisplayMessageBody>()
        var index = 0
        while (index < bodies.size) {
            if (bodies[index].message.role != MessageRole.Assistant || isCompactionBody(bodies[index])) {
                merged += bodies[index]
                index += 1
                continue
            }
            var end = index + 1
            while (end < bodies.size &&
                bodies[end].message.role == MessageRole.Assistant &&
                !isCompactionBody(bodies[end])
            ) {
                end += 1
            }
            if (end == index + 1) {
                merged += bodies[index]
                index += 1
                continue
            }
            val run = bodies.subList(index, end)
            val first = run.first()
            val parts = run.flatMap { it.message.parts }
            val messageStarts = run.runningFold(0) { start, body -> start + body.message.parts.size }.toSet()
            val result =
                build(
                    role = MessageRole.Assistant,
                    parts = parts,
                    collapseConsecutiveToolCalls = collapseConsecutiveToolCalls,
                    stepRail = stepRail,
                    activityCard = activityCard,
                    activityCardStyle = activityCardStyle,
                    messageStarts = messageStarts,
                )
            when (result) {
                // Streaming is derived from parts, so the merged parts carry
                // "any member streaming".
                is SessionChatTimelineBlocksResult.Ok ->
                    merged +=
                        DisplayMessageBody(
                            message =
                                first.message.copy(
                                    text = mergedText(run),
                                    parts = parts,
                                    stopReason = run.last().message.stopReason,
                                    failure = run.lastOrNull { it.message.failure != null }?.message?.failure,
                                ),
                            blocks = reattachMarkdown(result.blocks, run),
                            failedAtEpochMs = failedAt(run),
                        )
                SessionChatTimelineBlocksResult.MissingPartIds -> merged += run
            }
            index = end
        }
        return merged
    }

    /** When the merged turn's failure happened: the failing step's time, not the first step's. */
    private fun failedAt(run: List<DisplayMessageBody>): Long? =
        run.lastOrNull { it.message.failure != null }?.let(SessionChatFailureRuns::failedAt)

    /**
     * The text of every merged message, so Copy message and Select text cover the
     * whole turn rather than its first step.
     */
    private fun mergedText(run: List<DisplayMessageBody>): String =
        run.map { it.message.text }.filter { it.isNotBlank() }.joinToString("\n\n")

    /** Rebuilt text blocks reuse the markdown their source bodies already carried. */
    private fun reattachMarkdown(
        blocks: List<SessionChatTimelineBlock>,
        run: List<DisplayMessageBody>,
    ): List<SessionChatTimelineBlock> {
        val markdownByTextId =
            buildMap {
                run.forEach { body ->
                    body.blocks.forEach { block ->
                        val id = (block as? SessionChatTimelineBlock.Text)?.blockID
                        val document = block.decoratedMarkdown
                        if (id != null && document != null) put(id, document)
                    }
                }
            }
        if (markdownByTextId.isEmpty()) return blocks
        return blocks.map { block ->
            when {
                block is SessionChatTimelineBlock.Text && block.renderedMarkdown == null ->
                    markdownByTextId[block.blockID]?.let { block.copy(renderedMarkdown = it) } ?: block
                else -> block
            }
        }
    }

    private fun isMergeableToolOnlyAssistant(body: DisplayMessageBody): Boolean {
        if (body.message.role != MessageRole.Assistant || body.blocks.isEmpty()) return false
        if (isCompactionBody(body)) return false
        return body.blocks.all { isGroupableToolBlock(it) }
    }

    private fun isGroupableToolBlock(block: SessionChatTimelineBlock): Boolean =
        when (block) {
            is SessionChatTimelineBlock.ToolGroup -> true
            is SessionChatTimelineBlock.ToolCard -> !isChildSessionTool(block.toolName)
            // Rebuilt from the tools' parts when the run merges, so it never breaks a run.
            is SessionChatTimelineBlock.ImageGallery -> block.fromTool
            is SessionChatTimelineBlock.Text,
            is SessionChatTimelineBlock.Attachment,
            is SessionChatTimelineBlock.ChildSessionRow,
            is SessionChatTimelineBlock.Reasoning,
            is SessionChatTimelineBlock.StepRail,
            is SessionChatTimelineBlock.ActivityCard,
            is SessionChatTimelineBlock.StopNote,
            is SessionChatTimelineBlock.FailureLine,
            is SessionChatTimelineBlock.Notice,
            is SessionChatTimelineBlock.GoalStatus,
            -> false
        }

    /**
     * Builds the blocks Session Chat shows for one message: part blocks, then
     * the slash token for a skill admitted beside the user's text, then
     * template collapse. Skill admission has to happen before collapse so a
     * skill-plus-image send displays as one `[/name] args` row and matches the
     * optimistic send instead of leaving a second copy of the image.
     */
    fun present(
        message: Message,
        catalog: CommandInvocationCollapser.Catalog = CommandInvocationCollapser.Catalog(emptyList()),
        collapseConsecutiveToolCalls: Boolean = false,
        stepRail: Boolean = false,
        activityCard: Boolean = false,
        activityCardStyle: SessionChatActivityCardStyle = SessionChatActivityCardStyle.Card,
    ): List<SessionChatTimelineBlock> {
        val built =
            buildOrFallback(
                role = message.role,
                parts = message.parts,
                messageId = message.id,
                fallbackText = message.text,
                collapseConsecutiveToolCalls = collapseConsecutiveToolCalls,
                stepRail = stepRail,
                activityCard = activityCard,
                activityCardStyle = activityCardStyle,
            )
        val collapsed =
            collapseCommandInvocations(
                role = message.role,
                blocks = admitPromptSkills(message.role, built, message.promptSkills, catalog),
                catalog = catalog,
                skillMentions = skillMentions(message.promptSkills, catalog.commands),
            )
        return limitUserText(message.role, collapsed)
    }

    /**
     * Puts [document], parsed from the shown part of [messageText] (`Message.markdownSourceText`), on the
     * sole cut user text when that text is the same shown part, so a cut bubble renders like an
     * uncut one up to the cut (#1043). Any other blocks are returned as they are.
     */
    fun attachLimitedTextMarkdown(
        blocks: List<SessionChatTimelineBlock>,
        document: MarkdownDocument?,
        messageText: String,
    ): List<SessionChatTimelineBlock> {
        if (document == null) return blocks
        if (blocks.count { it is SessionChatTimelineBlock.Text } != 1) return blocks
        val index = blocks.indexOfFirst { it is SessionChatTimelineBlock.Text && it.limit != null }
        if (index < 0) return blocks
        val block = blocks[index] as SessionChatTimelineBlock.Text
        if (block.renderedMarkdown != null || MessageTextLimit.cut(messageText)?.visibleText != block.text) return blocks
        return blocks.toMutableList().also { it[index] = block.copy(renderedMarkdown = document) }
    }

    /**
     * Cuts each user text block that is too long to lay out ([MessageTextLimit]) to the part the
     * timeline shows, so the row never lays out, measures or parses the rest (#1043). Assistant
     * and every other role keep their text.
     */
    fun limitUserText(
        role: MessageRole,
        blocks: List<SessionChatTimelineBlock>,
    ): List<SessionChatTimelineBlock> {
        if (role != MessageRole.User) return blocks
        return blocks.map { block ->
            if (block !is SessionChatTimelineBlock.Text || block.limit != null) return@map block
            val cut = MessageTextLimit.cut(block.text) ?: return@map block
            block.copy(
                text = cut.visibleText,
                renderedMarkdown = null,
                limit = SessionChatTextLimit(shownCharacters = cut.shownCharacters, totalCharacters = block.text.length),
            )
        }
    }

    /**
     * The `/name` spans a user prompt carries, for `[/name]` collapse. A skill sent without
     * offsets (an older client, or one `admitPromptSkills` just prefixed) is placed by token search.
     */
    fun skillMentions(
        skills: List<PromptSkill>,
        commands: List<ServerCommand>,
    ): List<SkillMention> =
        skills.mapIndexedNotNull { index, skill ->
            val name = slashName(skill, commands) ?: return@mapIndexedNotNull null
            SkillMention(
                id = "prompt-skill:$index",
                skillId = skill.id,
                name = name,
                start = skill.mentionStart ?: -1,
                end = skill.mentionEnd ?: -1,
            )
        }

    /**
     * A v2 skill prompt stores the user's arguments as the message text and the
     * skill beside it. Restore `/name` so collapse can show `[/name] args` on
     * that same row. Skip when the text is already a slash invocation or an
     * expanded template — prefixing those would hide the command collapse.
     */
    fun admitPromptSkills(
        role: MessageRole,
        blocks: List<SessionChatTimelineBlock>,
        skills: List<PromptSkill>,
        catalog: CommandInvocationCollapser.Catalog,
    ): List<SessionChatTimelineBlock> {
        if (role != MessageRole.User || skills.isEmpty()) return blocks
        val names = skills.mapNotNull { slashName(it, catalog.commands) }.distinct()
        if (names.isEmpty()) return blocks
        val textIndex = blocks.indexOfFirst { it is SessionChatTimelineBlock.Text }
        val existing = (blocks.getOrNull(textIndex) as? SessionChatTimelineBlock.Text)?.text.orEmpty()
        if (existing.isNotBlank() && CommandInvocationCollapser.collapse(existing, catalog) != null) {
            return blocks
        }
        val missing = names.filter { name -> !alreadyAdmitted(existing, name, skills) }
        if (missing.isEmpty()) return blocks
        val prefix = missing.joinToString(" ") { "/$it" }
        val nextText = if (existing.isBlank()) prefix else "$prefix ${existing.trimStart()}"
        if (textIndex >= 0) {
            return blocks.mapIndexed { index, block ->
                if (index != textIndex || block !is SessionChatTimelineBlock.Text) {
                    block
                } else {
                    block.copy(text = nextText, renderedMarkdown = null)
                }
            }
        }
        val inserted =
            SessionChatTimelineBlock.Text(
                blockID = PresentationBlockId.direct("prompt-skill:${names.first()}"),
                text = prefix,
            )
        return listOf(inserted) + blocks
    }

    private fun slashName(
        skill: PromptSkill,
        commands: List<ServerCommand>,
    ): String? {
        val id = skill.id.trim()
        val name = skill.name.trim()
        val fromCatalog =
            commands
                .firstOrNull { command ->
                    val skillId = command.skillId?.trim().orEmpty()
                    skillId.isNotEmpty() && (skillId == id || skillId == name)
                }?.name
                ?: commands.firstOrNull { it.name == name || (id.isNotEmpty() && it.name == id) }?.name
        val resolved = fromCatalog?.trim().orEmpty().ifEmpty { name.ifEmpty { id } }
        return resolved.takeIf { it.isNotEmpty() }
    }

    private fun alreadyAdmitted(
        text: String,
        name: String,
        skills: List<PromptSkill>,
    ): Boolean {
        val trimmed = text.trim()
        if (trimmed.startsWith("[/$name]") || startsWithSlashToken(trimmed, name)) return true
        return skills.any { skill ->
            val mention = skill.mentionText?.trim().orEmpty()
            mention.isNotEmpty() && text.contains(mention) &&
                (skill.name == name || skill.id == name)
        }
    }

    private fun startsWithSlashToken(
        text: String,
        name: String,
    ): Boolean {
        val token = "/$name"
        if (!text.startsWith(token)) return false
        return text.length == token.length || text[token.length].isWhitespace()
    }

    /**
     * Rewrites user text blocks that are expanded slash-command / skill
     * templates into `[/name] args` for Session Chat display.
     */
    fun collapseCommandInvocations(
        role: MessageRole,
        blocks: List<SessionChatTimelineBlock>,
        catalog: CommandInvocationCollapser.Catalog,
        skillMentions: List<SkillMention> = emptyList(),
    ): List<SessionChatTimelineBlock> {
        if (role != MessageRole.User || blocks.isEmpty()) return blocks
        if (skillMentions.isNotEmpty()) {
            // Only the first text block carries the prompt the spans were measured against.
            val firstText = blocks.indexOfFirst { it is SessionChatTimelineBlock.Text }
            if (firstText < 0) return blocks
            val block = blocks[firstText] as SessionChatTimelineBlock.Text
            val collapsed = CommandInvocationCollapser.collapseSkillMentions(block.text, skillMentions) ?: return blocks
            return blocks.toMutableList().apply {
                this[firstText] = block.copy(text = collapsed.text, renderedMarkdown = null)
            }
        }
        if (catalog.commands.isEmpty()) return blocks
        return blocks.map { block ->
            if (block !is SessionChatTimelineBlock.Text) return@map block
            val collapsed = CommandInvocationCollapser.collapse(block.text, catalog) ?: return@map block
            block.copy(text = collapsed.text, renderedMarkdown = null)
        }
    }

    /** [thoughtDuration] resolved with [text]: "6.4s" in en-US, "6,4s" in de-DE. */
    fun thoughtDurationLabel(
        durationMs: Long?,
        text: UiTextLookup,
    ): String? = thoughtDuration(durationMs)?.resolve(text)

    /**
     * How long a thought took, in the TUI's buckets ("438ms", "6.4s", "2m 7s", "1h 5m"). The
     * units are keyed format strings; the seconds with a decimal take a [UiText.Number], so
     * the number follows the reader's locale.
     */
    fun thoughtDuration(durationMs: Long?): UiText? {
        val duration = durationMs ?: return null
        if (duration < 0) return null
        return when {
            duration < 1_000 -> UiText.resource(R.string.component_reasoning_row_duration_ms, duration)
            duration < 60_000 ->
                UiText.resource(R.string.component_reasoning_row_duration_seconds, UiText.Number(duration / 1000.0, 1, 1))
            duration < 3_600_000 -> {
                val minutes = duration / 60_000
                val seconds = (duration % 60_000) / 1_000
                UiText.resource(R.string.component_reasoning_row_duration_minutes_seconds, minutes, seconds)
            }
            else -> {
                val hours = duration / 3_600_000
                val minutes = (duration % 3_600_000) / 60_000
                UiText.resource(R.string.component_reasoning_row_duration_hours_minutes, hours, minutes)
            }
        }
    }

    private fun thoughtDurationMs(
        start: Long?,
        end: Long?,
    ): Long? {
        if (start == null || end == null) return null
        val duration = end - start
        return duration.takeIf { it >= 0 }
    }

    private fun isVisibleTool(tool: MessagePart.Tool): Boolean = ToolPartIdentity.isVisibleOnTimeline(tool)

    private fun isContextTool(toolName: String): Boolean = TimelineSegments.isContextTool(toolName)

    private fun toToolGroup(tools: List<MessagePart.Tool>): SessionChatTimelineBlock.ToolGroup? {
        val memberIds = tools.map { it.id ?: return null }
        val members =
            tools.map { tool ->
                toToolCard(tool) as? SessionChatTimelineBlock.ToolCard ?: return null
            }
        val status = worstStatus(members.map { it.status })
        val errorText = members.firstOrNull { it.status == ToolStatus.Error }?.errorText
        return SessionChatTimelineBlock.ToolGroup(
            blockID = PresentationBlockId.toolGroup(memberIds),
            count = tools.size,
            status = status,
            title = groupTitle(tools),
            subtitle = groupSubtitle(tools),
            errorText = errorText,
            members = members,
        )
    }

    /** Context-only groups match TUI (`Explored — 1 read`). Mixed groups stay `N tools`. */
    private fun groupTitle(tools: List<MessagePart.Tool>): UiText =
        if (tools.isNotEmpty() && tools.all { isContextTool(it.toolName) }) {
            exploredTitle(tools)
        } else {
            UiText.plural(R.plurals.tool_count_tool, tools.size)
        }

    /**
     * Family one-liner in encounter order (`Edit · Write · 5 shells`).
     * A single member of a family is just the verb; multiples get a count.
     */
    private fun groupSubtitle(tools: List<MessagePart.Tool>): UiText? {
        if (tools.isNotEmpty() && tools.all { isContextTool(it.toolName) }) {
            return exploredGroupSubtitle(tools)
        }
        val (order, counts) = countsByToolName(tools)
        return TimelineText.joined(order.map { name -> familyPhrase(name, counts.getValue(name)) })
    }

    /**
     * One explore tool keeps its argument (a glob pattern, a path); several are `4 tools` (the title
     * already counts each kind, and each row keeps its own argument).
     */
    private fun exploredGroupSubtitle(tools: List<MessagePart.Tool>): UiText? =
        if (tools.size == 1) {
            TimelineText.verbatim(contextSubtitle(tools.single()))
        } else {
            UiText.plural(R.plurals.tool_count_tool, tools.size)
        }

    private fun exploredTitle(tools: List<MessagePart.Tool>): UiText {
        val (order, counts) = countsByToolName(tools)
        val summary =
            TimelineText.joined(order.map { name -> exploredFamilyPhrase(name, counts.getValue(name)) })
                ?: UiText.verbatim("")
        return UiText.resource(R.string.timeline_explore_title, summary)
    }

    private fun exploredFamilyPhrase(
        name: String,
        count: Int,
    ): UiText =
        when (name) {
            "read" -> UiText.plural(R.plurals.tool_count_read, count)
            "grep" -> UiText.plural(R.plurals.tool_count_grep, count)
            "glob" -> UiText.plural(R.plurals.tool_count_glob, count)
            "websearch" -> UiText.plural(R.plurals.tool_count_search, count)
            else -> familyPhrase(name, count)
        }

    private fun contextSubtitle(tool: MessagePart.Tool): String? =
        when (tool.toolName.lowercase()) {
            "read" -> readPath(tool)
            "glob", "grep" -> patternPathSubtitle(tool)
            "websearch" -> tool.inputQuery
            else -> null
        }

    /** One run is the tool's title (`Shell`); more are a count (`5 shells`). */
    private fun familyPhrase(
        name: String,
        count: Int,
    ): UiText {
        if (name == "question") return askedQuestionsTitle(count)
        val (title, plural) =
            when (name) {
                "read" -> R.string.tool_title_read to R.plurals.tool_count_read
                "grep" -> R.string.tool_title_grep to R.plurals.tool_count_grep
                "glob" -> R.string.tool_title_glob to R.plurals.tool_count_glob
                "bash", "shell" -> R.string.tool_title_shell to R.plurals.tool_count_shell
                "execute" -> R.string.tool_title_execute to R.plurals.tool_count_execute
                "lsp" -> R.string.tool_title_lsp to R.plurals.tool_count_lsp
                "plan_exit" -> R.string.tool_title_plan to R.plurals.tool_count_plan
                "edit" -> R.string.tool_title_edit to R.plurals.tool_count_edit
                "write" -> R.string.tool_title_write to R.plurals.tool_count_write
                "webfetch" -> R.string.tool_title_fetch to R.plurals.tool_count_fetch
                "websearch" -> R.string.tool_title_search to R.plurals.tool_count_search
                "skill" -> R.string.tool_title_skill to R.plurals.tool_count_skill
                "apply_patch", "patch" -> R.string.tool_title_patch to R.plurals.tool_count_patch
                "linear_get_issue" -> R.string.tool_title_get_issue to R.plurals.tool_count_get_issue
                "linear_save_issue" -> R.string.tool_title_save_issue to R.plurals.tool_count_save_issue
                // Any other tool keeps its own name, which is server content.
                else ->
                    return if (count == 1) {
                        UiText.verbatim(name)
                    } else {
                        UiText.plural(R.plurals.tool_count_named, count, count, name)
                    }
            }
        return if (count == 1) UiText.resource(title) else UiText.plural(plural, count)
    }

    private fun worstStatus(statuses: List<ToolStatus>): ToolStatus {
        if (statuses.any { it == ToolStatus.Error }) return ToolStatus.Error
        if (statuses.any { it == ToolStatus.Running || it == ToolStatus.Pending }) {
            return ToolStatus.Running
        }
        return ToolStatus.Completed
    }

    private fun toToolBlock(tool: MessagePart.Tool): SessionChatTimelineBlock? {
        if (isChildSessionTool(tool.toolName) && tool.status != ToolStatus.Error) {
            return toChildSessionRow(tool)
        }
        return toToolCard(tool)
    }

    private fun toChildSessionRow(tool: MessagePart.Tool): SessionChatTimelineBlock.ChildSessionRow? {
        val partId = tool.id ?: return null
        val agentName = taskAgentName(tool)
        val secondLine =
            tool.inputTaskBrief
                ?: childSessionTitle(tool)
        return SessionChatTimelineBlock.ChildSessionRow(
            blockID = PresentationBlockId.direct(partId),
            agentName = agentName,
            letter = SessionChatChildSessionElapsed.letter(from = agentName),
            isBackground = tool.isBackground,
            secondLine = secondLine,
            timeStartEpochMs =
                if (tool.status == ToolStatus.Pending || tool.status == ToolStatus.Running) {
                    tool.timeStartEpochMs
                } else {
                    null
                },
            childSessionId = childSessionId(tool),
        )
    }

    private fun toToolCard(tool: MessagePart.Tool): SessionChatTimelineBlock.ToolCard? {
        val partId = tool.id ?: return null
        val name = tool.toolName.lowercase()
        val chrome = specializedChrome(name, tool) ?: genericChrome(tool)
        val failedExit = failedShellExitCode(name, tool)
        val status = if (failedExit != null) ToolStatus.Error else tool.status
        val interrupted = failedExit == null && tool.status == ToolStatus.Error && tool.isInterrupted
        val errorText =
            when {
                failedExit != null -> UiText.resource(R.string.tool_error_exit_code, failedExit)
                interrupted -> interruptedToolText(tool.error, declined = tool.isDeclined)
                tool.status == ToolStatus.Error -> TimelineText.verbatim(tool.error?.takeIf { it.isNotEmpty() })
                else -> null
            }
        val receivingArguments = ToolArgumentsPreview.isReceiving(tool)
        return SessionChatTimelineBlock.ToolCard(
            blockID = PresentationBlockId.direct(partId),
            toolName = tool.toolName,
            status = status,
            title = chrome.title,
            subtitle = chrome.subtitle ?: receivingArgumentsPlaceholder(name).takeIf { receivingArguments },
            errorText = errorText,
            additions = chrome.additions,
            deletions = chrome.deletions,
            opensToolDetail = chrome.detail != null || ToolResultInspector.hasResult(tool),
            detailRevision = detailRevision(tool),
            childSessionId = chrome.childSessionId,
            opensChangesReview = chrome.opensChangesReview,
            changesInitialFilePath = chrome.changesInitialFilePath,
            isInterrupted = interrupted,
            noteText = tool.userNote?.takeIf { interrupted }?.let { UiText.resource(R.string.tool_user_note, it) },
            isMalformed = tool.isMalformed,
            isReceivingArguments = receivingArguments,
            images = tool.images.map(AttachmentPresentationMapper::from),
        )
    }

    private fun detailRevision(tool: MessagePart.Tool): Int {
        var revision = tool.output?.length ?: -1
        revision = 31 * revision + (tool.error?.length ?: -1)
        return 31 * revision + (tool.writeContent?.length ?: -1)
    }

    /** What a card says while its arguments stream in and none can be read yet (TUI v2 copy). */
    private fun receivingArgumentsPlaceholder(name: String): UiText? =
        when (name) {
            "bash", "shell" -> UiText.resource(R.string.tool_placeholder_writing_command)
            "read" -> UiText.resource(R.string.tool_placeholder_preparing_read)
            "edit" -> UiText.resource(R.string.tool_placeholder_preparing_edit)
            "write" -> UiText.resource(R.string.tool_placeholder_preparing_write)
            else -> null
        }

    /**
     * A shell run the server reports as completed but whose command exited
     * non-zero (`metadata.exit`): shown as failed with the exit code.
     */
    private fun failedShellExitCode(
        name: String,
        tool: MessagePart.Tool,
    ): Int? {
        if (name != "bash" && name != "shell") return null
        if (tool.status != ToolStatus.Completed) return null
        val exit = tool.exitCode ?: return null
        return exit.takeIf { it != 0 }
    }

    /** The card [tool] draws as a tool group member, the same one the timeline projects. */
    fun toolCard(tool: MessagePart.Tool): SessionChatTimelineBlock.ToolCard? = toToolCard(tool)

    /**
     * A tool card's detail sheet body and inspector, built from the tool part when the detail
     * opens, never during timeline projection (#1033). Null when [tool] opens no detail.
     */
    fun toolDetail(tool: MessagePart.Tool): ToolCardDetail? {
        val name = tool.toolName.lowercase()
        val chrome = specializedChrome(name, tool) ?: genericChrome(tool)
        val presentation = ToolResultInspector.fromTool(tool, chrome.title)
        val text = chrome.detail?.invoke()
        if (presentation == null && text == null) return null
        return ToolCardDetail(text = text, presentation = presentation)
    }

    /**
     * What a tool card's detail shows: [text] is the plain body the card used to carry, and
     * [presentation] the typed inspector body.
     */
    data class ToolCardDetail(
        val text: String?,
        val presentation: ToolResultPresentation?,
    )

    private data class Chrome(
        val title: UiText,
        val subtitle: UiText?,
        val additions: Int? = null,
        val deletions: Int? = null,
        /** Builds the detail body when the detail opens; null when the card has none. */
        val detail: (() -> String?)? = null,
        val childSessionId: String? = null,
        val opensChangesReview: Boolean = false,
        val changesInitialFilePath: String? = null,
    )

    private fun genericChrome(tool: MessagePart.Tool): Chrome {
        val subtitle =
            runningTitleOverride(tool)?.takeIf { !it.equals(tool.toolName, ignoreCase = true) }
                ?: tool.inputPreview
                ?: tool.title?.takeIf { it.isNotEmpty() && !it.equals(tool.toolName, ignoreCase = true) }
        return Chrome(
            title = UiText.verbatim(ToolPartIdentity.calledTitle(tool.toolName)),
            subtitle = TimelineText.verbatim(subtitle),
            detail = settledDetailSource(tool),
        )
    }

    private fun specializedChrome(
        name: String,
        tool: MessagePart.Tool,
    ): Chrome? {
        if (isQuestionTool(tool)) return questionChrome(tool)
        return when (name) {
            "read" -> contextChrome(tool, subtitle = readPath(tool))
            "glob" -> contextChrome(tool, subtitle = patternPathSubtitle(tool))
            "grep" -> contextChrome(tool, subtitle = patternPathSubtitle(tool))
            "bash", "shell" -> shellChrome(tool)
            "execute" -> executeChrome(tool)
            "lsp" -> lspChrome(tool)
            "plan_exit" -> planExitChrome(tool)
            "webfetch" -> networkChrome(tool, displayTitle = UiText.resource(R.string.tool_title_fetch), subtitle = tool.inputUrl)
            "websearch" -> contextChrome(tool, subtitle = tool.inputQuery)
            "skill" ->
                Chrome(
                    title = UiText.resource(R.string.tool_title_skill),
                    subtitle = TimelineText.verbatim(skillName(tool) ?: runningTitleOverride(tool)),
                )
            "task", "subagent" -> taskChrome(tool)
            "edit" -> fileChangeChrome(tool, displayTitle = UiText.resource(R.string.tool_title_edit))
            "write" -> fileChangeChrome(tool, displayTitle = UiText.resource(R.string.tool_title_write))
            "apply_patch", "patch" -> fileChangeChrome(tool, displayTitle = UiText.resource(R.string.tool_title_patch))
            else -> null
        }
    }

    private fun fileChangeChrome(
        tool: MessagePart.Tool,
        displayTitle: UiText,
    ): Chrome {
        val fileCount = tool.patchFileCount
        val patchFiles = tool.patchFiles
        if (fileCount != null && fileCount > 1) {
            val additions = positiveCount(patchFiles.sumOf { it.additions ?: 0 })
            val deletions = positiveCount(patchFiles.sumOf { it.deletions ?: 0 })
            return Chrome(
                title = UiText.resource(R.string.tool_title_patch),
                subtitle = UiText.plural(R.plurals.tool_count_file, fileCount),
                additions = additions,
                deletions = deletions,
                opensChangesReview = canOpenChangesReview(tool.status),
                changesInitialFilePath = null,
            )
        }

        val singlePatchFile = patchFiles.singleOrNull()
        val path =
            tool.filediffPath
                ?: singlePatchFile?.path
                ?: tool.inputTargetPath
                ?: ToolArgumentsPreview.string(tool, "filePath", "path", "file")
        val additions =
            positiveCount(
                tool.filediffAdditions
                    ?: singlePatchFile?.additions
                    ?: newFileLineCount(tool),
            )
        val deletions =
            positiveCount(
                tool.filediffDeletions
                    ?: singlePatchFile?.deletions,
            )
        val opens = path != null && canOpenChangesReview(tool.status)
        return Chrome(
            title = displayTitle,
            subtitle = TimelineText.verbatim(path),
            additions = additions.takeIf { path != null },
            deletions = deletions.takeIf { path != null },
            opensChangesReview = opens,
            changesInitialFilePath = path.takeIf { opens },
        )
    }

    /**
     * A write that reports no diff counts (v2 sends none) and did not
     * overwrite an existing file adds every line of its `content`.
     */
    private fun newFileLineCount(tool: MessagePart.Tool): Int? {
        if (!tool.toolName.equals("write", ignoreCase = true)) return null
        if (tool.fileExisted) return null
        val content = tool.writeContent ?: return null
        return lineCount(content)
    }

    /**
     * Lines in a file body; a trailing newline does not start another line. Counts without
     * splitting, so projecting a large write allocates nothing per line (#1033).
     */
    private fun lineCount(content: String): Int {
        if (content.isEmpty()) return 0
        var newlines = 0
        for (char in content) if (char == '\n') newlines++
        return if (content.endsWith('\n')) newlines else newlines + 1
    }

    private fun canOpenChangesReview(status: ToolStatus): Boolean = status == ToolStatus.Completed || status == ToolStatus.Error

    private fun positiveCount(value: Int?): Int? = value?.takeIf { it > 0 }

    private fun taskChrome(tool: MessagePart.Tool): Chrome {
        val title = taskAgentName(tool)
        val description =
            tool.inputTaskBrief
                ?: runningTitleOverride(tool)
        val subtitle =
            when {
                description != null && tool.isBackground ->
                    UiText.resource(R.string.tool_subtitle_background, description)
                else -> TimelineText.verbatim(description)
            }
        return Chrome(
            title = UiText.verbatim(title),
            subtitle = subtitle,
            childSessionId = childSessionId(tool),
        )
    }

    private fun taskAgentName(tool: MessagePart.Tool): String =
        tool.inputAgent
            ?: tool.metadataAgent
            ?: if (tool.toolName.equals("subagent", ignoreCase = true)) "General" else "Task"

    private fun childSessionTitle(tool: MessagePart.Tool): String? {
        val title = tool.title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (title.equals(tool.toolName, ignoreCase = true)) return null
        if (isCompositeChildTitle(title)) return null
        return title
    }

    private fun isCompositeChildTitle(title: String): Boolean {
        val lower = title.lowercase()
        return lower.contains(" subagent") ||
            title.contains(" — ") ||
            title.contains(" – ")
    }

    private fun isChildSessionTool(toolName: String): Boolean = TimelineSegments.isChildSessionTool(toolName)

    private fun childSessionId(tool: MessagePart.Tool): String? = tool.childSessionId

    private fun contextChrome(
        tool: MessagePart.Tool,
        subtitle: String?,
    ): Chrome =
        Chrome(
            title = exploredTitle(listOf(tool)),
            subtitle = TimelineText.verbatim(runningTitleOverride(tool) ?: subtitle),
            detail = settledDetailSource(tool),
        )

    private fun shellChrome(tool: MessagePart.Tool): Chrome {
        val command =
            tool.inputCommand
                ?: runningTitleOverride(tool)
                ?: ToolArgumentsPreview.string(tool, "command")
        return Chrome(
            title = UiText.resource(R.string.tool_title_shell),
            subtitle = TimelineText.verbatim(command),
            detail = settledDetailSource(tool),
        )
    }

    private fun executeChrome(tool: MessagePart.Tool): Chrome {
        val calls = tool.executeCallPreviews
        val subtitle =
            when {
                calls.isEmpty() ->
                    TimelineText.verbatim(
                        runningTitleOverride(tool)
                            ?: tool.title?.takeIf { it.isNotEmpty() },
                    )
                calls.size == 1 -> UiText.verbatim(calls.first())
                else -> UiText.plural(R.plurals.tool_count_tool, calls.size)
            }
        val callsText = calls.joinToString("\n")
        val detail: (() -> String?)? =
            if (callsText.isEmpty() && !hasSettledDetail(tool)) {
                null
            } else {
                {
                    buildString {
                        append(callsText)
                        val extra = settledDetail(tool)
                        if (extra != null) {
                            if (isNotEmpty()) append("\n\n")
                            append(extra)
                        }
                    }.takeIf { it.isNotEmpty() }
                }
            }
        return Chrome(title = UiText.resource(R.string.tool_title_execute), subtitle = subtitle, detail = detail)
    }

    private fun lspChrome(tool: MessagePart.Tool): Chrome {
        val operation = tool.inputOperation
        val path = tool.inputTargetPath
        val line = tool.inputLine
        val query = tool.inputQuery
        val location =
            when {
                path != null && line != null -> "$path:$line"
                path != null -> path
                query != null -> query
                else -> null
            }
        val subtitle =
            when {
                operation != null && location != null -> "$operation · $location"
                operation != null -> operation
                location != null -> location
                else ->
                    runningTitleOverride(tool)
                        ?: tool.title?.takeIf { it.isNotEmpty() }
            }
        return Chrome(
            title = UiText.resource(R.string.tool_title_lsp),
            subtitle = TimelineText.verbatim(subtitle),
            detail = settledDetailSource(tool),
        )
    }

    private fun planExitChrome(tool: MessagePart.Tool): Chrome =
        Chrome(
            title = UiText.resource(R.string.tool_title_plan),
            subtitle =
                TimelineText.verbatim(tool.title?.takeIf { it.isNotEmpty() })
                    ?: UiText.resource(R.string.tool_subtitle_plan_ready),
            detail = settledDetailSource(tool),
        )

    /** [settledDetail] for [Chrome.detail]: checked here without building it. */
    private fun settledDetailSource(tool: MessagePart.Tool): (() -> String?)? =
        if (hasSettledDetail(tool)) {
            { settledDetail(tool) }
        } else {
            null
        }

    /** Whether [settledDetail] is non-null, reading only as far as the first non-blank character. */
    private fun hasSettledDetail(tool: MessagePart.Tool): Boolean =
        when (tool.status) {
            ToolStatus.Completed, ToolStatus.Error ->
                (tool.status == ToolStatus.Error && !tool.error.isNullOrBlank()) || !tool.output.isNullOrBlank()
            ToolStatus.Pending, ToolStatus.Running -> false
        }

    private fun settledDetail(tool: MessagePart.Tool): String? =
        when (tool.status) {
            ToolStatus.Completed, ToolStatus.Error ->
                listOfNotNull(
                    tool.error?.takeIf { tool.status == ToolStatus.Error && it.isNotEmpty() },
                    tool.output?.takeIf { it.isNotEmpty() },
                ).joinToString("\n\n").ifBlank { null }
            ToolStatus.Pending, ToolStatus.Running -> null
        }

    private fun networkChrome(
        tool: MessagePart.Tool,
        displayTitle: UiText,
        subtitle: String?,
    ): Chrome {
        val subtitle =
            subtitle
                ?: runningTitleOverride(tool)
        val detail =
            when (tool.status) {
                ToolStatus.Completed, ToolStatus.Error ->
                    (tool.output?.takeIf { it.isNotEmpty() } ?: tool.error?.takeIf { it.isNotEmpty() })
                        ?.let { body -> { body } }
                ToolStatus.Pending, ToolStatus.Running -> null
            }
        return Chrome(
            title = displayTitle,
            subtitle = TimelineText.verbatim(subtitle),
            detail = detail,
        )
    }

    private fun runningTitleOverride(tool: MessagePart.Tool): String? =
        when (tool.status) {
            ToolStatus.Running -> tool.title?.takeIf { it.isNotEmpty() }
            else -> null
        }

    /** Read chrome is the file, settled or still streaming in: v1 sends `filePath`, v2 sends `path`. */
    private fun readPath(tool: MessagePart.Tool): String? =
        tool.inputReadPath
            ?: ToolArgumentsPreview.string(tool, "filePath", "file", "path")

    /** The shell command, settled or still streaming in. */
    private fun shellCommand(tool: MessagePart.Tool): String? =
        tool.inputCommand ?: ToolArgumentsPreview.string(tool, "command")

    private fun patternPathSubtitle(tool: MessagePart.Tool): String? {
        val pattern = tool.inputPattern
        val path = tool.inputSearchPath
        return when {
            pattern != null && path != null -> "$pattern · $path"
            pattern != null -> pattern
            path != null -> path
            else -> null
        }
    }

    private fun isQuestionTool(tool: MessagePart.Tool): Boolean = ToolPartIdentity.isQuestion(tool)

    private fun askedQuestionsTitle(count: Int): UiText = UiText.plural(R.plurals.tool_title_asked_questions, count)

    private fun questionChrome(tool: MessagePart.Tool): Chrome {
        val questions = tool.inputQuestions
        val answers = tool.questionAnswers
        val firstQuestion =
            questions.firstOrNull()
                ?: tool.inputQuestionPrompt
                ?: runningTitleOverride(tool)
        val firstAnswer = answers.firstOrNull()
        val dismissed = if (tool.status == ToolStatus.Error) tool.error?.takeIf { it.isNotEmpty() } else null
        val count = questions.size.coerceAtLeast(if (firstQuestion != null) 1 else 0)
        return Chrome(
            title = askedQuestionsTitle(count),
            subtitle = TimelineText.verbatim(firstAnswer),
            detail =
                questionDetail(
                    questions = questions.ifEmpty { listOfNotNull(firstQuestion) },
                    answers = answers,
                    error = dismissed,
                )?.let { text -> { text } },
        )
    }

    private fun questionDetail(
        questions: List<String>,
        answers: List<String>,
        error: String? = null,
    ): String? {
        val count = maxOf(questions.size, answers.size)
        val pairs =
            (0 until count).map { index ->
                val question = questions.getOrNull(index).orEmpty()
                val answer = answers.getOrNull(index).orEmpty()
                when {
                    question.isNotEmpty() && answer.isNotEmpty() -> "$question\n$answer"
                    question.isNotEmpty() -> question
                    else -> answer
                }
            }
        return (pairs.filter { it.isNotEmpty() } + listOfNotNull(error))
            .takeIf { it.isNotEmpty() }
            ?.joinToString("\n\n")
    }
}
