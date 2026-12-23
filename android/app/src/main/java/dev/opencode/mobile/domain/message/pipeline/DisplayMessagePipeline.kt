package dev.opencode.mobile.domain.message

import dev.opencode.mobile.markdown.CodeSpan
import dev.opencode.mobile.markdown.MarkdownBlock
import dev.opencode.mobile.markdown.MarkdownDocument
import dev.opencode.mobile.markdown.stableMarkdownSourceHash
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.time.TimeSource

/** Open window that coalesces a burst of streaming tokens into one UI frame. */
internal const val STREAMING_PREPARE_DEBOUNCE_MS = 80L

/** Cap how long dense SSE bursts can delay a UI publish. Keep flat so long replies
 * do not intentionally slow down as they grow. */
internal const val STREAMING_PREPARE_MAX_BATCH_MS = 160L

class DisplayMessagePipeline(
    private val snapshotSource: DisplayMessageSnapshotSource,
    private val contentPreparer: DisplayMessagePreparing,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val delayMillis: suspend (Long) -> Unit = { delay(it) },
    private val messageSync: MessageSync? = null,
) {
    constructor(
        messageSync: MessageSync,
        contentPreparer: MessageContentPreparer,
        timeSource: TimeSource = TimeSource.Monotonic,
        delayMillis: suspend (Long) -> Unit = { delay(it) },
    ) : this(
        snapshotSource = messageSync.asDisplayMessageSnapshotSource(),
        contentPreparer = contentPreparer.asDisplayMessagePreparing(),
        timeSource = timeSource,
        delayMillis = delayMillis,
        messageSync = messageSync,
    )

    fun observeDisplayMessages(
        sessionId: String,
        directory: String?,
    ): Flow<DisplayMessageListUpdate> =
        channelFlow {
            var previousById = emptyMap<String, DisplayMessage>()
            var pendingMessages: List<Message>? = null
            var lastPublishedMessages: List<Message>? = null
            var currentGeneration = 0L
            var debounceJob: Job? = null
            var prepareJob: Job? = null
            var enrichmentJob: Job? = null
            var highlightJob: Job? = null
            var highlightEpoch = 0L
            val streamingDocs = mutableMapOf<String, MarkdownDocument>()
            var lastPublishedAt: kotlin.time.TimeMark? = null
            // True while coalescing a live streaming reply (including in-flight prepare).
            var isStreamingSession = false

            // When a reasoning / tool-argument snapshot last started a settled publish.
            var lastLiveDeltaPublishAt: kotlin.time.TimeMark? = null
            var sourceIsFromCache = false

            // The origin of the newest snapshot's rows; a cache confirm does not change it.
            var contentIsFromCache = false

            var sourceHasOlder = false

            suspend fun emitDisplayMessages(messages: List<DisplayMessage>) {
                send(
                    DisplayMessageListUpdate.Messages(
                        messages = messages,
                        isFromCache = sourceIsFromCache,
                        hasOlder = sourceHasOlder,
                        contentFromCache = contentIsFromCache,
                    ),
                )
            }

            fun invalidateInFlightWork() {
                debounceJob?.cancel()
                debounceJob = null
                prepareJob?.cancel()
                prepareJob = null
                enrichmentJob?.cancel()
                enrichmentJob = null
                highlightJob?.cancel()
                highlightJob = null
            }

            fun nextGeneration(): Long {
                currentGeneration += 1
                return currentGeneration
            }

            fun isCurrent(generation: Long): Boolean = generation == currentGeneration

            fun commitPrepared(
                generation: Long,
                prepared: List<DisplayMessage>,
                mode: MessagePreparationMode,
            ): Boolean {
                if (!isCurrent(generation)) return false
                if (mode.replacesPreparedCache) {
                    previousById = prepared.associateBy { it.id }
                } else {
                    for (display in prepared) {
                        if (display.renderedMarkdown != null) {
                            previousById = previousById + (display.id to display)
                        }
                    }
                }
                lastPublishedAt = timeSource.markNow()
                return true
            }

            /**
             * Documents for the runs of a streaming message other than the one being streamed.
             * The streaming block cache is small and keyed by streaming state, so it cannot be
             * what keeps an earlier run formatted while a later one streams.
             */
            suspend fun settledTextRunMarkdown(
                message: Message,
                streamingBlockID: String?,
                previous: DisplayMessage?,
            ): Map<String, TextRunMarkdown> {
                val runs = TimelineSegments.splitTextRuns(message.role, message.parts)
                if (runs.isEmpty()) return emptyMap()
                val documents = LinkedHashMap<String, TextRunMarkdown>(runs.size)
                for (run in runs) {
                    if (run.blockId == streamingBlockID) continue
                    val reused = previous?.textRunMarkdown?.get(run.blockId)?.takeIf { it.matches(run.text) }
                    val document =
                        reused
                            ?: BlockDecorationCache
                                .get(
                                    sessionKey = sessionId,
                                    blockID = run.blockId,
                                    textHash = stableMarkdownSourceHash(run.text),
                                    textLength = run.text.length,
                                    isStreaming = true,
                                )?.let { TextRunMarkdown.of(run.text, it, settled = false) }
                            ?: contentPreparer
                                .prepareStructureOnlyTextBlock(
                                    blockID = run.blockId,
                                    plain = run.text,
                                    sessionKey = sessionId,
                                )?.let { TextRunMarkdown.of(run.text, it, settled = false) }
                    if (document != null) documents[run.blockId] = document
                }
                return documents
            }

            suspend fun buildStructureFirstStreamingFrame(messages: List<Message>): Pair<List<DisplayMessage>, List<HighlightTarget>> {
                streamingDocs.retainStillStreaming(messages)
                val out = ArrayList<DisplayMessage>(messages.size)
                val targets = mutableListOf<HighlightTarget>()
                for (message in messages) {
                    val previous = previousById[message.id]
                    if (!messageHasStreamingText(message)) {
                        out +=
                            when {
                                previous != null &&
                                    previous.text == message.text &&
                                    !previous.isStreaming ->
                                    // Preserve upgrade metadata so concurrent streams do not
                                    // clear HistoryPlainFirst / enrichment pending flags.
                                    previous.copy(message = message)
                                // Finished since the last frame, and the pass that finishes it
                                // was cancelled (the next turn started in the same update) or
                                // has not run: format it now rather than show it plain until
                                // the stream ends. Colors follow with the next Final. A message
                                // first seen here stays plain so a long history does not hold
                                // up the frame.
                                previous != null &&
                                    MarkdownInputProbe.shouldRender(message.markdownSourceText) ->
                                    contentPreparer.prepareMessage(
                                        message = message,
                                        previous = previous,
                                        mode = MessagePreparationMode.HistoryPlainFirst,
                                    )
                                else -> DisplayMessage(message = message, renderedMarkdown = null)
                            }
                        continue
                    }
                    val target = resolveStreamingDecorationTarget(message)
                    val parsed =
                        if (target != null) {
                            contentPreparer.prepareStructureOnlyTextBlock(
                                blockID = target.blockID,
                                plain = target.plain,
                                sessionKey = sessionId,
                            )
                        } else {
                            null
                        }
                    // Retry partial highlights against this frame's parse, without carried spans.
                    if (target != null && parsed != null && parsed.hasCodeFence()) {
                        targets += HighlightTarget(message.id, target, parsed)
                    }
                    val structure = parsed?.carryingCodeSpans(streamingDocs[message.id])
                    if (structure != null) {
                        streamingDocs[message.id] = structure
                    }
                    if (structure != null && target != null) {
                        BlockDecorationCache.put(
                            sessionKey = sessionId,
                            blockID = target.blockID,
                            textHash = target.textHash,
                            textLength = target.textLength,
                            isStreaming = true,
                            document = structure,
                        )
                    }
                    val awaitingColors = structure?.hasUncoloredCodeFence() == true
                    out +=
                        DisplayMessage(
                            message = message,
                            renderedMarkdown = structure.takeIf { messageHasSoleTextBlock(message) },
                            awaitingTextMateUpgrade = awaitingColors,
                            textRunMarkdown = settledTextRunMarkdown(message, target?.blockID, previous),
                        )
                }
                return out to targets
            }

            suspend fun applyStreamingColors(
                messageId: String,
                target: StreamingDecorationTarget,
                document: MarkdownDocument,
                partial: Boolean,
            ) {
                if (!isCurrent(currentGeneration)) return
                streamingDocs[messageId] = document
                BlockDecorationCache.put(
                    sessionKey = sessionId,
                    blockID = target.blockID,
                    textHash = target.textHash,
                    textLength = target.textLength,
                    isStreaming = true,
                    document = document,
                )
                val messages = lastPublishedMessages ?: return
                val frame =
                    messages.map { message ->
                        if (message.id != messageId) {
                            previousById[message.id]?.copy(message = message)
                                ?: DisplayMessage(message = message, renderedMarkdown = null)
                        } else {
                            DisplayMessage(
                                message = message,
                                renderedMarkdown = document.takeIf { messageHasSoleTextBlock(message) },
                                awaitingTextMateUpgrade = partial,
                                textRunMarkdown = previousById[message.id]?.textRunMarkdown.orEmpty(),
                            )
                        }
                    }
                previousById = frame.associateBy { it.id }
                emitDisplayMessages(frame)
            }

            fun scheduleStreamingHighlight(
                generation: Long,
                targets: List<HighlightTarget>,
            ) {
                highlightJob?.cancel()
                highlightEpoch += 1
                val epoch = highlightEpoch
                if (targets.isEmpty()) return
                highlightJob =
                    launch {
                        for ((messageId, target, structure) in targets) {
                            var partial = true
                            var stalled = false
                            while (partial) {
                                ensureActive()
                                if (!isCurrent(generation) || highlightEpoch != epoch) return@launch
                                val highlighted =
                                    contentPreparer.highlightStreamingTextBlock(
                                        blockID = target.blockID,
                                        structure = structure,
                                        sessionKey = sessionId,
                                    ) ?: break
                                if (!isCurrent(generation) || highlightEpoch != epoch) return@launch
                                val latest = lastPublishedMessages?.find { it.id == messageId }
                                val currentPlain = latest?.let { resolveStreamingDecorationTarget(it)?.plain }
                                if (currentPlain != target.plain) break
                                val previous = streamingDocs[messageId]
                                val unchanged = previous != null && previous.hasSameCodeSpans(highlighted.document)
                                if (unchanged && (!highlighted.partial || stalled)) break
                                stalled = unchanged
                                if (!unchanged) {
                                    applyStreamingColors(
                                        messageId = messageId,
                                        target = target,
                                        document = highlighted.document,
                                        partial = highlighted.partial,
                                    )
                                }
                                partial = highlighted.partial
                            }
                        }
                    }
            }

            suspend fun publishPlainStreamingFrame(
                generation: Long,
                messages: List<Message>,
            ) {
                if (!isCurrent(generation)) return
                val (frame, targets) = buildStructureFirstStreamingFrame(messages)
                previousById = frame.associateBy { it.id }
                lastPublishedMessages = messages
                lastPublishedAt = timeSource.markNow()
                emitDisplayMessages(frame)
                scheduleStreamingHighlight(generation, targets)
            }

            fun isDueForMaxBatch(): Boolean {
                return lastPublishedAt
                    ?.elapsedNow()
                    ?.inWholeMilliseconds
                    ?.let { it >= STREAMING_PREPARE_MAX_BATCH_MS }
                    ?: true
            }

            fun scheduleStreamingPublish(generation: Long) {
                if (debounceJob?.isActive == true) return
                debounceJob =
                    launch {
                        delayMillis(STREAMING_PREPARE_DEBOUNCE_MS)
                        if (!isActive || !isCurrent(generation)) return@launch
                        val latest = pendingMessages ?: return@launch
                        pendingMessages = null
                        publishPlainStreamingFrame(generation, latest)
                        // Catch up if denser tokens arrived during this plain publish.
                        val catchUp = pendingMessages
                        if (catchUp != null && hasStreamingDelta(catchUp)) {
                            if (isDueForMaxBatch()) {
                                pendingMessages = null
                                publishPlainStreamingFrame(currentGeneration, catchUp)
                            } else {
                                scheduleStreamingPublish(currentGeneration)
                            }
                        }
                    }
            }

            fun scheduleFinalization(
                generation: Long,
                messages: List<Message>,
            ) {
                prepareJob?.cancel()
                prepareJob =
                    launch {
                        val snapshot = previousById
                        val placeholder =
                            contentPreparer.prepareMessages(
                                messages,
                                snapshot,
                                MessagePreparationMode.FinalPlaceholder,
                            )
                        if (!isActive || !isCurrent(generation)) return@launch
                        if (!commitPrepared(generation, placeholder, MessagePreparationMode.FinalPlaceholder)) {
                            return@launch
                        }
                        lastPublishedMessages = messages
                        emitDisplayMessages(placeholder)

                        val finalized =
                            contentPreparer.prepareMessages(
                                messages,
                                // Use pre-placeholder snapshot so Final does not
                                // settle-reuse streaming-quality spans via the
                                // placeholder DisplayMessage (isStreaming=false).
                                snapshot,
                                MessagePreparationMode.Final,
                            )
                        if (!isActive || !isCurrent(generation)) return@launch
                        if (!commitPrepared(generation, finalized, MessagePreparationMode.Final)) return@launch
                        lastPublishedMessages = messages
                        emitDisplayMessages(finalized)
                    }
            }

            fun enrichHistoryInBackground(
                generation: Long,
                messages: List<Message>,
            ) {
                enrichmentJob?.cancel()
                enrichmentJob =
                    launch {
                        val holdReady = MessageContentPreparer.HOLD_READY_UNTIL_NEWEST_MARKDOWN
                        // Spinner is already up when holding Ready — start highlighting ASAP.
                        if (!holdReady) {
                            delayMillis(48)
                        }
                        if (!isActive || !isCurrent(generation)) return@launch

                        val byId =
                            messages
                                .associate { message ->
                                    message.id to
                                        (
                                            previousById[message.id]?.takeIf { it.text == message.text }
                                                ?: DisplayMessage(message = message, renderedMarkdown = null)
                                        )
                                }.toMutableMap()
                        var enrichedCount = 0
                        var viewportEnrichedCount = 0
                        var viewportCharactersRemaining =
                            MessageContentPreparer.HISTORY_ENRICH_VIEWPORT_CHARACTER_BUDGET
                        var publishedViewport = false

                        suspend fun publishSnapshot() {
                            if (!isCurrent(generation)) return
                            previousById = byId.toMap()
                            lastPublishedMessages = messages
                            lastPublishedAt = timeSource.markNow()
                            emitDisplayMessages(messages.map { byId.getValue(it.id) })
                        }

                        // Newest first: open settles near the bottom, so enrich what the
                        // user is looking at before older off-screen history.
                        for (message in messages.asReversed()) {
                            ensureActive()
                            if (!isCurrent(generation)) return@launch
                            val markdownSource = message.markdownSourceText
                            if (!MarkdownInputProbe.shouldRender(markdownSource)) continue
                            val cached = byId[message.id]
                            if (cached?.renderedMarkdown != null &&
                                cached.text == message.text &&
                                !cached.awaitingTextMateUpgrade
                            ) {
                                continue
                            }
                            val prepared =
                                contentPreparer.prepareMessage(
                                    message,
                                    previous = byId[message.id],
                                    mode = MessagePreparationMode.HistoryEnrichment,
                                )
                            if (!isActive || !isCurrent(generation)) return@launch
                            byId[message.id] = prepared
                            previousById = previousById + (message.id to prepared)
                            enrichedCount += 1

                            if (!publishedViewport) {
                                viewportEnrichedCount += 1
                                viewportCharactersRemaining -= markdownSource.length
                                val viewportReady =
                                    holdReady ||
                                        viewportEnrichedCount >=
                                        MessageContentPreparer.HISTORY_ENRICH_VIEWPORT_MESSAGE_COUNT ||
                                        viewportCharactersRemaining <= 0
                                if (viewportReady) {
                                    publishSnapshot()
                                    publishedViewport = true
                                }
                            }
                            // Cooperative cancel point while preparing the remaining batch.
                            yield()
                        }
                        if (!isActive || !isCurrent(generation)) return@launch
                        // Escape hatch: hold path must not leave the UI on Loading forever.
                        if (holdReady && !publishedViewport) {
                            publishSnapshot()
                            return@launch
                        }
                        if (enrichedCount == 0) return@launch
                        if (!publishedViewport || enrichedCount > viewportEnrichedCount) {
                            publishSnapshot()
                        }
                    }
            }

            fun schedulePrepare(
                generation: Long,
                messages: List<Message>,
                mode: MessagePreparationMode,
                onCommitted: (() -> Unit)? = null,
            ) {
                prepareJob?.cancel()
                prepareJob =
                    launch {
                        val snapshot = previousById
                        val prepared =
                            contentPreparer.prepareMessages(
                                messages,
                                snapshot,
                                mode,
                            )
                        if (!isActive || !isCurrent(generation)) return@launch
                        if (!commitPrepared(generation, prepared, mode)) return@launch
                        lastPublishedMessages = messages
                        // Format-first history is publishable; do not hold Ready on
                        // unprocessed plain while highlighting enrichment catches up.
                        emitDisplayMessages(prepared)
                        onCommitted?.invoke()
                    }
            }

            /**
             * HistoryPlainFirst newest-first: format the newest turn first and
             * publish immediately, then fill the rest of history.
             */
            fun schedulePlainFirstNewestFirst(
                generation: Long,
                messages: List<Message>,
                onCommitted: (() -> Unit)? = null,
            ) {
                prepareJob?.cancel()
                prepareJob =
                    launch {
                        val byId =
                            messages
                                .associate { message ->
                                    val previous = previousById[message.id]?.takeIf { it.text == message.text }
                                    message.id to (
                                        previous
                                            ?: DisplayMessage(message = message, renderedMarkdown = null)
                                    )
                                }.toMutableMap()

                        suspend fun publish(label: String) {
                            if (!isCurrent(generation)) return
                            val frame = messages.map { byId.getValue(it.id) }
                            if (!commitPrepared(generation, frame, MessagePreparationMode.HistoryPlainFirst)) {
                                return
                            }
                            lastPublishedMessages = messages
                            lastPublishedAt = timeSource.markNow()
                            emitDisplayMessages(frame)
                        }

                        // Phase 1: the newest turn — what the open viewport
                        // shows — then publish before older history.
                        val newestTurn = newestTurnMarkdownIds(messages)
                        for (id in newestTurn) {
                            val display = byId.getValue(id)
                            val prepared =
                                contentPreparer.prepareMessage(
                                    message = display.message,
                                    previous = display,
                                    mode = MessagePreparationMode.HistoryPlainFirst,
                                )
                            if (!isActive || !isCurrent(generation)) return@launch
                            byId[id] = prepared
                            previousById = previousById + (id to prepared)
                        }
                        if (newestTurn.isNotEmpty()) publish("plain-first-newest")

                        // Phase 2: remaining HistoryPlainFirst (reuses newest).
                        val phase2 =
                            contentPreparer.prepareMessages(
                                messages,
                                byId,
                                MessagePreparationMode.HistoryPlainFirst,
                            )
                        if (!isActive || !isCurrent(generation)) return@launch
                        for (display in phase2) {
                            byId[display.id] = display
                        }
                        previousById = byId.toMap()
                        publish("plain-first-rest")
                        onCommitted?.invoke()
                    }
            }

            /** A snapshot with no streaming reply text: finalize, plain-first, or a Final prepare. */
            suspend fun publishSettledSnapshot(
                messages: List<Message>,
                previousSourceIsFromCache: Boolean,
            ) {
                if (!sourceIsFromCache &&
                    !isStreamingSession &&
                    lastPublishedMessages != null &&
                    messages == lastPublishedMessages
                ) {
                    // A correction back to the displayed state supersedes a queued delta.
                    debounceJob?.cancel()
                    debounceJob = null
                    pendingMessages = null
                    // A network frame identical to the cache-seeded one confirms
                    // the cache; skipping it silently would leave Syncing… up.
                    if (previousSourceIsFromCache) {
                        send(DisplayMessageListUpdate.CacheSyncConfirmed(hasOlder = sourceHasOlder))
                    }
                    return
                }
                val generation = nextGeneration()
                invalidateInFlightWork()
                pendingMessages = null
                isStreamingSession = false
                streamingDocs.retainStillStreaming(messages)
                val hadStreamingPrevious = previousById.values.any { it.isStreaming }
                if (hadStreamingPrevious) {
                    scheduleFinalization(generation, messages)
                } else if (sourceIsFromCache ||
                    shouldPlainFirstHistoryPublish(messages, previousById)
                ) {
                    // Newest-first HistoryPlainFirst: format the open
                    // viewport (newest turn) before older history.
                    // Skip null-markdown flash. REST identity-unchanged
                    // keeps highlighting enrichment from being cancelled.
                    schedulePlainFirstNewestFirst(
                        generation = generation,
                        messages = messages,
                        onCommitted = {
                            if (isCurrent(generation)) {
                                enrichHistoryInBackground(generation, messages)
                            }
                        },
                    )
                } else {
                    schedulePrepare(generation, messages, MessagePreparationMode.Final)
                }
            }

            fun isDueForLiveDeltaBatch(): Boolean =
                lastLiveDeltaPublishAt
                    ?.elapsedNow()
                    ?.inWholeMilliseconds
                    ?.let { it >= STREAMING_PREPARE_MAX_BATCH_MS }
                    ?: true

            /**
             * Publishes the newest held reasoning / tool-argument snapshot when the window
             * closes. Any snapshot that is not held cancels this and publishes itself, so a
             * held one is never shown after a newer one.
             */
            fun scheduleLiveDeltaPublish(generation: Long) {
                if (debounceJob?.isActive == true) return
                debounceJob =
                    launch {
                        delayMillis(STREAMING_PREPARE_DEBOUNCE_MS)
                        if (!isActive || !isCurrent(generation)) return@launch
                        val latest = pendingMessages ?: return@launch
                        pendingMessages = null
                        // Publishing invalidates in-flight work; this job is the one doing it.
                        debounceJob = null
                        lastLiveDeltaPublishAt = timeSource.markNow()
                        publishSettledSnapshot(latest, previousSourceIsFromCache = false)
                    }
            }

            try {
                snapshotSource.observeMessages(sessionId, directory).collect { update ->
                    when (update) {
                        is MessageListUpdate.LoadFailed -> {
                            nextGeneration()
                            invalidateInFlightWork()
                            pendingMessages = null
                            lastPublishedMessages = null
                            isStreamingSession = false
                            streamingDocs.clear()
                            BlockDecorationCache.clear()
                            send(DisplayMessageListUpdate.LoadFailed(update.error))
                        }
                        is MessageListUpdate.CacheSyncConfirmed -> {
                            // Network agreed with the cache. Clear the flag so in-flight
                            // plain-first / enrichment publishes cannot re-raise Syncing.
                            sourceIsFromCache = false
                            sourceHasOlder = update.hasOlder
                            send(DisplayMessageListUpdate.CacheSyncConfirmed(hasOlder = update.hasOlder))
                        }
                        is MessageListUpdate.Messages -> {
                            val previousSourceIsFromCache = sourceIsFromCache
                            sourceIsFromCache = update.isFromCache
                            contentIsFromCache = update.isFromCache
                            sourceHasOlder = update.hasOlder
                            if (hasStreamingDelta(update.messages)) {
                                // Coalesce streaming tokens into pendingMessages. Do not bump
                                // generation on every delta — decoration stays generation-gated
                                // and rejects on text-identity mismatch within the session.
                                if (!isStreamingSession) {
                                    isStreamingSession = true
                                    nextGeneration()
                                    invalidateInFlightWork()
                                } else {
                                    enrichmentJob?.cancel()
                                    enrichmentJob = null
                                    // Keep the open coalesce window. Later deltas replace
                                    // pendingMessages instead of restarting the quiet timer.
                                }
                                pendingMessages = update.messages
                                if (isDueForMaxBatch()) {
                                    debounceJob?.cancel()
                                    debounceJob = null
                                    val latest = pendingMessages ?: update.messages
                                    pendingMessages = null
                                    publishPlainStreamingFrame(currentGeneration, latest)
                                } else {
                                    scheduleStreamingPublish(currentGeneration)
                                }
                            } else {
                                // Reasoning and tool-argument deltas change no reply text, so
                                // they share one settled publish per coalesce window. A frame
                                // that ends a text stream, comes from the cache, or is the first
                                // one is never held back.
                                val coalescesLiveDelta =
                                    hasLiveNonTextDelta(update.messages) &&
                                        !update.isFromCache &&
                                        !previousSourceIsFromCache &&
                                        !isStreamingSession &&
                                        lastPublishedMessages != null &&
                                        previousById.values.none { it.isStreaming }
                                if (coalescesLiveDelta && !isDueForLiveDeltaBatch()) {
                                    pendingMessages = update.messages
                                    scheduleLiveDeltaPublish(currentGeneration)
                                    return@collect
                                }
                                if (coalescesLiveDelta) lastLiveDeltaPublishAt = timeSource.markNow()
                                publishSettledSnapshot(update.messages, previousSourceIsFromCache)
                            }
                        }
                    }
                }
            } finally {
                // Teardown cancels and drops unpublished work. No flush contract.
                invalidateInFlightWork()
                pendingMessages = null
            }
        }

    suspend fun refreshDisplayMessages(
        sessionId: String,
        directory: String?,
    ): List<DisplayMessage> {
        val sync =
            messageSync
                ?: error("refreshDisplayMessages requires a MessageSync-backed pipeline")
        val messages = sync.refreshMessages(sessionId, directory)
        return contentPreparer.prepareMessages(messages, mode = MessagePreparationMode.Final)
    }

    suspend fun loadOlderDisplayMessages(
        sessionId: String,
        directory: String?,
    ): OlderDisplayLoadResult {
        val sync =
            messageSync
                ?: error("loadOlderDisplayMessages requires a MessageSync-backed pipeline")
        val result = sync.loadOlderMessages(sessionId, directory)
        if (result.addedCount == 0) {
            return OlderDisplayLoadResult(
                messages = emptyList(),
                hasOlder = result.hasOlder,
                addedCount = 0,
            )
        }
        val prepared =
            contentPreparer.prepareMessages(
                result.messages,
                mode = MessagePreparationMode.Final,
            )
        return OlderDisplayLoadResult(
            messages = prepared,
            hasOlder = result.hasOlder,
            addedCount = result.addedCount,
        )
    }

    private fun hasStreamingDelta(messages: List<Message>): Boolean = messages.any(::messageHasStreamingText)
}

