package dev.opencode.mobile.domain.shell

/** Running shells per session, in memory only, for the sessions seen most recently. */
internal class RunningShellMemory {
    /** Oldest first. */
    private val entries = LinkedHashMap<String, List<AgentShell>>()

    @Synchronized
    fun running(sessionId: String): List<AgentShell> = entries[sessionId].orEmpty()

    @Synchronized
    fun note(
        shells: List<AgentShell>,
        sessionId: String,
    ) {
        entries.remove(sessionId)
        val running = shells.filter { it.isRunning }
        if (running.isEmpty()) return
        entries[sessionId] = running
        if (entries.size > MAX_SESSIONS) entries.remove(entries.keys.first())
    }

    companion object {
        const val MAX_SESSIONS = 32
    }
}
