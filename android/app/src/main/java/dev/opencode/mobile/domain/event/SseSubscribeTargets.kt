package dev.opencode.mobile.domain.event

import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogPath

object SseSubscribeTargets {
    const val V2_EVENT = "api/event"
    const val V1_GLOBAL_EVENT = "global/event"
    const val V1_INSTANCE_EVENT = "event"

    data class Target(
        val path: String,
        val directory: String? = null,
    ) {
        val key: String
            get() = directory?.let { "$path:$it" } ?: path

        /** [key] for the diagnostic log, which never carries the directory. */
        val logKey: String
            get() = directory?.let { "$path:${DiagnosticLogPath.token(it)}" } ?: path
    }

    fun forProtocol(
        protocol: ServerProtocol,
        directories: List<String> = emptyList(),
    ): List<Target> =
        when (protocol) {
            ServerProtocol.V2 -> listOf(Target(V2_EVENT))
            ServerProtocol.V1 ->
                listOf(Target(V1_GLOBAL_EVENT)) +
                    directories
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .map { Target(V1_INSTANCE_EVENT, it) }
        }

    /**
     * The lease whose events keep a projection of [directory] current. v2 has one stream for
     * everything. On v1 a directory's own instance stream covers it; a directory without one
     * (a worktree that is not an added project) falls back to the global stream.
     */
    fun covering(
        protocol: ServerProtocol,
        directories: List<String>,
        directory: String,
    ): Target =
        when (protocol) {
            ServerProtocol.V2 -> Target(V2_EVENT)
            ServerProtocol.V1 -> {
                val wanted = normalized(directory)
                directories
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() && normalized(it) == wanted }
                    ?.let { Target(V1_INSTANCE_EVENT, it) }
                    ?: Target(V1_GLOBAL_EVENT)
            }
        }

    private fun normalized(directory: String): String = directory.trim().trimEnd('/').ifEmpty { "/" }
}
