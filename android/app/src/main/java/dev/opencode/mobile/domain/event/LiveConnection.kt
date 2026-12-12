package dev.opencode.mobile.domain.event

import dev.opencode.mobile.domain.connection.ServerProtocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class LiveConnectionConfig(
    val profileId: String,
    val connectionIdentity: String,
    val protocol: ServerProtocol,
    val directories: List<String>,
    val credentialFingerprint: String = "",
) {
    data class Identity(
        val profileId: String,
        val connectionIdentity: String,
        val protocol: ServerProtocol,
        val credentialFingerprint: String = "",
    )

    val identity: Identity
        get() =
            Identity(
                profileId = profileId,
                connectionIdentity = connectionIdentity,
                protocol = protocol,
                credentialFingerprint = credentialFingerprint,
            )
}

data class LiveConnectionSnapshot(
    val config: LiveConnectionConfig? = null,
    val generation: Long = 0,
    val connectionState: EventStreamConnectionState = EventStreamConnectionState.Idle,
    val requiredTargets: List<String> = emptyList(),
    val liveTargets: List<String> = emptyList(),
)

/**
 * Transport authority for foreground SSE. [ForegroundEventStream] stays the
 * caller-facing occupancy seam; this snapshot surface is what later
 * phases query instead of inventing another clock.
 */
interface LiveConnection : ForegroundEventStream {
    val snapshot: StateFlow<LiveConnectionSnapshot>

    /**
     * When the live lease [target] last delivered anything (a heartbeat counts), on the stream's
     * clock; null while it is not live or the stream does not track it.
     */
    fun lastFrameAtMs(target: String): Long? = null
}

fun LiveConnectionSnapshot.isReachable(): Boolean =
    connectionState == EventStreamConnectionState.Connecting ||
        connectionState == EventStreamConnectionState.Connected ||
        connectionState == EventStreamConnectionState.Reconnecting

/** Every required SSE lease is actually up. Connecting/Reconnecting are not live. */
fun LiveConnectionSnapshot.isFullyLive(): Boolean = requiredTargets.isNotEmpty() && liveTargets.containsAll(requiredTargets)

/**
 * REST may run: the stream is not stopped, the device has a network path, and the server did not
 * reject the credentials. SSE liveness is not required; `Grace` (backgrounded, stream still up)
 * counts as usable. Coverage ([coveringTarget]) decides confirmation, never whether to load.
 */
fun canAttemptRest(
    occupancy: StreamOccupancy,
    snapshot: LiveConnectionSnapshot,
    pathReady: Boolean = true,
    configured: Boolean = true,
): Boolean =
    occupancy != StreamOccupancy.Stopped &&
        pathReady &&
        configured &&
        snapshot.connectionState != EventStreamConnectionState.AuthFailed

/**
 * The lease key covering projections of [directory] ([SseSubscribeTargets.covering]); null when no
 * lease is required yet. Without an applied config the required targets stand in for it.
 */
fun LiveConnectionSnapshot.coveringTarget(directory: String): String? {
    config?.let { applied ->
        return SseSubscribeTargets.covering(applied.protocol, applied.directories, directory).key
    }
    val required = requiredTargets
    if (SseSubscribeTargets.V2_EVENT in required) return SseSubscribeTargets.V2_EVENT
    val own = SseSubscribeTargets.Target(SseSubscribeTargets.V1_INSTANCE_EVENT, directory).key
    if (own in required) return own
    if (SseSubscribeTargets.V1_GLOBAL_EVENT in required) return SseSubscribeTargets.V1_GLOBAL_EVENT
    return required.firstOrNull()
}

/** The lease covering [directory] is live, so events for it arrive. */
fun LiveConnectionSnapshot.isCovered(directory: String): Boolean = coveringTarget(directory)?.let { it in liveTargets } == true

fun ForegroundEventStream.asLiveConnection(): LiveConnection = this as? LiveConnection ?: AdaptedLiveConnection(this)

private class AdaptedLiveConnection(
    private val stream: ForegroundEventStream,
) : LiveConnection,
    ForegroundEventStream by stream {
    override val snapshot: StateFlow<LiveConnectionSnapshot> =
        MutableStateFlow(LiveConnectionSnapshot(connectionState = stream.connectionState.value))
}