/**
 * A reasoning part still streaming, or a tool still receiving its arguments: live deltas that
 * change no reply text. Markdown preparation keeps its own text-only streaming checks.
 */
internal fun hasLiveNonTextDelta(messages: List<Message>): Boolean =
    messages.any { message ->
        message.parts.any { part ->
            when (part) {
                is MessagePart.Reasoning -> part.isStreaming
                is MessagePart.Tool -> ToolArgumentsPreview.isReceiving(part)
                else -> false
            }
        }
    }

private fun messageHasStreamingText(message: Message): Boolean = message.parts.any { part -> part is MessagePart.Text && part.isStreaming }

/** Drops the live documents of messages in [messages] that stopped streaming or are gone. */
internal fun MutableMap<String, MarkdownDocument>.retainStillStreaming(messages: List<Message>) {
    if (isEmpty()) return
    val streaming = messages.filter(::messageHasStreamingText).mapTo(HashSet()) { it.id }
    keys.retainAll(streaming)
}

private data class HighlightTarget(
    val messageId: String,
    val target: StreamingDecorationTarget,
    val structure: MarkdownDocument,
)

internal data class StreamingDecorationTarget(
    val blockID: String,
    val plain: String,
    val textHash: Int,
    val textLength: Int,
    val isStreaming: Boolean,
)

