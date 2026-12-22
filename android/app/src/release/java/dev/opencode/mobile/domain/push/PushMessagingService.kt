package dev.opencode.mobile.domain.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * Release-only FCM entry point (#1171). A new token re-registers every profile; a message is the
 * relay's data-only envelope, handled on FCM's worker thread before this call returns.
 */
@AndroidEntryPoint
class PushMessagingService : FirebaseMessagingService() {
    @Inject lateinit var handler: PushMessageHandler

    @Inject lateinit var coordinator: PushCoordinator

    override fun onNewToken(token: String) = coordinator.onNewToken()

    override fun onMessageReceived(message: RemoteMessage) = runBlocking { handler.handle(message.data) }
}
