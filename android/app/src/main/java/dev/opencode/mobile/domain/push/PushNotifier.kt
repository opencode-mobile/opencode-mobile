package dev.opencode.mobile.domain.push

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.opencode.mobile.MainActivity
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shows push notifications (#1171). Every notification is posted with tag `<ref>:<id>` and the one
 * id [NOTIFICATION_ID], so a later message with the same id replaces it and a clear finds it.
 */
@Singleton
class PushNotifier
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val compat = NotificationManagerCompat.from(context)
        private val system: NotificationManager? get() = context.getSystemService(NotificationManager::class.java)

        fun canPost(): Boolean = compat.areNotificationsEnabled()

        /** The contract's two channels: "Needs you" (high importance) and "Finished" (default). */
        fun ensureChannels() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = system ?: return
            listOf(
                Triple(PushChannel.NeedsYou, R.string.push_channel_needs_you, R.string.push_channel_needs_you_description),
                Triple(PushChannel.Finished, R.string.push_channel_finished, R.string.push_channel_finished_description),
            ).forEach { (channel, name, description) ->
                val importance =
                    if (channel == PushChannel.NeedsYou) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT
                manager.createNotificationChannel(
                    NotificationChannel(channel.id, context.getString(name), importance).also {
                        it.description = context.getString(description)
                    },
                )
            }
        }

        fun post(
            target: PushTarget,
            presentation: PushPresentation,
            time: Long,
        ) {
            val needsYou = presentation.channel == PushChannel.NeedsYou
            val builder =
                base(target, presentation.channel)
                    .setContentTitle(presentation.title)
                    .setContentText(presentation.text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(presentation.expandedText))
                    .setSubText(target.directory?.let(::lastPathSegment))
                    .setPriority(if (needsYou) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                    .setCategory(if (needsYou) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_STATUS)
                    .setPublicVersion(lockScreenVersion(presentation.channel))
            if (time > 0) builder.setWhen(time).setShowWhen(true)
            presentation.actions.forEachIndexed { index, action ->
                builder.addAction(button(target, action, slot = index))
            }
            presentation.pending?.let { builder.addExtras(pendingExtras(it)) }
            builder.addExtras(
                Bundle().apply {
                    putString(EXTRA_PRESENTATION, json.encodeToString(PushPresentation.serializer(), presentation))
                    putLong(EXTRA_TIME, time)
                },
            )
            show(target.key, builder)
        }

        /** A button's reply went through or was already settled: clear the notification. */
        fun resolve(
            target: PushTarget,
            sentText: String?,
        ) {
            if (sentText == null) {
                compat.cancel(target.key, NOTIFICATION_ID)
                return
            }
            // After an inline reply Android keeps the notification until the app updates it, so
            // update it to show what was sent, then let it time out.
            val builder =
                base(target, PushChannel.Finished)
                    .setContentTitle(target.title)
                    .setContentText(sentText)
                    .setOnlyAlertOnce(true)
                    .setSilent(true)
                    .setTimeoutAfter(SENT_VISIBLE_MS)
            show(target.key, builder)
        }

        /**
         * A button's reply failed: post the notification again so it alerts, saying so, with the
         * buttons and pending ids it had. When it is no longer shown (swiped while the reply was
         * on its way), what [request] alone can rebuild is posted instead.
         */
        fun showActionFailed(
            target: PushTarget,
            request: PushReplyRequest,
        ) {
            val failure = context.getString(R.string.push_action_failed)
            val shown = ours().firstOrNull { it.first == target.key }?.second
            val presentation =
                shown
                    ?.getString(EXTRA_PRESENTATION)
                    ?.let { runCatching { json.decodeFromString(PushPresentation.serializer(), it) }.getOrNull() }
                    ?: request.retryPresentation(target.title)
            post(target, presentation.failed(failure).forDevice(Build.VERSION.SDK_INT), shown?.getLong(EXTRA_TIME) ?: 0L)
        }

        fun cancel(key: String) {
            compat.cancel(key, NOTIFICATION_ID)
        }

        /** Removes every shown notification of [ref]. */
        fun cancelRef(ref: String) {
            ours().filter { it.first.startsWith("$ref:") }.forEach { (key, _) -> compat.cancel(key, NOTIFICATION_ID) }
        }

        /** Shown permission and form notifications as (key, ref, pending ids), for reconciling with the server. */
        fun shownPending(): List<Triple<String, String, PushPending>> =
            ours().mapNotNull { (key, extras) ->
                val ref = extras.getString(EXTRA_REF) ?: return@mapNotNull null
                val session = extras.getString(EXTRA_REPLY_SESSION) ?: return@mapNotNull null
                Triple(key, ref, PushPending(session, extras.getString(EXTRA_REQUEST_ID), extras.getString(EXTRA_FORM_ID)))
            }

        private fun ours(): List<Pair<String, Bundle>> =
            system
                ?.activeNotifications
                .orEmpty()
                .filter { it.id == NOTIFICATION_ID && it.tag != null }
                .map { it.tag to it.notification.extras }

        /** What every push notification shares: icon, channel, tap target and its ref. */
        private fun base(
            target: PushTarget,
            channel: PushChannel,
        ): NotificationCompat.Builder =
            NotificationCompat
                .Builder(context, channel.id)
                .setSmallIcon(R.drawable.ic_notification)
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(openSession(target))
                .addExtras(Bundle().apply { putString(EXTRA_REF, target.ref) })

        @SuppressLint("MissingPermission")
        private fun show(
            key: String,
            builder: NotificationCompat.Builder,
        ) {
            if (!canPost()) return
            ensureChannels()
            try {
                compat.notify(key, NOTIFICATION_ID, builder.build())
            } catch (error: SecurityException) {
                DiagnosticLog.warning(DiagnosticLogArea.Push, "push notify refused ${error::class.java.simpleName}")
            }
        }

        private fun lockScreenVersion(channel: PushChannel) =
            NotificationCompat
                .Builder(context, channel.id)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(context.getString(lockScreenText(channel)))
                .build()

        private fun lockScreenText(channel: PushChannel): Int =
            when (channel) {
                PushChannel.NeedsYou -> R.string.push_public_needs_you
                PushChannel.Finished -> R.string.push_public_activity
            }

        private fun pendingExtras(pending: PushPending) =
            Bundle().apply {
                putString(EXTRA_REPLY_SESSION, pending.replySessionId)
                pending.requestId?.let { putString(EXTRA_REQUEST_ID, it) }
                pending.formId?.let { putString(EXTRA_FORM_ID, it) }
            }

        private fun button(
            target: PushTarget,
            action: PushAction,
            slot: Int,
        ): NotificationCompat.Action {
            val request =
                when (action) {
                    PushAction.Reply -> PushReplyRequest.Prompt(requireNotNull(target.sessionId))
                    else -> PushReplyRequest.of(action)
                }
            val label =
                when (action) {
                    is PushAction.Permission ->
                        context.getString(
                            when (action.decision) {
                                "once" -> R.string.component_composer_allow_once
                                "always" -> R.string.push_action_always_allow
                                else -> R.string.component_composer_deny
                            },
                        )
                    is PushAction.FormOption -> action.label
                    is PushAction.FormText -> context.getString(R.string.push_action_answer)
                    PushAction.Reply -> context.getString(R.string.push_action_reply)
                }
            val typed = request.needsText
            // RemoteInput writes the typed text into the fired intent, which needs a mutable PendingIntent.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (typed) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
            val intent =
                PushActionReceiver
                    .intent(context, target, request)
                    .setData(Uri.parse(PushIntentIdentity.action(target.key, slot, typed)))
            val pending = PendingIntent.getBroadcast(context, 0, intent, flags)
            val builder = NotificationCompat.Action.Builder(0, label, pending).setAuthenticationRequired(true)
            if (typed) builder.addRemoteInput(RemoteInput.Builder(PushActionReceiver.KEY_TEXT).setLabel(label).build())
            return builder.build()
        }

        private fun openSession(target: PushTarget): PendingIntent {
            val intent =
                Intent(context, MainActivity::class.java)
                    .setAction(PushDeepLink.ACTION_OPEN)
                    .setData(Uri.parse(PushIntentIdentity.open(target.key)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            PushDeepLink.write(intent, PushDeepLink(target.profileId, target.sessionId, target.directory, target.title))
            return PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun lastPathSegment(directory: String): String? = directory.trimEnd('/').substringAfterLast('/').ifEmpty { null }

        companion object {
            const val NOTIFICATION_ID = 1171
            private const val SENT_VISIBLE_MS = 4_000L
            private const val EXTRA_REF = "dev.opencode.mobile.push.ref"
            private const val EXTRA_REPLY_SESSION = "dev.opencode.mobile.push.replySession"
            private const val EXTRA_REQUEST_ID = "dev.opencode.mobile.push.requestId"
            private const val EXTRA_FORM_ID = "dev.opencode.mobile.push.formId"
            private const val EXTRA_PRESENTATION = "dev.opencode.mobile.push.presentation"
            private const val EXTRA_TIME = "dev.opencode.mobile.push.time"
            private val json = Json { ignoreUnknownKeys = true }
        }
    }