/**
 * Resolve the streaming text presentation block for decoration.
 *
 * Matches the timeline text-run boundaries ([TimelineSegments]): visible tools and
 * file parts flush a run; invisible tools (e.g. todowrite) do not. Prefer the
 * last run that still contains streaming text — the active block the user is
 * watching — then fall back to [PresentationBlockId.messageFallback].
 */
internal fun resolveStreamingDecorationTarget(message: Message): StreamingDecorationTarget? {
    if (!messageHasStreamingText(message)) return null
    val allowToolCards = message.role == MessageRole.Assistant
    val runs = mutableListOf<List<Pair<MessagePart.Text, String>>>()
    var current = mutableListOf<Pair<MessagePart.Text, String>>()

    fun flush() {
        if (current.isEmpty()) return
        runs += current.toList()
        current = mutableListOf()
    }

    for (part in message.parts) {
        when (part) {
            is MessagePart.Text -> {
                val trimmed = part.text.trim()
                if (trimmed.isEmpty()) continue
                if (part.id == null) {
                    flush()
                    continue
                }
                current += part to trimmed
            }
            is MessagePart.Tool -> {
                if (!allowToolCards || !isVisibleToolForStreamingDecoration(part)) continue
                flush()
            }
            is MessagePart.File,
            is MessagePart.Compaction,
            is MessagePart.Reasoning,
            is MessagePart.Notice,
            -> flush()
        }
    }
    flush()

    val selected =
        runs.lastOrNull { run -> run.any { (textPart, _) -> textPart.isStreaming } }
    if (selected == null) {
        return StreamingDecorationTarget(
            blockID = PresentationBlockId.messageFallback(message.id),
            plain = message.text,
            textHash = stableMarkdownSourceHash(message.text),
            textLength = message.text.length,
            isStreaming = true,
        )
    }
    val partIds = selected.mapNotNull { (textPart, _) -> textPart.id }
    val plain = selected.joinToString("\n") { it.second }
    return StreamingDecorationTarget(
        blockID = PresentationBlockId.mergedText(partIds),
        plain = plain,
        textHash = stableMarkdownSourceHash(plain),
        textLength = plain.length,
        isStreaming = true,
    )
}

