package dev.opencode.mobile.domain.message

import dev.opencode.mobile.domain.connection.DeviceNetworkPath
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.sessioncache.SessionCache
import dev.opencode.mobile.domain.sync.SyncCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A session Home lists that prefetch may warm. */
data class PrefetchCandidate(
    val sessionId: String,
    val directory: String,
    val updatedAtEpochMs: Long?,
    val running: Boolean = false,
    val unread: Boolean = false,
)

/** Which sessions to prefetch (design 6.5). Pure. */
internal object PrefetchPlan {
    const val PREFETCH_COUNT = 3
    const val MAX_HOT_DIRECTORIES = 8

    /**
     * Up to [count] sessions in hot directories (at most [maxDirectories] of them): running or
     * unread first, then the most recently updated.
     */
    fun select(
        candidates: List<PrefetchCandidate>,
        isHot: (directory: String) -> Boolean,
        count: Int = PREFETCH_COUNT,
        maxDirectories: Int = MAX_HOT_DIRECTORIES,
    ): List<PrefetchCandidate> {
        val hot =
            candidates
                .map { it.directory }
                .distinct()
                .filter(isHot)
                .take(maxDirectories)
                .toSet()
        return candidates
            .filter { it.directory in hot }
            .distinctBy { it.sessionId }
            .sortedWith(
                compareByDescending<PrefetchCandidate> { it.running || it.unread }
                    .thenByDescending { it.updatedAtEpochMs ?: Long.MIN_VALUE },
            ).take(count)
    }

    /**
     * The cached transcript was fetched against this `updatedAt` or a newer one. Freshness is
     * the session `updatedAt` recorded at fetch time (also for an empty transcript), not the
     * newest message's time: on v1 `time.updated` trails the last message, so a message-time
     * check never matched and every start re-fetched. Same rule as iOS.
     */
    fun isFresh(
        fetchedAgainst: Long?,
        updatedAtEpochMs: Long?,
    ): Boolean {
        if (fetchedAgainst == null || updatedAtEpochMs == null) return false
        return fetchedAgainst >= updatedAtEpochMs
    }
}

/**
 * Warms the Session Cache for a few sessions the user is likely to open next, after Home's lists
 * are fresh and no Interactive or Visible work waits. One session at a time in a Background slot,
 * a short tail each, cancelled by any Interactive load, never on a constrained network.
 */
class TranscriptPrefetcher(
    private val fetchFirstFrame: MessageTailFetcher,
    private val sessionCache: SessionCache,
    private val syncCoordinator: SyncCoordinator,
    private val deviceNetworkPath: DeviceNetworkPath,
    /** The transcript is in memory already (open or warm). */
    private val isWarm: (sessionId: String, directory: String) -> Boolean,
    /** v1: the directory's instance lease is live (its instance is booted). v2: always. */
    private val isHot: (directory: String) -> Boolean,
    private val scope: CoroutineScope,
) {
    private val lock = Any()
    private var job: Job? = null

    /** `sessionId|updatedAt` already prefetched, so a Home visit reads each at most once. */
    private val done = LinkedHashSet<String>()

    /** Running sessions already prefetched during this run. */
    private val prefetchedWhileRunning = HashSet<String>()

    /** Home's lists are fresh: prefetch from [candidates] unless a plan still runs. */
    fun offer(candidates: List<PrefetchCandidate>) {
        if (deviceNetworkPath.isConstrained) return
        if (syncCoordinator.hasForegroundWork()) return
        synchronized(lock) {
            // A session that stopped running may be read once more for its final state.
            candidates.filter { !it.running }.forEach { prefetchedWhileRunning.remove(it.sessionId) }
            if (job?.isActive == true) return
            val plan =
                PrefetchPlan
                    .select(candidates, isHot)
                    .filter { mark(it) !in done }
                    // Every event of a running session moves its updatedAt: read it once, then
                    // leave it to the live events (and the tail read when it is opened).
                    .filterNot { it.running && it.sessionId in prefetchedWhileRunning }
            if (plan.isEmpty()) return
            job = scope.launch { run(plan) }
        }
    }

    fun cancel() {
        synchronized(lock) {
            job?.cancel()
            job = null
        }
    }

    private suspend fun run(plan: List<PrefetchCandidate>) {
        for (candidate in plan) {
            if (deviceNetworkPath.isConstrained) return
            if (isWarm(candidate.sessionId, candidate.directory)) continue
            try {
                val fetchedAgainst = sessionCache.seedTranscriptFreshness(candidate.sessionId, candidate.directory)
                if (PrefetchPlan.isFresh(fetchedAgainst, candidate.updatedAtEpochMs)) {
                    synchronized(lock) { done += mark(candidate) }
                    continue
                }
                val finished =
                    syncCoordinator.runBackground {
                        val page = fetchFirstFrame(candidate.sessionId, candidate.directory.ifEmpty { null })
                        if (isWarm(candidate.sessionId, candidate.directory)) return@runBackground
                        if (page.messages.isNotEmpty()) {
                            val handle = sessionCache.openMessages(sessionId = candidate.sessionId, worktree = candidate.directory)
                            try {
                                handle.note(page.messages)
                                handle.flush()
                            } finally {
                                handle.close()
                            }
                        }
                        candidate.updatedAtEpochMs?.let { updated ->
                            sessionCache.rememberTranscriptFreshness(candidate.sessionId, candidate.directory, updated)
                        }
                    }
                // Preempted by Interactive work: the user is busy, stop here.
                if (!finished) return
                synchronized(lock) {
                    done += mark(candidate)
                    while (done.size > MAX_REMEMBERED) done.remove(done.first())
                    if (candidate.running) prefetchedWhileRunning += candidate.sessionId
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                // Identifiers only: a transport error's message can carry the request URL and path.
                DiagnosticLog.warning(
                    DiagnosticLogArea.Chat,
                    "prefetch failed session=${candidate.sessionId} error=${error::class.simpleName}",
                )
            }
        }
    }

    private fun mark(candidate: PrefetchCandidate): String = "${candidate.sessionId}|${candidate.updatedAtEpochMs}"

    private companion object {
        const val MAX_REMEMBERED = 256
    }
}

/**
 * A directory whose server instance is already running: on v1 its own instance lease is live; on
 * v2 every directory shares the one stream, so any is.
 */
fun dev.opencode.mobile.domain.event.LiveConnectionSnapshot.isHotForPrefetch(directory: String): Boolean {
    val instance =
        dev.opencode.mobile.domain.event.SseSubscribeTargets
            .Target(dev.opencode.mobile.domain.event.SseSubscribeTargets.V1_INSTANCE_EVENT, directory)
            .key
    return dev.opencode.mobile.domain.event.SseSubscribeTargets.V2_EVENT in liveTargets || instance in liveTargets
}
