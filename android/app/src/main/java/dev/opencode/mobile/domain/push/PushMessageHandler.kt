package dev.opencode.mobile.domain.push

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.network.ActiveConnectionManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Receiving side of #1171: FCM data → envelope → profile by ref → decrypted message → ledger →
 * notification. A push that fails any step is dropped, logging only the step.
 */
@Singleton
class PushMessageHandler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val registration: PushRegistration,
        private val keyStore: PushKeyStore,
        private val ledger: FilePushLedgerStore,
        private val notifier: PushNotifier,
        private val clock: PushClock,
        private val activeConnectionManager: ActiveConnectionManager,
        private val heldNotifications: PushHeldNotifications,
    ) {
        private class Opened(
            val ref: String,
            val profileId: String,
            val message: PushMessage,
        )

        suspend fun handle(data: Map<String, String>) {
            val opened = open(data) ?: return
            when (opened.message.kind) {
                PushMessage.Kind.Clear -> applyClear(opened)
                else -> applyMessage(opened)
            }
        }

        private suspend fun open(data: Map<String, String>): Opened? {
            val envelope = PushEnvelope.parse(data[PushEnvelope.DATA_KEY]) ?: return skipped("envelope")
            val profileId = registration.profileIdForRef(envelope.ref) ?: return skipped("ref")
            val key = keyStore.sharedKey(envelope.ref) ?: return skipped("key")
            val text = runCatching { PushCrypto.open(envelope.box, envelope.ref, key) }.getOrNull() ?: return skipped("decrypt")
            val message = PushMessage.parse(text) ?: return skipped("parse")
            return Opened(envelope.ref, profileId, message)
        }

        private suspend fun applyClear(opened: Opened) {
            val now = clock.nowMillis()
            val named = opened.message.ids.map { PushLedger.key(opened.ref, it) }
            // A held push the clear settles is not posted later; release checks the clear time too.
            named.forEach { heldNotifications.drop(it) }
            val removable = named.filter { key -> ledger.update { it.clear(key, opened.message.time, now) } }
            removable.forEach(notifier::cancel)
            DiagnosticLog.info(DiagnosticLogArea.Push, "push clear named=${opened.message.ids.size} cancelled=${removable.size}")
        }

        private suspend fun applyMessage(opened: Opened) {
            val message = opened.message
            // Every shown message carries an id (the spec); without one there is nothing to replace or clear.
            val id = message.id
            val presentation =
                PushPresenter
                    .present(message, context.getString(R.string.app_name))
                    ?.forDevice(Build.VERSION.SDK_INT)
            if (id == null || presentation == null) {
                skipped(if (id == null) "no id" else "no body")
                return
            }
            val key = PushLedger.key(opened.ref, id)
            if (!ledger.update { it.message(key, message.time, clock.nowMillis()) }) {
                skipped("older than shown or cleared")
                return
            }
            val target = PushTarget(opened.ref, opened.profileId, key, message.sessionID, message.directory, presentation.title)
            val profileIsActive = activeConnectionManager.currentProfile()?.id == opened.profileId
            if (VisibleSessionTracker.isVisible(message.sessionID, profileIsActive)) {
                // Posted after all if the user leaves the session without answering (#1176).
                val held = heldNotifications.hold(target, presentation, message.time)
                skipped(if (held) "session on screen, held" else "session on screen")
                // The user may have left between the check and the hold.
                if (held) heldNotifications.release()
                return
            }
            notifier.post(target, presentation, message.time)
            DiagnosticLog.info(DiagnosticLogArea.Push, "push ${message.type} posted buttons=${presentation.actions.size}")
        }

        private fun skipped(step: String): Nothing? {
            DiagnosticLog.info(DiagnosticLogArea.Push, "push skipped at $step")
            return null
        }
    }
