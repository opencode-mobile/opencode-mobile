package dev.opencode.mobile.ui.push

import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.push.PushDeepLink
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull

/** The session a tapped push notification opens once its server is active. */
data class PushOpenTarget(
    val sessionId: String,
    val directory: String,
    val title: String,
)

/**
 * Opens tapped push notifications one at a time while Home is shown (#1171): switches to the
 * notification's server when another one is active, then opens its session.
 *
 * Consuming a link clears [requests]. The caller must keep this running across that change;
 * stopping it there cancels the switch and the open, and the tap only brings the app forward.
 */
suspend fun handlePushOpens(
    requests: StateFlow<PushDeepLink?>,
    consume: (PushDeepLink) -> Unit,
    activate: suspend (PushDeepLink) -> PushOpenViewModel.Result,
    /** Waits until a switch has cleared the previous server's session routes. */
    awaitSwitchReset: suspend () -> Unit,
    /** Returns false when the session was already on top. */
    openSession: (PushOpenTarget) -> Boolean,
) {
    requests.filterNotNull().collect { link ->
        consume(link)
        val result = activate(link)
        DiagnosticLog.info(DiagnosticLogArea.Push, "push open result=$result session=${link.sessionId ?: "none"}")
        when (result) {
            PushOpenViewModel.Result.Missing -> return@collect skipped("server-missing")
            PushOpenViewModel.Result.Switched -> awaitSwitchReset()
            PushOpenViewModel.Result.Active -> Unit
        }
        val sessionId = link.sessionId ?: return@collect skipped("no-session")
        val directory = link.directory ?: return@collect skipped("no-directory")
        if (openSession(PushOpenTarget(sessionId, directory, link.title))) {
            DiagnosticLog.info(DiagnosticLogArea.Push, "push open session opened session=$sessionId")
        } else {
            skipped("already-open")
        }
    }
}

private fun skipped(reason: String) {
    DiagnosticLog.info(DiagnosticLogArea.Push, "push open session skipped reason=$reason")
}
