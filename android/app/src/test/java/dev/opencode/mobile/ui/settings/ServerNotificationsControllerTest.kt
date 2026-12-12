package dev.opencode.mobile.ui.settings

import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.push.PushAvailability
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.domain.push.PushRegistrationOutcome
import dev.opencode.mobile.domain.push.PushRegistrationRecord
import dev.opencode.mobile.domain.push.ServerPushProbe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ServerNotificationsControllerTest {
    private val dispatcher = StandardTestDispatcher()
    private val profileId = "profile-1"

    private class FakeBackend : ServerNotificationsBackend {
        override var isAvailable = true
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
        var version: String? = "2.4.7"
        var outcome = PushRegistrationOutcome.Registered
        val saved = mutableListOf<PushLevel>()

        /** When set, each save waits for its own gate, so a test controls when the server answers. */
        var gated = false
        val gates = mutableListOf<CompletableDeferred<PushRegistrationOutcome>>()

        override suspend fun profile(profileId: String): ConnectionProfile? = profile.also { asked += 1 }

        override suspend fun record(profileId: String): PushRegistrationRecord? = record.also { asked += 1 }

        override suspend fun profiles(): List<ConnectionProfile> = listOfNotNull(profile)

        override fun activeProfileId(): String? = profile?.id

        override suspend fun probe(profileId: String): ServerPushProbe? =
            availability?.let { ServerPushProbe(ServerProtocol.V2, version, it) }.also { asked += 1 }

        override suspend fun setLevel(
            profileId: String,
            level: PushLevel,
        ): PushRegistrationOutcome {
            saved += level
            if (!gated) return outcome
            val gate = CompletableDeferred<PushRegistrationOutcome>()
            gates += gate
            return gate.await()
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

    private fun TestScope.loaded(): ServerNotificationsController =
        // Like a Screen Model's scope: on the test dispatcher, outliving the test body.
        ServerNotificationsController(profileId, CoroutineScope(dispatcher), backend, permission).also {
            it.refresh()
            advanceUntilIdle()
        }

    private fun record(
        desired: PushLevel,
        accepted: PushLevel? = desired,
        failure: PushRegistrationOutcome? = null,
    ) = PushRegistrationRecord(
        profileId = profileId,
        ref = "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a",
        desiredLevel = desired.wireValue,
        acceptedLevel = accepted?.wireValue,
        lastFailure = failure?.name,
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
    fun aServerWithoutCorePushNeedsAnUpdate() =
        runTest(dispatcher) {
            backend.availability = PushAvailability.NotOffered
            val state = loaded().state.value
            assertEquals(ServerNotificationsStatus.ServerUpdateNeeded, state.status)
            // Still choosable: the choice is kept and sent once the server is updated.
            assertTrue(state.canChoose)
        }

    @Test
    fun aServerWithoutCorePushNeedsAnUpdateEvenWithASavedChoice() =
        runTest(dispatcher) {
            backend.availability = PushAvailability.NotOffered
            backend.record = record(PushLevel.NeedsMe)
            val state = loaded().state.value
            assertEquals(PushLevel.NeedsMe, state.level)
            assertEquals(ServerNotificationsStatus.ServerUpdateNeeded, state.status)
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
    fun aKeptChoiceThatNeedsAServerUpdateShowsWhy() =
        runTest(dispatcher) {
            backend.record = record(PushLevel.NeedsMe, accepted = null, failure = PushRegistrationOutcome.ServerUpdateNeeded)
            val state = loaded().state.value
            assertEquals(PushLevel.NeedsMe, state.level)
            assertEquals(ServerNotificationsStatus.ServerUpdateNeeded, state.status)
            assertTrue(state.canChoose)
        }

    @Test
    fun failuresSavedByOlderVersionsReadAsServerUpdateNeeded() =
        runTest(dispatcher) {
            for (old in listOf("PluginNeeded", "RelayNotAllowed", "NotOffered")) {
                backend.record = record(PushLevel.NeedsMe, accepted = null).copy(lastFailure = old)
                assertEquals(old, ServerNotificationsStatus.ServerUpdateNeeded, loaded().state.value.status)
            }
        }

    @Test
    fun anUnknownSavedFailureReadsAsAFailure() =
        runTest(dispatcher) {
            backend.record = record(PushLevel.NeedsMe, accepted = null).copy(lastFailure = "SomethingNew")
            assertEquals(ServerNotificationsStatus.Failed, loaded().state.value.status)
        }

    @Test
    fun choosingALevelSavesItOnceTheServerAccepts() =
        runTest(dispatcher) {
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            assertEquals(ServerNotificationsStatus.Saving, viewModel.state.value.status)
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.NeedsMe), backend.saved)
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
        }

    @Test
    fun aTappedLevelShowsAtOnceAndTheChoicesStayEnabledWhileItSaves() =
        runTest(dispatcher) {
            backend.gated = true
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            runCurrent()
            val saving = viewModel.state.value
            assertEquals(PushLevel.NeedsMe, saving.level)
            assertEquals(ServerNotificationsStatus.Saving, saving.status)
            assertTrue(saving.canChoose)

            backend.gates.single().complete(PushRegistrationOutcome.Registered)
            advanceUntilIdle()
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
        }

    @Test
    fun aTapWhileSavingIsSentOnceTheSaveInFlightFinishes() =
        runTest(dispatcher) {
            backend.gated = true
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            runCurrent()
            viewModel.select(PushLevel.Everything)
            viewModel.select(PushLevel.Off)
            viewModel.select(PushLevel.Everything)
            runCurrent()
            // The first save isn't cancelled, and nothing else is sent while it runs.
            assertEquals(listOf(PushLevel.NeedsMe), backend.saved)
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Saving, viewModel.state.value.status)

            // A failure of the older choice doesn't show: only the latest choice's outcome does.
            backend.gates[0].complete(PushRegistrationOutcome.Failed)
            runCurrent()
            assertEquals(listOf(PushLevel.NeedsMe, PushLevel.Everything), backend.saved)
            assertEquals(ServerNotificationsStatus.Saving, viewModel.state.value.status)

            backend.gates[1].complete(PushRegistrationOutcome.Registered)
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.NeedsMe, PushLevel.Everything), backend.saved)
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
        }

    @Test
    fun tappingBackToTheLevelBeingSavedSendsNothingMore() =
        runTest(dispatcher) {
            backend.gated = true
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            runCurrent()
            viewModel.select(PushLevel.Everything)
            viewModel.select(PushLevel.NeedsMe)
            backend.gates.single().complete(PushRegistrationOutcome.Registered)
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.NeedsMe), backend.saved)
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
        }

    @Test
    fun tappingBackToTheLevelBeingSentTakesItsOutcome() =
        runTest(dispatcher) {
            backend.gated = true
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            runCurrent()
            viewModel.select(PushLevel.Everything)
            viewModel.select(PushLevel.NeedsMe)
            backend.gates.single().complete(PushRegistrationOutcome.Failed)
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.NeedsMe), backend.saved)
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Failed, viewModel.state.value.status)
        }

    @Test
    fun theSavingLineReplacesANoticeUntilTheOutcomeArrives() =
        runTest(dispatcher) {
            backend.outcome = PushRegistrationOutcome.Failed
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            advanceUntilIdle()
            assertEquals(ServerNotificationsStatus.Failed, viewModel.state.value.status)

            backend.gated = true
            viewModel.select(PushLevel.Everything)
            assertEquals(ServerNotificationsStatus.Saving, viewModel.state.value.status)
            runCurrent()
            backend.gates.single().complete(PushRegistrationOutcome.ServerUpdateNeeded)
            advanceUntilIdle()
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.ServerUpdateNeeded, viewModel.state.value.status)
        }

    @Test
    fun aV1AnswerMovesTheChoiceBack() =
        runTest(dispatcher) {
            backend.record = record(PushLevel.NeedsMe)
            backend.outcome = PushRegistrationOutcome.Unsupported
            val viewModel = loaded()
            viewModel.select(PushLevel.Everything)
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
            advanceUntilIdle()
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.RequiresV2, viewModel.state.value.status)
        }

    @Test
    fun aFailedSwitchToOffKeepsTheEarlierLevel() =
        runTest(dispatcher) {
            backend.record = record(PushLevel.Everything)
            backend.outcome = PushRegistrationOutcome.Failed
            val viewModel = loaded()
            viewModel.select(PushLevel.Off)
            assertEquals(PushLevel.Off, viewModel.state.value.level)
            advanceUntilIdle()
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Failed, viewModel.state.value.status)
        }

    @Test
    fun aTapWhileThePermissionPromptIsUpReplacesThePendingChoice() =
        runTest(dispatcher) {
            permission.granted = false
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            assertEquals(ServerNotificationsEvent.RequestPermission, viewModel.events.first())
            viewModel.select(PushLevel.Everything)
            assertEquals(ServerNotificationsEvent.RequestPermission, viewModel.events.first())
            assertEquals(PushLevel.Everything, viewModel.state.value.level)

            permission.granted = true
            viewModel.onPermissionResult(granted = true)
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.Everything), backend.saved)
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
        }

    @Test
    fun aRefusedChoiceDuringASaveShowsTheLevelThatSaveLeavesInEffect() =
        runTest(dispatcher) {
            backend.gated = true
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            runCurrent()
            permission.granted = false
            permission.requestable = false
            viewModel.select(PushLevel.Everything)
            // The level being sent is the one in effect once it lands.
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.PermissionDenied, viewModel.state.value.status)

            backend.gates.single().complete(PushRegistrationOutcome.Unavailable)
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.NeedsMe), backend.saved)
            assertEquals(PushLevel.Off, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.PermissionDenied, viewModel.state.value.status)
        }

    @Test
    fun aRefreshDuringASaveDoesNotOverwriteTheChoice() =
        runTest(dispatcher) {
            backend.gated = true
            val viewModel = loaded()
            viewModel.select(PushLevel.Everything)
            runCurrent()
            viewModel.refresh()
            runCurrent()
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Saving, viewModel.state.value.status)
            backend.gates.single().complete(PushRegistrationOutcome.Registered)
            advanceUntilIdle()
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
        }

    @Test
    fun aResumeWhileThePermissionPromptIsUpKeepsTheChoice() =
        runTest(dispatcher) {
            permission.granted = false
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            assertEquals(ServerNotificationsEvent.RequestPermission, viewModel.events.first())
            // The prompt pauses the screen; returning refreshes before the result arrives.
            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)

            permission.granted = true
            viewModel.onPermissionResult(granted = true)
            advanceUntilIdle()
            assertEquals(listOf(PushLevel.NeedsMe), backend.saved)
            assertEquals(ServerNotificationsStatus.Ready, viewModel.state.value.status)
        }

    @Test
    fun aServerThatNeedsAnUpdateKeepsTheChoiceForARetry() =
        runTest(dispatcher) {
            backend.outcome = PushRegistrationOutcome.ServerUpdateNeeded
            val viewModel = loaded()
            viewModel.select(PushLevel.Everything)
            advanceUntilIdle()
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.ServerUpdateNeeded, viewModel.state.value.status)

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
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
            advanceUntilIdle()
            assertEquals(PushLevel.Off, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.Unavailable, viewModel.state.value.status)
        }

    @Test
    fun turningOnAsksForPermissionFirst() =
        runTest(dispatcher) {
            permission.granted = false
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            assertEquals(ServerNotificationsEvent.RequestPermission, viewModel.events.first())
            assertEquals(PushLevel.NeedsMe, viewModel.state.value.level)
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
            assertEquals(PushLevel.Everything, viewModel.state.value.level)
            viewModel.onPermissionResult(granted = false)
            advanceUntilIdle()
            assertTrue(backend.saved.isEmpty())
            // Back to the level in effect.
            assertEquals(PushLevel.Off, viewModel.state.value.level)
            assertEquals(ServerNotificationsStatus.PermissionDenied, viewModel.state.value.status)
            assertTrue(viewModel.state.value.canChoose)
        }

    @Test
    fun withoutARuntimePromptADeniedPermissionShowsAtOnce() =
        runTest(dispatcher) {
            permission.granted = false
            permission.requestable = false
            val viewModel = loaded()
            viewModel.select(PushLevel.NeedsMe)
            assertEquals(PushLevel.Off, viewModel.state.value.level)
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
}
