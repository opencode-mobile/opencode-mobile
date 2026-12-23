package dev.opencode.mobile.domain.speech

import dev.opencode.voiceengine.ModelDownloadException
import dev.opencode.voiceengine.ModelProblem
import dev.opencode.voiceengine.WaitingForWifiException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechModelsStoreTest {
    private val dispatcher = StandardTestDispatcher()

    // advanceUntilIdle doesn't run backgroundScope's work, so the store gets a scope of its own.
    private val storeScope = CoroutineScope(SupervisorJob() + dispatcher)

    @After
    fun tearDown() {
        storeScope.cancel()
    }

    private val engine = FakeSpeechEngine()
    private val preferences = FakeSpeechModelPreferences()
    private var unmetered = CompletableDeferred<Unit>()

    private fun TestScope.store(
        hasEngine: Boolean = true,
        builtIn: Boolean = true,
        device: String = "en",
    ): SpeechModelsStore =
        SpeechModelsStore(
            engines = { engine.takeIf { hasEngine } },
            preferences = preferences,
            builtInProbe = { builtIn },
            network = { unmetered.await() },
            deviceLanguage = { device },
            scope = storeScope,
            io = dispatcher,
        ).also {
            it.load()
            advanceUntilIdle()
        }

    @Test
    fun loadingFindsTheSuggestionAndWhatIsOnThePhone() =
        runTest(dispatcher) {
            engine.installed += SpeechModelCatalogue.WHISPER_SMALL
            val store = store(device = "de")
            val state = store.state.value

            assertTrue(state.loaded)
            assertTrue(state.downloadable)
            assertTrue(state.builtInAvailable)
            assertEquals("de", state.choice.spoken)
            assertEquals(SpeechModelCatalogue.WHISPER_SMALL, state.choice.active)
            assertFalse(state.needsSetup)
        }

    @Test
    fun withoutTheEngineOnlyBuiltInDictationIsOffered() =
        runTest(dispatcher) {
            val state = store(hasEngine = false).state.value

            assertFalse(state.downloadable)
            assertTrue(state.available)
            assertTrue(state.usesBuiltIn)
            assertEquals(listOf(SpeechModelCatalogue.BUILT_IN), state.choice.models.map { it.id })
        }

    @Test
    fun withNeitherTheScreenIsHidden() =
        runTest(dispatcher) {
            assertFalse(store(hasEngine = false, builtIn = false).state.value.available)
        }

    @Test
    fun aDownloadReportsProgressThenReadyAndTheModelBecomesActive() =
        runTest(dispatcher) {
            val store = store()
            val events = mutableListOf<SpeechModelEvent>()
            storeScope.launch { store.events.collect { events += it } }
            assertTrue(store.state.value.needsSetup)

            store.download()
            advanceUntilIdle()
            val downloading =
                store.state.value.choice
                    .phaseOf(SpeechModelCatalogue.PARAKEET_V2)
            assertTrue(downloading is SpeechModelPhase.Downloading)
            assertEquals(0.5f, (downloading as SpeechModelPhase.Downloading).fraction, 0.01f)

            engine.downloads.getValue(SpeechModelCatalogue.PARAKEET_V2).complete(Unit)
            advanceUntilIdle()

            assertEquals(SpeechModelCatalogue.PARAKEET_V2, store.state.value.choice.active)
            assertFalse(store.state.value.needsSetup)
            assertTrue(events.single() is SpeechModelEvent.Ready)
            assertEquals(SpeechModelCatalogue.PARAKEET_V2, preferences.chosenModel)
            assertTrue(preferences.picked)
        }

    @Test
    fun cancelStopsTheEngineDownload() =
        runTest(dispatcher) {
            val store = store()
            store.download()
            advanceUntilIdle()

            store.cancel()
            advanceUntilIdle()

            assertEquals(1, engine.cancelled)
            assertEquals(
                SpeechModelPhase.None,
                store.state.value.choice
                    .phaseOf(SpeechModelCatalogue.PARAKEET_V2),
            )
        }

    @Test
    fun onlyOneDownloadRunsAtATime() =
        runTest(dispatcher) {
            val store = store()
            store.download()
            store.download()
            advanceUntilIdle()

            assertEquals(1, engine.downloadCalls)
        }

    @Test
    fun pickingAnotherModelStopsTheUnfinishedDownload() =
        runTest(dispatcher) {
            val store = store()
            store.download()
            advanceUntilIdle()

            store.pick(SpeechModelCatalogue.WHISPER_SMALL)
            advanceUntilIdle()

            assertEquals(1, engine.cancelled)
            assertEquals(SpeechModelCatalogue.WHISPER_SMALL, store.state.value.choice.chosen)
        }

    @Test
    fun aFailureIsTypedAndTryAgainStartsAgain() =
        runTest(dispatcher) {
            val store = store()
            store.download()
            advanceUntilIdle()
            engine.downloads.getValue(SpeechModelCatalogue.PARAKEET_V2).completeExceptionally(
                ModelDownloadException(ModelProblem.Damaged, "checksum"),
            )
            advanceUntilIdle()
            assertEquals(
                SpeechModelPhase.Failed(SpeechModelProblem.Damaged),
                store.state.value.choice
                    .phaseOf(SpeechModelCatalogue.PARAKEET_V2),
            )

            engine.downloads.clear()
            store.download()
            advanceUntilIdle()

            assertEquals(2, engine.downloadCalls)
            assertTrue(
                store.state.value.choice
                    .phaseOf(SpeechModelCatalogue.PARAKEET_V2) is SpeechModelPhase.Downloading,
            )
        }

    @Test
    fun onMeteredNetworksItWaitsUntilWifiOrMobileDataIsChosen() =
        runTest(dispatcher) {
            val store = store()
            store.download()
            advanceUntilIdle()
            engine.downloads.getValue(SpeechModelCatalogue.PARAKEET_V2).completeExceptionally(WaitingForWifiException(100))
            advanceUntilIdle()
            assertTrue(
                store.state.value.choice
                    .phaseOf(SpeechModelCatalogue.PARAKEET_V2) is SpeechModelPhase.WaitingForWifi,
            )

            // Try Again is not consent: nothing starts.
            engine.downloads.clear()
            store.download()
            advanceUntilIdle()
            assertEquals(1, engine.downloadCalls)
            assertTrue(engine.mobileData.isEmpty())

            store.useMobileData()
            advanceUntilIdle()
            assertEquals(listOf(SpeechModelCatalogue.PARAKEET_V2), engine.mobileData)
            assertEquals(2, engine.downloadCalls)
        }

    @Test
    fun wifiComingBackResumesTheWaitingDownload() =
        runTest(dispatcher) {
            val store = store()
            store.download()
            advanceUntilIdle()
            engine.downloads.getValue(SpeechModelCatalogue.PARAKEET_V2).completeExceptionally(WaitingForWifiException(100))
            advanceUntilIdle()
            engine.downloads.clear()

            unmetered.complete(Unit)
            advanceUntilIdle()

            assertEquals(2, engine.downloadCalls)
            assertTrue(engine.mobileData.isEmpty())
        }

    @Test
    fun removingTheModelInUseUnloadsAndDeletesItAndSwitches() =
        runTest(dispatcher) {
            engine.installed += listOf(SpeechModelCatalogue.PARAKEET_V2, SpeechModelCatalogue.WHISPER_SMALL)
            val store = store()
            assertEquals(SpeechModelCatalogue.PARAKEET_V2, store.state.value.choice.active)

            store.remove(SpeechModelCatalogue.PARAKEET_V2)
            advanceUntilIdle()

            assertEquals(listOf(SpeechModelCatalogue.PARAKEET_V2), engine.deleted)
            assertEquals(SpeechModelCatalogue.WHISPER_SMALL, store.state.value.choice.active)
        }

    @Test
    fun choosingAFoundModelRegistersItAndAnUnfinishedOneIsForgottenWhenLeft() =
        runTest(dispatcher) {
            val store = store()
            val found =
                FoundSpeechModel(
                    repo = "handy-computer/parakeet-tdt-0.6b-v3-gguf",
                    revision = "d".repeat(40),
                    file = "parakeet-tdt-0.6b-v3-Q8_0.gguf",
                    bytes = 739_508_576,
                    sha256 = "5".repeat(64),
                    family = "parakeet",
                    languages = listOf("en", "de"),
                )

            store.choose(found, listedId = null)
            advanceUntilIdle()
            val id = store.state.value.choice.chosen!!
            assertTrue(
                store.state.value.choice
                    .model(id)!!
                    .custom,
            )

            store.pick(SpeechModelCatalogue.PARAKEET_110M)
            advanceUntilIdle()

            assertEquals(listOf(id), engine.removedCustom)
            assertNull(
                store.state.value.choice
                    .model(id),
            )
        }

    @Test
    fun whisperGetsTheSpokenLanguageAsItsHint() =
        runTest(dispatcher) {
            engine.installed += SpeechModelCatalogue.WHISPER_SMALL
            val store = store(device = "ja")

            assertEquals(engine, store.prepareActive())

            assertEquals(SpeechModelCatalogue.WHISPER_SMALL to "ja", engine.used.single().let { it.first to it.second.language })
        }

    @Test
    fun builtInDictationLoadsNothing() =
        runTest(dispatcher) {
            val store = store()
            store.pick(SpeechModelCatalogue.BUILT_IN)

            assertNull(store.prepareActive())
            assertTrue(store.state.value.usesBuiltIn)
            assertTrue(engine.used.isEmpty())
        }

    @Test
    fun clearAllDataDeletesEveryModelAndForgetsTheChoice() =
        runTest(dispatcher) {
            engine.installed += SpeechModelCatalogue.WHISPER_SMALL
            val store = store()
            val found =
                FoundSpeechModel(
                    repo = "handy-computer/parakeet-tdt_ctc-110m-gguf",
                    revision = "d".repeat(40),
                    file = "parakeet-tdt_ctc-110m-Q8_0.gguf",
                    bytes = 135_000_000,
                    sha256 = "6".repeat(64),
                    family = "parakeet",
                    languages = listOf("en"),
                )
            store.choose(found, listedId = null)
            val foundId = engine.custom.single().id
            store.download()
            advanceUntilIdle()
            engine.downloads.getValue(foundId).complete(Unit)
            advanceUntilIdle()
            store.speak("fr")
            assertTrue(engine.isInstalled(engine.custom.single()))

            store.clearAll()
            advanceUntilIdle()

            val state = store.state.value
            assertEquals(1, engine.removedAll)
            assertTrue(engine.installed.isEmpty())
            assertNull(state.choice.model(foundId))
            assertTrue(state.choice.onPhone.all { it.builtIn })
            assertEquals("en", state.choice.spoken)
            // The suggestion, not yet picked, as on a new install.
            assertEquals(SpeechModelCatalogue.PARAKEET_V2, state.choice.chosen)
            assertFalse(state.choice.picked)
            assertNull(preferences.spokenLanguage)
            assertNull(preferences.chosenModel)
        }

    @Test
    fun clearAllDataStopsADownloadBeforeDeleting() =
        runTest(dispatcher) {
            val late = CompletableDeferred<Exception>()
            engine.stubborn = late
            val store = store()
            store.download()
            advanceUntilIdle()

            store.clearAll()
            advanceUntilIdle()
            assertEquals("the files go once the download let go of them", 0, engine.removedAll)

            late.complete(ModelDownloadException(ModelProblem.Connection, "dropped"))
            advanceUntilIdle()

            assertEquals(1, engine.removedAll)
            assertEquals(
                SpeechModelPhase.None,
                store.state.value.choice
                    .phaseOf(SpeechModelCatalogue.PARAKEET_V2),
            )
        }

    @Test
    fun aStoppedDownloadEndingLateLeavesTheRestartedOneAlone() =
        runTest(dispatcher) {
            val late = CompletableDeferred<Exception>()
            engine.stubborn = late
            val store = store()
            val events = mutableListOf<SpeechModelEvent>()
            storeScope.launch { store.events.collect { events += it } }
            store.download()
            advanceUntilIdle()

            store.cancel()
            store.download()
            advanceUntilIdle()
            assertEquals("the restart waits for the stopped download", 1, engine.downloadCalls)

            late.complete(ModelDownloadException(ModelProblem.Connection, "dropped"))
            advanceUntilIdle()
            assertTrue(
                store.state.value.choice
                    .phaseOf(SpeechModelCatalogue.PARAKEET_V2) is SpeechModelPhase.Downloading,
            )
            assertTrue(events.isEmpty())

            engine.downloads.getValue(SpeechModelCatalogue.PARAKEET_V2).complete(Unit)
            advanceUntilIdle()

            assertEquals(2, engine.downloadCalls)
            assertEquals(1, engine.mostAtOnce)
            assertEquals(
                SpeechModelPhase.Installed,
                store.state.value.choice
                    .phaseOf(SpeechModelCatalogue.PARAKEET_V2),
            )
            assertTrue(events.single() is SpeechModelEvent.Ready)
        }

    @Test
    fun anUnfinishedFoundModelFromAnEarlierRunIsForgottenAtLaunch() =
        runTest(dispatcher) {
            engine.custom += SpeechModelFixtures.engineModel("custom-old", "old", 10, "parakeet", listOf("en"), custom = true)

            store()
            advanceUntilIdle()

            assertEquals(listOf("custom-old"), engine.removedCustom)
        }

    @Test
    fun aDeclinedNoModelCardIsRememberedAcrossLaunchesOnlyWhileNoModelKnowsTheLanguage() =
        runTest(dispatcher) {
            preferences.spokenLanguage = "ga"
            val first = store()
            assertTrue(first.state.value.hasNoModel)
            first.declineSetup()

            val again = store()
            assertTrue(again.state.value.setupDeclined)

            again.speak("en")
            advanceUntilIdle()
            assertFalse(again.state.value.hasNoModel)
            assertFalse(again.state.value.setupDeclined)
        }

    @Test
    fun aCardWithAModelIsNeverDeclined() =
        runTest(dispatcher) {
            val store = store()

            store.declineSetup()

            assertTrue(preferences.declinedSetup.isEmpty())
            assertFalse(store.state.value.setupDeclined)
        }

    @Test
    fun aChosenFoundModelKeepsItsReadableNameInThePickerAndStorage() =
        runTest(dispatcher) {
            val store = store()
            val found =
                FoundSpeechModel(
                    repo = "handy-computer/parakeet-tdt_ctc-110m-gguf",
                    revision = "d".repeat(40),
                    file = "parakeet-tdt_ctc-110m-Q8_0.gguf",
                    bytes = 135_000_000,
                    sha256 = "6".repeat(64),
                    family = "parakeet",
                    languages = listOf("en"),
                )

            store.choose(found, listedId = null)
            advanceUntilIdle()

            val choice = store.state.value.choice
            assertEquals("Parakeet TDT CTC 110M", choice.model(choice.chosen)?.name)
            assertEquals(listOf("Parakeet TDT CTC 110M"), engine.custom.map { it.title })
        }

    @Test
    fun clearAllDataBringsTheInviteBack() =
        runTest(dispatcher) {
            val store = store()
            advanceUntilIdle()
            store.dismissInvite(reason = "closed")
            assertEquals(false, store.state.value.invitesDictation)

            store.clearAll()
            advanceUntilIdle()

            assertEquals(true, store.state.value.invitesDictation)
        }
}
