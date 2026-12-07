package dev.opencode.mobile.domain.home

/**
 * Needs input on Home (#1217): which root session rows wait on the user, from the pending
 * permissions and questions (v2 forms) of the directories Home watches. A child session's
 * request rolls up to its root row like a busy child does.
 */
object HomeNeedsInput {
    data class Roots(
        /** Root session ids with at least one pending request. */
        val rootIds: Set<String>,
        /** Request session ids whose root is not known yet; the ancestry resolves them. */
        val unresolvedIds: List<String>,
    )

    /**
     * [requestSessionIds] are the session ids of pending permissions and questions. An id whose
     * root is unknown counts as its own root until the ancestry learns more (a root asking is the
     * common case), and is reported in [Roots.unresolvedIds].
     */
    fun roots(
        requestSessionIds: Collection<String>,
        rootOf: (String) -> String?,
    ): Roots {
        val rootIds = LinkedHashSet<String>()
        val unresolved = mutableListOf<String>()
        for (id in requestSessionIds.distinct()) {
            val root = rootOf(id)
            if (root == null) unresolved += id
            rootIds += root ?: id
        }
        return Roots(rootIds = rootIds, unresolvedIds = unresolved)
    }

    /**
     * Directories whose pending requests Home fetches: only those with a session row that is
     * running or was updated within the Recent window ([RecentWindow]).
     */
    fun <T> watchedDirectories(
        rows: List<T>,
        directory: (T) -> String,
        facts: (T) -> RecentsRowFacts,
        windowHours: Int,
        nowEpochMs: Long,
    ): Set<String> {
        val cutoff = RecentWindow.cutoffEpochMs(windowHours, nowEpochMs)
        return rows
            .filter { row ->
                val fact = facts(row)
                fact.isRunning || fact.needsInput || (fact.updatedAtEpochMs ?: Long.MIN_VALUE) >= cutoff
            }.mapTo(LinkedHashSet()) { directory(it) }
            .filterTo(LinkedHashSet()) { it.isNotBlank() }
    }
}
