package dev.opencode.mobile.network

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CancellationTest {
    @Test
    fun cancelledCallsAreCancellations() {
        assertTrue(isCancellation(CancellationException("Parent job is Completed")))
        assertTrue(isCancellation(IOException("Canceled")))
        assertTrue(isCancellation(IllegalStateException("wrapped", IOException("Canceled"))))
        assertFalse(isCancellation(IOException("Connection reset")))
        assertFalse(isCancellation(IllegalStateException("boom")))
    }

    @Test
    fun ktorFailureLinesForCancelledCallsSayCancelled() {
        assertEquals(
            "REQUEST http://example.com/permission cancelled",
            ApiLogLines.describe(
                "REQUEST http://example.com/permission failed with exception: " +
                    "kotlinx.coroutines.JobCancellationException: Parent job is Completed; job=JobImpl{Completed}",
            ),
        )
        assertEquals(
            "REQUEST http://example.com/global/health cancelled",
            ApiLogLines.describe("REQUEST http://example.com/global/health failed with exception: java.io.IOException: Canceled"),
        )
        val failure = "REQUEST http://example.com/question failed with exception: java.net.ConnectException: refused"
        assertEquals(failure, ApiLogLines.describe(failure))
        assertEquals("RESPONSE: 200 OK", ApiLogLines.describe("RESPONSE: 200 OK"))
    }
}
