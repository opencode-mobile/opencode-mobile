package dev.opencode.mobile.ui.settings

import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.push.PushAvailability
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.domain.push.PushRegistrationOutcome
import dev.opencode.mobile.domain.push.PushRegistrationRecord
import dev.opencode.mobile.domain.releasenotes.SemanticVersion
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
    /** The latest choice; it moves as soon as a level is tapped, before the server answers. */
    val level: PushLevel = PushLevel.Off,
    val status: ServerNotificationsStatus = ServerNotificationsStatus.Loading,
    /** The opencode version the server last reported (#1273); null until a check reached it. */
    val serverVersion: String? = null,
) {
    val levels: List<PushLevel> get() = PushLevel.entries

    /** The choices are disabled only where no choice could work; never while one is being saved. */
    val canChoose: Boolean
        get() =
            status !in
                setOf(
                    ServerNotificationsStatus.Loading,
                    ServerNotificationsStatus.Unavailable,
                    ServerNotificationsStatus.RequiresV2,
                )

    /**
     * The server runs an opencode without core push for this app: it said so, or it reported a
     * version before [CORE_PUSH_VERSION].
     */
    val needsServerUpdate: Boolean
        get() =
            status == ServerNotificationsStatus.ServerUpdateNeeded ||
                (
                    status != ServerNotificationsStatus.RequiresV2 &&
                        status != ServerNotificationsStatus.Unavailable &&
                        isBeforeCorePush(serverVersion)
                )

    companion object {
        /** The first opencode release that sends core push to this app's relay. */
        val CORE_PUSH_VERSION = SemanticVersion(2, 4, 5)

        /** False for an unreadable version, and for 0.x, which local development builds of opencode report. */
        fun isBeforeCorePush(version: String?): Boolean =
            SemanticVersion.parse(version)?.takeIf { it.major > 0 }?.let { it < CORE_PUSH_VERSION } ?: false
    }
}

sealed interface ServerNotificationsEvent {
    /** Ask for POST_NOTIFICATIONS, then call [ServerNotificationsController.onPermissionResult]. */
    data object RequestPermission : ServerNotificationsEvent
}

/**
 * One Connection Profile's Notifications setting (#1171, #1273): Off, Needs me or Everything, and
 * why a choice can't work. The Notifications screen holds one per saved server, each on its own,
 * so a choice for one server never touches another. A choice the server didn't take (a server too
 * old for core push, or a failure while it was unreachable) stays chosen, and the next foreground
 * sends it again (#1176).
 *
 * A tap shows its level at once and applies right away. Each tap gets a number, and only the
 * outcome of the latest tap sets the level and status. Saves run one at a time and are never
 * cancelled: a tap while one is sent waits for it, then the latest choice is sent unless it is the
 * level just sent. A choice that can't apply (permission refused, no relay, a v1 server) goes back
 * to the level in effect.
 *
 * [scope] is the owner's (the Screen Model's); its cancellation stops loads, and a save in flight
 * ends with it.
 */
