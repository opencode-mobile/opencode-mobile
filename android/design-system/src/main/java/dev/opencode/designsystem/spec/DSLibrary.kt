package dev.opencode.designsystem.spec

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The whole spec as this build ships it: catalogue, icons and every style in display order. */
@Immutable
class DSLibrary internal constructor(
    val catalog: DSCatalog,
    val styles: List<DSStyle>,
    val defaultStyle: DSStyle,
) {
    /** The style with this id, or the default one. */
    fun style(id: String?): DSStyle = styles.firstOrNull { it.id == id } ?: defaultStyle

    companion object {
        private val json =
            Json {
                ignoreUnknownKeys = true
                isLenient = true
            }

        @Volatile
        private var loaded: DSLibrary? = null

        /** Reads the bundled spec once per process. */
        fun load(context: Context): DSLibrary =
            loaded ?: synchronized(this) {
                loaded ?: parse { path ->
                    context.assets
                        .open("design-system/$path")
                        .bufferedReader()
                        .use { it.readText() }
                }.also { loaded = it }
            }

        /** Parses the spec; [read] returns a file's text by its path in `shared/design-system`. */
        fun parse(read: (String) -> String): DSLibrary {
            val catalog = json.decodeFromString<DSCatalog>(read("catalog.json"))
            val icons = json.decodeFromString<DSIconFile>(read("icons.json")).glyphs.associateBy { it.id }
            val glass = json.decodeFromString<DSGlassFile>(read("glass.json"))
            val manifest = json.decodeFromString<Manifest>(read("styles/manifest.json"))
            val styles =
                manifest.styles.map { id ->
                    json.decodeFromString<DSStyleFile>(read("styles/$id.json")).toStyle(catalog, icons, glass)
                }
            return DSLibrary(catalog, styles, styles.firstOrNull { it.id == manifest.default } ?: styles.first())
        }
    }

    @Serializable
    private class Manifest(
        val default: String,
        val styles: List<String>,
    )
}
