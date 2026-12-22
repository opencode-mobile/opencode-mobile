package dev.opencode.mobile.domain.session

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shares one read between callers (design 5.2). With nothing in flight, the first caller opens a
 * batch that collects for [collectMs]; everyone who calls before the read starts gets its answer.
 * A caller arriving while a read is in flight joins the single follow-up read, which starts as
 * soon as that read ends. No caller ever receives a response older than its own call: the read
 * it gets started after it called.
 *
 * Reads run in [scope], so one caller's cancellation does not fail the others.
 */
class CoalescedRead<T>(
    private val scope: CoroutineScope,
    private val collectMs: Long = SHARED_READ_COLLECT_MS,
    private val wait: suspend (Long) -> Unit = { delay(it) },
) {
    private val lock = Any()

    /** Callers waiting for a read that has not started (the collect window or the follow-up). */
    private var waiting: CompletableDeferred<T>? = null
    private var inFlight = false

    suspend fun read(fetch: suspend () -> T): T {
        var startCollect = false
        val batch =
            synchronized(lock) {
                waiting ?: CompletableDeferred<T>().also { created ->
                    waiting = created
                    // In flight: this becomes the follow-up, started when the read ends.
                    startCollect = !inFlight
                }
            }
        if (startCollect) {
            scope.launch {
                wait(collectMs)
                start(batch, fetch)
            }
        }
        return batch.await()
    }

    private suspend fun start(
        batch: CompletableDeferred<T>,
        fetch: suspend () -> T,
    ) {
        synchronized(lock) {
            if (waiting === batch) waiting = null
            inFlight = true
        }
        try {
            batch.complete(withContext(NonCancellable) { fetch() })
        } catch (error: Throwable) {
            batch.completeExceptionally(if (error is CancellationException) IllegalStateException(error) else error)
        } finally {
            val followUp =
                synchronized(lock) {
                    inFlight = false
                    waiting
                }
            // Callers that came during the read share one more, which starts after all of them.
            if (followUp != null) scope.launch { start(followUp, fetch) }
        }
    }

    companion object {
        const val SHARED_READ_COLLECT_MS = 10L
    }
}
