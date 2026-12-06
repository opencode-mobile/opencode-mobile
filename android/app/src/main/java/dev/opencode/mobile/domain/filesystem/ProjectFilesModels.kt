package dev.opencode.mobile.domain.filesystem

import dev.opencode.mobile.domain.text.UiText
import java.net.URLEncoder

/** What the File Viewer can show for one file. */
sealed interface ProjectFileContent {
    data class Text(
        val text: String,
        val isTruncated: Boolean = false,
        /** Full UTF-8 size when the server reported or sent it. */
        val totalBytes: Long? = null,
    ) : ProjectFileContent

    class Image(
        val bytes: ByteArray,
        val mimeType: String?,
    ) : ProjectFileContent {
        override fun equals(other: Any?): Boolean = other is Image && other.mimeType == mimeType && other.bytes.contentEquals(bytes)

        override fun hashCode(): Int = 31 * bytes.contentHashCode() + (mimeType?.hashCode() ?: 0)

        override fun toString(): String = "Image(bytes=${bytes.size}, mimeType=$mimeType)"
    }

    data class Binary(
        val mimeType: String? = null,
        val byteCount: Long? = null,
    ) : ProjectFileContent

    data object Empty : ProjectFileContent

    /** Past a read cap (v1 body or image preview); [byteCount] is the file size when known. */
    data class TooLarge(
        val byteCount: Long? = null,
    ) : ProjectFileContent
}

/** A whole project file read for sharing or saving to the device. */
sealed interface ProjectFileDownload {
    class File(
        val bytes: ByteArray,
        /** The server's type, when it sent one. */
        val mimeType: String?,
    ) : ProjectFileDownload {
        override fun equals(other: Any?): Boolean = other is File && other.mimeType == mimeType && other.bytes.contentEquals(bytes)

        override fun hashCode(): Int = 31 * bytes.contentHashCode() + (mimeType?.hashCode() ?: 0)

        override fun toString(): String = "File(bytes=${bytes.size}, mimeType=$mimeType)"
    }

    /** Past [ProjectFileLimits.DOWNLOAD_BYTES]; [byteCount] is the file size when known. */
    data class TooLarge(
        val byteCount: Long? = null,
    ) : ProjectFileDownload

    /** The server does not send this file's bytes (v1 answers non-image binaries without content). */
    data object Unavailable : ProjectFileDownload
}

/** A File Browser request that failed (HTTP error, transport, or undecodable body). */
class ProjectFilesException(
    message: String,
    /** One-line reason for the user, such as the HTTP status. */
    val detail: UiText,
    cause: Throwable? = null,
) : Exception(message, cause) {
    /** A detail that is already user-facing text, shown as is. */
    constructor(
        message: String,
        detail: String,
        cause: Throwable? = null,
    ) : this(message, UiText.verbatim(detail), cause)
}

object ProjectFileLimits {
    /** Text preview cap; larger files show the first 1 MiB. */
    const val TEXT_PREVIEW_BYTES: Int = 1024 * 1024

    /** Images above this show as too large to preview. */
    const val IMAGE_PREVIEW_BYTES: Int = 10 * 1024 * 1024

    /** v1 reads stop past this body size (the server has no cap) and show as too large to preview. */
    const val V1_BODY_BYTES: Int = 16 * 1024 * 1024

    /** A NUL byte in this prefix marks a v2 file as binary. */
    const val BINARY_SNIFF_BYTES: Int = 8 * 1024

    /** Largest file the viewer shares or saves to the device (25 MB, as the message says); bigger files are refused with the reason. */
    const val DOWNLOAD_BYTES: Int = 25_000_000

    /** v1 download body cap: base64 grows a file by a third, plus the JSON around it. */
    const val V1_DOWNLOAD_BODY_BYTES: Int = DOWNLOAD_BYTES / 3 * 4 + 64 * 1024

    /** Largest text Copy contents puts on the clipboard (UTF-8 bytes); Android's clipboard fails past about 1 MB of UTF-16. */
    const val COPY_BYTES: Int = 256 * 1024

    const val FIND_LIMIT: Int = 50
}

/**
 * `file://` URL for a project file on the connected server. The worktree is a server path,
 * so this joins with `/` and does not touch the device filesystem.
 */
object ProjectFileReference {
    fun filename(relativePath: String): String {
        val trimmed = relativePath.trim().trim('/')
        val name = trimmed.substringAfterLast('/')
        return name.ifEmpty { trimmed }
    }

    fun url(
        worktree: String,
        relativePath: String,
    ): String {
        val base = worktree.trim().trimEnd('/')
        val relative = relativePath.trim().replace('\\', '/').trim('/')
        val absolute =
            when {
                base.isEmpty() -> "/$relative"
                relative.isEmpty() -> base
                else -> "$base/$relative"
            }
        val encoded =
            absolute.split('/').joinToString("/") { segment ->
                if (segment.isEmpty()) "" else URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
            }
        return "file://$encoded"
    }
}
