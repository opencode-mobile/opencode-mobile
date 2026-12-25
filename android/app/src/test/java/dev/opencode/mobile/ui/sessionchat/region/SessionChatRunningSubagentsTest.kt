package dev.opencode.mobile.ui.sessionchat.region

import dev.opencode.mobile.domain.job.RunningJob
import dev.opencode.mobile.domain.job.SessionJobRepository
import dev.opencode.mobile.domain.job.SessionRunningJobs
import dev.opencode.mobile.domain.session.Session
import dev.opencode.mobile.ui.sessionchat.SessionChatRunningSubagent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionChatRunningSubagentsTest {
    private val jobs = MutableStateFlow<SessionRunningJobs?>(null)
    private val busy = MutableStateFlow<Set<String>>(emptySet())
    private var children = listOf(session("ses_a", parent = ROOT))
    private val others = mutableMapOf<String, Session>()
    private val reads = mutableListOf<String>()

    @Test
    fun aChildWithAJobGetsItsSessionsTitleAndAgent() =
        runTest {
            val region = region()

            jobs.value = running(RunningJob("job_1", "ses_a"))
            runCurrent()

            assertEquals(
                listOf(SessionChatRunningSubagent("ses_a", ROOT, "Title ses_a", "explore", 5)),
                region.state.value,
            )
        }

    @Test
    fun withoutJobDataNothingIsReadAndABusyChildAddsNoRow() =
        runTest {
            val region = region()

            busy.value = setOf("ses_a")
            runCurrent()

            assertTrue(region.state.value.isEmpty())
            assertTrue(reads.isEmpty())
        }

    @Test
    fun losingTheJobDataDropsTheRows() =
        runTest {
            val region = region()
            jobs.value = running(RunningJob("job_1", "ses_a"))
            runCurrent()

            jobs.value = null
            runCurrent()

            assertTrue(region.state.value.isEmpty())
        }

    @Test
    fun aDeeperJobReadsTheParentsItNeeds() =
        runTest {
            others["ses_deep"] = session("ses_deep", parent = "ses_a")
            val region = region()

            jobs.value = running(RunningJob("job_1", "ses_deep"))
            runCurrent()

            assertEquals(listOf(ROOT, "ses_deep"), reads)
            assertEquals(listOf("ses_a", "ses_deep"), region.state.value.map { it.sessionId })
        }

    @Test
    fun aSessionThatCannotBeReadIsTriedAgainOnlyAfterTheNextList() =
        runTest {
            val region = region()
            jobs.value = running(RunningJob("job_1", "ses_deep"))
            runCurrent()
            busy.value = setOf("ses_a")
            runCurrent()
            assertEquals(1, reads.count { it == "ses_deep" })
            assertEquals(listOf("ses_a"), region.state.value.map { it.sessionId })

            others["ses_deep"] = session("ses_deep", parent = "ses_a")
            jobs.value = running(RunningJob("job_1", "ses_deep"), revision = 2)
            runCurrent()

            assertEquals(listOf("ses_a", "ses_deep"), region.state.value.map { it.sessionId })
        }

    @Test
    fun aSubagentJobNamesItsRowUntilTheSessionIsRead() =
        runTest {
            children = emptyList()
            val region = region()

            jobs.value = running(RunningJob("job_1", ROOT, "ses_new", "general", "Run the build"))
            runCurrent()

            assertEquals(
                listOf(SessionChatRunningSubagent("ses_new", ROOT, "Run the build", "general", null)),
                region.state.value,
            )
        }

    private fun TestScope.region() =
        SessionChatRunningSubagents(
            jobRepository =
                object : SessionJobRepository {
                    override fun runningJobs(sessionId: String): Flow<SessionRunningJobs?> = jobs
                },
            listChildSessions = { id -> children.also { reads += id } },
            getSession = { id ->
                reads += id
                others[id] ?: error("HTTP 404")
            },
            busySessionIds = busy,
            scope = backgroundScope,
        ).also {
            it.ioDispatcher = StandardTestDispatcher(testScheduler)
            it.bind(ROOT)
            runCurrent()
        }

    private fun running(
        vararg jobs: RunningJob,
        revision: Int = 1,
    ) = SessionRunningJobs(jobs.toList(), revision)

    private fun session(
        id: String,
        parent: String,
    ) = Session(id = id, title = "Title $id", parentId = parent, agentName = "explore", createdAtEpochMs = 5)

    private companion object {
        const val ROOT = "ses_root"
    }
}
