package dev.opencode.mobile.domain.push

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URLEncoder

/** What a notification, and each of its buttons, needs to find its server, session and request again. */
@Serializable
data class PushTarget(
    val ref: String,
    val profileId: String,
    val key: String,
    val sessionId: String?,
    val directory: String?,
    val title: String,
)

/** One button or reply field on a push notification. */
@Serializable
sealed interface PushAction {
    @Serializable
    @SerialName("permission")
    data class Permission(
        val replySessionId: String,
        val requestId: String,
        val decision: String,
    ) : PushAction

    @Serializable
    @SerialName("option")
    data class FormOption(
        val replySessionId: String,
        val formId: String,
        val fieldKey: String,
        val multiselect: Boolean,
        val label: String,
        val value: String,
    ) : PushAction

    @Serializable
    @SerialName("text")
    data class FormText(
        val replySessionId: String,
        val formId: String,
        val fieldKey: String,
        val multiselect: Boolean,
    ) : PushAction

    @Serializable
    @SerialName("reply")
    data object Reply : PushAction
}

/**
 * What a push message shows: text and buttons, decided without Android so it can be tested. The
 * notification carries it as JSON, so a failed button can show it again with its buttons.
 */
@Serializable
data class PushPresentation(
    val channel: PushChannel,
    val title: String,
    val text: String,
    val expandedText: String,
    val actions: List<PushAction>,
    /** The ids reconcile checks against the server; null for a turn or unknown type. */
    val pending: PushPending?,
) {
    /**
     * The presentation this Android version can show safely. A button that needs the device
     * unlocked exists from API 31; below it a button would answer from a locked phone, so there
     * are none and the tap opens the session.
     */
    fun forDevice(sdkInt: Int): PushPresentation = if (sdkInt >= UNLOCK_REQUIRED_SDK) this else copy(actions = emptyList())

    /**
     * After a button's reply failed: [failureText] first, then what was asked, with the same
     * buttons and pending ids so the user can try again and reconcile can still remove it.
     */
    fun failed(failureText: String): PushPresentation =
        if (text == failureText) {
            this
        } else {
            copy(text = failureText, expandedText = listOf(failureText, expandedText).filter { it.isNotBlank() }.joinToString("\n"))
        }

    companion object {
        /** Android 12, where `Notification.Action.Builder.setAuthenticationRequired` takes effect. */
        const val UNLOCK_REQUIRED_SDK = 31
    }
}

@Serializable
data class PushPending(
    val replySessionId: String,
    val requestId: String?,
    val formId: String?,
)

@Serializable
enum class PushChannel(
    val id: String,
) {
    NeedsYou("push_needs_you"),
    Finished("push_finished"),
}

object PushPresenter {
    /** Android shows at most three actions. */
    private const val MAX_ACTIONS = 3

    /**
     * The notification for [message], or null when nothing is shown: a clear, or a message without
     * a body to fall back on.
     */
    fun present(
        message: PushMessage,
        fallbackTitle: String,
    ): PushPresentation? {
        val body = message.body?.takeIf { it.isNotBlank() } ?: return null
        val title = message.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
        return when (message.kind) {
            PushMessage.Kind.Clear -> null
            PushMessage.Kind.Permission -> permission(requireNotNull(message.permission), title, body)
            PushMessage.Kind.Form -> form(requireNotNull(message.form), title, body)
            PushMessage.Kind.Turn -> {
                val text = message.turn?.text?.takeIf { it.isNotBlank() } ?: body
                PushPresentation(
                    channel = PushChannel.Finished,
                    title = title,
                    text = text,
                    expandedText = text,
                    actions = if (message.sessionID != null) listOf(PushAction.Reply) else emptyList(),
                    pending = null,
                )
            }
            PushMessage.Kind.Other ->
                PushPresentation(
                    channel = if (message.attention) PushChannel.NeedsYou else PushChannel.Finished,
                    title = title,
                    text = body,
                    expandedText = body,
                    actions = emptyList(),
                    pending = null,
                )
        }
    }

    private fun permission(
        data: PushMessage.PermissionRequest,
        title: String,
        body: String,
    ): PushPresentation {
        val resources = data.resources.filter { it.isNotBlank() }
        // How many there are when the server left them out to fit.
        val count = data.resourceCount?.takeIf { data.resources.isEmpty() && it > 0 }?.let { "($it)" }
        val expanded = (listOf(body) + resources + listOfNotNull(count)).joinToString("\n")
        return PushPresentation(
            channel = PushChannel.NeedsYou,
            title = title,
            text = body,
            expandedText = expanded,
            actions = data.offeredDecisions.map { PushAction.Permission(data.replySessionID, data.requestID, it) },
            pending = PushPending(data.replySessionID, requestId = data.requestID, formId = null),
        )
    }

    private fun form(
        data: PushMessage.FormRequest,
        title: String,
        body: String,
    ): PushPresentation {
        val field = data.inlineField
        val actions = mutableListOf<PushAction>()
        if (field != null) {
            val multiselect = field.type == "multiselect"
            val room = if (field.custom) MAX_ACTIONS - 1 else MAX_ACTIONS
            // Every option or none: a subset would hide a choice. A multiselect answer can hold
            // several options, which one button can't say, so it has no option buttons.
            if (!multiselect && field.options.isNotEmpty() && field.options.size <= room) {
                field.options.forEach { option ->
                    actions +=
                        PushAction.FormOption(
                            replySessionId = data.replySessionID,
                            formId = data.formID,
                            fieldKey = field.key,
                            multiselect = multiselect,
                            label = option.label,
                            value = option.answer,
                        )
                }
            }
            if (field.custom) actions += PushAction.FormText(data.replySessionID, data.formID, field.key, multiselect)
        }
        val question = field?.description?.takeIf { it.isNotBlank() } ?: body
        return PushPresentation(
            channel = PushChannel.NeedsYou,
            title = title,
            text = question,
            expandedText = question,
            actions = actions,
            pending = PushPending(data.replySessionID, requestId = null, formId = data.formID),
        )
    }
}

/**
 * What makes each notification PendingIntent its own (#1171). Two intents that differ only in
 * extras are the same PendingIntent, so every tap target and button carries a data URI naming its
 * notification and slot; request codes play no part.
 */
object PushIntentIdentity {
    private const val BASE = "opencode-push://notification/"

    /** The notification's tap. */
    fun open(key: String): String = "$BASE${encoded(key)}/open"

    /**
     * Button [slot] of the notification. A typed button's PendingIntent is mutable and a tapped
     * one is not, so the two never share an identity either.
     */
    fun action(
        key: String,
        slot: Int,
        typed: Boolean,
    ): String = "$BASE${encoded(key)}/action/$slot/${if (typed) "text" else "tap"}"

    private fun encoded(key: String): String = URLEncoder.encode(key, "UTF-8")
}
