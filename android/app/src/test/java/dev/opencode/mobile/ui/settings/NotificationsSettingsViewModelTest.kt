package dev.opencode.mobile.ui.settings

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.push.PushAvailability
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.domain.push.PushRegistrationOutcome
import dev.opencode.mobile.domain.push.PushRegistrationRecord
import dev.opencode.mobile.domain.push.ServerPushProbe
import dev.opencode.mobile.domain.text.UiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsSettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    private class FakeBackend : ServerNotificationsBackend {
        override var isAvailable = true
        val profiles = mutableListOf<ConnectionProfile>()
        var activeId: String? = null
        val records = mutableMapOf<String, PushRegistrationRecord>()

        /** No entry: the server can't be reached. */
        val probes = mutableMapOf<String, ServerPushProbe>()
        val saved = mutableListOf<Pair<String, PushLevel>>()
        var outcome = PushRegistrationOutcome.Registered

        override suspend fun profile(profileId: String): ConnectionProfile? = profiles.firstOrNull { it.id == profileId }

        override suspend fun profiles(): List<ConnectionProfile> = profiles.toList()

        override fun activeProfileId(): String? = activeId

        override suspend fun record(profileId: String): PushRegistrationRecord? = records[profileId]

        /** When set, every probe waits for it, as servers that are slow to answer. */
        var probeGate: CompletableDeferred<Unit>? = null

        override suspend fun probe(profileId: String): ServerPushProbe? {
            probeGate?.await()
            return probes[profileId]
        }

        override suspend fun setLevel(
            profileId: String,
            level: PushLevel,
        ): PushRegistrationOutcome {
            saved += profileId to level
            records[profileId] = record(profileId, level)
            return outcome
        }

        fun add(
            id: String,
            name: String,
            host: String,
            protocol: ServerProtocol = ServerProtocol.V2,
            probe: ServerPushProbe? = ServerPushProbe(ServerProtocol.V2, "2.4.7", PushAvailability.Offered),
            level: PushLevel = PushLevel.Off,
        ) {
            profiles += ConnectionProfile(baseUrl = "http://$host/", username = "opencode", id = id, name = name, serverProtocol = protocol)
            probe?.let { probes[id] = it }
            if (level != PushLevel.Off) records[id] = record(id, level)
        }

        fun record(
            id: String,
            level: PushLevel,
        ) = PushRegistrationRecord(profileId = id, ref = "ref-$id", desiredLevel = level.wireValue, acceptedLevel = level.wireValue)
    }

    private class FakePermission(
        var granted: Boolean = true,
        var requestable: Boolean = true,
    ) : NotificationPermission {
        override fun isGranted(): Boolean = granted

        override fun canRequest(): Boolean = requestable
    }

    private val backend = FakeBackend()
    private val permission = FakePermission()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Studio Mac 2.4.7 (Needs me, active), Home server 2.4.6, Build box 2.3.1 without push, Laptop on v1. */
    private fun addMixedServers() {
        backend.add("studio", "Studio Mac", "studio.tail1234.ts.net:4096", level = PushLevel.NeedsMe)
        backend.add("home", "Home server", "10.0.0.1:4096", probe = ServerPushProbe(ServerProtocol.V2, "2.4.6", PushAvailability.Offered))
        backend.add(
            "build",
            "Build box",
            "build.example.com",
            probe = ServerPushProbe(ServerProtocol.V2, "2.3.1", PushAvailability.NotOffered),
            level = PushLevel.NeedsMe,
        )
        backend.add("laptop", "Laptop", "192.168.1.2:4096", protocol = ServerProtocol.V1, probe = null)
        backend.activeId = "studio"
    }

    private fun TestScope.loaded(): NotificationsSettingsViewModel =
        NotificationsSettingsViewModel(backend, permission).also {
            it.refresh()
            advanceUntilIdle()
        }

    @Test
    fun sortsServersIntoReadyAndNeedsSetupInListOrder() =
        runTest(dispatcher) {
            addMixedServers()
            val state = loaded().state.value
            assertEquals(listOf("studio", "home"), state.readyRows.map { it.profileId })
            assertEquals(listOf("build", "laptop"), state.needsSetupRows.map { it.profileId })
            assertEquals(NotificationsServerSection.NeedsUpdate, state.row("build")?.section)
            assertEquals(NotificationsServerSection.RequiresV2, state.row("laptop")?.section)
            assertEquals("2.4.7", state.row("studio")?.version)
            assertTrue(state.row("studio")!!.isActive)
            assertFalse(state.row("home")!!.isActive)
        }

    @Test
    fun aServerThatCantBeReachedStaysReady() =
        runTest(dispatcher) {
            backend.add("away", "Away", "203.0.113.5:4096", probe = null, level = PushLevel.Everything)
            val row = loaded().state.value.row("away")!!
            assertEquals(NotificationsServerSection.Ready, row.section)
            assertNull(row.version)
            assertEquals(PushLevel.Everything, row.notifications.level)
        }

    @Test
    fun aV2ServerReportingAnOldVersionNeedsAnUpdateEvenIfItAnswersPush() =
        runTest(dispatcher) {
            backend.add("old", "Old", "198.51.100.7:4096", probe = ServerPushProbe(ServerProtocol.V2, "2.4.0", PushAvailability.Offered))
            backend.add(
                "dev",
                "Dev",
                "198.51.100.8:4096",
                probe = ServerPushProbe(ServerProtocol.V2, "0.0.0-dev", PushAvailability.Offered),
            )
            val state = loaded().state.value
            assertEquals(NotificationsServerSection.NeedsUpdate, state.row("old")?.section)
            // Local development builds report 0.x; whether they offer push decides.
            assertEquals(NotificationsServerSection.Ready, state.row("dev")?.section)
        }

    @Test
    fun summaryCountsReadyServersThatAreOnAndAddsTheUpdateCount() =
        runTest(dispatcher) {
            addMixedServers()
            val state = loaded().state.value
            val count = UiText.plural(R.plurals.push_settings_summary_on, 4, 1, 4)
            assertEquals(1, state.onCount)
            assertEquals(count, state.countSummary)
            assertEquals(count, state.screenSubtitle)
            assertEquals(
                UiText.resource(
                    R.string.push_settings_summary_joined,
                    count,
                    UiText.plural(R.plurals.push_settings_summary_needs_update, 1),
                ),
                state.settingsSummary,
            )
        }

    @Test
    fun summarySaysOffForAllServersWithNothingOn() =
        runTest(dispatcher) {
            backend.add("home", "Home server", "10.0.0.1:4096")
            assertEquals(UiText.resource(R.string.push_settings_summary_off_all), loaded().state.value.settingsSummary)
        }

    @Test
    fun summaryWithoutServersOrPush() =
        runTest(dispatcher) {
            assertEquals(UiText.resource(R.string.push_settings_summary_no_servers), loaded().state.value.settingsSummary)
            backend.isAvailable = false
            backend.add("home", "Home server", "10.0.0.1:4096")
            val state = loaded().state.value
            assertFalse(state.available)
            assertEquals(UiText.resource(R.string.push_settings_status_unavailable), state.settingsSummary)
            assertEquals(UiText.resource(R.string.push_settings_status_unavailable), state.editRowSummary("home"))
        }

    @Test
    fun savedLevelsShowBeforeTheServersAnswer() =
        runTest(dispatcher) {
            addMixedServers()
            val gate = CompletableDeferred<Unit>()
            backend.probeGate = gate
            val viewModel = NotificationsSettingsViewModel(backend, permission)
            viewModel.refresh()
            advanceUntilIdle()
            val waiting = viewModel.state.value
            assertEquals(ServerNotificationsStatus.Loading, waiting.row("studio")?.notifications?.status)
            assertEquals(PushLevel.NeedsMe, waiting.row("studio")?.notifications?.level)
            assertEquals(UiText.plural(R.plurals.push_settings_summary_on, 4, 2, 4), waiting.settingsSummary)
            gate.complete(Unit)
            advanceUntilIdle()
            assertEquals(1, viewModel.state.value.updateCount)
        }

    @Test
    fun choosingALevelForOneServerLeavesTheOthersAlone() =
        runTest(dispatcher) {
            addMixedServers()
            val viewModel = loaded()
            viewModel.select("home", PushLevel.Everything)
            advanceUntilIdle()
            assertEquals(listOf("home" to PushLevel.Everything), backend.saved)
            val state = viewModel.state.value
            assertEquals(PushLevel.Everything, state.row("home")?.notifications?.level)
            assertEquals(PushLevel.NeedsMe, state.row("studio")?.notifications?.level)
            assertEquals(PushLevel.NeedsMe, state.row("build")?.notifications?.level)
            assertEquals(2, state.onCount)
        }

    @Test
    fun checkAgainMovesAnUpdatedServerToReady() =
        runTest(dispatcher) {
            addMixedServers()
            val viewModel = loaded()
            backend.probes["build"] = ServerPushProbe(ServerProtocol.V2, "2.4.7", PushAvailability.Offered)
            viewModel.checkAgain("build")
            advanceUntilIdle()
            val row = viewModel.state.value.row("build")!!
            assertEquals(NotificationsServerSection.Ready, row.section)
            assertEquals("2.4.7", row.version)
            assertFalse(row.checking)
            // The kept choice stays and the summary drops the update count.
            assertEquals(PushLevel.NeedsMe, row.notifications.level)
            assertEquals(UiText.plural(R.plurals.push_settings_summary_on, 4, 2, 4), viewModel.state.value.settingsSummary)
        }

    @Test
    fun checkAgainResendsAKeptChoiceTheServerRefusedBefore() =
        runTest(dispatcher) {
            backend.add("build", "Build box", "build.example.com", level = PushLevel.NeedsMe)
            backend.records["build"] =
                backend
                    .record(
                        "build",
                        PushLevel.NeedsMe,
                    ).copy(acceptedLevel = null, lastFailure = PushRegistrationOutcome.ServerUpdateNeeded.name)
            val viewModel = loaded()
            assertEquals(
                NotificationsServerSection.NeedsUpdate,
                viewModel.state.value
                    .row("build")
                    ?.section,
            )
            viewModel.checkAgain("build")
            advanceUntilIdle()
            assertEquals(listOf("build" to PushLevel.NeedsMe), backend.saved)
            assertEquals(
                NotificationsServerSection.Ready,
                viewModel.state.value
                    .row("build")
                    ?.section,
            )
        }

    @Test
    fun checkAgainOnAServerStillTooOldSaysSo() =
        runTest(dispatcher) {
            addMixedServers()
            val viewModel = loaded()
            viewModel.checkAgain("build")
            advanceUntilIdle()
            assertEquals(NotificationsSettingsEvent.StillOutdated("Build box", "2.3.1"), viewModel.events.first())
            assertEquals(
                NotificationsServerSection.NeedsUpdate,
                viewModel.state.value
                    .row("build")
                    ?.section,
            )
            assertFalse(
                viewModel.state.value
                    .row("build")!!
                    .checking,
            )
        }

    @Test
    fun aDeniedPermissionShowsTheBannerAndBlocksServersThatAreOn() =
        runTest(dispatcher) {
            addMixedServers()
            permission.granted = false
            val state = loaded().state.value
            assertTrue(state.permissionDenied)
            assertTrue(state.showsPermissionBanner)
            assertEquals(NotificationsServerPill.Blocked, state.row("studio")?.pill(state.permissionDenied))
            assertEquals(NotificationsServerPill.Off, state.row("home")?.pill(state.permissionDenied))
            assertEquals(UiText.resource(R.string.push_settings_summary_system_off), state.settingsSummary)
            assertEquals(UiText.resource(R.string.push_settings_summary_system_off), state.editRowSummary("studio"))
        }

    @Test
    fun aDeniedPermissionWithEveryServerOffShowsNoBanner() =
        runTest(dispatcher) {
            backend.add("home", "Home server", "10.0.0.1:4096")
            permission.granted = false
            val state = loaded().state.value
            assertFalse(state.showsPermissionBanner)
            assertEquals(UiText.resource(R.string.push_settings_summary_off_all), state.settingsSummary)
        }

    @Test
    fun thePermissionAnswerGoesToTheServerThatAsked() =
        runTest(dispatcher) {
            addMixedServers()
            permission.granted = false
            val viewModel = loaded()
            viewModel.select("home", PushLevel.NeedsMe)
            advanceUntilIdle()
            assertEquals(NotificationsSettingsEvent.RequestPermission, viewModel.events.first())
            permission.granted = true
            viewModel.onPermissionResult(granted = true)
            advanceUntilIdle()
            assertEquals(listOf("home" to PushLevel.NeedsMe), backend.saved)
            assertFalse(viewModel.state.value.permissionDenied)
        }

    @Test
    fun editRowSummaryNamesThisServersState() =
        runTest(dispatcher) {
            addMixedServers()
            val state = loaded().state.value
            assertEquals(UiText.resource(R.string.push_settings_level_needs_me), state.editRowSummary("studio"))
            assertEquals(UiText.resource(R.string.push_settings_level_off), state.editRowSummary("home"))
            assertEquals(UiText.resource(R.string.push_settings_row_update), state.editRowSummary("build"))
            assertEquals(UiText.resource(R.string.push_settings_row_requires_v2), state.editRowSummary("laptop"))
        }

    @Test
    fun aRemovedServerLeavesTheList() =
        runTest(dispatcher) {
            addMixedServers()
            val viewModel = loaded()
            backend.profiles.removeAll { it.id == "home" }
            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(
                listOf("studio", "build", "laptop"),
                viewModel.state.value.rows
                    .map { it.profileId },
            )
        }
}
