package dev.opencode.mobile.domain.event

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Where an SSE frame says its event happened: the v1 `/global/event` envelope's `directory`, or
 * the v2 envelope `location` (directory, and project when named). Wire keys stay here.
 */
internal data class EventScope(
    val directory: String?,
    val projectId: String?,
) {
    val isEmpty: Boolean
        get() = directory == null && projectId == null

    /** [event] with the envelope's scope where the event itself names none. */
    fun stamp(event: OpencodeEvent): OpencodeEvent =
        event.copy(
            directory = event.directory ?: directory,
            projectId = event.projectId ?: event.namedProjectId() ?: projectId,
        )

    companion object {
        fun of(
            raw: JsonObject,
            payload: JsonObject?,
        ): EventScope {
            val location = (raw["location"] as? JsonObject) ?: (payload?.get("location") as? JsonObject)
            val directory =
                raw.string("directory")
                    ?: payload?.string("directory")
                    ?: location?.string("directory")
            val projectId =
                location?.project()
                    ?: raw.project()
                    ?: payload?.project()
            return EventScope(directory = directory, projectId = projectId)
        }

        private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

        private fun JsonObject.project(): String? =
            string("projectID")
                ?: string("projectId")
                ?: string("project")
                ?: (this["project"] as? JsonObject)?.string("id")
    }
}
