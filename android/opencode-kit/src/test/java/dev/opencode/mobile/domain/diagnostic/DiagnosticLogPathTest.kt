package dev.opencode.mobile.domain.diagnostic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** #1374: a directory is logged as a token that still tells which lines are about the same one. */
class DiagnosticLogPathTest {
    @Test
    fun theSameDirectoryKeepsItsToken() {
        val token = DiagnosticLogPath.token("/Users/example/project")

        assertTrue(token, Regex("dir-[0-9a-f]{8}").matches(token))
        assertEquals(token, DiagnosticLogPath.token(" /Users/example/project/ "))
        assertNotEquals(token, DiagnosticLogPath.token("/Users/example/other"))
    }

    @Test
    fun noDirectoryIsADash() {
        assertEquals("-", DiagnosticLogPath.token(null))
        assertEquals("-", DiagnosticLogPath.token(" "))
    }

    @Test
    fun tokensMatchAcrossRestartsButNotAcrossInstalls() {
        val directory = Files.createTempDirectory("diagnostic-log-salt").toFile()
        val file = File(directory, DiagnosticLogPathTokens.FILE_NAME)
        val first = DiagnosticLogPathTokens(file).token("/repo")

        assertEquals(first, DiagnosticLogPathTokens(file).token("/repo"))
        assertNotEquals(first, DiagnosticLogPathTokens(File(directory, "other")).token("/repo"))
        assertNotEquals(first, DiagnosticLogPathTokens(null).token("/repo"))
    }
}