class ServerNotificationsController(
    val profileId: String,
    private val scope: CoroutineScope,
    private val backend: ServerNotificationsBackend,
    private val permission: NotificationPermission,
) {
    private val mutableState = MutableStateFlow(ServerNotificationsUiState())
    val state: StateFlow<ServerNotificationsUiState> = mutableState.asStateFlow()

    private val eventChannel = Channel<ServerNotificationsEvent>(Channel.BUFFERED)
    val events: Flow<ServerNotificationsEvent> = eventChannel.receiveAsFlow()

    private data class Choice(
        val level: PushLevel,
        val tap: Int,
    )

    /** The number of the latest tap; also tells a load that started earlier not to overwrite it. */
    private var latestTap = 0

    /** A choice waiting for the permission prompt's answer. */
    private var pendingChoice: Choice? = null

    /** The choice to send once the save in flight finishes. */
    private var queuedChoice: Choice? = null

    /** The level being sent right now. */
    private var sendingLevel: PushLevel? = null

    /** The level in effect: what the registration keeps as the choice. */
    private var keptLevel: PushLevel = PushLevel.Off

    /** What the last check that reached the server said about core push. */
    private var lastAvailability: PushAvailability? = null
    private var loading: Job? = null
    private var saving: Job? = null

    /** Reads the saved choice and the server again; also after the user returns from system settings. */
    fun refresh() {
        if (loading?.isActive == true || saving?.isActive == true) return
        loading = scope.launch { load() }
    }

    /**
     * Checks the server again now, for Check again (#1273), and returns once that check is done.
     * A server that now offers core push gets its kept choice sent again, and this waits for that.
     */
    suspend fun checkAgain() {
        saving?.join()
        loading?.join()
        val check = scope.launch { load() }
        loading = check
        check.join()
        val state = mutableState.value
        val resend =
            state.status == ServerNotificationsStatus.ServerUpdateNeeded &&
                lastAvailability == PushAvailability.Offered &&
                state.level != PushLevel.Off &&
                permission.isGranted()
        if (resend) {
            choose(state.level)
            saving?.join()
        }
    }

    fun select(level: PushLevel) {
        val state = mutableState.value
        if (!state.canChoose || level == state.level && state.status in settledOrSaving) return
        choose(level)
    }

    fun onPermissionResult(granted: Boolean) {
        val choice = pendingChoice ?: return
        pendingChoice = null
        // A later tap replaced this choice; that one is what counts now.
        if (choice.tap != latestTap) return
        if (granted) enqueueSave(choice) else denyPermission()
    }

    /** Whether this setting waits for the permission prompt's answer. */
    val awaitsPermission: Boolean get() = pendingChoice != null

    /** Tries the shown choice again, after a failure, a server update or a permission change. */
    fun retry() {
        if (saving?.isActive == true) return
        val level = mutableState.value.level
        if (level == PushLevel.Off) refresh() else choose(level)
    }

    private fun choose(level: PushLevel) {
        latestTap += 1
        val choice = Choice(level, latestTap)
        // This tap replaces whatever earlier one still waits to be sent or for the prompt.
        pendingChoice = null
        queuedChoice = null
        mutableState.update { it.copy(level = level) }
        when {
            level == PushLevel.Off || permission.isGranted() -> enqueueSave(choice)
            permission.canRequest() -> {
                pendingChoice = choice
                eventChannel.trySend(ServerNotificationsEvent.RequestPermission)
            }
            else -> denyPermission()
        }
    }

    /** Not sent: the choice goes back to the level in effect, counting the one being sent. */
    private fun denyPermission() {
        val inEffect = sendingLevel ?: keptLevel
        mutableState.update { it.copy(level = inEffect, status = ServerNotificationsStatus.PermissionDenied) }
    }

    private fun enqueueSave(choice: Choice) {
        queuedChoice = choice
        mutableState.update { it.copy(status = ServerNotificationsStatus.Saving) }
        if (saving?.isActive == true) return
        saving = scope.launch { saveQueued() }
    }

    /** Sends queued choices one at a time until the latest one has its outcome. */
    private suspend fun saveQueued() {
        var choice = queuedChoice ?: return
        while (true) {
            queuedChoice = null
            sendingLevel = choice.level
            val outcome =
                try {
                    backend.setLevel(profileId, choice.level)
                } finally {
                    sendingLevel = null
                }
            keptLevel = keptLevelAfter(choice.level, keptLevel, outcome)
            val next = queuedChoice
            if (next == null || next.level == choice.level) {
                // The level just sent needs no second call; its outcome answers the later tap.
                queuedChoice = null
                applyOutcome(next ?: choice, outcome)
                return
            }
            choice = next
        }
    }

    private fun keptLevelAfter(
        level: PushLevel,
        previous: PushLevel,
        outcome: PushRegistrationOutcome,
    ): PushLevel =
        when (outcome) {
            PushRegistrationOutcome.Registered, PushRegistrationOutcome.Unregistered -> level
            // Not saved: without a relay, or on a v1 server.
            PushRegistrationOutcome.Unavailable, PushRegistrationOutcome.Unsupported -> previous
            // Kept, so a refresh, a retry or a server update can still make it work.
            PushRegistrationOutcome.ServerUpdateNeeded -> level
            // A failed switch to Off leaves the earlier level in effect.
            PushRegistrationOutcome.NoToken, PushRegistrationOutcome.ProfileMissing, PushRegistrationOutcome.Failed ->
                if (level == PushLevel.Off) previous else level
        }

    private fun applyOutcome(
        choice: Choice,
        outcome: PushRegistrationOutcome,
    ) {
        mutableState.update { state ->
            when {
                choice.tap == latestTap -> state.copy(level = keptLevel, status = outcome.toStatus())
                // The latest tap waits for the permission prompt; its answer sets the status.
                pendingChoice != null -> state.copy(status = ServerNotificationsStatus.Ready)
                // The latest tap was refused permission: show the level now in effect.
                else -> state.copy(level = keptLevel)
            }
        }
    }

    private suspend fun load() {
        val tap = latestTap
        val profile = backend.profile(profileId)
        val name = profile?.displayName.orEmpty()
        val known = mutableState.value.serverVersion
        val loaded =
            when {
                !backend.isAvailable -> ServerNotificationsUiState(name, PushLevel.Off, ServerNotificationsStatus.Unavailable)
                profile?.serverProtocol == ServerProtocol.V1 ->
                    ServerNotificationsUiState(name, PushLevel.Off, ServerNotificationsStatus.RequiresV2, known)
                else -> {
                    val record = backend.record(profileId)
                    val level = record?.desired ?: PushLevel.Off
                    // The saved choice shows before the server answers, so summaries don't wait on it.
                    if (tap == latestTap && pendingChoice == null && saving?.isActive != true) {
                        mutableState.update { state ->
                            val waiting = state.status == ServerNotificationsStatus.Loading
                            if (waiting) state.copy(profileName = name, level = level) else state
                        }
                    }
                    // One check gives the protocol, the version and core push (#1273).
                    val probe = backend.probe(profileId)
                    if (probe != null) lastAvailability = probe.availability
                    val status =
                        when (probe?.availability) {
                            PushAvailability.Unsupported -> ServerNotificationsStatus.RequiresV2
                            PushAvailability.NotOffered -> ServerNotificationsStatus.ServerUpdateNeeded
                            PushAvailability.Offered, null -> savedStatus(record, level)
                        }
                    // An unreachable server keeps the version it reported last.
                    ServerNotificationsUiState(name, level, status, probe?.version ?: known)
                }
            }
        // A tap while this loaded wins, as does a choice waiting for the permission prompt
        // (which pauses and resumes the screen) or being saved: what this read may be stale.
        if (tap != latestTap || pendingChoice != null || saving?.isActive == true) {
            mutableState.update { it.copy(profileName = name, serverVersion = loaded.serverVersion) }
            return
        }
        keptLevel = loaded.level
        mutableState.value = loaded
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

    private companion object {
        /** A tap on the shown level changes nothing while it is saved or being saved. */
        val settledOrSaving = setOf(ServerNotificationsStatus.Ready, ServerNotificationsStatus.Saving)
    }
}
