package dev.opencode.mobile.domain.push

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Forgotten refs whose server hasn't confirmed the unregister yet (#1176): notifications were
 * turned off, or the profile was removed, while the server couldn't be reached. The unregister is
 * sent again on foreground until it goes through or the entry expires.
 *
 * The same bounds as iOS's tombstone list: at most [MAX_COUNT] entries, each dropped when the
 * callback the server pushes through expires (never later than [MAX_RETENTION_MS]). Android
 * keeps no tombstone for display: a push for a ref without a key is dropped unread anyway.
 */
@Serializable
data class PushPendingDeletes(
    val entries: List<Entry> = emptyList(),
) {
    @Serializable
    data class Entry(
        val ref: String,
        /** The profile to send the unregister as. */
        val profileId: String,
        /** Core push still has to be told. */
        val core: Boolean,
        /** The notifications plugin still has to be told. */
        val plugin: Boolean,
        val forgottenAtMillis: Long,
        val expiresAtMillis: Long,
    )

    /** Lists [ref]; [callbackExpiresAtMillis] is when the server stops being able to push for it. */
    fun add(
        ref: String,
        profileId: String,
        core: Boolean,
        plugin: Boolean,
        callbackExpiresAtMillis: Long?,
        now: Long,
    ): PushPendingDeletes {
        val kept = expired(now).entries.filterNot { it.ref == ref }
        val expiresAt = minOf(callbackExpiresAtMillis ?: (now + DEFAULT_RETENTION_MS), now + MAX_RETENTION_MS)
        if (expiresAt <= now || (!core && !plugin)) return PushPendingDeletes(kept)
        val added = kept + Entry(ref, profileId, core, plugin, now, expiresAt)
        // Oldest first: the newest forgotten refs are the ones still likely to get pushes.
        return PushPendingDeletes(added.sortedBy { it.forgottenAtMillis }.takeLast(MAX_COUNT))
    }

    /** Entries still waiting to be told, not yet expired. */
    fun due(now: Long): List<Entry> = entries.filter { it.expiresAtMillis > now }

    /** The server confirmed one or both removals; an entry with nothing left goes. */
    fun confirmed(
        ref: String,
        core: Boolean,
        plugin: Boolean,
    ): PushPendingDeletes =
        PushPendingDeletes(
            entries.mapNotNull { entry ->
                if (entry.ref != ref) return@mapNotNull entry
                val next = entry.copy(core = entry.core && !core, plugin = entry.plugin && !plugin)
                next.takeIf { it.core || it.plugin }
            },
        )

    fun expired(now: Long): PushPendingDeletes {
        val live = entries.filter { it.expiresAtMillis > now }
        return if (live.size == entries.size) this else PushPendingDeletes(live)
    }

    companion object {
        const val MAX_COUNT = 32

        /** Kept this long when the callback's expiry is unknown. */
        const val DEFAULT_RETENTION_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_RETENTION_MS = 60L * 24 * 60 * 60 * 1000
    }
}

/** Where the [PushPendingDeletes] are kept. */
interface PushPendingDeleteStore {
    /** Applies [change] under a lock and returns its result. */
    suspend fun <T> update(change: (PushPendingDeletes) -> Pair<PushPendingDeletes, T>): T

    suspend fun read(): PushPendingDeletes = update { it to it }
}

/** The list in memory, for tests. */
class InMemoryPushPendingDeleteStore : PushPendingDeleteStore {
    private val mutex = Mutex()
    private var value = PushPendingDeletes()

    override suspend fun <T> update(change: (PushPendingDeletes) -> Pair<PushPendingDeletes, T>): T =
        mutex.withLock {
            val (next, result) = change(value)
            value = next
            result
        }
}

/** The list as one JSON file; put it in `noBackupFilesDir` next to the registrations. */
class FilePushPendingDeleteStore(
    file: File,
) : PushPendingDeleteStore {
    private val json = JsonFile(file, PushPendingDeletes.serializer(), PushPendingDeletes())
    private val mutex = Mutex()

    override suspend fun <T> update(change: (PushPendingDeletes) -> Pair<PushPendingDeletes, T>): T =
        mutex.withLock {
            val current = json.read()
            val (next, result) = change(current)
            if (next != current) json.write(next)
            result
        }
}