/** The timeline visibility used when flushing text runs. */
private fun isVisibleToolForStreamingDecoration(tool: MessagePart.Tool): Boolean = ToolPartIdentity.isVisibleOnTimeline(tool)

/** Copies stable fence colors onto a newly parsed structure so a growing stream does not flash plain. */
internal fun MarkdownDocument.carryingCodeSpans(from: MarkdownDocument?): MarkdownDocument {
    if (from == null) return this
    val previous = from.blocks.filterIsInstance<MarkdownBlock.CodeBlock>()
    if (previous.isEmpty()) return this
    var fence = 0
    var changed = false
    val updated =
        blocks.map { block ->
            if (block !is MarkdownBlock.CodeBlock) return@map block
            val old = previous.getOrNull(fence) ?: return@map block
            fence += 1
            val carried = carryCodeSpans(oldCode = old.code, oldSpans = old.spans, newCode = block.code)
            if (carried.isEmpty() || carried == block.spans) return@map block
            changed = true
            block.copy(spans = carried)
        }
    return if (changed) copy(blocks = updated) else this
}

internal fun carryCodeSpans(
    oldCode: String,
    oldSpans: List<CodeSpan>,
    newCode: String,
): List<CodeSpan> {
    if (oldSpans.isEmpty()) return emptyList()
    if (newCode == oldCode) return oldSpans
    if (!newCode.startsWith(oldCode)) return emptyList()
    val limit = oldCode.length
    return oldSpans.filter { span -> span.start >= 0 && span.end <= limit && span.start < span.end }
}

