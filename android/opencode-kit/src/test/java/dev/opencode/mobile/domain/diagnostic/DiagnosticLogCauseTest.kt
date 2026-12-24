package dev.opencode.mobile.domain.diagnostic

import dev.opencode.mobile.data.remote.WorktreeHttpException
import dev.opencode.mobile.domain.project.ServerProbeError
import dev.opencode.mobile.domain.push.PushRemoteException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.net.ConnectException

/** #1374: a cause names what failed, never the message, response body, path or host in it. */
class DiagnosticLogCauseTest {
    @Test
    fun summarizeUsesTheTypeAndLeavesTheMessageOut() {
        val summary = DiagnosticLogCause.summarize(ConnectException("Failed to connect to /192.0.2.4:4096"))
        assertEquals("cause=ConnectException", summary)
    }

    @Test
    fun summarizeWalksCauseChain() {
        val summary =
            DiagnosticLogCause.summarize(
                RuntimeException("GET https://example.com/session", ConnectException("Failed to connect to /192.0.2.4:4096")),
            )
        assertEquals("cause=RuntimeException <- ConnectException", summary)
    }

    @Test
    fun summarizeKeepsTheHttpStatusWithoutTheServerText() {
        assertEquals(
            "cause=ServerProbeError.Http: HTTP 503",
            DiagnosticLogCause.summarize(ServerProbeError.Http(503, "fatal: /Users/example/project")),
        )
        assertEquals(
            "cause=WorktreeHttpException: HTTP 409",
            DiagnosticLogCause.summarize(WorktreeHttpException(409, "fatal: /Users/example/project")),
        )
    }

    @Test
    fun summarizeKeepsTheStatusOfAKtorResponse() =
        runTest {
            val client =
                HttpClient(MockEngine { respond("fatal: /Users/example/project", HttpStatusCode.NotFound) }) { expectSuccess = true }
            val error = runCatching { client.get("https://example.com/file?path=/Users/example/project") }.exceptionOrNull()

            val summary = DiagnosticLogCause.summarize(error as ResponseException)

            assertEquals("cause=ClientRequestException: HTTP 404", summary)
        }

    @Test
    fun summarizeKeepsTheReasonOfAPushFailure() {
        assertEquals(
            "cause=PushRemoteException: Rejected HTTP 400",
            DiagnosticLogCause.summarize(PushRemoteException(PushRemoteException.Reason.Rejected, 400)),
        )
        assertEquals(
            "cause=PushRemoteException: Failed",
            DiagnosticLogCause.summarize(PushRemoteException(PushRemoteException.Reason.Failed)),
        )
    }

    @Test
    fun summarizeTellsNestedTypesApart() {
        assertEquals(
            "cause=ServerProbeError.Transport <- ConnectException",
            DiagnosticLogCause.summarize(ServerProbeError.Transport(ConnectException("refused"))),
        )
    }

    @Test
    fun summarizeStopsOnCauseCycles() {
        assertEquals("cause=DiagnosticLogCauseTest.CyclicException", DiagnosticLogCause.summarize(CyclicException()))
    }

    @Test
    fun appendToLeavesMessageAloneWithoutThrowable() {
        assertEquals("sendPromptAsync failed", DiagnosticLogCause.appendTo("sendPromptAsync failed", null))
    }

    @Test
    fun appendToAddsCauseSuffix() {
        val combined = DiagnosticLogCause.appendTo("sendPromptAsync failed", ConnectException("Failed to connect to /192.0.2.4:4096"))
        assertEquals("sendPromptAsync failed cause=ConnectException", combined)
        assertFalse(combined.contains("192.0.2.4"))
    }

    @Test
    fun appendToDoesNotDuplicateExistingSummary() {
        val throwable = ConnectException("Failed to connect")
        val once = DiagnosticLogCause.appendTo("sendPromptAsync failed", throwable)
        assertEquals(once, DiagnosticLogCause.appendTo(once, throwable))
    }

    private class CyclicException : RuntimeException("loop") {
        override val cause: Throwable
            get() = this
    }
}
