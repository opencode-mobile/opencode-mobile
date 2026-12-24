package dev.opencode.mobile.domain.event

import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogPath
import dev.opencode.mobile.domain.feedback.FeedbackLogRedactor
import org.junit.Assert.assertEquals
import org.junit.Test

class SseSubscribeTargetsTest {
    @Test
    fun v2_isApiEventOnly() {
        val targets =
            SseSubscribeTargets.forProtocol(
                ServerProtocol.V2,
                directories = listOf("/tmp/a", "/tmp/b"),
            )
        assertEquals(listOf(SseSubscribeTargets.Target("api/event")), targets)
    }

    @Test
    fun v1_isGlobalPlusDistinctInstanceDirectories() {
        val targets =
            SseSubscribeTargets.forProtocol(
                ServerProtocol.V1,
                directories = listOf("/tmp/a", " /tmp/a ", "", "/tmp/b"),
            )
        assertEquals(
            listOf(
                SseSubscribeTargets.Target("global/event"),
                SseSubscribeTargets.Target("event", "/tmp/a"),
                SseSubscribeTargets.Target("event", "/tmp/b"),
            ),
            targets,
        )
    }

    /** #1374: the log tells targets apart without naming the directory. */
    @Test
    fun logKeyCarriesATokenInsteadOfTheDirectory() {
        val target = SseSubscribeTargets.Target(SseSubscribeTargets.V1_INSTANCE_EVENT, "/Users/example/project")
        val logKey = "event:${DiagnosticLogPath.token("/Users/example/project")}"

        assertEquals(logKey, target.logKey)
        assertEquals("api/event", SseSubscribeTargets.Target(SseSubscribeTargets.V2_EVENT).logKey)
        // The export's address masking leaves the token readable.
        assertEquals("target=$logKey end", FeedbackLogRedactor.redact("target=$logKey end"))
    }
}
