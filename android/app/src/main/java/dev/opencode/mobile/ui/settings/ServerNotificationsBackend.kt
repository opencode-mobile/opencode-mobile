package dev.opencode.mobile.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.push.ProfilePushRemotes
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.domain.push.PushRegistration
import dev.opencode.mobile.domain.push.PushRegistrationOutcome
import dev.opencode.mobile.domain.push.PushRegistrationRecord
import dev.opencode.mobile.domain.push.ServerPushProbe
import dev.opencode.mobile.network.ActiveConnectionManager
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/** Push registration as the Notifications setting needs it; [DefaultServerNotificationsBackend] in the app. */
interface ServerNotificationsBackend {
    val isAvailable: Boolean

    suspend fun profile(profileId: String): ConnectionProfile?

    /** Every saved profile, in the order the Servers screen lists them. */
    suspend fun profiles(): List<ConnectionProfile>

    /** The active profile's id; null when none is active. */
    fun activeProfileId(): String?

    suspend fun record(profileId: String): PushRegistrationRecord?

    /**
     * One check of the server: protocol, opencode version and core push (#1273). Null when the
     * profile is gone or the server can't be asked right now.
     */
    suspend fun probe(profileId: String): ServerPushProbe?

    suspend fun setLevel(
        profileId: String,
        level: PushLevel,
    ): PushRegistrationOutcome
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
        private val activeConnectionManager: ActiveConnectionManager,
    ) : ServerNotificationsBackend {
        override val isAvailable: Boolean get() = registration.isAvailable

        override suspend fun profile(profileId: String): ConnectionProfile? = remotes.profile(profileId)

        override suspend fun profiles(): List<ConnectionProfile> = remotes.profiles()

        override fun activeProfileId(): String? = activeConnectionManager.currentProfile()?.id

        override suspend fun record(profileId: String): PushRegistrationRecord? = registration.record(profileId)

        override suspend fun probe(profileId: String): ServerPushProbe? {
            val profile = remotes.profile(profileId) ?: return null
            return try {
                remotes.probePush(profile)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Expected while a server is asleep or off this network; the screen offers Retry.
                DiagnosticLog.warning(DiagnosticLogArea.Push, "push probe failed id=$profileId", error)
                null
            }
        }

        override suspend fun setLevel(
            profileId: String,
            level: PushLevel,
        ): PushRegistrationOutcome = registration.setLevel(profileId, level)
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