internal fun MarkdownDocument.hasCodeFence(): Boolean = blocks.any { it is MarkdownBlock.CodeBlock }

/** A fence the streaming pass still needs to color. Carried spans do not count as uncolored. */
internal fun MarkdownDocument.hasUncoloredCodeFence(): Boolean =
    blocks.filterIsInstance<MarkdownBlock.CodeBlock>().any { block -> block.spans.isEmpty() && block.code.isNotEmpty() }

internal fun MarkdownDocument.hasSameCodeSpans(other: MarkdownDocument): Boolean {
    val left = blocks.filterIsInstance<MarkdownBlock.CodeBlock>()
    val right = other.blocks.filterIsInstance<MarkdownBlock.CodeBlock>()
    if (left.size != right.size) return false
    return left.zip(right).all { (a, b) -> a.code == b.code && a.spans == b.spans }
}

private fun messageHasSoleTextBlock(message: Message): Boolean =
    TimelineSegments.hasSoleTextBlock(
        role = message.role,
        parts = message.parts,
        fallbackText = message.text,
    )

internal fun shouldPlainFirstHistoryPublish(
    messages: List<Message>,
    previousById: Map<String, DisplayMessage>,
): Boolean {
    if (previousById.values.any { it.renderedMarkdown != null }) return false
    var markdownChars = 0
    for (message in messages) {
        // A cut user message counts, and is detected, by its shown part only (#1043).
        val source = message.markdownSourceText
        if (!MarkdownInputProbe.shouldRender(source)) continue
        markdownChars += source.length
        if (markdownChars >= MessageContentPreparer.HISTORY_PLAIN_FIRST_MARKDOWN_CHARACTER_THRESHOLD) {
            return true
        }
    }
    return false
}

