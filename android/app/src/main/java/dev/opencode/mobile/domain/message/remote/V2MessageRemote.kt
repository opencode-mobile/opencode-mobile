package dev.opencode.mobile.domain.message

import dev.opencode.mobile.data.remote.MessagesApi
import dev.opencode.mobile.data.remote.SessionsApi
import dev.opencode.mobile.data.remote.dto.V2InboxItemDto
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.event.ResumeTiming
import dev.opencode.mobile.domain.event.SyncRouteClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

internal class V2MessageRemote(
    private val api: MessagesApi,
    private val sessionsApi: SessionsApi,
    private val adapter: MessageDomainAdapter,
    /** The inbox read with a two-step open's first frame, reused once by its authoritative tail. */
    private val firstFrameInbox: FirstFrameInbox = FirstFrameInbox(),
) : MessageRemote {
    private val selection = V2SessionSelectionApplier(api, sessionsApi)

    override suspend fun listMessages(
        sessionId: String,
        directory: String?,
    ): List<Message> =
        coroutineScope {
            val inbox = async { inboxOrNull(sessionId) }
            ResumeTiming.countRequest(SyncRouteClass.Message)
            val messages = adapter.projectV2(api.listMessagesV2(sessionId, directory))
            mergeInboxOrUnchanged(sessionId, messages, inbox.await())
        }

    override suspend fun listMessagePage(
        sessionId: String,
        directory: String?,
        query: MessageHistoryQuery,
    ): MessagePage =
        coroutineScope {
            // The tail and the inbox go out together: first paint costs one round trip, not two. A
            // two-step open reads the inbox with its first frame only; the full tail right after
            // reuses that answer (same as iOS).
            val isFirstFrame = query.isTail && query.limit == MessageHistoryWindow.FIRST_FRAME_LIMIT
            val reused = if (query.isTail && !isFirstFrame) firstFrameInbox.take(sessionId) else null
            val inbox =
                when {
                    !query.isTail -> null
                    reused != null -> CompletableDeferred(reused)
                    else -> async { inboxOrNull(sessionId) }
                }
            ResumeTiming.countRequest(SyncRouteClass.Message)
            val envelope =
                api.listMessagesV2Page(
                    sessionId = sessionId,
                    directory = directory,
                    limit = query.limit,
                    newestFirst = query.isTail,
                    cursor = query.olderCursor,
                )
            // desc / cursor-desc pages are newest-first. Reverse exactly once.
            val chronological = envelope.data.asReversed()
            val olderCursor = envelope.cursor?.next?.takeIf { it.isNotBlank() }
            val messages = adapter.projectV2(chronological)
            val pending = inbox?.await()
            if (isFirstFrame && pending != null) firstFrameInbox.store(sessionId, pending)
            MessagePage(
                messages = if (inbox != null) mergeInboxOrUnchanged(sessionId, messages, pending) else messages,
                olderCursor = olderCursor,
                hasOlder = olderCursor != null,
            )
        }

    override suspend fun getMessage(
        sessionId: String,
        messageId: String,
        directory: String?,
    ): Message {
        val projected = adapter.projectV2(listOf(api.getMessageV2(sessionId, messageId)))
        return projected.firstOrNull { it.id == messageId }
            ?: throw MessageError.Decoding(IllegalStateException("message did not project"))
    }

    override suspend fun sendPromptAsync(
        sessionId: String,
        options: PromptSendOptions,
        directory: String?,
    ) {
        selection.apply(sessionId, options.mode, adapter.toV2SwitchModelRequest(options), directory)
        api.sendPromptV2(sessionId, adapter.toV2PromptRequest(options), directory, options.attachments.inlineAttachments())
    }

    /**
     * Like the TUI, a shell command leaves the session's agent and model alone: v2 runs it
     * outside the agent loop.
     */
    override suspend fun runShellCommand(
        sessionId: String,
        options: ShellCommandOptions,
        directory: String?,
    ) {
        api.runShellV2(sessionId, adapter.toV2ShellRequest(options))
    }

    /** The session's inbox, or null when it failed (the transcript still loads). */
    private suspend fun inboxOrNull(sessionId: String) =
        try {
            ResumeTiming.countRequest(SyncRouteClass.Inbox)
            sessionsApi.listInboxV2(sessionId)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            DiagnosticLog.warning(DiagnosticLogArea.Chat, "inbox read failed session=$sessionId", error)
            null
        }

    private fun mergeInboxOrUnchanged(
        sessionId: String,
        messages: List<Message>,
        inbox: List<V2InboxItemDto>?,
    ): List<Message> {
        if (inbox == null) return messages
        return runCatching { adapter.mergeInbox(messages, inbox) }
            .onFailure { error ->
                DiagnosticLog.warning(DiagnosticLogArea.Chat, "inbox merge failed session=$sessionId", error)
            }.getOrDefault(messages)
    }
}

/**
 * One-shot hand-off of a session's inbox from a two-step open's first frame to the full tail
 * read right after it (#1263), so an uncached v2 open reads the inbox once. Unused for longer
 * than [MAX_AGE_MS] it is dropped; [invalidate] drops it at once. Inbox events during the open
 * still apply live on top of the tail. Same as iOS `FirstFrameInbox`.
 */
internal class FirstFrameInbox(
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private class Stored(
        val items: List<V2InboxItemDto>,
        val atMs: Long,
    )

    private val lock = Any()
    private val stored = HashMap<String, Stored>()

    fun store(
        sessionId: String,
        items: List<V2InboxItemDto>,
    ) {
        val now = nowMs()
        synchronized(lock) {
            stored.entries.removeAll { now - it.value.atMs >= MAX_AGE_MS }
            stored[sessionId] = Stored(items, now)
        }
    }

    fun take(sessionId: String): List<V2InboxItemDto>? {
        val now = nowMs()
        return synchronized(lock) {
            stored.remove(sessionId)?.takeIf { now - it.atMs < MAX_AGE_MS }?.items
        }
    }

    fun invalidate(sessionId: String) {
        synchronized(lock) { stored.remove(sessionId) }
    }

    companion object {
        const val MAX_AGE_MS = 5_000L
    }
}
