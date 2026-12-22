package dev.opencode.mobile.ui.files

import dev.opencode.mobile.domain.filesystem.ProjectFileLimits
import dev.opencode.mobile.ui.components.OpenCodeCodeLine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilesExportRulesTest {
    private fun text(
        source: String,
        isTruncated: Boolean = false,
    ) = FilesViewerContent.Text(listOf(OpenCodeCodeLine(source)), source, "Text", isTruncated)

    @Test
    fun copy_wholeTextUpToTheLimit_isTheSource() {
        val atLimit = "é".repeat(ProjectFileLimits.COPY_BYTES / 2)

        assertEquals(FilesExportRules.Copy.Text(atLimit), FilesExportRules.copy(text(atLimit)))
        assertEquals(FilesExportRules.Copy.TooLarge, FilesExportRules.copy(text(atLimit + "a")))
        assertEquals(FilesExportRules.Copy.TooLarge, FilesExportRules.copy(text("short", isTruncated = true)))
    }

    @Test
    fun availability_copyForTextOnly_exportOnceLoaded() {
        assertTrue(FilesExportRules.canCopy(text("a")))
        assertFalse(FilesExportRules.canCopy(FilesViewerContent.Image(byteArrayOf(1), "image/png")))
        assertFalse(FilesExportRules.canCopy(FilesViewerContent.Empty))

        assertTrue(FilesExportRules.canExport(FilesViewerContent.Binary(null)))
        assertTrue(FilesExportRules.canExport(FilesViewerContent.TooLarge(null)))
        assertTrue(FilesExportRules.canExport(FilesViewerContent.Empty))
        assertFalse(FilesExportRules.canExport(FilesViewerContent.Loading))
        assertFalse(
            FilesExportRules.canExport(
                FilesViewerContent.Failed(
                    dev.opencode.mobile.domain.text.UiText
                        .verbatim("x"),
                ),
            ),
        )
    }

    @Test
    fun localBytes_onlyWhenTheViewerHoldsTheWholeFile() {
        assertArrayEquals("héllo".encodeToByteArray(), FilesExportRules.localBytes(text("héllo"))!!.first)
        assertNull(FilesExportRules.localBytes(text("cut", isTruncated = true)))
        assertNull(FilesExportRules.localBytes(FilesViewerContent.Binary("application/pdf")))
        assertNull(FilesExportRules.localBytes(FilesViewerContent.TooLarge(10)))
        assertEquals(0, FilesExportRules.localBytes(FilesViewerContent.Empty)!!.first.size)
    }

    @Test
    fun knownTooLarge_onlyPastTheDownloadCap() {
        assertTrue(FilesExportRules.knownTooLarge(FilesViewerContent.TooLarge(ProjectFileLimits.DOWNLOAD_BYTES + 1L)))
        assertFalse(FilesExportRules.knownTooLarge(FilesViewerContent.TooLarge(12_000_000)))
        assertFalse(FilesExportRules.knownTooLarge(FilesViewerContent.TooLarge(null)))
    }

    @Test
    fun mimeType_prefersTheServerTypeOverGenericBytes() {
        assertEquals("application/pdf", FilesExportRules.mimeType("application/pdf; q=1", isText = false))
        assertEquals("text/plain", FilesExportRules.mimeType("application/octet-stream", isText = true))
        assertEquals("application/octet-stream", FilesExportRules.mimeType(null, isText = false))
        assertEquals("text/plain", FilesExportRules.mimeType("", isText = true))
    }

    @Test
    fun saveMimeType_keepsTheFileNameWhenTheTypeWouldAddAnExtension() {
        val extensions = mapOf("text/plain" to "txt", "image/png" to "png", "text/markdown" to "md")

        assertEquals("application/octet-stream", FilesExportRules.saveMimeType("text/plain", "build.log", extensions::get))
        assertEquals("text/plain", FilesExportRules.saveMimeType("text/plain", "notes.txt", extensions::get))
        assertEquals("image/png", FilesExportRules.saveMimeType("image/png", "logo.PNG", extensions::get))
        assertEquals("text/markdown", FilesExportRules.saveMimeType("text/markdown", "NOTES.md", extensions::get))
        assertEquals("application/octet-stream", FilesExportRules.saveMimeType("text/plain", "Makefile", extensions::get))
    }

    @Test
    fun safeFilename_keepsTheNameAndReplacesUnsafeCharacters() {
        assertEquals("README.md", FilesExportRules.safeFilename("README.md"))
        assertEquals(".env", FilesExportRules.safeFilename(".env"))
        assertEquals("Ünïcode name.txt", FilesExportRules.safeFilename("Ünïcode name.txt"))
        assertEquals("a_b_c.txt", FilesExportRules.safeFilename("a:b?c.txt"))
        assertEquals("file", FilesExportRules.safeFilename(".."))
        assertEquals("file", FilesExportRules.safeFilename("   "))
        assertEquals(120, FilesExportRules.safeFilename("x".repeat(300)).length)
    }
}
