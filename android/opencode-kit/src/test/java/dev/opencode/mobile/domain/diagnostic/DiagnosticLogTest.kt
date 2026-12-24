package dev.opencode.mobile.domain.diagnostic

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ConnectException

class DiagnosticLogTest {
    @Test
    fun errorBuffersCauseChain() {
        DiagnosticLogBuffer.resetSharedForTests()
        try {
            DiagnosticLog.error(
                DiagnosticLogArea.Chat,
                "sendPromptAsync failed",
                RuntimeException("Transport", ConnectException("Failed to connect to /10.0.0.1:4096")),
            )
            val message =
                DiagnosticLogBuffer.shared
                    .snapshot()
                    .entries
                    .single()
                    .message
            assertEquals("sendPromptAsync failed cause=RuntimeException <- ConnectException", message)
        } finally {
            DiagnosticLogBuffer.resetSharedForTests()
        }
    }

    @Test
    fun errorLeavesTheCauseMessageOut() {
        DiagnosticLogBuffer.resetSharedForTests()
        try {
            DiagnosticLog.error(
                DiagnosticLogArea.Connection,
                "probe failed",
                RuntimeException("password=super-secret"),
            )
            val message =
                DiagnosticLogBuffer.shared
                    .snapshot()
                    .entries
                    .single()
                    .message
            assertEquals("probe failed cause=RuntimeException", message)
        } finally {
            DiagnosticLogBuffer.resetSharedForTests()
        }
    }

    @Test
    fun infoStoresTheRedactedLine() {
        DiagnosticLogBuffer.resetSharedForTests()
        try {
            DiagnosticLog.info(DiagnosticLogArea.Connection, "probe password=leaked-value status=200")
            val message =
                DiagnosticLogBuffer.shared
                    .snapshot()
                    .entries
                    .single()
                    .message
            assertEquals("probe password=[REDACTED] status=200", message)
        } finally {
            DiagnosticLogBuffer.resetSharedForTests()
        }
    }
}
