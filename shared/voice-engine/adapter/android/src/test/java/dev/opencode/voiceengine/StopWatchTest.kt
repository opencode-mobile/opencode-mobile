package dev.opencode.voiceengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class StopWatchTest {
    /** A server that accepts and then sends nothing: the client's read stalls as a model download's does. */
    @Test
    fun aStopEndsAReadStalledOnASilentConnection() {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            Socket(server.inetAddress, server.localPort).use { client ->
                server.accept().use {
                    // The read would otherwise wait out the download's 45 s read timeout.
                    client.soTimeout = 45_000
                    val stop = AtomicBoolean(false)
                    StopWatch(stopped = stop::get, everyMs = 20) { client.close() }.use {
                        // The stop comes while the read below is waiting; either way the read must end promptly.
                        Thread {
                            Thread.sleep(200)
                            stop.set(true)
                        }.start()
                        val started = System.nanoTime()
                        val failed = runCatching { client.getInputStream().read() }.exceptionOrNull()
                        val ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)

                        assertTrue("the read ends by failing, got $failed", failed is IOException)
                        assertTrue("the read ended after $ms ms", ms < 5_000)
                    }
                }
            }
        }
    }

    @Test
    fun aClosedWatchNeverStopsAnything() {
        val stops = AtomicInteger()
        val watch = StopWatch(stopped = { true }, everyMs = 60_000) { stops.incrementAndGet() }

        watch.close()
        watch.join(5_000)

        assertEquals(0, stops.get())
    }

    @Test
    fun itKeepsClosingUntilClosedSoALaterConnectionIsClosedToo() {
        val twice = CountDownLatch(2)
        StopWatch(stopped = { true }, everyMs = 10) { twice.countDown() }.use {
            assertTrue(twice.await(5, TimeUnit.SECONDS))
        }
    }
}
