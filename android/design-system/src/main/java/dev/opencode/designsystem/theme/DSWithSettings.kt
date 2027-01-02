package dev.opencode.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** Draws the [component] inside [content] with these [settings] in place of the style's, for one that is a part of another. */
@Composable
internal fun WithSettings(
    component: String,
    settings: Map<String, String>,
    dark: Boolean = DSTheme.isDark,
    content: @Composable () -> Unit,
) {
    val style = DSTheme.style
    val changed = remember(style, component, settings) { style.withSettings(mapOf(component to settings)) }
    DSTheme(changed, DSTheme.colorTheme.id, dark, content = content)
}
