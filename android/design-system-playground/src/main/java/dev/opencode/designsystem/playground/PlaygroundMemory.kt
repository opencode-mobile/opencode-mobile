package dev.opencode.designsystem.playground

import android.content.Context
import androidx.core.content.edit
import dev.opencode.designsystem.playground.tool.BubblePlace
import dev.opencode.designsystem.spec.DSLibrary

/** What the playground was left with, for the next start. */
internal data class Left(
    val style: String? = null,
    val themes: ThemeMemory = ThemeMemory(),
    val group: String? = null,
    val bubble: BubblePlace = BubblePlace(),
)

/** Keeps [Left] across restarts. */
internal class PlaygroundMemory(
    context: Context,
) {
    private val file = context.getSharedPreferences("playground", Context.MODE_PRIVATE)

    fun read(): Left {
        val themes =
            file.all
                .filterKeys { it.startsWith(THEME) }
                .entries
                .associate { it.key.removePrefix(THEME) to it.value.toString() }
        val first = BubblePlace()
        val bubble = BubblePlace(file.getBoolean(BUBBLE_AT_END, first.atEnd), file.getFloat(BUBBLE_SHARE, first.share))
        return Left(file.getString(STYLE, null), ThemeMemory(themes), file.getString(GROUP, null), bubble)
    }

    fun write(left: Left) =
        file.edit {
            putString(STYLE, left.style)
            putString(GROUP, left.group)
            putBoolean(BUBBLE_AT_END, left.bubble.atEnd)
            putFloat(BUBBLE_SHARE, left.bubble.share)
            left.themes.themes.forEach { (style, theme) -> putString(THEME + style, theme) }
        }

    private companion object {
        const val STYLE = "style"
        const val GROUP = "group"
        const val THEME = "theme."
        const val BUBBLE_AT_END = "bubble.atEnd"
        const val BUBBLE_SHARE = "bubble.share"
    }
}

/**
 * Where the playground starts, from the launch [extras] and what it was [left] with. A page that names a screen or a group decides the
 * group. A named group decides the style too, unless a style is named. A screen that only the web draws opens its group.
 */
internal fun playgroundStart(
    library: DSLibrary,
    screens: ScreenFile,
    left: Left,
    bare: Boolean,
    extras: (String) -> String?,
): PlaygroundStart {
    val route = extras("page").orEmpty()
    val page = PlaygroundPage.parse(route)
    val screen = (page as? PlaygroundPage.Screen)?.let { screens.screen(it.id.substringBefore(':')) }
    val named = (page as? PlaygroundPage.ScreensOf)?.let { screens.group(it.id).id }
    val ofGroup = named?.takeIf { it != GENERIC }
    val style = extras("style")
    return PlaygroundStart(
        styleId = library.style(style ?: ofGroup ?: left.style).id,
        themeId = extras("theme"),
        mode = PlaygroundMode.entries.firstOrNull { it.id == extras("mode") } ?: PlaygroundMode.System,
        page = if (screen?.webOnly == true || page is PlaygroundPage.ScreensOf) PlaygroundArea.Screens.route else route,
        bare = bare,
        group = screens.group(named ?: screen?.group ?: left.group).id,
        // A style that is named without a theme is shown in its first one, as an address says.
        themes = if (style == null) left.themes else ThemeMemory(left.themes.themes - library.style(style).id),
        bubble = left.bubble,
    )
}
