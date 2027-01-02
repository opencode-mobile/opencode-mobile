package dev.opencode.mobile.domain.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunningShellMemoryTest {
    private val memory = RunningShellMemory()

    @Test
    fun keepsRunningShellsOfTheLatestSessions() {
        repeat(RunningShellMemory.MAX_SESSIONS + 1) { memory.note(listOf(shell()), "ses_$it") }

        assertTrue(memory.running("ses_0").isEmpty())
        assertEquals(listOf(shell()), memory.running("ses_1"))
    }

    @Test
    fun forgetsShellsThatEnded() {
        memory.note(listOf(shell()), "ses_test")
        memory.note(listOf(shell().copy(status = AgentShellStatus.Stopped)), "ses_test")

        assertTrue(memory.running("ses_test").isEmpty())
    }

    private fun shell() =
        AgentShell(
            id = "sh_1",
            sessionId = "ses_test",
            command = "npm test",
            description = null,
            status = AgentShellStatus.Running,
            startedAtMs = 1_000,
            finishedAtMs = null,
            canStop = true,
        )
}
