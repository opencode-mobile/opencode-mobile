package dev.opencode.mobile.domain.push

import android.content.Intent
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A tapped push notification: open [profileId], and its session when there is one. */
data class PushDeepLink(
    val profileId: String,
    val sessionId: String?,
    val directory: String?,
    val title: String,
) {
    companion object {
        const val ACTION_OPEN = "dev.opencode.mobile.push.OPEN"
        private const val EXTRA_PROFILE = "dev.opencode.mobile.push.profile"
        private const val EXTRA_SESSION = "dev.opencode.mobile.push.session"
        private const val EXTRA_DIRECTORY = "dev.opencode.mobile.push.directory"
        private const val EXTRA_TITLE = "dev.opencode.mobile.push.title"

        fun write(
            intent: Intent,
            link: PushDeepLink,
        ) {
            intent.putExtra(EXTRA_PROFILE, link.profileId)
            intent.putExtra(EXTRA_SESSION, link.sessionId)
            intent.putExtra(EXTRA_DIRECTORY, link.directory)
            intent.putExtra(EXTRA_TITLE, link.title)
        }

        fun read(intent: Intent?): PushDeepLink? {
            if (intent?.action != ACTION_OPEN) return null
            val profile = intent.getStringExtra(EXTRA_PROFILE)?.takeIf { it.isNotBlank() } ?: return null
            return PushDeepLink(
                profileId = profile,
                sessionId = intent.getStringExtra(EXTRA_SESSION)?.takeIf(PushMessage::isSafeId),
                directory = intent.getStringExtra(EXTRA_DIRECTORY)?.takeIf { it.isNotBlank() },
                title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            )
        }
    }
}

/** The latest tapped notification, waiting for navigation to open it. */
object PushDeepLinks {
    private val pending = MutableStateFlow<PushDeepLink?>(null)
    val requests: StateFlow<PushDeepLink?> = pending.asStateFlow()

    fun offer(intent: Intent?): Boolean {
        val link = PushDeepLink.read(intent) ?: return false
        DiagnosticLog.info(DiagnosticLogArea.Push, "push open link received session=${link.sessionId ?: "none"}")
        pending.value = link
        return true
    }

    /**
     * The intent an activity was created with. Reopening the app from recents hands back the
     * notification intent it was first started with; that tap was already handled, so it is
     * skipped, as is the intent of an activity restored from saved state.
     */
    fun offerLaunch(
        intent: Intent?,
        restored: Boolean,
    ): Boolean = isFreshLaunch(intent?.flags ?: 0, restored) && offer(intent)

    fun isFreshLaunch(
        intentFlags: Int,
        restored: Boolean,
    ): Boolean = !restored && intentFlags and LAUNCHED_FROM_HISTORY == 0

    /** `Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY`, as a number so the rule has no Android in it. */
    private const val LAUNCHED_FROM_HISTORY = 0x00100000

    fun consume(link: PushDeepLink) {
        pending.compareAndSet(link, null)
    }
}
