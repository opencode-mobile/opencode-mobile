package dev.opencode.mobile.ui.files

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

/** A project file written to the device for one share or save. */
data class StagedProjectFile(
    val filename: String,
    val mimeType: String,
    /** FileProvider `content://` URI another app may read. */
    val contentUri: String,
)

/**
 * Holds at most one exported project file on the device: each [stage] replaces the previous file,
 * so nothing piles up. A share target reads the file after the chooser closes, so a share keeps
 * it until the next export or until the Files screen goes away; [release] deletes it.
 */
interface ProjectFileExportStaging {
    suspend fun stage(
        bytes: ByteArray,
        filename: String,
        mimeType: String,
    ): StagedProjectFile

    /** Copies the staged file to [destinationUri], a document the user picked. */
    suspend fun save(
        file: StagedProjectFile,
        destinationUri: String,
    )

    /** Deletes the staged file without waiting; safe after the caller's scope is gone. */
    fun release()
}

/** Writes to the cache's `shared-files/` FileProvider path (see `res/xml/file_paths.xml`). */
class CacheProjectFileExportStaging
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : ProjectFileExportStaging {
        private val directory: File get() = File(context.cacheDir, DIRECTORY)

        override suspend fun stage(
            bytes: ByteArray,
            filename: String,
            mimeType: String,
        ): StagedProjectFile =
            withContext(Dispatchers.IO) {
                directory.deleteRecursively()
                if (!directory.mkdirs() && !directory.isDirectory) throw IOException("Can't create the export directory")
                val file = File(directory, filename).apply { writeBytes(bytes) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                StagedProjectFile(filename = filename, mimeType = refinedMimeType(filename, mimeType), contentUri = uri.toString())
            }

        override suspend fun save(
            file: StagedProjectFile,
            destinationUri: String,
        ): Unit =
            withContext(Dispatchers.IO) {
                val output =
                    context.contentResolver.openOutputStream(Uri.parse(destinationUri))
                        ?: throw IOException("Can't open the destination")
                output.use { stream ->
                    File(directory, file.filename).inputStream().use { it.copyTo(stream) }
                }
            }

        override fun release() {
            releaseScope.launch { directory.deleteRecursively() }
        }

        private companion object {
            const val DIRECTORY = "shared-files"

            /** Release outlives the Screen Model that asks for it (onCleared cancels its scope). */
            val releaseScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

            /** The extension's type when the server sent only a generic one. */
            fun refinedMimeType(
                filename: String,
                mimeType: String,
            ): String {
                if (mimeType != FilesExportRules.GENERIC_MIME_TYPE && mimeType != FilesExportRules.TEXT_MIME_TYPE) return mimeType
                val extension = filename.substringAfterLast('.', "").lowercase()
                return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: mimeType
            }
        }
    }
