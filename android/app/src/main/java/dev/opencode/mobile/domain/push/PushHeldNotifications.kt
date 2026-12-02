package dev.opencode.mobile.domain.push

import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.network.ActiveConnectionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Permission and question pushes not shown because their session was on screen (#1176). Once the
 * user leaves that session, each one still waiting on the server is posted, so leaving without
 * answering doesn't lose it. Held in memory only: the process that skipped it is the one showing
 * the session, and [PushHeld] bounds how many and for how long.
 */
@Singleton
class PushHeldNotifications
    @Inject
    constructor(
        private val notifier: PushNotifier,
        private val ledger: FilePushLedgerStore,
        private val remotes: ProfilePushRemotes,
        private val clock: PushClock,
        private val activeConnectionManager: ActiveConnectionManager,
    ) {
        /** What posting a held push later needs. */
        data class Post(
            val target: PushTarget,
            val presentation: PushPresentation,
        )

        private val mutex = Mutex()
        private var held = PushHeld<Post>()

        /**
         * Holds a push skipped because its session is on screen. False for one that doesn't wait
         * on an answer (a finished turn): the user saw it happen, so it is not posted later.
         */
        suspend fun hold(
            target: PushTarget,
            presentation: PushPresentation,
            time: Long,
        ): Boolean {
            val pending = presentation.pending ?: return false
            val sessionId = target.sessionId ?: return false
            val requestId = pending.requestId ?: pending.formId ?: return false
            val entry =
                PushHeld.Entry(
                    key = target.key,
                    profileId = target.profileId,
                    sessionId = sessionId,
                    time = time,
                    requestId = requestId,
                    replySessionId = pending.replySessionId,
                    heldAt = clock.nowMillis(),
                    payload = Post(target, presentation),
                )
            mutex.withLock { held = held.hold(entry, clock.nowMillis()) }
            return true
        }

        suspend fun drop(key: String) {
            mutex.withLock { held = held.drop(key) }
        }

        suspend fun forgetRef(ref: String) {
            mutex.withLock { held = held.forgetRef(ref) }
        }

        /** Posts what is held for sessions no longer on screen, unless it was answered meanwhile. */
        suspend fun release() {
            val activeProfileId = activeConnectionManager.currentProfile()?.id
            val leaving =
                mutex.withLock {
                    val (next, out) =
                        held.release(clock.nowMillis()) { profileId, sessionId ->
                            VisibleSessionTracker.isVisible(sessionId, profileIsActive = profileId == activeProfileId)
                        }
                    held = next
                    out
                }
            if (leaving.isEmpty()) return
            val (post, settled) =
                PushHeld.decide(
                    leaving,
                    clearTime = { key -> ledger.update { it to it.clearTime(key) } },
                    waiting = ::waitingOrNull,
                )
            post.forEach { notifier.post(it.payload.target, it.payload.presentation, it.time) }
            settled.forEach { entry -> ledger.update { it.dismissed(entry.key) to Unit } }
            DiagnosticLog.info(DiagnosticLogArea.Push, "push held released posted=${post.size} settled=${settled.size}")
        }

        private suspend fun waitingOrNull(
            profileId: String,
            replySessionId: String,
        ): Set<String>? =
            try {
                remotes.withSessions(profileId) { api -> PushReconcile.waitingIds(api, replySessionId) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
    }
