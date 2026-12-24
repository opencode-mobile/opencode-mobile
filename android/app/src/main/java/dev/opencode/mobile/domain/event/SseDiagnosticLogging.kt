package dev.opencode.mobile.domain.event

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

object SseDiagnosticLogging {
    fun droppedMessage(type: String): String = "SSE event dropped type=$type"

    fun parseFailedMessage(dataLine: String): String {
        val trimmed = dataLine.trim()
        val type = EVENT_TYPE.find(trimmed)?.groupValues?.getOrNull(1) ?: "-"
        return "SSE event parse failed type=$type chars=${trimmed.length}"
    }

    fun bufferMessage(event: OpencodeEvent): String? =
        when (event.type) {
            "server.heartbeat",
            "message.part.delta",
            "message.part.updated",
            "message.updated",
            "file.watcher.updated",
            "file.edited",
            "session.diff",
            "session.updated",
            -> null
            "session.status" -> {
                val status = event.rawProperties.statusType() ?: "-"
                "SSE event type=session.status session=${event.sessionId ?: "-"} status=$status"
            }
            "session.error" -> {
                val error = event.rawProperties.errorCause()
                "SSE event type=session.error session=${event.sessionId ?: "-"} error=$error"
            }
            else -> "SSE event type=${event.type} session=${event.sessionId ?: "-"}"
        }

    private val EVENT_TYPE = Regex(""""type"\s*:\s*"([^"]+)"""")
}

private fun JsonObject?.statusType(): String? {
    val status = this?.get("status") as? JsonObject ?: return null
    return (status["type"] as? JsonPrimitive)?.contentOrNull
}

/** The error's name or type and HTTP status. Its message can quote a prompt, a path or a URL. */
private fun JsonObject?.errorCause(): String {
    val error = this?.get("error") as? JsonObject
    val data = error?.get("data") as? JsonObject
    val name =
        sequenceOf(error?.get("name"), error?.get("type"))
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            .firstOrNull { ERROR_NAME.matches(it) }
    val status =
        sequenceOf(data?.get("statusCode"), error?.get("status"))
            .mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            .firstOrNull()
    return (name ?: "-") + status?.let { " status=$it" }.orEmpty()
}

/** An identifier from the server's code, such as `ProviderAuthError` or `provider.rate_limit`. */
private val ERROR_NAME = Regex("[A-Za-z0-9._-]{1,60}")
