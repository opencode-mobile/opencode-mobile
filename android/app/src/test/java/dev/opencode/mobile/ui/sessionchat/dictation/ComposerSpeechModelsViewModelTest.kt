package dev.opencode.mobile.ui.sessionchat.dictation

import dev.opencode.mobile.domain.speech.FakeSpeechEngine
import dev.opencode.mobile.domain.speech.FakeSpeechModelPreferences
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue
import dev.opencode.mobile.domain.speech.SpeechModelsStore
import dev.opencode.mobile.ui.settings.speechmodels.SpeechModelsCard
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ComposerSpeechModelsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val storeScope = CoroutineScope(SupervisorJob() + dispatcher)
    private val engine = FakeSpeechEngine()
    private val preferences = FakeSpeechModelPreferences()
    private lateinit var store: SpeechModelsStore

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        storeScope.cancel()
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(
        hasEngine: Boolean = true,
        builtIn: Boolean = true,
    ): ComposerSpeechModelsViewModel {
        store =
            SpeechModelsStore(
                engines = { engine.takeIf { hasEngine } },
                preferences = preferences,
                builtInProbe = { builtIn },
                network = { CompletableDeferred<Unit>().await() },
                deviceLanguage = { "en" },
                scope = storeScope,
                io = dispatcher,
            )
        return ComposerSpeechModelsViewModel(store).also { advanceUntilIdle() }
    }

    @Test
    fun withoutDownloadableModelsTheMicUsesTheSystemRecogniser() =
        runTest(dispatcher) {
            val viewModel = viewModel(hasEngine = false)

            assertEquals(ComposerMicRoute.System, viewModel.micTapped())
            assertFalse(viewModel.state.value.downloadable)
            assertNull(viewModel.state.value.setup)
        }

    @Test
    fun theFirstMicTapOpensTheSetupCardOfferingTheSuggestion() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            assertEquals(ComposerMicRoute.Setup, viewModel.micTapped())
            advanceUntilIdle()

            val offer = viewModel.state.value.setup as SpeechModelsCard.Offer
            assertEquals(SpeechModelCatalogue.PARAKEET_V2, offer.model.id)
            assertNull(viewModel.state.value.pill)
        }

    @Test
    fun notNowClosesTheCardWithoutDownloading() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.micTapped()

            viewModel.notNow()
            advanceUntilIdle()

            assertNull(viewModel.state.value.setup)
            assertEquals(0, engine.downloadCalls)
        }

    @Test
    fun aHiddenDownloadShowsAsAPillAndOnTheMic() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.micTapped()
            viewModel.download()
            advanceUntilIdle()
            assertTrue(viewModel.state.value.setup is SpeechModelsCard.Downloading)
            assertNull(viewModel.state.value.pill)

            viewModel.hide()
            advanceUntilIdle()

            assertEquals(ComposerSpeechPill.Downloading(0.5f), viewModel.state.value.pill)
            assertEquals(0.5f, viewModel.state.value.micProgress)

            viewModel.openCard()
            advanceUntilIdle()
            assertTrue(viewModel.state.value.setup is SpeechModelsCard.Downloading)
        }

    @Test
    fun aFinishedDownloadClosesTheCardFlashesReadyAndTheMicStartsTakes() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.micTapped()
            viewModel.download()
            advanceUntilIdle()

            engine.downloads.getValue(SpeechModelCatalogue.PARAKEET_V2).complete(Unit)
            advanceUntilIdle()
            // advanceUntilIdle runs the flash's delay too; take the state right after the event instead.
            val state = viewModel.state.value
            assertNull(state.setup)
            assertTrue(state.usesEngine)
            assertEquals(ComposerMicRoute.Engine, viewModel.micTapped())
        }

    @Test
    fun readyShowsBrieflyThenGoes() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.micTapped()
            viewModel.download()
            advanceUntilIdle()

            engine.downloads.getValue(SpeechModelCatalogue.PARAKEET_V2).complete(Unit)
            advanceTimeBy(100)
            assertEquals(ComposerSpeechPill.Ready, viewModel.state.value.pill)

            advanceTimeBy(ComposerSpeechModelsViewModel.READY_FLASH_MS)
            assertNull(viewModel.state.value.pill)
        }

    @Test
    fun cancelClosesTheCardAndTheMicOffersSetupAgain() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.micTapped()
            viewModel.download()
            advanceUntilIdle()

            viewModel.cancel()
            advanceUntilIdle()

            assertNull(viewModel.state.value.setup)
            assertNull(viewModel.state.value.pill)
            assertEquals(ComposerMicRoute.Setup, viewModel.micTapped())
        }

    @Test
    fun choosingBuiltInDictationSendsTheMicToTheRecogniser() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.micTapped()

            viewModel.useBuiltIn()
            advanceUntilIdle()

            assertNull(viewModel.state.value.setup)
            assertFalse(viewModel.state.value.usesEngine)
            assertEquals(ComposerMicRoute.System, viewModel.micTapped())
        }

    @Test
    fun aModelAlreadyOnThePhoneSkipsSetup() =
        runTest(dispatcher) {
            engine.installed += SpeechModelCatalogue.PARAKEET_110M
            val viewModel = viewModel()

            assertTrue(viewModel.state.value.usesEngine)
            assertEquals(ComposerMicRoute.Engine, viewModel.micTapped())
            assertNull(viewModel.state.value.setup)
        }

    /** "I speak" Irish: no model knows it, so the card is the no-model card. */
    private fun TestScope.speakingALanguageNoModelKnows(builtIn: Boolean = true): ComposerSpeechModelsViewModel =
        viewModel(builtIn = builtIn).also {
            store.speak("ga")
            advanceUntilIdle()
        }

    @Test
    fun theNoModelCardShowsOncePerLanguageThenTheMicOpensSpeechModels() =
        runTest(dispatcher) {
            val viewModel = speakingALanguageNoModelKnows()
            assertEquals(ComposerMicRoute.Setup, viewModel.micTapped())
            advanceUntilIdle()
            assertEquals(SpeechModelsCard.Gap(builtInAvailable = true), viewModel.state.value.setup)

            viewModel.notNow()
            advanceUntilIdle()

            assertEquals(setOf("ga"), preferences.declinedSetup)
            assertEquals(ComposerMicRoute.SpeechModels, viewModel.micTapped())
            advanceUntilIdle()
            assertNull(viewModel.state.value.setup)
        }

    @Test
    fun anotherLanguageWithNoModelShowsItsCardAgain() =
        runTest(dispatcher) {
            val viewModel = speakingALanguageNoModelKnows()
            viewModel.micTapped()
            viewModel.notNow()

            store.speak("gd")
            advanceUntilIdle()

            assertEquals(ComposerMicRoute.Setup, viewModel.micTapped())
        }

    @Test
    fun notNowOnADownloadOfferKeepsOfferingIt() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.micTapped()

            viewModel.notNow()
            advanceUntilIdle()

            assertTrue(preferences.declinedSetup.isEmpty())
            assertEquals(ComposerMicRoute.Setup, viewModel.micTapped())
        }

    @Test
    fun findMoreOpensSearchAndChangeLanguageOpensSpeechModelsBothClosingTheCardForGood() =
        runTest(dispatcher) {
            val viewModel = speakingALanguageNoModelKnows(builtIn = false)
            val opened = mutableListOf<Boolean>()
            val actions = composerSpeechModelsCardActions(viewModel) { search -> opened += search }

            viewModel.micTapped()
            actions.onFindMore()
            advanceUntilIdle()
            assertEquals(ComposerMicRoute.SpeechModels, viewModel.micTapped())

            store.clearAll()
            advanceUntilIdle()
            store.speak("ga")
            advanceUntilIdle()
            assertEquals(ComposerMicRoute.Setup, viewModel.micTapped())
            actions.onChangeLanguage()

            assertEquals(listOf(true, false), opened)
            assertEquals(setOf("ga"), preferences.declinedSetup)
        }

    @Test
    fun clearAllDataForgetsDeclinedCards() =
        runTest(dispatcher) {
            val viewModel = speakingALanguageNoModelKnows()
            viewModel.micTapped()
            viewModel.notNow()

            store.clearAll()
            advanceUntilIdle()
            store.speak("ga")
            advanceUntilIdle()

            assertTrue(preferences.declinedSetup.isEmpty())
            assertEquals(ComposerMicRoute.Setup, viewModel.micTapped())
        }

    @Test
    fun theInviteShowsUntilItIsClosed() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            assertEquals(ComposerSpeechPill.Invite, viewModel.state.value.pill)

            viewModel.dismissInvite()
            advanceUntilIdle()

            assertNull(viewModel.state.value.pill)
            assertTrue(preferences.inviteDismissed)
            assertNull(viewModel().state.value.pill)
        }

    @Test
    fun openingSetupAnswersTheInvite() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.micTapped()
            viewModel.notNow()
            advanceUntilIdle()

            assertNull(viewModel.state.value.pill)
        }

    @Test
    fun theInviteNeedsADownloadableModelAndNoneInUse() =
        runTest(dispatcher) {
            assertNull(viewModel(hasEngine = false).state.value.pill)

            engine.installed += SpeechModelCatalogue.PARAKEET_110M
            assertNull(viewModel().state.value.pill)
        }

    @Test
    fun aDownloadStartedElsewhereAndCancelledDoesNotBringTheInvite() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            // Settings starts it without the composer's card.
            viewModel.download()
            advanceUntilIdle()
            assertTrue(viewModel.state.value.pill is ComposerSpeechPill.Downloading)

            viewModel.cancel()
            advanceUntilIdle()

            assertNull(viewModel.state.value.pill)
        }
}
