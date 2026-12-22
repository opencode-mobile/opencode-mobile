package dev.opencode.mobile.domain.message

import androidx.annotation.VisibleForTesting
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * What a session's own live events changed while a REST page for it was in flight (#1203).
 *
 * The server reads the page at some unknown moment inside that window. A part the stream did
 * not touch can only be stale locally, so the page wins for it. A part the stream did touch is
 * reconciled with its live copy (see [keepsLiveText] and `InMemoryMessageStore`). Edits are
 * noted from the event before it reaches the store, so a commit never runs on a store that
 * already holds an edit these do not name. Thread-safe: the event consumer notes edits while
 * the loader reads [snapshot]. Mirrors iOS `MessageLiveEdits`.
 */
class MessageLiveEdits private constructor(
    private val messages: MutableSet<String>,
    private val infos: MutableList<JsonObject>,
    private val parts: MutableMap<String, MutableSet<String>>,
    private val removedMessages: MutableSet<String>,
    private val removedParts: MutableMap<String, MutableSet<String>>,
    private val baseTexts: MutableMap<String, String>,
    private var revert: Boolean,
) {
    constructor() : this(mutableSetOf(), mutableListOf(), mutableMapOf(), mutableSetOf(), mutableMapOf(), mutableMapOf(), false)

    /** Messages whose info or parts the stream changed. */
    val messageIds: Set<String>
        @Synchronized get() = messages.toSet()

    /**
     * The infos the stream delivered, in order. Live infos are partial projections (a v2 step info
     * has no times or model), so the page stays the info authority and these are applied onto it
     * again in the same locked commit, the way the live path merges any info.
     */
    val infoUpdates: List<JsonObject>
        @Synchronized get() = infos.toList()

    val removedMessageIds: Set<String>
        @Synchronized get() = removedMessages.toSet()

    /** A revert cannot be placed against a page read at an unknown moment; reload instead. */
    val requiresReload: Boolean
        @Synchronized get() = revert

    val isEmpty: Boolean
        @Synchronized get() = messages.isEmpty() && removedMessages.isEmpty() && removedParts.isEmpty() && !revert

    /** An immutable copy for one commit attempt. */
    @Synchronized
    fun snapshot(): MessageLiveEdits =
        MessageLiveEdits(
            messages.toMutableSet(),
            infos.toMutableList(),
            parts.mapValuesTo(mutableMapOf()) { it.value.toMutableSet() },
            removedMessages.toMutableSet(),
            removedParts.mapValuesTo(mutableMapOf()) { it.value.toMutableSet() },
            baseTexts.toMutableMap(),
            revert,
        )

    @Synchronized
    fun noteInfo(
        messageId: String,
        info: JsonObject,
    ) {
        infos += info
        messages += messageId
        removedMessages -= messageId
    }

    /** [baseText] is the part's shown text before this edit; only the first edit's is kept. */
    @Synchronized
    fun notePart(
        messageId: String,
        partId: String,
        baseText: String?,
    ) {
        if (isNewPart(messageId, partId)) baseTexts[key(messageId, partId)] = baseText.orEmpty()
        messages += messageId
        parts.getOrPut(messageId) { mutableSetOf() } += partId
        removedParts[messageId]?.remove(partId)
    }

    @Synchronized
    fun touchesAnyPart(messageId: String): Boolean = parts[messageId]?.isNotEmpty() == true

    @Synchronized
    fun isNewPart(
        messageId: String,
        partId: String,
    ): Boolean = parts[messageId]?.contains(partId) != true

    @Synchronized
    fun noteRemovedMessage(messageId: String) {
        removedMessages += messageId
        messages -= messageId
        infos.removeAll { it["id"]?.jsonPrimitive?.contentOrNull == messageId }
        parts -= messageId
        removedParts -= messageId
    }

    @Synchronized
    fun noteRemovedPart(
        messageId: String,
        partId: String,
    ) {
        removedParts.getOrPut(messageId) { mutableSetOf() } += partId
        parts[messageId]?.remove(partId)
    }

    @Synchronized
    fun noteRevert() {
        revert = true
    }

    @Synchronized
    fun touchesPart(
        messageId: String,
        partId: String,
    ): Boolean = parts[messageId]?.contains(partId) == true

    @Synchronized
    fun removedPart(
        messageId: String,
        partId: String,
    ): Boolean = removedParts[messageId]?.contains(partId) == true

    @Synchronized
    fun baseText(
        messageId: String,
        partId: String,
    ): String = baseTexts[key(messageId, partId)].orEmpty()

    companion object {
        /**
         * Whether a touched text or reasoning part keeps its live copy over the page's text.
         *
         * Text grows by appending. A live copy that extends the page is at least as new (taking the
         * page could replay deltas still on their way). Otherwise, a page that extends the part's
         * text from before the window is the same stream further on, so the live copy missed
         * deltas and the page wins. A page that does not is stale, and the live copy wins.
         */
        fun keepsLiveText(
            shown: String,
            page: String,
            base: String,
        ): Boolean = shown.startsWith(page) || !page.startsWith(base)

        private fun key(
            messageId: String,
            partId: String,
        ) = "$messageId\u0000$partId"
    }
}

/** How a page commit under live edits went (#1203). Mirrors iOS `LiveMergeOutcome`. */
enum class LiveMergeOutcome {
    /** The store changed since the revision the merge was computed for; nothing was written. */
    RevisionChanged,
    Merged,

    /**
     * Merged, but a touched text part took the page over a live copy that is neither a prefix nor
     * an extension of it, so a live delta may be lost: a follow-up reload must settle it.
     */
    MergedLosingLiveText,
}

/**
 * Test-only seam for `MessageSync`: a hook runs at each commit attempt (after the revision was
 * read, before the compare-and-set), right after a successful merge, and on both sides of every
 * publish of the frame (a page or older history, and a live frame). It never runs while the
 * publish lock is held, so a test can wait in it for a signal from the other side. Production
 * passes no hook. Mirrors iOS `LiveCommitStage`.
 */
@VisibleForTesting
sealed interface LiveCommitStage {
    data class Attempt(
        val index: Int,
    ) : LiveCommitStage

    data object Merged : LiveCommitStage

    /** About to read the store and publish it (a page, older history, backfill). */
    data object Publishing : LiveCommitStage

    /** That publish is done and the publish lock released. */
    data object Published : LiveCommitStage

    /** The event consumer applied a live change and is about to build its frame. */
    data object LiveFraming : LiveCommitStage

    /** That live frame is published and the publish lock released. */
    data object LivePublished : LiveCommitStage
}
