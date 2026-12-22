package dev.opencode.mobile.domain.event

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope

/**
 * Runs the foreground stream on the test scheduler: its retry backoff, auth retry, recheck window,
 * connect budget, and idle timeout all pass in virtual time.
 */
internal fun TestScope.streamDispatcher(): TestDispatcher = StandardTestDispatcher(testScheduler)

/** The stream's clock, read from the test scheduler so it agrees with virtual delays. */
internal fun TestScope.streamClock(): () -> Long = { testScheduler.currentTime }

/**
 * A mock server whose handlers run on the test scheduler too. On its default IO dispatcher the
 * scheduler would see the stream idle mid-request and jump virtual time past its timeouts.
 */
internal fun TestScope.virtualMockClient(handler: MockRequestHandler): HttpClient {
    val dispatcher = streamDispatcher()
    return HttpClient(MockEngine) {
        engine {
            this.dispatcher = dispatcher
            addHandler(handler)
        }
    }
}
