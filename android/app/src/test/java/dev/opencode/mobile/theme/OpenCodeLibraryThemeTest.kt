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

    /** The roles of the style that are a token of the app. */
    private val roles =
        mapOf(
            "bg" to "background-base",
            "surface" to "surface-raised-base",
            "surfaceQuiet" to "surface-base",
            "surfaceInverse" to "text-strong",
            "text" to "text-strong",
            "textMuted" to "text-base",
            "textSubtle" to "text-weak",
            "textFaint" to "text-weaker",
            "textDisabled" to "text-weaker",
            "border" to "border-weak-base",
            "borderSoft" to "border-weaker-base",
            "glyphMuted" to "icon-base",
            "accent" to "interactive",
            "accentSoft" to "surface-interactive-weak",
            "accentText" to "interactive",
            "selection" to "text-strong",
            "primary" to "button-primary-base",
            "danger" to "error",
            "onDanger" to "surface-base",
            "success" to "success",
            "warning" to "warning",
            "info" to "info",
        ) + libraryMixedRoles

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

    /** A mix the app works out and the style file holds is a level apart where the two round it another way, so the app hands its own over. */
    @Test
    fun everyRoleHasTheAppsColour() {
        val wrong =
            presets.flatMap { id ->
                val theme = Json { ignoreUnknownKeys = true }.decodeFromString<OpenCodeTheme>(File("src/main/assets/theme-presets/$id.json").readText())
                listOf(false, true).flatMap { dark ->
                    val app = ThemeResolver.resolve(if (dark) theme.dark else theme.light, dark)
                    val library = style.theme(id).colors(dark)
                    roles.filter { (role, token) -> library[role] != ThemeResolver.parseHexColor(app[token]) }.keys.map { "$it in $id ${if (dark) "dark" else "light"}" }
                }
            }
        assertEquals(emptyList<String>(), wrong.filter { it.substringBefore(" ") !in libraryMixedRoles })
        assertEquals("handed over without need", libraryMixedRoles.keys, wrong.map { it.substringBefore(" ") }.toSet())
    }

    /** The words on a red button are the style's own on both platforms (#1426), and not the white Material has for them. */
    @Test
    fun theWordsOnRedAreNotReplaced() {
        val theme = File("src/main/java/dev/opencode/mobile/theme/OpenCodeLibraryTheme.kt").readText()
        assertEquals(false, "onDanger" in theme || "onError" in theme)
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
