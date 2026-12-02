package dev.opencode.mobile.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.opencode.mobile.BuildConfig
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.push.ProfilePushRemotes
import dev.opencode.mobile.domain.push.PushAvailability
import dev.opencode.mobile.domain.push.PushDeepLink
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.domain.push.PushPluginSetup
import dev.opencode.mobile.domain.push.PushRegistration
import dev.opencode.mobile.domain.push.PushRegistrationOutcome
import dev.opencode.mobile.domain.push.PushRegistrationRecord
import dev.opencode.mobile.domain.push.PushRelayOrigin
import javax.inject.Inject

/** Push registration as the Notifications setting needs it; [DefaultServerNotificationsBackend] in the app. */
interface ServerNotificationsBackend {
    /** Whether push is switched on; when it isn't the setting is hidden and nothing is asked. */
    val isEnabled: Boolean

    val isAvailable: Boolean

    /** This build's relay origin (`https://host[:port]`); null without a relay. */
    val relayOrigin: String?

    suspend fun profile(profileId: String): ConnectionProfile?

    suspend fun record(profileId: String): PushRegistrationRecord?

    /** Core push on the server; null when the server can't be asked right now. */
    suspend fun availability(profileId: String): PushAvailability?

    /** Whether the notifications plugin answers; null when the server can't be asked right now. */
    suspend fun pluginAvailable(profileId: String): Boolean?

    suspend fun setLevel(
        profileId: String,
        level: PushLevel,
    ): PushRegistrationOutcome

    /** Creates the session that installs the plugin; null when that failed. */
    suspend fun startPluginSetup(profileId: String): PushDeepLink?
}

/** Whether this app may post notifications, and whether the system can be asked (API 33+). */
interface NotificationPermission {
    fun isGranted(): Boolean

    fun canRequest(): Boolean
}

class DefaultServerNotificationsBackend
    @Inject
    constructor(
        private val registration: PushRegistration,
        private val remotes: ProfilePushRemotes,
        private val pluginSetup: PushPluginSetup,
    ) : ServerNotificationsBackend {
        override val isEnabled: Boolean get() = registration.isEnabled

        override val isAvailable: Boolean get() = registration.isAvailable

        override val relayOrigin: String? get() = PushRelayOrigin.parse(BuildConfig.PUSH_RELAY_URL)

        override suspend fun profile(profileId: String): ConnectionProfile? = remotes.profile(profileId)

        override suspend fun record(profileId: String): PushRegistrationRecord? = registration.record(profileId)

        override suspend fun availability(profileId: String): PushAvailability? = registration.availability(profileId)

        override suspend fun pluginAvailable(profileId: String): Boolean? = registration.pluginAvailable(profileId)

        override suspend fun setLevel(
            profileId: String,
            level: PushLevel,
        ): PushRegistrationOutcome = registration.setLevel(profileId, level)

        override suspend fun startPluginSetup(profileId: String): PushDeepLink? = pluginSetup.start(profileId)
    }

class AndroidNotificationPermission
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : NotificationPermission {
        override fun isGranted(): Boolean {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        }

        override fun canRequest(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }
