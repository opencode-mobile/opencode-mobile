package dev.opencode.mobile.ui.settings

import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.push.PushAvailability
import dev.opencode.mobile.domain.push.PushClock
import dev.opencode.mobile.domain.push.PushDeepLink
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.domain.push.PushPath
import dev.opencode.mobile.domain.push.PushRegistrationOutcome
import dev.opencode.mobile.domain.push.PushRegistrationRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ServerNotificationsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val profileId = "profile-1"

    private class FakeBackend : ServerNotificationsBackend {
        override var isEnabled = true
        override var isAvailable = true
        override var relayOrigin: String? = "https://relay.example.com"
        var asked = 0
        var profile: ConnectionProfile? =
            ConnectionProfile(
                baseUrl = "http://192.168.1.2:4096/",
                username = "opencode",
                id = "profile-1",
                name = "Studio",
                serverProtocol = ServerProtocol.V2,
            )
        var record: PushRegistrationRecord? = null
        var availability: PushAvailability? = PushAvailability.Offered
        var outcome = PushRegistrationOutcome.Registered
        val saved = mutableListOf<PushLevel>()

        override suspend fun profile(profileId: String): ConnectionProfile? = profile.also { asked += 1 }

        override suspend fun record(profileId: String): PushRegistrationRecord? = record.also { asked += 1 }

        override suspend fun availability(profileId: String): PushAvailability? = availability.also { asked += 1 }

        override suspend fun setLevel(
            profileId: String,
            level: PushLevel,
        ): PushRegistrationOutcome {
            saved += level
            return outcome
        }

        /** Answers of the plugin's `info`, one per poll; the last one repeats. */
        var pluginAnswers: List<Boolean?> = listOf(false)
        var pluginPolls = 0
        var setupLink: PushDeepLink? = PushDeepLink("profile-1", "ses_setup", "/srv/project", "Install plugin")
        var setupStarts = 0

        override suspend fun pluginAvailable(profileId: String): Boolean? {
            val answer = pluginAnswers[minOf(pluginPolls, pluginAnswers.lastIndex)]
            pluginPolls += 1
            asked += 1
            return answer
        }

        override suspend fun startPluginSetup(profileId: String): PushDeepLink? {
            setupStarts += 1
            asked += 1
            return setupLink
        }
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

    private fun TestScope.loaded(): ServerNotificationsViewModel =
        ServerNotificationsViewModel(backend, permission, PushClock { testScheduler.currentTime }).also {
            it.bind(profileId)
            advanceUntilIdle()
        }

    private fun record(
        desired: PushLevel,
        accepted: PushLevel? = desired,
        failure: PushRegistrationOutcome? = null,
        path: PushPath? = if (accepted != null) PushPath.Core else null,
    ) = PushRegistrationRecord(
        profileId = profileId,
        ref = "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a",
        desiredLevel = desired.wireValue,
        acceptedLevel = accepted?.wireValue,
        lastFailure = failure?.name,
        path = path?.wireValue,
    )

    @Test
    fun startsOffAndReady() =
        runTest(dispatcher) {
            val state = loaded().state.value
            assertEquals("Studio", state.profileName)
            assertEquals(PushLevel.Off, state.level)
            assertEquals(ServerNotificationsStatus.Ready, state.status)
            assertTrue(state.canChoose)
            assertEquals(listOf(PushLevel.Off, PushLevel.NeedsMe, PushLevel.Everything), state.levels)
        }

    @Test
    fun whileSwitchedOffTheSectionIsHiddenAndNothingIsAsked() =
        runTest(dispatcher) {
            backend.isEnabled = false
            backend.record = record(PushLevel.NeedsMe)
            permission.granted = false
            val created = ServerNotificationsViewModel(backend, permission, PushClock { testScheduler.currentTime })
            // Hidden before anything loads, so the section never flashes.
            assertFalse(created.state.value.isVisible)

            val viewModel = loaded()
            assertEquals(ServerNotificationsUiState(isVisible = false), viewModel.state.value)
            viewModel.select(PushLevel.Everything)
            viewModel.retry()
            viewModel.refresh()
            viewModel.setUpPlugin()
            advanceUntilIdle()
            assertEquals(0, backend.asked)
            assertEquals(0, backend.setupStarts)
            assertTrue(backend.saved.isEmpty())
            assertFalse(viewModel.state.value.isVisible)
        }

    @Test
    fun switchingOnShowsTheSectionAtTheNextRefresh() =
        runTest(dispatcher) {
            backend.isEnabled = false
            backend.record = record(PushLevel.NeedsMe)
            val viewModel = loaded()
            assertFalse(viewModel.state.value.isVisible)

            backend.isEnabled = true
            viewModel.refresh()
            advanceUntilIdle()
            val state = viewModel.state.value
            assertTrue(state.isVisible)
            assertEquals(PushLevel.NeedsMe, state.level)
            assertEquals(ServerNotificationsStatus.Ready, state.status)

            backend.isEnabled = false
            viewModel.refresh()
            advanceUntilIdle()
            assertFalse(viewModel.state.value.isVisible)
        }

    @Test
    fun aBuildWithoutPushSaysSoAndDisablesTheChoices() =
        runTest(dispatcher) {
            backend.isAvailable = false
            val state = loaded().state.value
            assertEquals(ServerNotificationsStatus.Unavailable, state.status)
            assertFalse(state.canChoose)
        }

    @Test
    fun aV1ServerRequiresV2() =
        runTest(dispatcher) {
            backend.profile = backend.profile?.copy(serverProtocol = ServerProtocol.V1)
            val state = loaded().state.value
            assertEquals(ServerNotificationsStatus.RequiresV2, state.status)
            assertFalse(state.canChoose)
        }

    @Test
    fun aServerWithoutCorePushOrThePluginNeedsThePlugin() =
        runTest(dispatcher) {
            backend.availability = PushAvailability.NotOffered
            val state = loaded().state.value
            assertEquals(ServerNotificationsStatus.PluginNeeded, state.status)
            assertTrue(state.canChoose)
        }

    @Test
    fun aServerWithoutCorePushButWithThePluginIsReady() =
        runTest(dispatcher) {
            backend.availability = PushAvailability.NotOffered
            backend.pluginAnswers = listOf(true)
            assertEquals(ServerNotificationsStatus.Ready, loaded().state.value.status)
        }

    @Test
    fun showsTheSavedLevel() =
        runTest(dispatcher) {
            backend.record = record(PushLevel.Everything)
            val state = loaded().state.value
            assertEquals(PushLevel.Everything, state.level)
            assertEquals(ServerNotificationsStatus.Ready, state.status)
        }

    @Test
    fun aKeptChoiceThatNeedsThePluginShowsWhy() =
        runTest(dispatcher) {
            backend.record = record(PushLevel.NeedsMe, accepted = null, failure = PushRegistrationOutcome.PluginNeeded)
            val state = loaded().state.value
            assertEquals(PushLevel.NeedsMe, state.level)
            assertEquals(ServerNotificationsStatus.PluginNeeded, state.status)
            assertTrue(state.canChoose)
        }

    @Test
    fun aFailureSavedByAnOlderVersionReadsAsAFailure() =
        runTest(dispatcher) {
            val old = record(PushLevel.NeedsMe, accepted = null).copy(lastFailure = "RelayNotAllowed")
            backend.record = old
            assertEquals(ServerNotificationsStatus.Failed, loaded().state.value.status)
        }

    @Test
    fun choosingALevelSavesItOnceTheServerAccepts() =
        runTest(dispatcher) {
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            assertEquals(ServerNotificationsStatus.Saving, viewModel.state.value.status)
            assertFalse(viewModel.state.value.canChoose)
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.NeedsMe), backend.saved)
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
        }

    @Test
    fun aMissingPluginKeepsTheChoiceForARetry() =
        runTest(dispatcher) {
            backend.outcome = PushRegistrationOutcome.PluginNeeded
            val viewModel = loaded()
            viewModel.select(PushLevel.Everything)
            advanceUntilIdle()
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.PluginNeeded, viewModel.state.value.status)

            backend.outcome = PushRegistrationOutcome.Registered
            viewModel.retry()
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.Everything, PushLevel.Everything), backend.saved)
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
        }

    @Test
    fun aFailureKeepsTheChosenLevelForTheNextRefresh() =
        runTest(dispatcher) {
            // Kept by the registration and sent again on the next foreground, as on iOS (#1176).
            backend.outcome = PushRegistrationOutcome.Failed
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            advanceUntilIdle()
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Failed, viewModel.state.value.status)
            assertTrue(viewModel.state.value.canChoose)
        }

    @Test
    fun aKeptChoiceThatFailedToSendShowsItWillRetry() =
        runTest(dispatcher) {
            backend.record = record(PushLevel.Everything, accepted = null, failure = PushRegistrationOutcome.Failed)
            val state = loaded().state.value
            assertEquals(PushLevel.Everything, state.level)
            assertEquals(ServerNotificationsStatus.Failed, state.status)
        }

    @Test
    fun withoutARelayAChoiceGoesBack() =
        runTest(dispatcher) {
            backend.outcome = PushRegistrationOutcome.Unavailable
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            advanceUntilIdle()
            assertEquals(PushLevel.Off, viewModel.state.value.level)
        }

    @Test
    fun thePluginNoteCarriesTheBuildsRelayOrigin() =
        runTest(dispatcher) {
            backend.availability = PushAvailability.NotOffered
            val state = loaded().state.value
            assertEquals(ServerNotificationsStatus.PluginNeeded, state.status)
            assertEquals("https://relay.example.com", state.relayOrigin)
        }

    @Test
    fun turningOnAsksForPermissionFirst() =
        runTest(dispatcher) {
            permission.granted = false
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            assertEquals(ServerNotificationsEvent.RequestPermission, viewModel.events.first())
            assertTrue(backend.saved.isEmpty())

            permission.granted = true
            viewModel.onPermissionResult(granted = true)
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.NeedsMe), backend.saved)
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
        }

    @Test
    fun aDeniedPermissionLinksToSettingsAndSavesNothing() =
        runTest(dispatcher) {
            permission.granted = false
            val viewModel = loaded()
            viewModel.select(PushLevel.Everything)
            viewModel.onPermissionResult(granted = false)
            advanceUntilIdle()
            assertTrue(backend.saved.isEmpty())
            assertEquals(ServerNotificationsStatus.PermissionDenied, viewModel.state.value.status)
        }

    @Test
    fun withoutARuntimePromptADeniedPermissionShowsAtOnce() =
        runTest(dispatcher) {
            permission.granted = false
            permission.requestable = false
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            assertEquals(ServerNotificationsStatus.PermissionDenied, viewModel.state.value.status)
            assertTrue(backend.saved.isEmpty())
        }

    @Test
    fun aSavedLevelWithNotificationsBlockedShowsPermissionDenied() =
        runTest(dispatcher) {
            backend.record = record(PushLevel.NeedsMe)
            permission.granted = false
            assertEquals(ServerNotificationsStatus.PermissionDenied, loaded().state.value.status)
        }

    @Test
    fun turningOffNeedsNoPermission() =
        runTest(dispatcher) {
            backend.record = record(PushLevel.NeedsMe)
            permission.granted = false
            val viewModel = loaded()
            backend.outcome = PushRegistrationOutcome.Unregistered
            viewModel.select(PushLevel.Off)
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.Off), backend.saved)
            assertEquals(PushLevel.Off, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
        }

    // The notifications plugin.

    @Test
    fun aRegistrationThroughThePluginSaysSo() =
        runTest(dispatcher) {
            backend.record = record(PushLevel.NeedsMe, path = PushPath.Plugin)
            assertEquals(ServerNotificationsStatus.UsingPlugin, loaded().state.value.status)
        }

    @Test
    fun choosingALevelThatLandsOnThePluginSaysSo() =
        runTest(dispatcher) {
            val viewModel = loaded()
            backend.record = record(PushLevel.Everything, path = PushPath.Plugin)
            viewModel.select(PushLevel.Everything)
            advanceUntilIdle()
            assertEquals(ServerNotificationsStatus.UsingPlugin, viewModel.state.value.status)
        }

    @Test
    fun aMissingPluginKeepsTheChoiceAndOffersSetUp() =
        runTest(dispatcher) {
            backend.outcome = PushRegistrationOutcome.PluginNeeded
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            advanceUntilIdle()
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.PluginNeeded, viewModel.state.value.status)
        }

    @Test
    fun setUpOpensTheSessionPollsThePluginAndRegistersOnceItAnswers() =
        runTest(dispatcher) {
            backend.outcome = PushRegistrationOutcome.PluginNeeded
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            advanceUntilIdle()
            backend.saved.clear()

            // Not loaded for the first three polls, then it answers.
            backend.pluginPolls = 0
            backend.pluginAnswers = listOf(false, false, null, true)
            backend.outcome = PushRegistrationOutcome.Registered
            backend.record = record(PushLevel.NeedsMe, path = PushPath.Plugin)
            viewModel.setUpPlugin()
            assertEquals(ServerNotificationsStatus.PluginInstalling, viewModel.state.value.status)
            assertFalse(viewModel.state.value.canChoose)
            val event = viewModel.events.first()
            assertEquals(ServerNotificationsEvent.OpenSession(requireNotNull(backend.setupLink)), event)

            advanceTimeBy(3 * ServerNotificationsViewModel.PLUGIN_POLL_MS + 1)
            advanceUntilIdle()
            assertEquals(4, backend.pluginPolls)
            assertEquals(1, backend.setupStarts)
            assertEquals(listOf(PushLevel.NeedsMe), backend.saved)
            assertEquals(ServerNotificationsStatus.UsingPlugin, viewModel.state.value.status)
        }

    @Test
    fun setUpGivesUpAfterSixtySeconds() =
        runTest(dispatcher) {
            backend.availability = PushAvailability.NotOffered
            val viewModel = loaded()
            assertEquals(ServerNotificationsStatus.PluginNeeded, viewModel.state.value.status)
            backend.pluginPolls = 0
            val started = testScheduler.currentTime
            viewModel.setUpPlugin()
            viewModel.events.first()

            advanceTimeBy(ServerNotificationsViewModel.PLUGIN_WAIT_MS - ServerNotificationsViewModel.PLUGIN_POLL_MS)
            assertEquals(ServerNotificationsStatus.PluginInstalling, viewModel.state.value.status)
            advanceUntilIdle()
            assertEquals(ServerNotificationsStatus.PluginNeeded, viewModel.state.value.status)
            assertTrue(testScheduler.currentTime - started <= ServerNotificationsViewModel.PLUGIN_WAIT_MS)
            assertEquals(31, backend.pluginPolls)
            assertTrue(backend.saved.isEmpty())
        }

    @Test
    fun setUpWithOffChosenJustBecomesReady() =
        runTest(dispatcher) {
            backend.availability = PushAvailability.NotOffered
            val viewModel = loaded()
            backend.pluginAnswers = listOf(true)
            viewModel.setUpPlugin()
            viewModel.events.first()
            advanceUntilIdle()
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
            assertTrue(backend.saved.isEmpty())
        }

    @Test
    fun aSetUpSessionThatCantBeCreatedFails() =
        runTest(dispatcher) {
            backend.availability = PushAvailability.NotOffered
            backend.setupLink = null
            val viewModel = loaded()
            viewModel.setUpPlugin()
            advanceUntilIdle()
            assertEquals(ServerNotificationsStatus.Failed, viewModel.state.value.status)
        }

    @Test
    fun setUpOnlyRunsFromThePluginNeededState() =
        runTest(dispatcher) {
            val viewModel = loaded()
            viewModel.setUpPlugin()
            advanceUntilIdle()
            assertEquals(0, backend.setupStarts)
        }
}
