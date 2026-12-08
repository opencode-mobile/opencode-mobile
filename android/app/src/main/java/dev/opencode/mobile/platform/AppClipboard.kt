package dev.opencode.mobile.platform

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.TransactionTooLargeException
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.AndroidClipboard
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.nativeClipboardManager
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
     * also shows a message saying so. [label] is the clip's description for clipboard UIs that
     * show one; pass a localized title when the screen has one.
     */
    fun copyText(
        context: Context,
        text: CharSequence,
        label: CharSequence = "",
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

    /** Tells the user a text was too long to copy. Safe from any thread. */
    internal fun showTooLarge(context: Context) {
        onMainThread { Toast.makeText(context, R.string.session_chat_copy_too_long, Toast.LENGTH_LONG).show() }
    }
}

/**
 * Runs [block] now on the main thread, or posts it there from any other thread. A Toast or a
 * Compose state write must not run on a background thread, and a [Clipboard] caller may be one.
 */
internal fun onMainThread(block: () -> Unit) {
    val main = Looper.getMainLooper()
    if (Looper.myLooper() == main) block() else Handler(main).post(block)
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
 * not written, and [onRefused] runs instead with the clip's text, on the main thread. Reads go
 * straight to [platform].
 *
 * It is an [AndroidClipboard] because Foundation reads the platform clipboard through
 * `Clipboard.nativeClipboardManager` (to decide whether a text field offers Paste), and that
 * throws for any other [Clipboard]. Compose marks the interface `@VisibleForTesting`, but it is the
 * only way to hand Foundation a wrapped clipboard, hence the lint suppression.
 */
@SuppressLint("VisibleForTests")
internal class GuardedClipboard(
    val platform: Clipboard,
    private val onRefused: (text: CharSequence?) -> Unit,
) : AndroidClipboard {
    override val clipboardManager: ClipboardManager
        get() = platform.nativeClipboardManager

    override suspend fun getClipEntry(): ClipEntry? = platform.getClipEntry()

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        val clipData = clipEntry?.clipData
        val chars = clipData?.textChars() ?: 0L
        val result = ClipboardWriteGuard.write(chars, ::isClipSizeFailure) { platform.setClipEntry(clipEntry) }
        if (result == ClipboardWriteResult.TooLarge) {
            val text = clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
            onMainThread { onRefused(text) }
        }
    }
}

/**
 * Makes [LocalClipboard] guarded for [content], so a Copy or Cut from a SelectionContainer or a
 * text field cannot crash the app with an oversized clip. Every Compose root re-provides the
 * platform clipboard, including a ComposeView that shares a parent composition (sheet overlays,
 * dialogs, popups), so call this at each root that hosts selectable or editable text.
 *
 * [onRefused] also runs, after the user is told, when a clip from [content] is refused; a text
 * field uses it to undo a Cut (see [CutGuardedTextField]).
 */
@Composable
fun ProvideGuardedClipboard(
    onRefused: ((text: CharSequence?) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val current = LocalClipboard.current
    if (current is GuardedClipboard && onRefused == null) {
        content()
        return
    }
    val platform = (current as? GuardedClipboard)?.platform ?: current
    val context = LocalContext.current
    val latestOnRefused = rememberUpdatedState(onRefused)
    val guarded =
        remember(platform, context) {
            GuardedClipboard(platform) { text ->
                AppClipboard.showTooLarge(context)
                latestOnRefused.value?.invoke(text)
            }
        }
    CompositionLocalProvider(LocalClipboard provides guarded, content = content)
}
