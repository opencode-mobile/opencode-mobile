package dev.opencode.designsystem.playground

import androidx.compose.runtime.saveable.listSaver
import dev.opencode.designsystem.spec.DSColorTheme
import dev.opencode.designsystem.spec.DSStyle

/** The theme each style was last shown in, by id. A style that is not in it starts in its first theme. */
internal data class ThemeMemory(
    private val themes: Map<String, String> = emptyMap(),
) {
    fun of(style: DSStyle): DSColorTheme = style.theme(themes[style.id])

    fun with(
        styleId: String,
        themeId: String?,
    ): ThemeMemory = if (themeId == null) this else ThemeMemory(themes + (styleId to themeId))

    companion object {
        val Saver =
            listSaver<ThemeMemory, String>({ memory -> memory.themes.flatMap { listOf(it.key, it.value) } }) { saved ->
                ThemeMemory(saved.chunked(2).associate { it[0] to it[1] })
            }
    }
}