/**
 * Markdown messages the first history frame must already show formatted, newest first: the
 * newest turn, and earlier whole turns until the open viewport is covered.
 *
 * Whole turns because a turn can be one timeline row. Formatting changes a message's height, so
 * a turn left partly plain changes the row's height a frame later and the open list jumps.
 */
internal fun newestTurnMarkdownIds(
    messages: List<Message>,
    viewportCount: Int = MessageContentPreparer.HISTORY_ENRICH_VIEWPORT_MESSAGE_COUNT,
    viewportCharBudget: Int = MessageContentPreparer.HISTORY_ENRICH_VIEWPORT_CHARACTER_BUDGET,
): Set<String> {
    val ids = LinkedHashSet<String>()
    var chars = 0
    for (message in messages.asReversed()) {
        val source = message.markdownSourceText
        if (MarkdownInputProbe.shouldRender(source)) {
            ids += message.id
            chars += source.length
        }
        if (message.startsVisibleTurn && (ids.size >= viewportCount || chars >= viewportCharBudget)) break
    }
    return ids
}

/** A prompt the timeline shows. A synthetic one is hidden, so the replies around it share a row. */
private val Message.startsVisibleTurn: Boolean
    get() = role == MessageRole.User && (parts.isEmpty() || parts.any { it !is MessagePart.Text || it.isDisplayable })
