package dev.opencode.designsystem.components.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** Where a Button at the end of a List Item tells the row that it is there, or null anywhere else. */
internal val LocalDSRowButtons = staticCompositionLocalOf<DSRowButtons?> { null }

/** Counts the Buttons with a label, and the links, at the end of one row. */
internal class DSRowButtons {
    private var count by mutableIntStateOf(0)

    private var linkCount by mutableIntStateOf(0)

    val any get() = count > 0
    val links get() = linkCount > 0

    @Composable
    fun Note() =
        DisposableEffect(this) {
            count++
            onDispose { count-- }
        }

    @Composable
    fun NoteLink() =
        DisposableEffect(this) {
            linkCount++
            onDispose { linkCount-- }
        }
}
