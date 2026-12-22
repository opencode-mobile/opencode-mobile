package dev.opencode.mobile.domain.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import dagger.hilt.android.AndroidEntryPoint
import dev.opencode.mobile.data.remote.dto.V2FormReplyRequestDto
import dev.opencode.mobile.data.remote.dto.V2PermissionReplyRequestDto
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.message.FollowUpDelivery
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/** What one notification button sends (#1171). Carried in the button's intent as JSON. */
@Serializable
sealed interface PushReplyRequest {
    @Serializable
    @SerialName("permission")
    data class Permission(
        val replySessionID: String,
        val requestID: String,
        val decision: String,
    ) : PushReplyRequest

    @Serializable
    @SerialName("option")
    data class Option(
        val replySessionID: String,
        val formID: String,
        val fieldKey: String,
        val multiselect: Boolean,
        val value: String,
    ) : PushReplyRequest

    /** A typed answer to a form; the text comes from the notification's input field. */
    @Serializable
    @SerialName("answer")
    data class Answer(
        val replySessionID: String,
        val formID: String,
        val fieldKey: String,
        val multiselect: Boolean,
    ) : PushReplyRequest

    /** A new prompt to the session; the text comes from the notification's input field. */
    @Serializable
    @SerialName("prompt")
    data class Prompt(
        val sessionID: String,
    ) : PushReplyRequest

    /** Every id here goes into a request path, so each must be a plain id. */
    fun isWellFormed(): Boolean =
        when (this) {
            is Permission ->
                PushMessage.isSafeId(replySessionID) && PushMessage.isSafeId(requestID) && decision in PushMessage.NOTIFICATION_DECISIONS
            is Option -> PushMessage.isSafeId(replySessionID) && PushMessage.isSafeId(formID)
            is Answer -> PushMessage.isSafeId(replySessionID) && PushMessage.isSafeId(formID)
            is Prompt -> PushMessage.isSafeId(sessionID)
        }

    val needsText: Boolean get() = this is Answer || this is Prompt

    /**
     * What a failed reply can show again from the request alone, when its notification is gone:
     * this one button, and the pending ids reconcile needs. An option's label is not part of the
     * request, so its button reads the value it sends.
     */
    fun retryPresentation(title: String): PushPresentation {
        val action: PushAction
        val pending: PushPending?
        when (this) {
            is Permission -> {
                action = PushAction.Permission(replySessionID, requestID, decision)
                pending = PushPending(replySessionID, requestId = requestID, formId = null)
            }
            is Option -> {
                action = PushAction.FormOption(replySessionID, formID, fieldKey, multiselect, label = value, value = value)
                pending = PushPending(replySessionID, requestId = null, formId = formID)
            }
            is Answer -> {
                action = PushAction.FormText(replySessionID, formID, fieldKey, multiselect)
                pending = PushPending(replySessionID, requestId = null, formId = formID)
            }
            is Prompt -> {
                action = PushAction.Reply
                pending = null
            }
        }
        return PushPresentation(
            channel = if (this is Prompt) PushChannel.Finished else PushChannel.NeedsYou,
            title = title,
            text = "",
            expandedText = "",
            actions = listOf(action),
            pending = pending,
        )
    }

    companion object {
        fun of(action: PushAction): PushReplyRequest =
            when (action) {
                is PushAction.Permission -> Permission(action.replySessionId, action.requestId, action.decision)
                is PushAction.FormOption -> Option(action.replySessionId, action.formId, action.fieldKey, action.multiselect, action.value)
                is PushAction.FormText -> Answer(action.replySessionId, action.formId, action.fieldKey, action.multiselect)
                PushAction.Reply -> error("a prompt needs the target's session")
            }
    }
}

/** How a reply ended: sent, already settled elsewhere (404/409), or failed. */
enum class PushReplyResult { Delivered, Settled, Failed }

/**
 * Sends notification replies with the profile's stored credentials and updates the notification.
 * The work outlives the receiver, so it runs in this singleton's scope under a deadline below the
 * broadcast limit.
 */
