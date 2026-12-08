package dev.opencode.mobile.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Hosts a `BasicTextField(value, onValueChange)` so that a Cut the clipboard refuses as too long
 * leaves the text in place (#1223).
 *
 * Compose's Cut deletes the selection through `onValueChange` first and writes the clip after,
 * in the same main-thread turn (Foundation 1.13 `TextFieldSelectionManager.cut`), so the
 * clipboard cannot stop the delete. Instead [content] gets an `onValueChange` that records each
 * change; when the guarded clipboard refuses exactly the text the last change removed, the field
 * gets its value from before that change back through [onValueChange], with the selection.
 */
@Composable
fun CutGuardedTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    content: @Composable (onValueChange: (TextFieldValue) -> Unit) -> Unit,
) {
    // The value this field shows: until it recomposes after a change, the value before it.
    val shown = rememberUpdatedState(value)
    val latestOnValueChange = rememberUpdatedState(onValueChange)
    val tracker = remember { TextFieldCutTracker() }
    val recordingOnValueChange: (TextFieldValue) -> Unit =
        remember {
            { next ->
                tracker.record(before = shown.value, after = next)
                latestOnValueChange.value(next)
            }
        }
    ProvideGuardedClipboard(
        onRefused = { refused -> tracker.valueToRestore(refused)?.let { latestOnValueChange.value(it) } },
    ) {
        content(recordingOnValueChange)
    }
}

/** Remembers a text field's last change, to undo it when it was a Cut the clipboard refused. */
internal class TextFieldCutTracker {
    private var before: TextFieldValue? = null
    private var after: TextFieldValue? = null

    fun record(
        before: TextFieldValue,
        after: TextFieldValue,
    ) {
        this.before = before
        this.after = after
    }

    /** The value to put back after the clipboard refused [refused], or null; forgets the change. */
    fun valueToRestore(refused: CharSequence?): TextFieldValue? {
        val restore = valueBeforeRefusedCut(before ?: return null, after ?: return null, refused)
        before = null
        after = null
        return restore
    }
}

/**
 * [before] when the change from [before] to [after] was a Cut of [refused]: [before] had [refused]
 * selected, and [after] is [before] with that selection removed and the caret where it started.
 * Null for any other change, such as a Copy, typing, or a Cut of different text.
 */
internal fun valueBeforeRefusedCut(
    before: TextFieldValue,
    after: TextFieldValue,
    refused: CharSequence?,
): TextFieldValue? {
    if (refused == null || before.selection.collapsed) return null
    val start = before.selection.min
    val end = before.selection.max
    if (before.text.substring(start, end) != refused.toString()) return null
    val cutText = before.text.removeRange(start, end)
    val caretAtCut = after.selection.collapsed && after.selection.start == start
    return if (after.text == cutText && caretAtCut) before else null
}
