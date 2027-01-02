package dev.opencode.mobile.domain.session

import dev.opencode.mobile.data.remote.dto.V2LocationInfoDto
import dev.opencode.mobile.domain.filesystem.MissingFolderError
import dev.opencode.mobile.domain.project.V2LocationSource
import dev.opencode.mobile.network.isCancellation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** The scope a directory's v2 session list reads: its project ([projectId]) or, when null, the directory alone. */
data class SessionListScope(
    val projectId: String?,
)

/**
 * v2 `GET /api/location` answers per connection and directory, shared by session lists (their
 * [scope]) and project resolution ([location]), so the app sends one location call per
 * directory and TTL (design 5.1). Same rules as iOS `V2LocationCache`:
 *
 * - Single-flight per directory; an answer stays fresh for [ttlMs].
 * - A persisted scope ([seed]) is used at once on a cold start and revalidated in the
 *   background. It carries no location answer, so the first [location] read loads one; that read
 *   doubles as the revalidation.
 * - Only a scope derived from the location response is persisted, never a session's project.
 * - [invalidate] forgets answers: connection change (the key includes the connection),
 *   `worktree.updated`, manual refresh. The persisted scope stays and is revalidated.
 * - A transport failure uses the answer still known; with none it fails, so the read retries.
 *   Any other failure (an older server without the route) lists the directory alone.
 */
