package dev.opencode.mobile.ui.files

import dev.opencode.mobile.domain.filesystem.ProjectFileContentDecoder
import dev.opencode.mobile.domain.filesystem.ProjectFileLimits

/** Where an exported project file goes. */
enum class FilesExportTarget {
    /** The system share sheet. */
    Share,

    /** A document the user picks on the device. */
    Save,
}

/** One-shot File Viewer work the screen does with platform services. */
sealed interface FilesViewerEffect {
    /** Put [text] on the clipboard and confirm. */
    data class CopyText(
        val text: String,
    ) : FilesViewerEffect

    /** Hand [file] to the share sheet or the save picker. */
    data class Export(
        val file: StagedProjectFile,
        val target: FilesExportTarget,
    ) : FilesViewerEffect
}

/** What the File Viewer can copy and export for the content it shows. Pure, shared with iOS. */
internal object FilesExportRules {
    const val GENERIC_MIME_TYPE = "application/octet-stream"
    const val TEXT_MIME_TYPE = "text/plain"

    /** The text Copy contents may put on the clipboard: the whole file, not past [ProjectFileLimits.COPY_BYTES]. */
    sealed interface Copy {
        data class Text(
            val text: String,
        ) : Copy

        /** A cut preview or a file past the clipboard limit; share or save it instead. */
        data object TooLarge : Copy
    }

    /** Copy contents applies to text files only. */
    fun canCopy(content: FilesViewerContent): Boolean = content is FilesViewerContent.Text

    fun copy(content: FilesViewerContent.Text): Copy =
        if (content.isTruncated || ProjectFileContentDecoder.utf8Length(content.source) > ProjectFileLimits.COPY_BYTES) {
            Copy.TooLarge
        } else {
            Copy.Text(content.source)
        }

    /** Share and Save apply once the file loaded, whatever it holds. */
    fun canExport(content: FilesViewerContent): Boolean = content !is FilesViewerContent.Loading && content !is FilesViewerContent.Failed

    /** Bytes already on the device that are the whole file; null when the server must send it. */
    fun localBytes(content: FilesViewerContent): Pair<ByteArray, String?>? =
        when (content) {
            is FilesViewerContent.Text -> if (content.isTruncated) null else content.source.encodeToByteArray() to TEXT_MIME_TYPE
            is FilesViewerContent.Image -> content.bytes to content.mimeType
            FilesViewerContent.Empty -> ByteArray(0) to null
            else -> null
        }

    /** True when the viewer already knows the file is past [ProjectFileLimits.DOWNLOAD_BYTES]. */
    fun knownTooLarge(content: FilesViewerContent): Boolean =
        content is FilesViewerContent.TooLarge && (content.byteCount ?: 0) > ProjectFileLimits.DOWNLOAD_BYTES

    /** The server's type without parameters, else text or generic bytes. */
    fun mimeType(
        serverType: String?,
        isText: Boolean,
    ): String {
        val base = serverType?.substringBefore(';')?.trim()?.lowercase()
        if (!base.isNullOrEmpty() && base.contains('/') && base != GENERIC_MIME_TYPE) return base
        return if (isText) TEXT_MIME_TYPE else GENERIC_MIME_TYPE
    }

    /**
     * The type Save to device asks the document picker for. Storage providers append the
     * type's usual extension when the name lacks it (`build.log` as `text/plain` becomes
     * `build.log.txt`), so a type whose extension differs from the file's falls back to
     * generic bytes, which keeps the name as is. [extensionForMimeType] is the platform lookup.
     */
    fun saveMimeType(
        mimeType: String,
        filename: String,
        extensionForMimeType: (String) -> String?,
    ): String {
        val extension = filename.substringAfterLast('.', "").lowercase()
        return if (extension.isNotEmpty() && extensionForMimeType(mimeType) == extension) mimeType else GENERIC_MIME_TYPE
    }

    /**
     * The file's own name, safe as one device file name: path separators and characters file
     * systems reject become `_`. Leading dots stay (`.env` keeps its name).
     */
    fun safeFilename(name: String): String {
        val cleaned =
            name
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[\\u0000-\\u001F:*?\"<>|]"), "_")
                .trim()
                .take(MAX_FILENAME_LENGTH)
        return if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") FALLBACK_FILENAME else cleaned
    }

    private const val MAX_FILENAME_LENGTH = 120
    private const val FALLBACK_FILENAME = "file"
}
