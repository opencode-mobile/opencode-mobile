package dev.opencode.designsystem.playground

import android.content.Context
import androidx.compose.runtime.Immutable
import dev.opencode.designsystem.playground.screens.SampleScreens
import dev.opencode.designsystem.spec.DSLibrary
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One sample screen of `screens.json`: its name, the group it is in, and whether an app draws it. */
@Immutable
@Serializable
internal class ScreenSpec(
    val id: String,
    val title: String,
    val group: String,
    /** Whether it has a second form for a wide window. The others are drawn as wide as a phone in any window. */
    val wide: Boolean = false,
    val webOnly: Boolean = false,
) {
    fun drawnHere() = ScreenSpec(id, title, group, wide)
}

/** The screens of one app: the invented one's, or those that follow the app of a style. [id] is [GENERIC] or the style's. */
@Immutable
internal class ScreenGroup(
    val id: String,
    val name: String,
    val screens: List<ScreenSpec>,
) {
    val drawn = screens.filter { !it.webOnly }
    private val elsewhere = screens.size - drawn.size

    /** What stands in place of the screens that no app draws, or under the others. Null when there are none. */
    val note: String? =
        when {
            elsewhere == 0 -> null
            drawn.isEmpty() -> "These screens are drawn on the web only."
            elsewhere == 1 -> "1 more screen is drawn on the web only"
            else -> "$elsewhere more screens are drawn on the web only"
        }

    val label = "$name · ${screens.size}"
    val spoken = "$name, ${screens.size} ${if (screens.size == 1) "screen" else "screens"}"
}

/** `screens.json`, in groups: the generic screens first, then the styles that have screens, in the manifest's order. */
@Immutable
internal class ScreenFile(
    val screens: List<ScreenSpec>,
    library: DSLibrary,
) {
    val groups: List<ScreenGroup> =
        (listOf(GENERIC to "Generic") + library.styles.map { it.id to it.name })
            .map { (id, name) -> ScreenGroup(id, name, screens.filter { it.group == id }) }
            .filter { it.screens.isNotEmpty() }

    fun screen(id: String): ScreenSpec? = screens.firstOrNull { it.id == id }

    /** The group with this id, or the generic one. */
    fun group(id: String?): ScreenGroup = groups.firstOrNull { it.id == id } ?: groups.first()

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun load(
            context: Context,
            library: DSLibrary,
        ): ScreenFile =
            parse(
                context.assets
                    .open("design-system/screens.json")
                    .bufferedReader()
                    .use { it.readText() },
                library,
            )

        fun parse(
            text: String,
            library: DSLibrary,
        ): ScreenFile {
            // A screen marked for the web only that is drawn here all the same is one of ours: the file is for every app, and waits for both.
            val ours = SampleScreens.map { it.id }.toSet()
            return ScreenFile(json.decodeFromString<Listed>(text).screens.map { if (it.id in ours) it.drawnHere() else it }, library)
        }
    }

    @Serializable
    private class Listed(
        val screens: List<ScreenSpec>,
    )
}

/** The group of the invented app's own screens. */
internal const val GENERIC = "generic"
