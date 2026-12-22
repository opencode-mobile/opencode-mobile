package dev.opencode.mobile.domain.push

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/**
 * The decrypted push message (#1171), read per opencode's `specs/v2/push.md`: `v` and `type` are
 * required, every other key is optional, keys of the wrong type count as missing, and unknown keys
 * are ignored. Ids that later go into a request path must be plain ids ([isSafeId]).
 */
data class PushMessage(
    val version: Int,
    val type: String,
    val id: String? = null,
    val time: Long = 0,
    val sessionID: String? = null,
    val directory: String? = null,
    val attention: Boolean = false,
    val title: String? = null,
    val body: String? = null,
    /** For a clear: the ids it removes. */
    val ids: List<String> = emptyList(),
    /** What `data` says, for the types this app knows. */
    val details: Details? = null,
) {
    enum class Kind { Permission, Form, Turn, Clear, Other }

    sealed interface Details

    data class PermissionRequest(
        val requestID: String,
        val replySessionID: String,
        val action: String?,
        val resources: List<String>,
        /** How many resources there are when the server left them out to fit. */
        val resourceCount: Int? = null,
        val decisions: List<String>,
        val truncated: Boolean,
    ) : Details {
        /**
         * Listed decisions a notification offers: Allow once and Deny. "Always allow" stays in the
         * app, where the user sees what it would allow from then on. A truncated request may only
         * be refused from a notification.
         */
        val offeredDecisions: List<String>
            get() {
                val known = decisions.distinct().filter { it in NOTIFICATION_DECISIONS }
                return if (truncated) known.filter { it == "reject" } else known
            }
    }

    data class FormOption(
        val label: String,
        val value: String?,
        val description: String?,
    ) {
        /** The spec: send `value`, or `label` when there is no value. */
        val answer: String get() = value ?: label
    }

    data class FormField(
        val key: String,
        val type: String,
        val title: String?,
        val description: String?,
        val custom: Boolean,
        val options: List<FormOption>,
    )

    data class FormRequest(
        val formID: String,
        val replySessionID: String,
        val kind: String?,
        val fieldCount: Int,
        val inlineReply: Boolean,
        val fields: List<FormField>,
    ) : Details {
        /**
         * The field a notification may answer: `inlineReply`, every field present, exactly one,
         * and a `string` or `multiselect` one. Otherwise the notification only opens the session.
         */
        val inlineField: FormField?
            get() =
                fields
                    .singleOrNull()
                    ?.takeIf { inlineReply && fieldCount == 1 && (it.type == "string" || it.type == "multiselect") }
    }

    data class TurnResult(
        val outcome: String?,
        val text: String?,
        val errorType: String?,
        val errorMessage: String?,
    ) : Details

    val permission: PermissionRequest? get() = details as? PermissionRequest
    val form: FormRequest? get() = details as? FormRequest
    val turn: TurnResult? get() = details as? TurnResult

    /** How the app treats the message; anything it doesn't fully know is [Kind.Other]. */
    val kind: Kind
        get() =
            if (version != CURRENT_VERSION) {
                Kind.Other
            } else {
                when (type) {
                    "clear" -> Kind.Clear
                    "permission" -> if (permission != null) Kind.Permission else Kind.Other
                    "form" -> if (form != null) Kind.Form else Kind.Other
                    "turn" -> Kind.Turn
                    else -> Kind.Other
                }
            }

    companion object {
        /** The message format version this app reads. */
        const val CURRENT_VERSION = 1

        /** The permission decisions a notification button can send. */
        val NOTIFICATION_DECISIONS = listOf("once", "reject")

        private val plainId = Regex("[A-Za-z0-9_-]{1,200}")
        private val reader = Json { ignoreUnknownKeys = true }

        fun isSafeId(value: String): Boolean = plainId.matches(value)

        fun parse(text: String): PushMessage? {
            val root = Fields.of(runCatching { reader.parseToJsonElement(text) }.getOrNull()) ?: return null
            val version = root.whole("v")?.toInt() ?: return null
            val type = root.text("type") ?: return null
            val data = Fields.of(root.raw("data"))
            val details =
                when (type) {
                    "permission" -> data?.let(::readPermission)
                    "form" -> data?.let(::readForm)
                    "turn" -> data?.let(::readTurn)
                    else -> null
                }
            return PushMessage(
                version = version,
                type = type,
                id = root.text("id"),
                time = root.whole("time") ?: 0,
                sessionID = root.id("sessionID"),
                directory = root.text("directory"),
                attention = root.flag("attention"),
                title = root.text("title"),
                body = root.text("body"),
                ids = root.texts("ids"),
                details = details,
            )
        }

        private fun readPermission(data: Fields): PermissionRequest? {
            val request = data.id("requestID") ?: return null
            val replySession = data.id("replySessionID") ?: return null
            return PermissionRequest(
                requestID = request,
                replySessionID = replySession,
                action = data.text("action"),
                resources = data.texts("resources"),
                resourceCount = data.whole("resourceCount")?.toInt(),
                decisions = data.texts("decisions"),
                truncated = data.flag("truncated"),
            )
        }

        private fun readForm(data: Fields): FormRequest? {
            val form = data.id("formID") ?: return null
            val replySession = data.id("replySessionID") ?: return null
            val fields = data.objects("fields").mapNotNull(::readField)
            return FormRequest(
                formID = form,
                replySessionID = replySession,
                kind = data.text("kind"),
                fieldCount = data.whole("fieldCount")?.toInt() ?: fields.size,
                inlineReply = data.flag("inlineReply"),
                fields = fields,
            )
        }

        private fun readField(field: Fields): FormField? {
            val key = field.text("key") ?: return null
            val type = field.text("type") ?: return null
            val options =
                field.objects("options").mapNotNull { option ->
                    option.text("label")?.let { FormOption(it, option.text("value"), option.text("description")) }
                }
            return FormField(key, type, field.text("title"), field.text("description"), field.flag("custom"), options)
        }

        private fun readTurn(data: Fields): TurnResult {
            val error = Fields.of(data.raw("error"))
            return TurnResult(
                outcome = data.text("outcome"),
                text = data.text("text"),
                errorType = error?.text("type"),
                errorMessage = error?.text("message"),
            )
        }
    }
}

/** Typed, forgiving reads from one JSON object: a key of the wrong type reads as missing. */
private class Fields private constructor(
    private val json: JsonObject,
) {
    fun raw(key: String): JsonElement? = json[key]

    fun text(key: String): String? = (json[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    fun id(key: String): String? = text(key)?.takeIf(PushMessage::isSafeId)

    fun whole(key: String): Long? = (json[key] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull

    fun flag(key: String): Boolean = (json[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: false

    fun texts(key: String): List<String> =
        (json[key] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { primitive -> primitive.isString }?.content }
            .orEmpty()

    fun objects(key: String): List<Fields> = (json[key] as? JsonArray)?.mapNotNull(::of).orEmpty()

    companion object {
        fun of(element: JsonElement?): Fields? = (element as? JsonObject)?.let(::Fields)
    }
}
