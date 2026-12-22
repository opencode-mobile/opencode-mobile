package dev.opencode.mobile.domain.sync

/**
 * Per-key confirmation on a logical clock, so no wall time is involved.
 *
 * `seq` increments on every lease transition and every load start. Each live target keeps the
 * `seq` it went live at; each key keeps the start `seq` of its last successful load. A key is
 * confirmed when that load started after its covering lease went live (and the lease has stayed
 * live since: a drop clears the target, a return gives it a newer `seq`). An unconfirmed key gets
 * at most one confirm read per `(key, liveSinceSeq)`, so confirms never loop.
 *
 * Not thread-safe: the coordinator calls it under its lock.
 */
internal class LeaseCoverage<K : Any> {
    data class Change(
        val wentLive: Set<String>,
        val dropped: Set<String>,
    ) {
        val isEmpty: Boolean get() = wentLive.isEmpty() && dropped.isEmpty()
    }

    private var seq = 0L
    private val liveSince = HashMap<String, Long>()
    private val lastLoadStart = HashMap<K, Long>()
    private val confirmIssuedFor = HashMap<K, Long>()

    /** Applies the live lease set; each target that went live or dropped is one transition. */
    fun updateLive(live: Collection<String>): Change {
        val now = live.toSet()
        val dropped = liveSince.keys.filter { it !in now }.toSet()
        dropped.forEach { target ->
            seq += 1
            liveSince.remove(target)
        }
        val wentLive = now.filter { it !in liveSince }.toSet()
        wentLive.forEach { target ->
            seq += 1
            liveSince[target] = seq
        }
        return Change(wentLive = wentLive, dropped = dropped)
    }

    /** The live targets as last applied by [updateLive]. */
    fun liveTargets(): Set<String> = liveSince.keys.toSet()

    fun isLive(target: String?): Boolean = target != null && target in liveSince

    fun liveSince(target: String?): Long? = target?.let(liveSince::get)

    /** Stamps a load start; pass the result to [recordSuccess]. */
    fun beginLoad(): Long {
        seq += 1
        return seq
    }

    fun recordSuccess(
        key: K,
        startSeq: Long,
    ) {
        lastLoadStart[key] = maxOf(lastLoadStart[key] ?: Long.MIN_VALUE, startSeq)
    }

    fun hasLoaded(key: K): Boolean = key in lastLoadStart

    fun isConfirmed(
        key: K,
        target: String?,
    ): Boolean {
        val since = liveSince(target) ?: return false
        val started = lastLoadStart[key] ?: return false
        return started > since
    }

    /** A loaded key whose lease is live but went live after the load started, and no confirm was issued yet. */
    fun needsConfirm(
        key: K,
        target: String?,
    ): Boolean {
        val since = liveSince(target) ?: return false
        if (!hasLoaded(key) || isConfirmed(key, target)) return false
        return confirmIssuedFor[key] != since
    }

    /** Records the confirm read for the current `(key, liveSinceSeq)`. */
    fun markConfirmIssued(
        key: K,
        target: String?,
    ) {
        val since = liveSince(target) ?: return
        confirmIssuedFor[key] = since
    }

    /** Forgets [key]'s loads, so it is unconfirmed until a load starts under a live lease. */
    fun unconfirm(key: K) {
        lastLoadStart.remove(key)
        confirmIssuedFor.remove(key)
    }

    fun forget(key: K) = unconfirm(key)

    fun reset() {
        liveSince.clear()
        lastLoadStart.clear()
        confirmIssuedFor.clear()
    }
}
