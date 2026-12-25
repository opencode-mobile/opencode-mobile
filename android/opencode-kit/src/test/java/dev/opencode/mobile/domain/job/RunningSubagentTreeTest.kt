package dev.opencode.mobile.domain.job

import dev.opencode.mobile.data.remote.dto.JobInfoDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RunningSubagentTreeTest {
    @Test
    fun aChildThatOwnsARunningJobIsRunning() {
        val tree = tree(jobs = listOf(shell("job_1", "ses_a")), parents = mapOf("ses_a" to ROOT, "ses_b" to ROOT))

        assertEquals(setOf("ses_a"), tree.running)
        assertEquals(emptySet<String>(), tree.unknown)
    }

    @Test
    fun aJobBelowAChildMakesEverySessionOnTheWayUpRunning() {
        val tree = tree(jobs = listOf(shell("job_1", "ses_deep")), parents = mapOf("ses_deep" to "ses_a", "ses_a" to ROOT))

        assertEquals(setOf("ses_deep", "ses_a"), tree.running)
    }

    @Test
    fun aSubagentJobBelongsToTheChildItRuns() {
        // The job names the link, so no session has to be read.
        val tree = tree(jobs = listOf(subagent("job_1", ROOT, child = "ses_a")))

        assertEquals(setOf("ses_a"), tree.running)
        assertEquals(emptySet<String>(), tree.unknown)
    }

    @Test
    fun aJobOfTheOpenSessionItselfIsNoSubagent() {
        assertEquals(emptySet<String>(), tree(jobs = listOf(shell("job_1", ROOT)), busy = setOf(ROOT)).running)
    }

    @Test
    fun aBusyDescendantIsRunningWithoutItsParent() {
        val tree = tree(busy = setOf("ses_deep"), parents = mapOf("ses_deep" to "ses_a", "ses_a" to ROOT))

        assertEquals(setOf("ses_deep"), tree.running)
    }

    @Test
    fun unrelatedSessionsAreNotRunning() {
        val tree =
            tree(
                jobs = listOf(shell("job_1", "ses_other")),
                busy = setOf("ses_other_child"),
                parents = mapOf("ses_other" to null, "ses_other_child" to "ses_other"),
            )

        assertEquals(emptySet<String>(), tree.running)
        assertEquals(emptySet<String>(), tree.unknown)
    }

    @Test
    fun unknownNamesTheSessionWhoseParentIsMissing() {
        val tree = tree(jobs = listOf(shell("job_1", "ses_deep")), parents = mapOf("ses_deep" to "ses_a"))

        assertEquals(emptySet<String>(), tree.running)
        assertEquals(setOf("ses_a"), tree.unknown)
    }

    @Test
    fun aParentCycleEnds() {
        val tree = tree(jobs = listOf(shell("job_1", "ses_a")), parents = mapOf("ses_a" to "ses_b", "ses_b" to "ses_a"))

        assertEquals(emptySet<String>(), tree.running)
    }

    @Test
    fun runningAddsOrReplacesAndAnythingElseRemoves() {
        val jobs = listOf(shell("job_1", "ses_a"))

        val added = jobs.applying(RunningJobAdapter.update(dto("job_2", "running")))
        assertEquals(listOf("job_1", "job_2"), added.map { it.id })
        assertEquals(added, added.applying(RunningJobAdapter.update(dto("job_2", "running"))))
        for (status in listOf("completed", "error", "cancelled", "paused")) {
            assertEquals(jobs, added.applying(RunningJobAdapter.update(dto("job_2", status))))
        }
    }

    @Test
    fun onlyASubagentJobHasAChild() {
        val child = JobInfoDto("job_1", "subagent", ROOT, "running", childSessionID = "ses_a", agent = "explore", description = "Look")

        assertEquals(RunningJob("job_1", ROOT, "ses_a", "explore", "Look"), RunningJobAdapter.job(child))
        assertEquals(RunningJob("job_1", ROOT), RunningJobAdapter.job(child.copy(kind = "shell")))
        assertNull(RunningJobAdapter.job(child.copy(status = "completed")))
    }

    private fun tree(
        jobs: List<RunningJob> = emptyList(),
        busy: Set<String> = emptySet(),
        parents: Map<String, String?> = emptyMap(),
    ) = RunningSubagentTree(ROOT, jobs, busy, parents)

    private fun shell(
        id: String,
        session: String,
    ) = RunningJob(id, session)

    private fun subagent(
        id: String,
        session: String,
        child: String,
    ) = RunningJob(id, session, childSessionId = child)

    private fun dto(
        id: String,
        status: String,
    ) = JobInfoDto(id = id, kind = "shell", sessionID = "ses_b", status = status)

    private companion object {
        const val ROOT = "ses_root"
    }
}
