package dev.opencode.mobile.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileIdentity
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.domain.text.UiText
import kotlinx.coroutines.CoroutineScope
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

/** Where a server sits on the Notifications screen (#1273). */
enum class NotificationsServerSection {
    /** Offers core push, or couldn't be reached to say otherwise. */
    Ready,

    /** A v2 server on an opencode before 2.4.5, or one that doesn't offer core push. */
    NeedsUpdate,

    /** A v1 server. */
    RequiresV2,
}

/** The status pill of a server card. */
enum class NotificationsServerPill {
    On,
    Off,

    /** A level other than Off while the system blocks this app's notifications. */
    Blocked,
    Saving,
    UpdateNeeded,
    NotSupported,
}

/** One saved server on the Notifications screen. */
data class NotificationsServerRow(
    val profileId: String,
    /** The profile's display name: user content, shown as is. */
    val name: String,
    /** Host and port, for the second line when the version isn't known. */
    val hostLabel: String,
    val isActive: Boolean,
    val notifications: ServerNotificationsUiState,
    /** Check again is running for this server. */
    val checking: Boolean = false,
) {
    val section: NotificationsServerSection
        get() =
            when {
                notifications.status == ServerNotificationsStatus.RequiresV2 -> NotificationsServerSection.RequiresV2
                notifications.needsServerUpdate -> NotificationsServerSection.NeedsUpdate
                else -> NotificationsServerSection.Ready
            }

    val version: String? get() = notifications.serverVersion

    /** Sends notifications now, as far as the app knows: ready, with a level other than Off. */
    val isOn: Boolean get() = section == NotificationsServerSection.Ready && notifications.level != PushLevel.Off

    fun pill(permissionDenied: Boolean): NotificationsServerPill =
        when (section) {
            NotificationsServerSection.NeedsUpdate -> NotificationsServerPill.UpdateNeeded
            NotificationsServerSection.RequiresV2 -> NotificationsServerPill.NotSupported
            NotificationsServerSection.Ready ->
                when {
                    notifications.status == ServerNotificationsStatus.Saving -> NotificationsServerPill.Saving
                    notifications.level == PushLevel.Off -> NotificationsServerPill.Off
                    permissionDenied || notifications.status == ServerNotificationsStatus.PermissionDenied ->
                        NotificationsServerPill.Blocked
                    else -> NotificationsServerPill.On
                }
        }
}

data class NotificationsSettingsUiState(
    /** False until the saved profiles have been read. */
    val loaded: Boolean = false,
    /** False in builds without push (debug, Firebase-free or relay-less). */
    val available: Boolean = true,
    /** The system blocks this app's notifications. */
    val permissionDenied: Boolean = false,
    /** Every saved server, in the order the Servers screen lists them. */
    val rows: List<NotificationsServerRow> = emptyList(),
) {
    val readyRows: List<NotificationsServerRow> get() = rows.filter { it.section == NotificationsServerSection.Ready }

    /** Too-old and v1 servers, in list order. */
    val needsSetupRows: List<NotificationsServerRow> get() = rows.filter { it.section != NotificationsServerSection.Ready }

    val onCount: Int get() = rows.count { it.isOn }

    val updateCount: Int get() = rows.count { it.section == NotificationsServerSection.NeedsUpdate }

    /** Whether the system block matters: some server has a level other than Off. */
    val showsPermissionBanner: Boolean
        get() =
            available &&
                rows.any {
                    val blocked = permissionDenied && it.notifications.level != PushLevel.Off
                    blocked || it.notifications.status == ServerNotificationsStatus.PermissionDenied
                }

    fun row(profileId: String): NotificationsServerRow? = rows.firstOrNull { it.profileId == profileId }

    /** "On for 1 of 4 servers", or "Off for all servers". */
    val countSummary: UiText
        get() =
            if (onCount == 0) {
                UiText.resource(R.string.push_settings_summary_off_all)
            } else {
                UiText.plural(R.plurals.push_settings_summary_on, rows.size, onCount, rows.size)
            }

    /** The Settings root row's subtitle. */
    val settingsSummary: UiText
        get() =
            when {
                !available -> UiText.resource(R.string.push_settings_status_unavailable)
                rows.isEmpty() -> UiText.resource(R.string.push_settings_summary_no_servers)
                showsPermissionBanner -> UiText.resource(R.string.push_settings_summary_system_off)
                updateCount > 0 ->
                    UiText.resource(
                        R.string.push_settings_summary_joined,
                        countSummary,
                        UiText.plural(R.plurals.push_settings_summary_needs_update, updateCount),
                    )
                else -> countSummary
            }

    /** The Notifications screen's top bar subtitle. */
    val screenSubtitle: UiText?
        get() =
            when {
                !available || rows.isEmpty() -> null
                else -> UiText.plural(R.plurals.push_settings_summary_on, rows.size, onCount, rows.size)
            }

    /** The Edit server row's subtitle for [profileId]: this server's state. */
    fun editRowSummary(profileId: String): UiText? {
        if (!available) return UiText.resource(R.string.push_settings_status_unavailable)
        val row = row(profileId) ?: return null
        return when (row.section) {
            NotificationsServerSection.NeedsUpdate -> UiText.resource(R.string.push_settings_row_update)
            NotificationsServerSection.RequiresV2 -> UiText.resource(R.string.push_settings_row_requires_v2)
            NotificationsServerSection.Ready ->
                if (row.pill(permissionDenied) == NotificationsServerPill.Blocked) {
                    UiText.resource(R.string.push_settings_summary_system_off)
                } else {
                    UiText.resource(row.notifications.level.titleRes())
                }
        }
    }
}

