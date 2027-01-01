package dev.opencode.designsystem

import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSStyle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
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
            "catalog.json" ->
                catalog.replaceFirst(
                    "{",
                    """{ "colorFallback": { "surfaceQuiet": "surface", "borderSoft": "border", "borderControl": "borderStrong", "dangerText": "danger", "bgDeep": "bgSubtle", "textSoft": "text",
                       "textStrong": "text", "textFaint": "textMuted", "glyphMuted": "textMuted", "link": "accentText", "selection": "accent", "onSelection": "onAccent" },
                       "textFallback": { "displayLarge": "display", "figure": "title", "bodyTight": "body", "micro": "labelSmall", "supporting": "caption" },""",
                )
            "styles/manifest.json" -> """{ "default": "opencode", "styles": ["opencode"], "unknown": 1 }"""
            "styles/opencode.json" ->
                text.substringBeforeLast("\"components\"") +
                    "\"unknown\": { \"a\": [] }, \"components\": $components }"
            else -> text
        }
    }

/** OpenCode as it is shipped, with each first text of [changes] in its file replaced by the second: for an option that no shipped style sets. */
internal fun openCodeWith(vararg changes: Pair<String, String>): DSStyle =
    DSLibrary
        .parse { path ->
            val text = File("src/main/assets/design-system/$path").readText()
            if (path != "styles/opencode.json") return@parse text
            changes.fold(text) { file, (old, new) ->
                check(file.split(old).size == 2) { old }
                file.replace(old, new)
            }
        }.style("opencode")

/** OpenCode with [changes], a piece of a style file, laid over it: for what no shipped style says. */
internal fun openCodeOver(changes: String): DSStyle =
    DSLibrary
        .parse { path ->
            val text = File("src/main/assets/design-system/$path").readText()
            if (path == "styles/opencode.json") Json.parseToJsonElement(text).with(changes).toString() else text
        }.style("opencode")

/** A style for tests of the token values, so they do not depend on a shipped style's look. It has two themes. */
internal fun sampleStyle(): DSStyle =
    DSLibrary
        .parse { path ->
            when (path) {
                "styles/manifest.json" -> """{ "default": "sample", "styles": ["sample"] }"""
                "styles/sample.json" -> sampleStyleFile()
                else -> File("src/main/assets/design-system/$path").readText()
            }
        }.defaultStyle

/** Every value a test reads is set here. The rest, which a style file must have, comes from the default style. */
private fun sampleStyleFile(): String {
    val base = Json.parseToJsonElement(File("src/main/assets/design-system/styles/opencode.json").readText()).jsonObject
    val theme = base.getValue("themes").jsonArray.first()
    val first = theme.with("""{ "id": "first", "name": "First" }""")
    val second =
        theme.with(
            """{ "id": "second", "name": "Second", "light": { "accent": "#FFE600" }, "dark": { "dangerText": "#FF9A8A" } }""",
        )
    return base
        .with(
            """
            {
              "id": "sample",
              "name": "Sample",
              "themes": [$first, $second],
              "typography": {
                "body": { "case": "none" },
                "label": { "family": "mono", "size": 13, "weight": 700, "lineHeight": 16, "tracking": 0.06, "case": "upper" }
              },
              "shape": { "full": 0 },
              "stroke": { "thick": 3 },
              "elevation": {
                "none": { "x": 0, "y": 0, "blur": 0, "opacity": 0 },
                "low": { "x": 3, "y": 3, "blur": 0, "opacity": 1 },
                "mid": { "x": 5, "y": 5, "blur": 0, "opacity": 1 }
              },
              "state": { "press": "sink" }
            }
            """.trimIndent(),
        ).toString()
}

private fun JsonElement.with(changes: String): JsonElement = merge(this, Json.parseToJsonElement(changes))

/** [changes] over [base], object by object. Anything else is replaced whole. */
private fun merge(
    base: JsonElement?,
    changes: JsonElement,
): JsonElement =
    if (base is JsonObject && changes is JsonObject) {
        JsonObject(base + changes.mapValues { (key, value) -> merge(base[key], value) })
    } else {
        changes
    }
