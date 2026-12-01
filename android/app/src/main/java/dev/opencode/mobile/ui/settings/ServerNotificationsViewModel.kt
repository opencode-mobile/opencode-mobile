package dev.opencode.mobile.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.push.ProfilePushRemotes
import dev.opencode.mobile.domain.push.PushAvailability
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.domain.push.PushRegistration
import dev.opencode.mobile.domain.push.PushRegistrationOutcome
import dev.opencode.mobile.domain.push.PushRegistrationRecord
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the Notifications setting of a Connection Profile says under its choices (#1171). */
enum class ServerNotificationsStatus {
    Loading,

    /** Debug, Firebase-free or relay-less builds. */
    Unavailable,

    /** A v1 server. */
    RequiresV2,

    /** The server answered 404 to `GET /api/experimental/push`. */
    NotOffered,

    /** The server's allowlist refused this app's relay; the choice is kept for a retry. */
    RelayNotAllowed,

    /** The system blocks this app's notifications. */
    PermissionDenied,

    /** A network, relay or server failure. */
    Failed,

    Saving,
    Ready,
}

data class ServerNotificationsUiState(
    val profileName: String = "",
    val level: PushLevel = PushLevel.Off,
    val status: ServerNotificationsStatus = ServerNotificationsStatus.Loading,
    /** False while push is switched off: the section isn't shown at all. */
    val isVisible: Boolean = true,
) {
    val levels: List<PushLevel> get() = PushLevel.entries

    /** The choices are disabled where no choice could work, and while one is being saved. */
    val canChoose: Boolean
        get() =
            status !in
                setOf(
                    ServerNotificationsStatus.Loading,
                    ServerNotificationsStatus.Unavailable,
                    ServerNotificationsStatus.RequiresV2,
                    ServerNotificationsStatus.NotOffered,
                    ServerNotificationsStatus.Saving,
                )
}

sealed interface ServerNotificationsEvent {
    /** Ask for POST_NOTIFICATIONS, then call [ServerNotificationsViewModel.onPermissionResult]. */
    data object RequestPermission : ServerNotificationsEvent
}

/** Push registration as the Notifications setting needs it; [DefaultServerNotificationsBackend] in the app. */
interface ServerNotificationsBackend {
    /** Whether push is switched on; when it isn't the setting is hidden and nothing is asked. */
    val isEnabled: Boolean

    val isAvailable: Boolean

    suspend fun profile(profileId: String): ConnectionProfile?

    suspend fun record(profileId: String): PushRegistrationRecord?

    /** Null when the server can't be asked right now. */
    suspend fun availability(profileId: String): PushAvailability?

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
    ) : ServerNotificationsBackend {
        override val isEnabled: Boolean get() = registration.isEnabled

        override val isAvailable: Boolean get() = registration.isAvailable

        override suspend fun profile(profileId: String): ConnectionProfile? = remotes.profile(profileId)

        override suspend fun record(profileId: String): PushRegistrationRecord? = registration.record(profileId)

        override suspend fun availability(profileId: String): PushAvailability? = registration.availability(profileId)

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

/**
 * Screen Model of a Connection Profile's Notifications setting (#1171): Off, Needs me or
 * Everything, and why a choice can't work. A choice is saved only once the server accepts it,
 * except a relay refusal, which keeps the choice so a later retry can succeed.
 */
@HiltViewModel
class ServerNotificationsViewModel
    @Inject
    constructor(
        private val backend: ServerNotificationsBackend,
        private val permission: NotificationPermission,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(ServerNotificationsUiState(isVisible = backend.isEnabled))
        val state: StateFlow<ServerNotificationsUiState> = mutableState.asStateFlow()

        private val eventChannel = Channel<ServerNotificationsEvent>(Channel.BUFFERED)
        val events: Flow<ServerNotificationsEvent> = eventChannel.receiveAsFlow()

        private var profileId: String? = null
        private var pendingLevel: PushLevel? = null
        private var work: Job? = null

        fun bind(profileId: String) {
            if (this.profileId == profileId) return
            this.profileId = profileId
            refresh()
        }

        /** Reads the saved choice and the server again; also after the user returns from system settings. */
        fun refresh() {
            val id = profileId ?: return
            if (work?.isActive == true) return
            work = viewModelScope.launch { load(id) }
        }

        fun select(level: PushLevel) {
            val id = profileId ?: return
            val state = mutableState.value
            if (!state.isVisible || !state.canChoose || work?.isActive == true) return
            if (level == state.level && state.status == ServerNotificationsStatus.Ready) return
            saveWithPermission(id, level)
        }

        fun onPermissionResult(granted: Boolean) {
            val id = profileId ?: return
            val level = pendingLevel ?: return
            pendingLevel = null
            if (granted) {
                save(id, level)
            } else {
                mutableState.update { it.copy(level = level, status = ServerNotificationsStatus.PermissionDenied) }
            }
        }

        /** Tries the shown choice again, after a failure, a relay refusal or a permission change. */
        fun retry() {
            val id = profileId ?: return
            if (!mutableState.value.isVisible || work?.isActive == true) return
            val level = mutableState.value.level
            if (level == PushLevel.Off) refresh() else saveWithPermission(id, level)
        }

        private fun saveWithPermission(
            profileId: String,
            level: PushLevel,
        ) {
            if (level == PushLevel.Off || permission.isGranted()) {
                save(profileId, level)
                return
            }
            if (permission.canRequest()) {
                pendingLevel = level
                eventChannel.trySend(ServerNotificationsEvent.RequestPermission)
            } else {
                mutableState.update { it.copy(level = level, status = ServerNotificationsStatus.PermissionDenied) }
            }
        }

        private fun save(
            profileId: String,
            level: PushLevel,
        ) {
            if (work?.isActive == true) return
            val previous = mutableState.value
            mutableState.update { it.copy(level = level, status = ServerNotificationsStatus.Saving) }
            work =
                viewModelScope.launch {
                    val outcome = backend.setLevel(profileId, level)
                    mutableState.update {
                        when (outcome) {
                            PushRegistrationOutcome.Registered, PushRegistrationOutcome.Unregistered ->
                                it.copy(level = level, status = ServerNotificationsStatus.Ready)
                            PushRegistrationOutcome.RelayNotAllowed ->
                                it.copy(level = level, status = ServerNotificationsStatus.RelayNotAllowed)
                            // Not saved: the choice goes back to what the server has.
                            else -> it.copy(level = previous.level, status = outcome.toStatus())
                        }
                    }
                }
        }

        private suspend fun load(profileId: String) {
            if (!backend.isEnabled) {
                mutableState.value = ServerNotificationsUiState(isVisible = false)
                return
            }
            val profile = backend.profile(profileId)
            val name = profile?.displayName.orEmpty()
            if (!backend.isAvailable) {
                mutableState.value = ServerNotificationsUiState(name, PushLevel.Off, ServerNotificationsStatus.Unavailable)
                return
            }
            if (profile?.serverProtocol == ServerProtocol.V1) {
                mutableState.value = ServerNotificationsUiState(name, PushLevel.Off, ServerNotificationsStatus.RequiresV2)
                return
            }
            val record = backend.record(profileId)
            val level = record?.desired ?: PushLevel.Off
            mutableState.update { it.copy(profileName = name, level = level, isVisible = true) }
            val status =
                when (backend.availability(profileId)) {
                    PushAvailability.Unsupported -> ServerNotificationsStatus.RequiresV2
                    PushAvailability.NotOffered -> ServerNotificationsStatus.NotOffered
                    PushAvailability.Offered, null -> savedStatus(record, level)
                }
            mutableState.value = ServerNotificationsUiState(name, level, status)
        }

        private fun savedStatus(
            record: PushRegistrationRecord?,
            level: PushLevel,
        ): ServerNotificationsStatus =
            when {
                level == PushLevel.Off -> ServerNotificationsStatus.Ready
                !permission.isGranted() -> ServerNotificationsStatus.PermissionDenied
                record != null && record.accepted != record.desired ->
                    record.lastFailure
                        ?.let { name -> PushRegistrationOutcome.entries.firstOrNull { it.name == name } }
                        ?.toStatus() ?: ServerNotificationsStatus.Failed
                else -> ServerNotificationsStatus.Ready
            }

        private fun PushRegistrationOutcome.toStatus(): ServerNotificationsStatus =
            when (this) {
                PushRegistrationOutcome.Registered, PushRegistrationOutcome.Unregistered -> ServerNotificationsStatus.Ready
                PushRegistrationOutcome.Unavailable -> ServerNotificationsStatus.Unavailable
                PushRegistrationOutcome.Unsupported -> ServerNotificationsStatus.RequiresV2
                PushRegistrationOutcome.NotOffered -> ServerNotificationsStatus.NotOffered
                PushRegistrationOutcome.RelayNotAllowed -> ServerNotificationsStatus.RelayNotAllowed
                PushRegistrationOutcome.NoToken, PushRegistrationOutcome.ProfileMissing, PushRegistrationOutcome.Failed ->
                    ServerNotificationsStatus.Failed
            }
    }