/** One-off things the Notifications screen shows or asks for. */
sealed interface NotificationsSettingsEvent {
    /** Ask for POST_NOTIFICATIONS, then call [NotificationsSettingsViewModel.onPermissionResult]. */
    data object RequestPermission : NotificationsSettingsEvent

    /** Check again found the server still too old. [version] is null when it didn't say. */
    data class StillOutdated(
        val serverName: String,
        val version: String?,
    ) : NotificationsSettingsEvent
}

/**
 * Screen Model of the Notifications screen in Settings (#1273): every saved server with its own
 * Notifications setting, sorted into Ready and Needs setup on the server, and the summary the
 * Settings root and Edit server show.
 *
 * Each server has its own [ServerNotificationsController], so a choice for one never changes
 * another. The saved levels show at once; each server is checked once per [refresh] (protocol,
 * opencode version and core push in one probe), and the update counts follow when the checks end.
 */
@HiltViewModel
class NotificationsSettingsViewModel
    @Inject
    constructor(
        private val backend: ServerNotificationsBackend,
        private val permission: NotificationPermission,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(NotificationsSettingsUiState(available = backend.isAvailable))
        val state: StateFlow<NotificationsSettingsUiState> = mutableState.asStateFlow()

        private val eventChannel = Channel<NotificationsSettingsEvent>(Channel.BUFFERED)
        val events: Flow<NotificationsSettingsEvent> = eventChannel.receiveAsFlow()

        /** One per saved profile, each in its own child scope so a removed profile's work stops. */
        private val controllers = linkedMapOf<String, ControllerHandle>()

        private class ControllerHandle(
            val controller: ServerNotificationsController,
            val job: Job,
        )

        /** The server whose choice waits for the permission prompt. */
        private var permissionRequester: String? = null
        private var loading: Job? = null

        /** Reads the saved servers again and checks each one; also on return from system settings. */
        fun refresh() {
            if (loading?.isActive == true) return
            loading = viewModelScope.launch { reload() }
        }

        fun select(
            profileId: String,
            level: PushLevel,
        ) {
            if (!mutableState.value.available) return
            controllers[profileId]?.controller?.select(level)
        }

        fun retry(profileId: String) {
            controllers[profileId]?.controller?.retry()
        }

        fun onPermissionResult(granted: Boolean) {
            val requester = permissionRequester ?: return
            permissionRequester = null
            controllers[requester]?.controller?.onPermissionResult(granted)
            publishPermission()
        }

        /** Checks [profileId]'s server again; a server still too old says so in a snackbar. */
        fun checkAgain(profileId: String) {
            val handle = controllers[profileId] ?: return
            val row = mutableState.value.row(profileId) ?: return
            if (row.checking) return
            setChecking(profileId, true)
            viewModelScope.launch {
                try {
                    handle.controller.checkAgain()
                } finally {
                    setChecking(profileId, false)
                }
                // The controller's own state: the row's copy is updated by a collector that may not
                // have run yet.
                val after =
                    mutableState.value.row(profileId)?.copy(notifications = handle.controller.state.value)
                        ?: return@launch
                if (after.section == NotificationsServerSection.NeedsUpdate) {
                    eventChannel.trySend(NotificationsSettingsEvent.StillOutdated(after.name, after.version))
                }
            }
        }

        private fun setChecking(
            profileId: String,
            checking: Boolean,
        ) {
            mutableState.update { state ->
                state.copy(rows = state.rows.map { if (it.profileId == profileId) it.copy(checking = checking) else it })
            }
        }

        private suspend fun reload() {
            val profiles = backend.profiles()
            val activeId = backend.activeProfileId()
            syncControllers(profiles)
            publishPermission()
            mutableState.update { state ->
                state.copy(
                    loaded = true,
                    available = backend.isAvailable,
                    rows = profiles.map { profile -> rowFor(profile, activeId, state.row(profile.id)?.checking ?: false) },
                )
            }
            controllers.values.forEach { it.controller.refresh() }
        }

        private fun rowFor(
            profile: ConnectionProfile,
            activeId: String?,
            checking: Boolean,
        ): NotificationsServerRow {
            val controllerState = controllers[profile.id]?.controller?.state?.value ?: ServerNotificationsUiState()
            return NotificationsServerRow(
                profileId = profile.id,
                name = profile.displayName,
                hostLabel = ConnectionProfileIdentity.hostLabel(profile.baseUrl),
                isActive = profile.id == activeId,
                notifications = controllerState,
                checking = checking,
            )
        }

        /** Adds a controller for each new profile and stops those of removed ones. */
        private fun syncControllers(profiles: List<ConnectionProfile>) {
            val ids = profiles.map { it.id }.toSet()
            controllers.keys.filter { it !in ids }.forEach { id ->
                controllers.remove(id)?.job?.cancel()
            }
            profiles.forEach { profile ->
                if (profile.id in controllers) return@forEach
                val job = Job(viewModelScope.coroutineContext[Job])
                val scope = CoroutineScope(viewModelScope.coroutineContext + job)
                val controller = ServerNotificationsController(profile.id, scope, backend, permission)
                controllers[profile.id] = ControllerHandle(controller, job)
                scope.launch {
                    controller.state.collect { notifications ->
                        mutableState.update { state ->
                            state.copy(
                                rows =
                                    state.rows.map { row ->
                                        if (row.profileId == profile.id) row.copy(notifications = notifications) else row
                                    },
                            )
                        }
                        publishPermission()
                    }
                }
                scope.launch {
                    controller.events.collect { event ->
                        when (event) {
                            ServerNotificationsEvent.RequestPermission -> {
                                permissionRequester = profile.id
                                eventChannel.trySend(NotificationsSettingsEvent.RequestPermission)
                            }
                        }
                    }
                }
            }
        }

        private fun publishPermission() {
            val denied = !permission.isGranted()
            if (mutableState.value.permissionDenied != denied) {
                mutableState.update { it.copy(permissionDenied = denied) }
            }
        }
    }

/** The title of a notification level. */
internal fun PushLevel.titleRes(): Int =
    when (this) {
        PushLevel.Off -> R.string.push_settings_level_off
        PushLevel.NeedsMe -> R.string.push_settings_level_needs_me
        PushLevel.Everything -> R.string.push_settings_level_everything
    }

/** The one-line description of a notification level. */
internal fun PushLevel.subtitleRes(): Int =
    when (this) {
        PushLevel.Off -> R.string.push_settings_level_off_subtitle
        PushLevel.NeedsMe -> R.string.push_settings_level_needs_me_subtitle
        PushLevel.Everything -> R.string.push_settings_level_everything_subtitle
    }
