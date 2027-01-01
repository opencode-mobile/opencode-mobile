package dev.opencode.designsystem

import android.content.Context
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSStyle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** OpenCode with [changes], a piece of a style file, laid over it: for a test of something the shipped style does not say. */
internal fun openCodeOver(
    context: Context,
    changes: String,
): DSStyle =
    DSLibrary
        .parse { path ->
            val text = context.assets.open("design-system/$path").bufferedReader().use { it.readText() }
            if (path == "styles/opencode.json") merged(Json.parseToJsonElement(text), Json.parseToJsonElement(changes)).toString() else text
        }.style("opencode")

/** [changes] over [base], object by object. Anything else is replaced whole. */
private fun merged(
    base: JsonElement?,
    changes: JsonElement,
): JsonElement =
    if (base is JsonObject && changes is JsonObject) {
        JsonObject(base + changes.mapValues { (key, value) -> merged(base[key], value) })
    } else {
        changes
    }