class V2LocationCache(
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val connectionKey: () -> Any? = { null },
    private val seed: suspend (directory: String) -> SessionListScope? = { null },
    private val persist: (directory: String, scope: SessionListScope) -> Unit = { _, _ -> },
    /** Runs a revalidation as background work (a Background sync slot in production). */
    private val revalidateInBackground: (suspend () -> Unit) -> Unit = { _ -> },
    /** Whether the server found the directory, for each answer of the current connection. */
    private val onFolderAnswer: (directory: String, isMissing: Boolean) -> Unit = { _, _ -> },
    /** Called once per location request sent (timing counters). */
    private val onRequest: () -> Unit = {},
    private val ttlMs: Long = TTL_MS,
    private val maxEntries: Int = MAX_ENTRIES,
) : V2LocationSource {
    private data class Key(
        val connection: Any?,
        val directory: String,
    )

    private class Entry(
        val scope: SessionListScope,
        /** The answer the scope came from; null when seeded or after a non-transport failure. */
        val location: V2LocationInfoDto?,
        /** Null for a persisted scope not yet revalidated: known, never fresh. */
        val fetchedAtMs: Long?,
    )

    private val lock = Any()
    private val entries = LinkedHashMap<Key, Entry>(16, 0.75f, true)
    private val inFlight = HashMap<Key, CompletableDeferred<Entry>>()
    private val revalidating = HashSet<Key>()
    private val firstListGates = HashMap<Key, CompletableDeferred<Unit>>()

    /** The list scope of [directory], reading [fetch] only when no fresh answer is known. */
    suspend fun scope(
        directory: String,
        fetch: suspend () -> V2LocationInfoDto,
    ): SessionListScope {
        val key = Key(connectionKey(), directory)
        val known = synchronized(lock) { entries[key] }
        if (known != null && isFresh(known)) return known.scope
        // A persisted scope not yet revalidated (seeded here or by project resolution) answers
        // the list; the revalidation runs after it.
        val persisted = if (known == null) seedEntry(key, directory) else known.takeIf { it.fetchedAtMs == null }
        if (persisted != null) {
            scheduleRevalidation(key, fetch)
            return persisted.scope
        }
        return load(key, fetch).scope
    }

    /**
     * The directory's first list read (after a cold start on a persisted scope) has gone out.
     * Location reads for it wait until then, so a cold start sends no location call before its
     * first list.
     */
    fun noteListed(directory: String) {
        val gates = synchronized(lock) { firstListGates.filterKeys { it.directory == directory }.values.toList() }
        gates.forEach { it.complete(Unit) }
    }

    /** The persisted scope as an unrevalidated entry, with a gate for the first list read. */
    private suspend fun seedEntry(
        key: Key,
        directory: String,
    ): Entry? {
        val persisted = seed(directory) ?: return null
        return synchronized(lock) {
            firstListGates.getOrPut(key) { CompletableDeferred() }
            entries[key] ?: Entry(persisted, location = null, fetchedAtMs = null).also { remember(key, it) }
        }
    }

    private suspend fun awaitFirstList(key: Key) {
        val gate = synchronized(lock) { firstListGates[key] } ?: return
        withTimeoutOrNull(FIRST_LIST_WAIT_MS) { gate.await() }
    }

    /**
     * The whole location answer for [directory] (project resolution), from the same entries as
     * [scope]. A seeded scope carries no answer, so this reads once.
     */
    override suspend fun location(
        directory: String,
        fetch: suspend () -> V2LocationInfoDto,
    ): V2LocationInfoDto {
        val key = Key(connectionKey(), directory)
        val known = synchronized(lock) { entries[key] }
        known?.let {
            val location = it.location
            if (location != null && isFresh(it)) return location
        }
        // Cold start on a persisted scope: the directory's first list goes out first.
        if (known == null) seedEntry(key, directory)
        awaitFirstList(key)
        return load(key, fetch).location ?: throw V2LocationSource.LocationUnavailable()
    }

    /** Forgets [directory]'s answer, or every answer when null. */
    fun invalidate(directory: String? = null) {
        synchronized(lock) {
            if (directory == null) {
                entries.clear()
            } else {
                entries.keys.removeAll { it.directory == directory }
            }
        }
    }

    private fun isFresh(entry: Entry): Boolean {
        val fetchedAt = entry.fetchedAtMs ?: return false
        return nowMs() - fetchedAt < ttlMs
    }

    private suspend fun load(
        key: Key,
        fetch: suspend () -> V2LocationInfoDto,
    ): Entry {
        val (deferred, owner) =
            synchronized(lock) {
                // Answered while this caller was suspended (seeding, waiting for the first list):
                // reuse it rather than read again (same fix as iOS).
                entries[key]?.takeIf(::isFresh)?.let { return it }
                inFlight[key]?.let { return@synchronized it to false }
                CompletableDeferred<Entry>().also { inFlight[key] = it } to true
            }
        if (!owner) return deferred.await()
        try {
            val entry = resolve(key, fetch)
            deferred.complete(entry)
            return entry
        } catch (error: Throwable) {
            deferred.completeExceptionally(error)
            throw error
        } finally {
            synchronized(lock) { if (inFlight[key] === deferred) inFlight.remove(key) }
        }
    }

    private suspend fun resolve(
        key: Key,
        fetch: suspend () -> V2LocationInfoDto,
    ): Entry {
        val entry =
            try {
                onRequest()
                val location = fetch()
                reportFolder(key, isMissing = false)
                Entry(SessionListScope(listableProjectId(location)), location, fetchedAtMs = nowMs())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                if (isCancellation(error)) throw CancellationException("location read cancelled").apply { initCause(error) }
                if (!isTransport(error)) {
                    if (MissingFolderError.matches(error)) reportFolder(key, isMissing = true)
                    // An older server without the route: list the directory alone.
                    Entry(SessionListScope(projectId = null), location = null, fetchedAtMs = nowMs())
                } else {
                    synchronized(lock) { entries[key] }?.let { return it }
                    throw error
                }
            }
        synchronized(lock) { remember(key, entry) }
        persist(key.directory, entry.scope)
        return entry
    }

    /** An answer from the connection before a switch says nothing about this one. */
    private fun reportFolder(
        key: Key,
        isMissing: Boolean,
    ) {
        if (connectionKey() == key.connection) onFolderAnswer(key.directory, isMissing)
    }

    private fun scheduleRevalidation(
        key: Key,
        fetch: suspend () -> V2LocationInfoDto,
    ) {
        if (!synchronized(lock) { revalidating.add(key) }) return
        revalidateInBackground {
            try {
                awaitFirstList(key)
                // Already read meanwhile (project resolution): nothing to revalidate.
                val fresh = synchronized(lock) { entries[key] }?.let(::isFresh) == true
                if (!fresh) load(key, fetch)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Throwable) {
                // The persisted answer stays; the next read after the TTL tries again.
            } finally {
                synchronized(lock) { revalidating.remove(key) }
            }
        }
    }

    private fun remember(
        key: Key,
        entry: Entry,
    ) {
        entries[key] = entry
        while (entries.size > maxEntries) {
            entries.remove(entries.keys.first())
        }
    }

    private fun isTransport(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is IOException) return true
            current = current.cause
        }
        return false
    }

    companion object {
        const val TTL_MS = 10 * 60 * 1_000L
        const val MAX_ENTRIES = 64

        /** A location read waits at most this long for the directory's first list. */
        const val FIRST_LIST_WAIT_MS = 5_000L
    }
}
