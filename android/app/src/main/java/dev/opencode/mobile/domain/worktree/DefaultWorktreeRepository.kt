package dev.opencode.mobile.domain.worktree

import dev.opencode.mobile.data.remote.V1WorktreeHttp
import dev.opencode.mobile.data.remote.WorktreeHttpException
import dev.opencode.mobile.data.remote.WorktreeRemote
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.filesystem.ServerPathPolicy
import dev.opencode.mobile.domain.home.HomeProjectGrouping.GLOBAL_PROJECT_ID
import dev.opencode.mobile.domain.json.serverPayloadJson
import dev.opencode.mobile.domain.session.ServerErrorMessage
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.network.ActiveConnectionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

class DefaultWorktreeRepository(
    private val remote: WorktreeRemote,
    /** Ties a create to the server it starts on: its request goes there or fails. */
    private val pinToServer: suspend () -> CoroutineContext = { EmptyCoroutineContext },
    private val protocol: suspend () -> ServerProtocol,
) : WorktreeRepository {
    @Inject
    constructor(
        remote: WorktreeRemote,
        activeConnectionManager: ActiveConnectionManager,
    ) : this(
        remote = remote,
        pinToServer = {
            // The New session draft already pinned its whole send.
            if (activeConnectionManager.pinnedConnection() != null) {
                EmptyCoroutineContext
            } else {
                activeConnectionManager.pinContext(activeConnectionManager.pinConnection())
            }
        },
        protocol = { activeConnectionManager.currentProtocolOrProbe() },
    )

    private var connectionKey: String? = null
    private var v1StoppedKey: String? = null
    private val _canCreate = MutableStateFlow(true)
    override val canCreate: StateFlow<Boolean> = _canCreate.asStateFlow()

    override suspend fun load(
        addedPath: String,
        projectId: String?,
        mainWorktree: String?,
    ): WorktreeLoad =
        when (protocol()) {
            ServerProtocol.V2 -> loadV2(projectId)
            ServerProtocol.V1 -> loadV1(addedPath, mainWorktree)
        }

    override suspend fun loadRefreshed(
        addedPath: String,
        projectId: String?,
        mainWorktree: String?,
    ): WorktreeLoad {
        val listed = load(addedPath, projectId, mainWorktree)
        if (listed !is WorktreeLoad.Loaded || listed.listsSessions || projectId.isNullOrBlank()) return listed
        if (!refresh(projectId)) return listed
        return when (val refreshed = refetch(projectId)) {
            is WorktreeLoad.Loaded, is WorktreeLoad.Failed -> refreshed
            WorktreeLoad.Unloaded, WorktreeLoad.Stopped -> listed
        }
    }

    override suspend fun refresh(projectId: String): Boolean {
        if (protocol() != ServerProtocol.V2 || projectId.isBlank()) return false
        return try {
            remote.refreshV2(projectId)
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun refetch(projectId: String): WorktreeLoad {
        if (protocol() != ServerProtocol.V2) return WorktreeLoad.Unloaded
        return loadV2(projectId)
    }

    override fun onDisconnected() {
        connectionKey = null
        v1StoppedKey = null
        _canCreate.value = true
    }

    override fun onConnection(key: String) {
        if (connectionKey != key) {
            v1StoppedKey = null
            connectionKey = key
            _canCreate.value = true
        }
    }

    override suspend fun create(request: CreateWorktreeRequest): CreatedWorktree =
        withContext(pinToServer()) {
            when (protocol()) {
                ServerProtocol.V2 -> createV2(request)
                ServerProtocol.V1 -> createV1(request)
            }
        }

    override suspend fun baseBranches(directory: String): List<String> =
        when (protocol()) {
            ServerProtocol.V2 -> remote.branchesV2(directory)
            ServerProtocol.V1 -> emptyList()
        }

    private suspend fun createV2(request: CreateWorktreeRequest): CreatedWorktree {
        val projectId = request.projectId?.trim()?.takeIf { it.isNotEmpty() } ?: throw WorktreeCreateError.notGit()
        val directory =
            createCall(notFoundMeansUnsupported = false) {
                remote.createV2(
                    projectId = projectId,
                    from = request.sourceDirectory,
                    name = request.name,
                    branch = request.baseRef?.takeIf { it.isNotBlank() },
                )
            }
        val canonical = ServerPathPolicy.canonical(directory.trim())
        return CreatedWorktree(
            directory = canonical,
            name = ServerPathPolicy.name(canonical).ifBlank { request.name },
            branch = null,
        )
    }

    private suspend fun createV1(request: CreateWorktreeRequest): CreatedWorktree {
        val startedOn = connectionKey
        val created =
            try {
                createCall(notFoundMeansUnsupported = true) { remote.createV1(request.sourceDirectory, request.name) }
            } catch (_: V1CreateNotFound) {
                // The server that answered may not be the connected one any more.
                if (connectionKey == startedOn) _canCreate.value = false
                throw WorktreeCreateError.unsupported()
            }
        val canonical = ServerPathPolicy.canonical(created.directory.trim())
        return CreatedWorktree(
            directory = canonical,
            name = created.name.trim().ifEmpty { ServerPathPolicy.name(canonical).ifBlank { request.name } },
            branch = created.branch?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    /** Runs a create call and turns its failure into [WorktreeCreateError] (a v1 404 into [V1CreateNotFound]). */
    private suspend fun <T> createCall(
        notFoundMeansUnsupported: Boolean,
        call: suspend () -> T,
    ): T =
        try {
            call()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: WorktreeCreateError) {
            throw error
        } catch (error: WorktreeHttpException) {
            if (error.statusCode == 404 && notFoundMeansUnsupported) throw V1CreateNotFound()
            val failure = httpFailure(error.statusCode, error.body)
            throw WorktreeCreateError(failure.message, failure.text, worktreeLogCause(error))
        } catch (error: Exception) {
            val cause = worktreeLogCause(error)
            throw error.message?.trim()?.takeIf { it.isNotEmpty() }?.let { WorktreeCreateError(it, logCause = cause) }
                ?: WorktreeCreateError.unknown(cause)
        }

    private class V1CreateNotFound : Exception()

    override suspend fun remove(request: RemoveWorktreeRequest) {
        val directory = ServerPathPolicy.canonical(request.directory.trim())
        when (protocol()) {
            ServerProtocol.V2 -> {
                val projectId =
                    request.projectId?.trim()?.takeIf { it.isNotEmpty() && it != GLOBAL_PROJECT_ID }
                        ?: throw WorktreeRemoveError.Unsupported()
                removeCall(notFoundMeansUnsupported = false) { remote.removeV2(projectId, directory, request.force) }
            }
            ServerProtocol.V1 ->
                removeCall(notFoundMeansUnsupported = true) {
                    remote.removeV1(ServerPathPolicy.canonical(request.projectDirectory.trim()), directory)
                }
        }
    }

    private suspend fun removeCall(
        notFoundMeansUnsupported: Boolean,
        call: suspend () -> Unit,
    ) {
        try {
            call()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: WorktreeHttpException) {
            if (error.statusCode == 404 && notFoundMeansUnsupported) throw WorktreeRemoveError.Unsupported()
            val failure = httpFailure(error.statusCode, error.body)
            if (WorktreeErrorBody.forceRequired(error.body)) throw WorktreeRemoveError.ForceRequired(failure.message)
            throw WorktreeRemoveError.Failed(failure.message, failure.text, worktreeLogCause(error))
        } catch (error: Exception) {
            // No HTTP answer: the transport failed. Its text names the server address, so neither
            // the snackbar nor the log carries it.
            throw WorktreeRemoveError.Unreachable(
                error.message?.trim()?.takeIf { it.isNotEmpty() } ?: "Unknown error",
                worktreeLogCause(error),
            )
        }
    }

    private suspend fun loadV2(projectId: String?): WorktreeLoad {
        if (projectId.isNullOrBlank()) return WorktreeLoad.Unloaded
        return try {
            WorktreeLoad.Loaded(remote.listV2(projectId), listsSessions = false)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            WorktreeLoad.Failed(error)
        }
    }

    private suspend fun loadV1(
        addedPath: String,
        mainWorktree: String?,
    ): WorktreeLoad {
        val main = listOfNotNull(mainWorktree?.trim()?.takeIf { it.isNotEmpty() })
        val mainOnly = if (main.isEmpty()) WorktreeLoad.Stopped else WorktreeLoad.Loaded(main, listsSessions = true)
        if (v1StoppedKey != null && v1StoppedKey == connectionKey) return mainOnly
        return when (val listed = runV1(addedPath)) {
            is V1WorktreeHttp.NotFound -> {
                // Older servers: no worktree route, so no extra worktrees.
                v1StoppedKey = connectionKey
                mainOnly
            }
            is V1WorktreeHttp.Failed ->
                WorktreeLoad.Failed(IllegalStateException("worktree list failed with status ${listed.statusCode}"))
            is V1WorktreeHttp.Ok -> {
                val directories =
                    WorktreeDirectoryParser.parse(listed.body)
                        ?: return WorktreeLoad.Failed(IllegalStateException("unrecognized worktree body"))
                WorktreeLoad.Loaded((main + directories).distinct(), listsSessions = true)
            }
        }
    }

    private suspend fun runV1(addedPath: String): V1WorktreeHttp =
        try {
            remote.listV1(addedPath)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            V1WorktreeHttp.Failed(-1)
        }
}

/** A failed worktree call: [message] for logs, [text] for the user. */
internal data class WorktreeHttpFailure(
    val message: String,
    val text: UiText,
)

/** The server's own message, else the trimmed raw body (both verbatim), else the keyed HTTP status. */
internal fun httpFailure(
    statusCode: Int,
    body: String,
): WorktreeHttpFailure {
    ServerErrorMessage.reason(body)?.let { reason ->
        return WorktreeHttpFailure(reason.serverText ?: "HTTP $statusCode", reason.text)
    }
    val serverText =
        body.trim().takeIf { it.isNotEmpty() && !it.startsWith("{") && !it.startsWith("[") && it.length <= 200 && !it.contains('\n') }
    return if (serverText != null) {
        WorktreeHttpFailure(serverText, UiText.verbatim(serverText))
    } else {
        WorktreeHttpFailure("HTTP $statusCode", WorktreeCreateCopy.requestFailed(statusCode))
    }
}

/** V2 `WorktreeError` body: `{"name":"WorktreeError","data":{"message","forceRequired"}}`. */
internal object WorktreeErrorBody {
    private val json = serverPayloadJson()

    fun forceRequired(body: String): Boolean =
        try {
            val data = (json.parseToJsonElement(body) as? JsonObject)?.get("data") as? JsonObject
            data?.get("forceRequired")?.jsonPrimitive?.booleanOrNull == true
        } catch (_: Exception) {
            false
        }
}
