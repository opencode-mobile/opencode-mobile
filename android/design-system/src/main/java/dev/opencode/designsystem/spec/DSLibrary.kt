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

        private val single = mutableMapOf<String, DSStyle>()

        /**
         * The one style [id], for an app that draws in no other. It reads the catalogue, the icons and that style's file, once per process: whoever
         * asks while it is being read waits for it. An [id] that is not among the styles throws.
         */
        fun loadStyle(
            context: Context,
            id: String,
        ): DSStyle =
            loaded?.styles?.firstOrNull { it.id == id } ?: synchronized(single) {
                single.getOrPut(id) {
                    val assets = context.applicationContext?.assets ?: context.assets
                    Spec { path -> assets.open("design-system/$path").bufferedReader().use { it.readText() } }.style(id)
                }
            }

        /** Parses the spec; [read] returns a file's text by its path in `shared/design-system`. */
        fun parse(read: (String) -> String): DSLibrary {
            val spec = Spec(read)
            val manifest = json.decodeFromString<Manifest>(read("styles/manifest.json"))
            val styles = manifest.styles.map(spec::style)
            return DSLibrary(spec.catalog, styles, styles.firstOrNull { it.id == manifest.default } ?: styles.first())
        }
    }

    /** What every style is drawn with. */
    private class Spec(
        private val read: (String) -> String,
    ) {
        val catalog = json.decodeFromString<DSCatalog>(read("catalog.json"))
        private val icons = json.decodeFromString<DSIconFile>(read("icons.json")).glyphs.associateBy { it.id }
        private val glass = json.decodeFromString<DSGlassFile>(read("glass.json"))

        fun style(id: String): DSStyle = json.decodeFromString<DSStyleFile>(read("styles/$id.json")).toStyle(catalog, icons, glass)
    }

    @Serializable
    private class Manifest(
        val default: String,
        val styles: List<String>,
    )
}
