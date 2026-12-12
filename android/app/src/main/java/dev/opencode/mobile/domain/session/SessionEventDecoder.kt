package dev.opencode.mobile.domain.session

import dev.opencode.mobile.data.remote.dto.SessionDto
import dev.opencode.mobile.domain.json.serverPayloadJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Decodes the session a v1 `session.created` / `session.updated` event carries under `info`
 * with the REST list's DTO and mapping, so a patched row matches what a read would show.
 */
class SessionEventDecoder(
    private val json: Json = serverPayloadJson(),
    private val adapter: SessionDomainAdapter = SessionDomainAdapter(),
) {
    /** The session, or null when the payload does not decode (the caller reads the list instead). */
    fun decode(info: JsonObject): Session? =
        try {
            adapter.toSession(json.decodeFromJsonElement(SessionDto.serializer(), info))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            null
        }
}
