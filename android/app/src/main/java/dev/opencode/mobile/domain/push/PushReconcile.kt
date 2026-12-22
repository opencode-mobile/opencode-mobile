package dev.opencode.mobile.domain.push

import dev.opencode.mobile.data.remote.SessionsApi
import io.ktor.client.plugins.ResponseException

/** What reconcile asks the server and decides from the answer (#1171), without Android. */
object PushReconcile {
    /**
     * Ids of the permissions and forms still waiting in [replySessionId]. A 404 means the session
     * is gone and its requests with it, so nothing waits. Any other failure is thrown: the server
     * couldn't be asked.
     */
    suspend fun waitingIds(
        api: SessionsApi,
        replySessionId: String,
    ): Set<String> {
        val permissions = noneWhenGone { api.listSessionPermissionsV2(replySessionId).map { it.id } }
        val forms = noneWhenGone { api.listSessionFormsV2(replySessionId).map { it.id } }
        return (permissions + forms).toSet()
    }

    /** Keys of the shown notifications whose request is no longer in [waiting]. */
    fun settled(
        shown: List<Pair<String, PushPending>>,
        waiting: Set<String>,
    ): List<String> =
        shown.mapNotNull { (key, pending) ->
            val id = pending.requestId ?: pending.formId
            key.takeIf { id != null && id !in waiting }
        }

    private suspend fun noneWhenGone(ids: suspend () -> List<String>): List<String> =
        try {
            ids()
        } catch (error: ResponseException) {
            if (error.response.status.value == GONE) emptyList() else throw error
        }

    private const val GONE = 404
}
