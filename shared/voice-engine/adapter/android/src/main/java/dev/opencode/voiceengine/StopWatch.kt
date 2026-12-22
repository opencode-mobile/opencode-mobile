package dev.opencode.voiceengine

import java.io.Closeable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Asks a blocking transfer's stop check from its own thread every [everyMs] and runs [onStop] while it says true, so a
 * read stalled on a silent connection ends as soon as the caller stops it rather than at the read timeout. [onStop]
 * closes the connection; it runs again at each tick until [close], so a connection opened after the stop is closed too.
 */
internal class StopWatch(
    private val stopped: () -> Boolean,
    private val everyMs: Long = 250,
    private val onStop: () -> Unit,
) : Closeable {
    private val ended = CountDownLatch(1)
    private val thread =
        Thread({
            try {
                while (!ended.await(everyMs, TimeUnit.MILLISECONDS)) {
                    if (stopped()) onStop()
                }
            } catch (_: InterruptedException) {
                // Ended with the process; nothing to stop.
            }
        }, "Model download stop watch").apply {
            isDaemon = true
            start()
        }

    override fun close() {
        ended.countDown()
    }

    /** For tests: waits until the watch thread has ended. */
    internal fun join(ms: Long) = thread.join(ms)
}