@Singleton
class PushReplySender
    @Inject
    constructor(
        private val remotes: ProfilePushRemotes,
        private val notifier: PushNotifier,
        private val ledger: FilePushLedgerStore,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun launch(
            target: PushTarget,
            request: PushReplyRequest,
            text: String?,
            done: () -> Unit,
        ) {
            scope.launch {
                try {
                    val result = withTimeoutOrNull(DEADLINE_MS) { send(target, request, text) } ?: PushReplyResult.Failed
                    DiagnosticLog.info(DiagnosticLogArea.Push, "push reply ${request::class.java.simpleName} result=$result")
                    when (result) {
                        PushReplyResult.Failed -> notifier.showActionFailed(target, request)
                        PushReplyResult.Delivered, PushReplyResult.Settled -> {
                            ledger.update { it.dismissed(target.key) to Unit }
                            notifier.resolve(target, sentText = text.takeIf { result == PushReplyResult.Delivered })
                        }
                    }
                } finally {
                    done()
                }
            }
        }

        suspend fun send(
            target: PushTarget,
            request: PushReplyRequest,
            text: String?,
        ): PushReplyResult {
            if (request.needsText && text.isNullOrBlank()) return PushReplyResult.Failed
            return try {
                val sent =
                    remotes.withSessions(target.profileId) { api ->
                        when (request) {
                            is PushReplyRequest.Permission -> {
                                val body = V2PermissionReplyRequestDto(request.decision)
                                api.respondToPermissionV2(request.replySessionID, request.requestID, body)
                            }
                            is PushReplyRequest.Option -> {
                                val body = answerBody(request.fieldKey, request.value, request.multiselect)
                                api.replyToFormV2(request.replySessionID, request.formID, body)
                            }
                            is PushReplyRequest.Answer ->
                                api.replyToFormV2(
                                    request.replySessionID,
                                    request.formID,
                                    answerBody(request.fieldKey, requireNotNull(text), request.multiselect),
                                )
                            is PushReplyRequest.Prompt ->
                                api.promptTextV2(
                                    id = request.sessionID,
                                    text = requireNotNull(text),
                                    delivery = FollowUpDelivery.Steer.wireValue,
                                )
                        }
                        true
                    }
                if (sent == true) PushReplyResult.Delivered else PushReplyResult.Failed
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: ResponseException) {
                val status = error.response.status.value
                if (status == 404 || status == 409) {
                    PushReplyResult.Settled
                } else {
                    DiagnosticLog.warning(DiagnosticLogArea.Push, "push reply refused status=$status")
                    PushReplyResult.Failed
                }
            } catch (error: Exception) {
                DiagnosticLog.warning(DiagnosticLogArea.Push, "push reply error ${error::class.java.simpleName}")
                PushReplyResult.Failed
            }
        }

        companion object {
            private const val DEADLINE_MS = 8_000L

            /** The spec's form answer: a string, or a list of strings for `multiselect`. */
            fun answerBody(
                fieldKey: String,
                value: String,
                multiselect: Boolean,
            ): V2FormReplyRequestDto {
                val answer = if (multiselect) JsonArray(listOf(JsonPrimitive(value))) else JsonPrimitive(value)
                return V2FormReplyRequestDto(answer = JsonObject(mapOf(fieldKey to answer)))
            }
        }
    }

/** Receives notification buttons and typed replies and hands them to [PushReplySender]. */
@AndroidEntryPoint
class PushActionReceiver : BroadcastReceiver() {
    @Inject lateinit var sender: PushReplySender

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != ACTION) return
        val target = decode(intent.getStringExtra(EXTRA_TARGET), PushTarget.serializer()) ?: return
        val request = decode(intent.getStringExtra(EXTRA_REQUEST), PushReplyRequest.serializer())?.takeIf { it.isWellFormed() } ?: return
        if (!PushCrypto.isValidRef(target.ref)) return
        val text =
            RemoteInput
                .getResultsFromIntent(intent)
                ?.getCharSequence(KEY_TEXT)
                ?.toString()
                ?.trim()
        val pending = goAsync()
        sender.launch(target, request, text) { pending.finish() }
    }

    companion object {
        const val ACTION = "dev.opencode.mobile.push.REPLY"
        const val KEY_TEXT = "dev.opencode.mobile.push.text"
        private const val EXTRA_TARGET = "dev.opencode.mobile.push.target"
        private const val EXTRA_REQUEST = "dev.opencode.mobile.push.request"
        private val json = Json { ignoreUnknownKeys = true }

        fun intent(
            context: Context,
            target: PushTarget,
            request: PushReplyRequest,
        ): Intent =
            Intent(context, PushActionReceiver::class.java)
                .setAction(ACTION)
                .putExtra(EXTRA_TARGET, json.encodeToString(PushTarget.serializer(), target))
                .putExtra(EXTRA_REQUEST, json.encodeToString(PushReplyRequest.serializer(), request))

        private fun <T> decode(
            text: String?,
            serializer: kotlinx.serialization.KSerializer<T>,
        ): T? = text?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }
    }
}
