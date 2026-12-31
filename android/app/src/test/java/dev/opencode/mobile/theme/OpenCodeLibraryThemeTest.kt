package dev.opencode.mobile.theme

import dev.opencode.designsystem.spec.DSLibrary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The app and the library go by the same names. A theme the library does not know would silently be its first, Porcelain. */
class OpenCodeLibraryThemeTest {
    private val style =
        DSLibrary
            .parse { File("../design-system/src/main/assets/design-system/$it").readText() }
            .styles
            .single { it.id == LIBRARY_STYLE_ID }

    private val presets =
        Json
            .parseToJsonElement(File("src/main/assets/theme-presets/manifest.json").readText())
            .jsonArray
            .map {
                it.jsonObject
                    .getValue("id")
                    .jsonPrimitive.content
            }

    @Test
    fun everyPresetFindsItsLibraryTheme() {
        assertEquals(5, presets.size)
        assertEquals(presets, presets.map { style.theme(libraryThemeId(it)).id })
        assertEquals(presets.toSet(), style.themes.map { it.id }.toSet())
    }

    @Test
    fun porcelainFromCodeIsPorcelain() {
        // Before ThemeManager has read the files it holds the theme from code.
        assertEquals("porcelain", libraryThemeId(ThemeManager.FALLBACK_THEME_ID))
        assertEquals("porcelain", style.theme(libraryThemeId(ThemeManager.FALLBACK_THEME_ID)).id)
    }

    /** Whatever draws in a window of its own begins with the theme or takes the one of the page. */
    @Test
    fun onlyTheAppThemeAndARaisedSurfaceSetTheLibrarysTheme() {
        val callers =
            File("src/main/java")
                .walk()
                .filter { it.extension == "kt" }
                .filter { file -> file.readLines().any { "OpenCodeLibraryTheme(" in it && "fun OpenCodeLibraryTheme(" !in it } }
                .map { it.name }
                .toList()
        // The second is the raised surface, which sets it again with Material's tint.
        assertEquals(setOf("Theme.kt", "OpenCodeLibraryTheme.kt"), callers.toSet())
    }
}
