package dev.opencode.mobile.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.TransactionTooLargeException
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import dev.opencode.mobile.R

/**
 * The one way the app writes to the system clipboard. Explicit copy actions call [copyText];
 * Compose's own copies (text selection, text fields) go through [GuardedClipboard], which
 * [ProvideGuardedClipboard] installs. Both apply [ClipboardWriteGuard] and tell the user when a
 * text is too long to copy, instead of crashing (#1223).
 */
object AppClipboard {
    /**
     * Copies [text] as plain text. Returns false when it was not copied; a text too long to copy
     * also shows a message saying so.
     */
    fun copyText(
        context: Context,
        label: String,
        text: CharSequence,
    ): Boolean {
        // Every Android device has a clipboard service; with none there is nothing to copy to.
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
        val result =
            ClipboardWriteGuard.write(text.length.toLong(), ::isClipSizeFailure) {
                clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            }
        if (result == ClipboardWriteResult.TooLarge) showTooLarge(context)
        return result == ClipboardWriteResult.Copied
    }

    internal fun showTooLarge(context: Context) {
        Toast.makeText(context, R.string.session_chat_copy_too_long, Toast.LENGTH_LONG).show()
    }
}

/** True for the failure `setPrimaryClip` throws when a clip does not fit one Binder call. */
internal fun isClipSizeFailure(error: RuntimeException): Boolean = error.hasCauseOfType(TransactionTooLargeException::class.java)

/** UTF-16 chars of text a clip carries: each item's text plus its HTML form, when it has one. */
internal fun ClipData.textChars(): Long {
    var chars = 0L
    for (index in 0 until itemCount) {
        val item = getItemAt(index)
        chars += item.text?.length ?: 0
        chars += item.htmlText?.length ?: 0
    }
    return chars
}

/**
 * A Compose [Clipboard] that writes through [ClipboardWriteGuard]. A clip that is too long is
 * not written, and [onTooLarge] runs instead. Reads go straight to [platform].
 */
internal class GuardedClipboard(
    val platform: Clipboard,
    private val onTooLarge: () -> Unit,
) : Clipboard {
    override val nativeClipboard: ClipboardManager
        get() = platform.nativeClipboard

    override suspend fun getClipEntry(): ClipEntry? = platform.getClipEntry()

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        val chars = clipEntry?.clipData?.textChars() ?: 0L
        val result = ClipboardWriteGuard.write(chars, ::isClipSizeFailure) { platform.setClipEntry(clipEntry) }
        if (result == ClipboardWriteResult.TooLarge) onTooLarge()
    }
}

/**
 * Makes [LocalClipboard] guarded for [content], so a Copy from a SelectionContainer or a text
 * field cannot crash the app with an oversized clip. Every Compose root re-provides the platform
 * clipboard, including a ComposeView that shares a parent composition (sheet overlays, dialogs,
 * popups), so call this at each root that hosts selectable or editable text.
 */
@Composable
fun ProvideGuardedClipboard(content: @Composable () -> Unit) {
    val current = LocalClipboard.current
    if (current is GuardedClipboard) {
        content()
        return
    }
    val context = LocalContext.current
    val guarded = remember(current, context) { GuardedClipboard(current) { AppClipboard.showTooLarge(context) } }
    CompositionLocalProvider(LocalClipboard provides guarded, content = content)
}
