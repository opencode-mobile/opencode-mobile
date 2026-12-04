package dev.opencode.mobile.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TerminalWebPageTest {
    @Test
    fun androidHostPinsViewportAndKeepsImeTextareaOnscreen() {
        val html = terminalWebIndexHtml()
        assertTrue(html.contains("html.android"))
        assertTrue(html.contains("position: fixed"))
        assertTrue(html.contains("left: 0 !important"))
        assertTrue(html.contains("if (window.AndroidTerminal) document.documentElement.classList.add(\"android\")"))
        assertTrue(html.contains("window.visualViewport && !window.AndroidTerminal"))
    }

    @Test
    fun parseTerminalBackgroundColorReadsRgbHex() {
        assertEquals(0xFF1A1A1A.toInt(), parseTerminalBackgroundColor("#1A1A1A"))
        assertEquals(0xFF000000.toInt(), parseTerminalBackgroundColor("not-a-color"))
    }

    @Test
    fun terminalLinkOpensOnlyHttpUrlsWithAHost() {
        assertEquals("https://example.com/login?code=1", terminalLinkOrNull("https://example.com/login?code=1"))
        assertEquals("http://192.0.2.1:4096/", terminalLinkOrNull("http://192.0.2.1:4096/"))
        assertNull(terminalLinkOrNull("javascript:alert(1)"))
        assertNull(terminalLinkOrNull("file:///etc/passwd"))
        assertNull(terminalLinkOrNull("intent://example.com#Intent;end"))
        assertNull(terminalLinkOrNull("https://"))
        assertNull(terminalLinkOrNull("not a url"))
    }

    @Test
    fun jsStringResultDecodesQuotedText() {
        assertEquals("line 1\nline \"2\"", decodeJsStringResult("\"line 1\\nline \\\"2\\\"\""))
        assertEquals("", decodeJsStringResult("null"))
        assertEquals("", decodeJsStringResult(null))
    }

    @Test
    fun pageTurnsTapsOnUrlsIntoLinkMessages() {
        val html = terminalWebIndexHtml()
        assertTrue(html.contains("<script src=\"terminal-links.js\"></script>"))
        assertTrue(html.contains("post({ type: \"link\", url: url })"))
        assertTrue(html.contains("window.terminalText = function"))
    }

    @Test
    fun pagePastesThroughXtermSoNewlinesAndBracketedPasteAreHandled() {
        val html = terminalWebIndexHtml()
        assertTrue(html.contains("window.terminalPaste = function"))
        assertTrue(html.contains("term.paste(text)"))
    }

    private fun terminalWebIndexHtml(): String {
        val candidates =
            listOf(
                File("src/main/assets/terminal/index.html"),
                File("android/app/src/main/assets/terminal/index.html"),
            )
        val file = candidates.firstOrNull { it.isFile } ?: error("terminal index.html not found")
        return file.readText()
    }
}
