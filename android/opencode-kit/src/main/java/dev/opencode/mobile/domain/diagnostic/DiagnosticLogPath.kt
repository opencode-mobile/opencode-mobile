package dev.opencode.mobile.domain.diagnostic

import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

/** Stands in for a directory in the diagnostic log, so lines about the same one can be matched. */
object DiagnosticLogPath {
    /** `dir-1a2b3c4d`, the same for the same [path] on this install; `-` without one. */
    fun token(path: String?): String {
        val trimmed = path?.trim().orEmpty()
        if (trimmed.isEmpty()) return "-"
        return DiagnosticLogBuffer.shared.pathTokens.token(trimmed.trimEnd('/').ifEmpty { "/" })
    }
}

/**
 * A short hash salted per install, so a guessed path cannot be checked against an exported log.
 * The salt lives next to the log in [saltFile]; without a readable one it lasts for the process.
 */
internal class DiagnosticLogPathTokens(
    private val saltFile: File?,
) {
    private val salt: ByteArray by lazy {
        val stored = saltFile?.takeIf(File::exists)?.let { runCatching { it.readBytes() }.getOrNull() }
        if (stored?.size == SALT_BYTES) {
            stored
        } else {
            ByteArray(SALT_BYTES).also { fresh ->
                SecureRandom().nextBytes(fresh)
                // Best effort, and it cannot log: tokens then only match until the app restarts.
                runCatching {
                    saltFile?.parentFile?.mkdirs()
                    saltFile?.writeBytes(fresh)
                }
            }
        }
    }

    fun token(path: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(salt + path.toByteArray(Charsets.UTF_8))
        return "dir-" + digest.take(TOKEN_BYTES).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val FILE_NAME = "diagnostic-log-salt"
        private const val SALT_BYTES = 16
        private const val TOKEN_BYTES = 4
    }
}
