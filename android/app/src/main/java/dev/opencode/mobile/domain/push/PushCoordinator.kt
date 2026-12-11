package dev.opencode.mobile.domain.push

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dev.opencode.mobile.data.remote.SessionsApi
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps push working while the app runs (#1171): re-registers when the FCM token changes and at
 * most daily on foreground, sends again unregisters that didn't get through (#1176), asks the server what is still waiting when the app opens, and
 * unregisters a profile before its credentials are deleted.
 */
@Singleton
class PushCoordinator
    @Inject
    constructor(
        private val registration: PushRegistration,
        private val remotes: ProfilePushRemotes,
        private val notifier: PushNotifier,
        private val ledger: FilePushLedgerStore,
        private val heldNotifications: PushHeldNotifications,
    ) : DefaultLifecycleObserver,
        PushProfileCleanup {
        /** App-lifetime work: registration and reconcile outlive any screen. */
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var started = false

        fun start() {
            if (started) return
            started = true
            ProcessLifecycleOwner.get().lifecycle.addObserver(this)
            // Leaving a session, or the app, posts what was held while it was on screen (#1176).
            scope.launch {
                VisibleSessionTracker.visible.collect { logFailures("held release") { heldNotifications.release() } }
            }
        }

        override fun onStart(owner: LifecycleOwner) {
            // Channels show in system settings, so builds without push don't create them.
            if (registration.isAvailable) notifier.ensureChannels()
            scope.launch {
                logFailures("refresh") { registration.refreshAll() }
                logFailures("unregister retry") { registration.retryPendingDeletes() }
                logFailures("reconcile") { reconcile() }
            }
        }

        /** FCM issued a new token: every registration needs a callback for it. */
        fun onNewToken() {
            scope.launch { logFailures("token refresh") { registration.refreshAll() } }
        }

        override suspend fun profileRemoving(profileId: String) {
            val record = registration.record(profileId) ?: return
            val profile = remotes.profile(profileId)
            notifier.cancelRef(record.ref)
            heldNotifications.forgetRef(record.ref)
            ledger.update { it.forgetRef(record.ref) to Unit }
            // Off the caller's lock: the DELETE may wait on the network.
            scope.launch {
                logFailures("forget") {
                    if (profile != null) {
                        registration.forget(profileId, remotes.boundTo(profile))
                    } else {
                        registration.forget(profileId)
                    }
                }
            }
        }

        override suspend fun allProfilesRemoving() {
            registration.records().forEach { profileRemoving(it.profileId) }
        }

        /** Removes notifications for permissions and forms the server no longer has waiting. */
        suspend fun reconcile() {
            val shown = notifier.shownPending()
            if (shown.isEmpty()) return
            val byRef = registration.records().associateBy { it.ref }
            var removed = 0
            // One client per server: every session of a ref is asked over the same connection.
            shown.groupBy { (_, ref, _) -> ref }.forEach { (ref, notifications) ->
                val profileId = byRef[ref]?.profileId
                if (profileId == null) {
                    notifications.forEach { (key, _, _) -> notifier.cancel(key) }
                    removed += notifications.size
                    return@forEach
                }
                val bySession =
                    notifications
                        .map { (key, _, pending) -> key to pending }
                        .groupBy { (_, pending) -> pending.replySessionId }
                val waiting =
                    try {
                        remotes.withSessions(profileId) { api ->
                            bySession.keys.associateWith { waitingOrNull(api, it) }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // This server's client couldn't be opened; the other servers are still asked.
                        null
                    } ?: return@forEach
                bySession.forEach { (session, ofSession) ->
                    // Unreachable: keep what is shown rather than guess.
                    val ids = waiting[session] ?: return@forEach
                    PushReconcile.settled(ofSession, ids).forEach { key ->
                        notifier.cancel(key)
                        ledger.update { it.dismissed(key) to Unit }
                        removed += 1
                    }
                }
            }
            DiagnosticLog.info(DiagnosticLogArea.Push, "push reconcile shown=${shown.size} removed=$removed")
        }

        private suspend fun waitingOrNull(
            api: SessionsApi,
            replySessionId: String,
        ): Set<String>? =
            try {
                PushReconcile.waitingIds(api, replySessionId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }

        private suspend fun logFailures(
            what: String,
            block: suspend () -> Unit,
        ) {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                DiagnosticLog.warning(DiagnosticLogArea.Push, "push $what failed ${error::class.java.simpleName}")
            }
        }
    }
