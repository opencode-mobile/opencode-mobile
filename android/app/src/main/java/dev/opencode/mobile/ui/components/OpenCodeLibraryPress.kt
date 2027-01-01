package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.draw.DSPressHook
import dev.opencode.designsystem.draw.LocalDSPressHook

/** What every control of the app has beside its press, for those whose parts no modifier from outside reaches. */
internal val OpenCodeLibraryPressHook = DSPressHook(before = { _, _ -> Modifier.openCodeLibraryControl() })

/**
 * The library's controls in [content] carry what every control of the app has beside its click, see [openCodeLibraryControl]. The
 * library draws the press, the mouse and the focus ring by itself.
 */
@Composable
internal fun OpenCodeLibraryPress(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDSPressHook provides OpenCodeLibraryPressHook, content = content)
}
