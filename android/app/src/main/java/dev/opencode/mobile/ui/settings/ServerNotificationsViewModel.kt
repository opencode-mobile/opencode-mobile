package dev.opencode.mobile.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.push.PushAvailability
import dev.opencode.mobile.domain.push.PushLevel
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

    /**
     * A v2 server whose core push can't be used: it has no push API, or it refused this app's
     * relay (opencode before 2.4.5). The choice is kept and sent again once the server is updated.
     */
    ServerUpdateNeeded,

    /** The system blocks this app's notifications. */
    PermissionDenied,

    /** A network, relay or server failure. The choice is kept and sent again on the next foreground. */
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
                    ServerNotificationsStatus.Saving,
                )
}

sealed interface ServerNotificationsEvent {
    /** Ask for POST_NOTIFICATIONS, then call [ServerNotificationsViewModel.onPermissionResult]. */
    data object RequestPermission : ServerNotificationsEvent
}

/**
 * Screen Model of a Connection Profile's Notifications setting (#1171): Off, Needs me or
 * Everything, and why a choice can't work. A choice the server didn't take (a server too old for
 * core push, or a failure while it was unreachable) stays chosen, and the next foreground sends it
 * again (#1176).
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

        /** Tries the shown choice again, after a failure, a server update or a permission change. */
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
            val previous = mutableState.value.level
            mutableState.update { it.copy(level = level, status = ServerNotificationsStatus.Saving) }
            work = viewModelScope.launch { applyOutcome(level, previous, backend.setLevel(profileId, level)) }
        }

        private fun applyOutcome(
            level: PushLevel,
            previous: PushLevel,
            outcome: PushRegistrationOutcome,
        ) {
            val next =
                when (outcome) {
                    PushRegistrationOutcome.Registered, PushRegistrationOutcome.Unregistered -> level to ServerNotificationsStatus.Ready
                    // Not saved without a relay: the choice goes back.
                    PushRegistrationOutcome.Unavailable -> previous to outcome.toStatus()
                    // Kept, so a refresh, a retry or a server update can still make it work.
                    else -> level to outcome.toStatus()
                }
            mutableState.update { it.copy(level = next.first, status = next.second) }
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
                    PushAvailability.NotOffered -> ServerNotificationsStatus.ServerUpdateNeeded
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
                    record.lastFailureOutcome?.toStatus() ?: ServerNotificationsStatus.Failed
                else -> ServerNotificationsStatus.Ready
            }

        private fun PushRegistrationOutcome.toStatus(): ServerNotificationsStatus =
            when (this) {
                PushRegistrationOutcome.Registered, PushRegistrationOutcome.Unregistered -> ServerNotificationsStatus.Ready
                PushRegistrationOutcome.Unavailable -> ServerNotificationsStatus.Unavailable
                PushRegistrationOutcome.Unsupported -> ServerNotificationsStatus.RequiresV2
                PushRegistrationOutcome.ServerUpdateNeeded -> ServerNotificationsStatus.ServerUpdateNeeded
                PushRegistrationOutcome.NoToken, PushRegistrationOutcome.ProfileMissing, PushRegistrationOutcome.Failed ->
                    ServerNotificationsStatus.Failed
            }
    }
