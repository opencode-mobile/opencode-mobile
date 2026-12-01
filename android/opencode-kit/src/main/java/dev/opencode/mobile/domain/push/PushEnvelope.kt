package dev.opencode.mobile.domain.push

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * The relay's FCM payload (#1171): data key [DATA_KEY] holds `{"v":2,"ref":…,"box":…}` as a string.
 * Anything else, including another version, a quoted version or a non-canonical ref, is refused.
 */
data class PushEnvelope(
    val ref: String,
    val box: String,
) {
    companion object {
        const val DATA_KEY = "envelope"
        const val VERSION = 2L

        fun parse(text: String?): PushEnvelope? {
            if (text.isNullOrBlank()) return null
            val root = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
            val version = (root["v"] as? JsonPrimitive)?.takeUnless { it.isString }?.longOrNull
            val ref = (root["ref"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val box = (root["box"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (version != VERSION || ref == null || box == null || !PushCrypto.isValidRef(ref)) return null
            return PushEnvelope(ref, box)
        }
    }
}
