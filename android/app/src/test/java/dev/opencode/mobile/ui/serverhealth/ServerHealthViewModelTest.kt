package dev.opencode.mobile.ui.serverhealth

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileCatalog
import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.serverhealth.InMemoryServerHealthStore
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityEntry
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityFilter
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityKind
import dev.opencode.mobile.domain.serverhealth.ServerHealthClock
import dev.opencode.mobile.domain.serverhealth.ServerHealthConnectionState
import dev.opencode.mobile.domain.serverhealth.ServerHealthEvent
import dev.opencode.mobile.domain.serverhealth.ServerHealthFailureCategory
import dev.opencode.mobile.domain.serverhealth.ServerHealthFailureDetail
import dev.opencode.mobile.domain.serverhealth.ServerHealthPing
import dev.opencode.mobile.domain.serverhealth.ServerHealthRange
import dev.opencode.mobile.domain.serverhealth.ServerHealthReportText
import dev.opencode.mobile.domain.serverhealth.ServerHealthStore
import dev.opencode.mobile.domain.text.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ServerHealthViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(
        store: ServerHealthStore,
        harness: MonitorHarness,
        activeId: String? = "a",
        profileStore: ConnectionProfileStore = ProfilesStore(listOf(workProfile, homeProfile), activeId),
    ) = ServerHealthViewModel(
        monitor = harness.monitor,
        store = store,
        profileStore = profileStore,
        clock = ServerHealthClock { HEALTH_EPOCH + testScheduler.currentTime },
    ).also {
        it.workDispatcher = testDispatcher
        it.appVersion = "1.6.1"
        it.zone = ZoneOffset.UTC
    }

    @Test
    fun filters_pickTheirLinesAndCountThem() =
        runTest(testDispatcher) {
            val store = InMemoryServerHealthStore()
            seedHealthHistory(store, "a")
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            val viewModel = viewModel(store, harness)
            viewModel.bind("a")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(ServerHealthActivityFilter.All, state.filter)
            assertEquals(4, state.activityCount(ServerHealthActivityFilter.All))
            assertEquals(1, state.activityCount(ServerHealthActivityFilter.Errors))
            assertEquals(3, state.activityCount(ServerHealthActivityFilter.Connection))
            assertEquals(0, state.activityCount(ServerHealthActivityFilter.Restarts))

            viewModel.selectFilter(ServerHealthActivityFilter.Errors)

            val errors = viewModel.uiState.value.visibleActivity
            assertEquals(listOf(ServerHealthActivityKind.Check), errors.map { it.kind })
            assertEquals(ServerHealthFailureCategory.Network, errors.single().category)
        }

    private val tailnetProfile =
        ConnectionProfile(
            baseUrl = "https://studio.tail1234.ts.net",
            username = "opencode",
            id = "c",
            name = "Studio",
            serverProtocol = ServerProtocol.V2,
        )

    /** A failed check whose error text names the host with no scheme, IP or port to give it away. */
    private suspend fun seedUnresolvedHost(store: ServerHealthStore) {
        seedHealthHistory(store, "c")
        store.appendPing(
            ServerHealthPing(
                "c",
                HEALTH_EPOCH - 2 * HEALTH_MINUTE,
                null,
                ServerHealthFailureCategory.Network,
                detail =
                    ServerHealthFailureDetail(
                        request = "GET /api/info",
                        error = "UnknownHostException: Unable to resolve host \"studio.tail1234.ts.net\"",
                    ),
            ),
        )
    }

    @Test
    fun copiedText_masksABareHostnameOnceTheProfileIsLoaded() =
        runTest(testDispatcher) {
            val store = InMemoryServerHealthStore()
            seedUnresolvedHost(store)
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            val viewModel = viewModel(store, harness, profileStore = ProfilesStore(listOf(workProfile, tailnetProfile), "a"))
            viewModel.bind("c")
            advanceUntilIdle()

            val report = viewModel.reportText()!!
            assertTrue(report.contains("UnknownHostException: Unable to resolve host \"[REDACTED]\""))
            assertFalse(report.contains("tail1234"))
            val failed = viewModel.uiState.value.visibleActivity.first { it.detail?.error != null }
            assertFalse(viewModel.eventText(failed).contains("tail1234"))
        }

    @Test
    fun copiedText_leavesErrorTextOutBeforeTheProfileLoads() =
        runTest(testDispatcher) {
            val store = InMemoryServerHealthStore()
            seedUnresolvedHost(store)
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            val viewModel = viewModel(store, harness, profileStore = ProfilesStore(listOf(workProfile, tailnetProfile), "a"))
            val entry =
                ServerHealthActivityEntry(
                    kind = ServerHealthActivityKind.Check,
                    firstAtMs = HEALTH_EPOCH,
                    category = ServerHealthFailureCategory.Network,
                    detail = ServerHealthFailureDetail(error = "UnknownHostException: Unable to resolve host \"studio.tail1234.ts.net\""),
                )

            // Not bound yet, then bound with the profile read still pending.
            val unbound = viewModel.eventText(entry)
            viewModel.bind("c")
            val pending = viewModel.eventText(entry)

            for (text in listOf(unbound, pending)) {
                assertTrue(text.contains(ServerHealthReportText.WITHHELD_ERROR))
                assertFalse(text.contains("tail1234"))
            }
            advanceUntilIdle()
            assertTrue(viewModel.eventText(entry).contains("Unable to resolve host \"[REDACTED]\""))
        }

    @Test
    fun copiedText_leavesErrorTextOutWhenTheProfileCannotBeRead() =
        runTest(testDispatcher) {
            val store = InMemoryServerHealthStore()
            seedUnresolvedHost(store)
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            val profiles =
                object : ConnectionProfileStore by ProfilesStore(listOf(workProfile, tailnetProfile), "a") {
                    override suspend fun catalogWithoutPasswords(): ConnectionProfileCatalog = error("catalog unreadable")
                }
            val viewModel = viewModel(store, harness, profileStore = profiles)
            viewModel.bind("c")
            advanceUntilIdle()

            val report = viewModel.reportText()!!
            assertTrue(report.contains("GET /api/info  no connection  ${ServerHealthReportText.WITHHELD_ERROR}"))
            assertFalse(report.contains("tail1234"))
            val failed = viewModel.uiState.value.visibleActivity.first { it.detail?.error != null }
            assertFalse(viewModel.eventText(failed).contains("tail1234"))

            // Binding another profile forgets the first one's values before the new ones are read.
            viewModel.bind("a")
            assertTrue(viewModel.eventText(failed).contains(ServerHealthReportText.WITHHELD_ERROR))
        }

    @Test
    fun copiedText_hidesTheServerAddress() =
        runTest(testDispatcher) {
            val store = InMemoryServerHealthStore()
            seedHealthHistory(store, "a")
            store.appendPing(
                ServerHealthPing(
                    "a",
                    HEALTH_EPOCH - 2 * HEALTH_MINUTE,
                    null,
                    ServerHealthFailureCategory.Network,
                    detail =
                        ServerHealthFailureDetail(
                            request = "GET /api/info",
                            error = "ConnectException: Failed to connect to 192.168.1.2:4096",
                        ),
                ),
            )
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            val viewModel = viewModel(store, harness)
            assertNull(viewModel.reportText())
            viewModel.bind("a")
            advanceUntilIdle()

            assertEquals("192.168.1.2:4096", viewModel.uiState.value.address)
            val report = viewModel.reportText()!!
            assertTrue(report.startsWith("OpenCode Mobile 1.6.1 · server health report\nServer: [REDACTED-HOST] · API v2 · opencode 1.4.0\n"))
            assertTrue(report.contains("State: not measuring"))
            assertFalse(report.contains("192.168.1.2"))
            assertFalse(report.contains("Work"))

            val failed = viewModel.uiState.value.visibleActivity.first { it.detail?.error != null }
            val event = viewModel.eventText(failed)
            assertTrue(event.startsWith("OpenCode Mobile 1.6.1 · server health event\nServer: [REDACTED-HOST]"))
            assertTrue(event.contains("GET /api/info  no connection  ConnectException: Failed to connect to "))
            assertFalse(event.contains("192.168.1.2"))
        }

    @Test
    fun bind_showsTheProfileWithoutReadingPasswords() =
        runTest(testDispatcher) {
            val store = InMemoryServerHealthStore()
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            val profiles =
                object : ConnectionProfileStore by ProfilesStore(listOf(workProfile, homeProfile), "a") {
                    override suspend fun activeProfile(): ConnectionProfile = error("decrypts a password")

                    override suspend fun listProfiles(): List<ConnectionProfile> = error("decrypts every password")

                    override suspend fun catalogWithoutPasswords() =
                        ConnectionProfileCatalog(listOf(workProfile, homeProfile), activeId = "a")
                }
            val viewModel = viewModel(store, harness, profileStore = profiles)

            viewModel.bind("a")
            advanceUntilIdle()

            assertEquals("Work", viewModel.uiState.value.profileName)
            assertTrue(viewModel.uiState.value.isActiveProfile)
        }

    @Test
    fun bind_loadsTheProfileAndTheDayReport() =
        runTest(testDispatcher) {
            val store = InMemoryServerHealthStore()
            seedHealthHistory(store, "a")
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            val viewModel = viewModel(store, harness)

            viewModel.bind("a")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("Work", state.profileName)
            assertEquals(UiText.resource(R.string.server_health_protocol_v2), state.protocolLabel)
            assertEquals(ServerHealthRange.Day, state.range)
            assertEquals(ServerHealthRange.Day, state.report?.range)
            assertEquals(96, state.report?.buckets?.size)
            assertEquals(1, state.report?.drops)
            assertEquals(80.0, state.report?.uptimePercent!!, 0.01)
            assertEquals(listOf(12, null, 15), state.recentPings)
            assertEquals(15, state.recentP95Ms)
            assertEquals("1.4.0", state.serverVersion)
            assertTrue(state.isActiveProfile)
            assertEquals(ServerHealthConnectionState.Stopped, state.status)
            assertNull(state.currentPingMs)
        }

    @Test
    fun selectRange_rebuildsTheReportForThatRange() =
        runTest(testDispatcher) {
            val store = InMemoryServerHealthStore()
            seedHealthHistory(store, "a")
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            val viewModel = viewModel(store, harness)
            viewModel.bind("a")
            advanceUntilIdle()

            viewModel.selectRange(ServerHealthRange.Hour)
            advanceUntilIdle()

            assertEquals(ServerHealthRange.Hour, viewModel.uiState.value.range)
            assertEquals(
                ServerHealthRange.Hour,
                viewModel.uiState.value.report
                    ?.range,
            )
            assertEquals(
                60,
                viewModel.uiState.value.report
                    ?.buckets
                    ?.size,
            )

            viewModel.selectRange(ServerHealthRange.Week)
            advanceUntilIdle()

            assertEquals(
                84,
                viewModel.uiState.value.report
                    ?.buckets
                    ?.size,
            )
        }

    @Test
    fun selectRange_buildsTheNewRangeEvenWhenTheStoreFails() =
        runTest(testDispatcher) {
            val seeded = InMemoryServerHealthStore()
            seedHealthHistory(seeded, "a")
            var failing = false
            val store =
                object : ServerHealthStore by seeded {
                    override suspend fun pings(
                        profileId: String,
                        sinceMs: Long,
                    ): List<ServerHealthPing> = if (failing) error("store closed") else seeded.pings(profileId, sinceMs)

                    override suspend fun events(
                        profileId: String,
                        sinceMs: Long,
                    ): List<ServerHealthEvent> = if (failing) error("store closed") else seeded.events(profileId, sinceMs)
                }
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            val viewModel = viewModel(store, harness, activeId = "b")
            viewModel.bind("a")
            advanceUntilIdle()
            failing = true

            viewModel.selectRange(ServerHealthRange.Week)
            advanceUntilIdle()

            assertEquals(ServerHealthRange.Week, viewModel.uiState.value.report?.range)
        }

    @Test
    fun selectRange_retriesTheStoreWhenTheFirstReadFailed() =
        runTest(testDispatcher) {
            val seeded = InMemoryServerHealthStore()
            seedHealthHistory(seeded, "a")
            var failing = true
            val store =
                object : ServerHealthStore by seeded {
                    override suspend fun pings(
                        profileId: String,
                        sinceMs: Long,
                    ): List<ServerHealthPing> = if (failing) error("store closed") else seeded.pings(profileId, sinceMs)
                }
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            val viewModel = viewModel(store, harness, activeId = "b")
            viewModel.bind("a")
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.report)
            failing = false

            viewModel.selectRange(ServerHealthRange.Week)
            advanceUntilIdle()

            assertEquals(ServerHealthRange.Week, viewModel.uiState.value.report?.range)
        }

    @Test
    fun liveStatus_showsOnlyForTheActiveProfile() =
        runTest(testDispatcher) {
            val store = InMemoryServerHealthStore()
            val harness = MonitorHarness(backgroundScope, store) { HEALTH_EPOCH + testScheduler.currentTime }
            harness.monitor.start()
            harness.connect("a")
            val active = viewModel(store, harness)
            val other = viewModel(store, harness)

            active.bind("a")
            other.bind("b")
            runCurrent()
            advanceUntilIdle()

            assertEquals(ServerHealthConnectionState.Live, active.uiState.value.status)
            assertEquals(2, active.uiState.value.liveTargets)
            assertEquals(2, active.uiState.value.requiredTargets)
            assertEquals(ServerHealthConnectionState.Stopped, other.uiState.value.status)
            assertFalse(other.uiState.value.isActiveProfile)
            assertEquals(0, other.uiState.value.requiredTargets)
            assertTrue(
                other.uiState.value.report
                    ?.isEmpty == true,
            )
        }
}
