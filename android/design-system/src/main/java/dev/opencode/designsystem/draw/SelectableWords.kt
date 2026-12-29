package dev.opencode.designsystem.draw

import android.content.ClipData
import android.text.SpannableStringBuilder
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard

/** Words that can be selected. What is copied is what was written, without the marks that hold a number together and in order. */
@Composable
internal fun SelectableWords(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val written = remember(clipboard) { WrittenWords(clipboard) }
    CompositionLocalProvider(LocalClipboard provides written) {
        SelectionContainer(modifier) {
            // A button that copies in here has the words as they are.
            CompositionLocalProvider(LocalClipboard provides clipboard, content = content)
        }
    }
}

private class WrittenWords(
    private val clipboard: Clipboard,
) : Clipboard by clipboard {
    override suspend fun setClipEntry(clipEntry: ClipEntry?) = clipboard.setClipEntry(clipEntry?.written())
}

private fun ClipEntry.written(): ClipEntry {
    val words = clipData.takeIf { it.itemCount == 1 }?.getItemAt(0)?.text ?: return this
    // What is selected may start or end inside the room of code, and then has only the space of it.
    val marks = marksIn(words) + listOf(0, words.lastIndex).filter { words.getOrNull(it) == NARROW_SPACE }
    if (marks.isEmpty()) return this
    val clean = SpannableStringBuilder(words)
    marks.sortedDescending().forEach { clean.delete(it, it + 1) }
    return ClipEntry(ClipData(clipData.description, ClipData.Item(clean)))
}
