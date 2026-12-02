package dev.opencode.mobile.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.push.PushAvailability
import dev.opencode.mobile.domain.push.PushClock
import dev.opencode.mobile.domain.push.PushDeepLink
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.domain.push.PushPath
import dev.opencode.mobile.domain.push.PushRegistrationOutcome
import dev.opencode.mobile.domain.push.PushRegistrationRecord
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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

    /** Core push can't be used and the notifications plugin isn't loaded; offers Set Up. */
    PluginNeeded,

    /** Set Up ran; waiting for the plugin's `info` to answer. */
    PluginInstalling,

    /** Registered through the notifications plugin. */
    UsingPlugin,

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
    /**
     * This build's relay origin, for the note that a server owner can allow it instead of
     * installing the plugin. Null when the build has no relay.
     */
    val relayOrigin: String? = null,
) {
    val levels: List<PushLevel> get() = PushLevel.entries

    /** The choices are disabled where no choice could work, and while one is being saved or set up. */
    val canChoose: Boolean
        get() =
            status !in
                setOf(
                    ServerNotificationsStatus.Loading,
                    ServerNotificationsStatus.Unavailable,
                    ServerNotificationsStatus.RequiresV2,
                    ServerNotificationsStatus.Saving,
                    ServerNotificationsStatus.PluginInstalling,
                )
}

sealed interface ServerNotificationsEvent {
    /** Ask for POST_NOTIFICATIONS, then call [ServerNotificationsViewModel.onPermissionResult]. */
    data object RequestPermission : ServerNotificationsEvent

    /** Open the session that installs the plugin, so the user can approve its shell command. */
    data class OpenSession(
        val link: PushDeepLink,
    ) : ServerNotificationsEvent
}

/**
 * Screen Model of a Connection Profile's Notifications setting (#1171): Off, Needs me or
 * Everything, and why a choice can't work. A choice the server didn't take (a missing plugin, or
 * a failure while it was unreachable) stays chosen, and the next foreground sends it again (#1176).
 * Set Up installs the notifications plugin through a session, then polls the plugin for up to
 * [PLUGIN_WAIT_MS] and registers once it answers.
 */
@HiltViewModel
class ServerNotificationsViewModel
    @Inject
    constructor(
        private val backend: ServerNotificationsBackend,
        private val permission: NotificationPermission,
        private val clock: PushClock,
    ) : ViewModel() {
        private val mutableState =
            MutableStateFlow(ServerNotificationsUiState(isVisible = backend.isEnabled, relayOrigin = backend.relayOrigin))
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
            val settled = state.status == ServerNotificationsStatus.Ready || state.status == ServerNotificationsStatus.UsingPlugin
            if (level == state.level && settled) return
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

        /** Tries the shown choice again, after a failure, a missing plugin or a permission change. */
        fun retry() {
            val id = profileId ?: return
            if (!mutableState.value.isVisible || work?.isActive == true) return
            val level = mutableState.value.level
            if (level == PushLevel.Off) refresh() else saveWithPermission(id, level)
        }

        /**
         * Set Up: start the install session and open it, then wait for the plugin. Once it answers,
         * the shown level is registered (Off just becomes ready to choose).
         */
        fun setUpPlugin() {
            val id = profileId ?: return
            val state = mutableState.value
            if (!state.isVisible || work?.isActive == true || state.status != ServerNotificationsStatus.PluginNeeded) return
            mutableState.update { it.copy(status = ServerNotificationsStatus.PluginInstalling) }
            work =
                viewModelScope.launch {
                    val link = backend.startPluginSetup(id)
                    if (link == null) {
                        mutableState.update { it.copy(status = ServerNotificationsStatus.Failed) }
                        return@launch
                    }
                    eventChannel.send(ServerNotificationsEvent.OpenSession(link))
                    if (!waitForPlugin(id)) {
                        mutableState.update { it.copy(status = ServerNotificationsStatus.PluginNeeded) }
                        return@launch
                    }
                    val level = mutableState.value.level
                    if (level == PushLevel.Off) {
                        mutableState.update { it.copy(status = ServerNotificationsStatus.Ready) }
                    } else {
                        applyOutcome(id, level, previous = level, outcome = backend.setLevel(id, level))
                    }
                }
        }

        /** Polls the plugin's `info` until it answers or [PLUGIN_WAIT_MS] pass. */
        private suspend fun waitForPlugin(profileId: String): Boolean {
            val deadline = clock.nowMillis() + PLUGIN_WAIT_MS
            while (true) {
                if (backend.pluginAvailable(profileId) == true) return true
                if (clock.nowMillis() + PLUGIN_POLL_MS > deadline) return false
                delay(PLUGIN_POLL_MS)
            }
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
            work = viewModelScope.launch { applyOutcome(profileId, level, previous, backend.setLevel(profileId, level)) }
        }

        private suspend fun applyOutcome(
            profileId: String,
            level: PushLevel,
            previous: PushLevel,
            outcome: PushRegistrationOutcome,
        ) {
            val next =
                when (outcome) {
                    PushRegistrationOutcome.Registered -> level to registeredStatus(backend.record(profileId))
                    PushRegistrationOutcome.Unregistered -> level to ServerNotificationsStatus.Ready
                    // Not saved without a relay: the choice goes back.
                    PushRegistrationOutcome.Unavailable -> previous to outcome.toStatus()
                    // Kept, so a refresh, a retry or the plugin can still make it work.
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
                    PushAvailability.NotOffered ->
                        if (level == PushLevel.Off && backend.pluginAvailable(profileId) == false) {
                            ServerNotificationsStatus.PluginNeeded
                        } else {
                            savedStatus(record, level)
                        }
                    PushAvailability.Offered, null -> savedStatus(record, level)
                }
            mutableState.value = ServerNotificationsUiState(name, level, status, relayOrigin = backend.relayOrigin)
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
                else -> registeredStatus(record)
            }

        private fun registeredStatus(record: PushRegistrationRecord?): ServerNotificationsStatus =
            if (record?.registeredPath == PushPath.Plugin) ServerNotificationsStatus.UsingPlugin else ServerNotificationsStatus.Ready

        private fun PushRegistrationOutcome.toStatus(): ServerNotificationsStatus =
            when (this) {
                PushRegistrationOutcome.Registered, PushRegistrationOutcome.Unregistered -> ServerNotificationsStatus.Ready
                PushRegistrationOutcome.Unavailable -> ServerNotificationsStatus.Unavailable
                PushRegistrationOutcome.Unsupported -> ServerNotificationsStatus.RequiresV2
                PushRegistrationOutcome.PluginNeeded -> ServerNotificationsStatus.PluginNeeded
                PushRegistrationOutcome.NoToken, PushRegistrationOutcome.ProfileMissing, PushRegistrationOutcome.Failed ->
                    ServerNotificationsStatus.Failed
            }

        companion object {
            /** How long Set Up waits for the plugin to load. */
            const val PLUGIN_WAIT_MS = 60_000L

            /** How often it asks the plugin's `info` meanwhile. */
            const val PLUGIN_POLL_MS = 2_000L
        }
    }
