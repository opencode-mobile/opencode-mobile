package dev.opencode.designsystem

import dev.opencode.designsystem.spec.DSLibrary
import java.io.File

/** The spec as the app bundles it. Unit tests run in the module's folder. */
internal fun bundledLibrary(): DSLibrary = DSLibrary.parse { File("src/main/assets/design-system/$it").readText() }

/** The bundled spec with the parts of one style file replaced, and a small catalogue of its own. */
internal fun libraryWith(
    catalog: String,
    components: String,
): DSLibrary =
    DSLibrary.parse { path ->
        val text = File("src/main/assets/design-system/$path").readText()
        when (path) {
            "catalog.json" -> catalog
            "styles/manifest.json" -> """{ "default": "opencode", "styles": ["opencode"], "unknown": 1 }"""
            "styles/opencode.json" ->
                text.substringBeforeLast("\"components\"") +
                    "\"unknown\": { \"a\": [] }, \"components\": $components }"
            else -> text
        }
    }
