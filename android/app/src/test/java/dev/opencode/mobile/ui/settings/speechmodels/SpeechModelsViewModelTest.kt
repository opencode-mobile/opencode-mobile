package dev.opencode.mobile.ui.settings.speechmodels

import dev.opencode.mobile.domain.speech.FakeSpeechEngine
import dev.opencode.mobile.domain.speech.FakeSpeechModelPreferences
import dev.opencode.mobile.domain.speech.HfModelDetails
import dev.opencode.mobile.domain.speech.HfModelSummary
import dev.opencode.mobile.domain.speech.SpeechModelCatalogue
import dev.opencode.mobile.domain.speech.SpeechModelSearchClient
import dev.opencode.mobile.domain.speech.SpeechModelSearchGroup
import dev.opencode.mobile.domain.speech.SpeechModelsStore
import dev.opencode.mobile.ui.components.DictationNoticeKind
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
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechModelsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val storeScope = CoroutineScope(SupervisorJob() + dispatcher)
    private val engine = FakeSpeechEngine()
    private val search = FakeSearch()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        storeScope.cancel()
        Dispatchers.resetMain()
    }

    /** Hugging Face as captured: "parakeet" answers with the saved search, details from the saved repositories. */
    private class FakeSearch : SpeechModelSearchClient {
        private val json = Json { ignoreUnknownKeys = true }
        val queries = mutableListOf<Pair<String, String?>>()
        var failing = false

        private fun resource(name: String): String? = javaClass.getResource("/speech-models/$name.json")?.readText()

        override suspend fun search(
            query: String,
            author: String?,
        ): List<HfModelSummary> {
            queries += query to author
            if (failing) error("offline")
            val all: List<HfModelSummary> = json.decodeFromString(requireNotNull(resource("search-parakeet")))
            return all.filter { (author == null || it.id.startsWith("$author/")) && it.id.contains(query, ignoreCase = true) }
        }

        override suspend fun details(repo: String): HfModelDetails =
            json.decodeFromString(resource("details-${repo.replace('/', '_')}") ?: error("not captured: $repo"))
    }

    private fun TestScope.viewModel(device: String = "en"): SpeechModelsViewModel {
        val store =
            SpeechModelsStore(
                engines = { engine },
                preferences = FakeSpeechModelPreferences(),
                builtInProbe = { true },
                network = { CompletableDeferred<Unit>().await() },
                deviceLanguage = { device },
                scope = storeScope,
                io = dispatcher,
            )
        return SpeechModelsViewModel(store, search).also { advanceUntilIdle() }
    }

    @Test
    fun aNewPhoneIsOfferedTheSuggestedModel() =
        runTest(dispatcher) {
            val state = viewModel().state.value

            assertTrue(state.loaded)
            val card = state.card as SpeechModelsCard.Offer
            assertEquals(SpeechModelCatalogue.PARAKEET_110M, card.model.id)
            assertNull(card.inUse)
            assertTrue(state.storage.isEmpty())
        }

    @Test
    fun aDownloadShowsProgressThenReadyWithASnackbar() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.download()
            advanceUntilIdle()
            val downloading = viewModel.state.value.card as SpeechModelsCard.Downloading
            assertEquals(0.5f, downloading.fraction, 0.01f)

            engine.downloads.getValue(SpeechModelCatalogue.PARAKEET_110M).complete(Unit)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertTrue(state.card is SpeechModelsCard.Ready)
            assertTrue(state.snackbar is SpeechModelsSnackbar.Ready)
            assertEquals(listOf(SpeechModelCatalogue.PARAKEET_110M), state.storage.map { it.model.id })
            assertTrue(state.storage.single().inUse)
        }

    @Test
    fun cancellingADownloadOffersItAgain() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.download()
            advanceUntilIdle()

            viewModel.cancelDownload()
            advanceUntilIdle()

            assertTrue(viewModel.state.value.card is SpeechModelsCard.Offer)
            assertEquals(1, engine.cancelled)
        }

    @Test
    fun findMoreModelsOpensOnTheTrustedPublishersModels() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openSearch()
            advanceUntilIdle()

            assertEquals(listOf("" to SpeechModelCatalogue.TRUSTED_PUBLISHER), search.queries)
            val results = viewModel.state.value.search as SpeechModelsSearch.Results
            assertTrue(results.groups.isNotEmpty())
            assertTrue(results.groups.flatMap { it.rows }.all { it.model.trusted })
        }

    @Test
    fun typingWaitsForAPauseAndOnlyTheLastQueryGoesOut() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openSearch()
            advanceUntilIdle()
            search.queries.clear()

            viewModel.setQuery("para")
            advanceTimeBy(200)
            viewModel.setQuery("parakeet")
            advanceTimeBy(SpeechModelsViewModel.SEARCH_DELAY_MS - 1)
            assertTrue(search.queries.isEmpty())
            assertEquals(SpeechModelsSearch.Searching, viewModel.state.value.search)

            advanceUntilIdle()

            assertEquals(listOf("parakeet" to null), search.queries)
            val results = viewModel.state.value.search as SpeechModelsSearch.Results
            assertTrue(results.groups.first().header is SpeechModelSearchGroup.Header.Publisher)
            assertEquals(SpeechModelSearchGroup.Header.OtherPublishers, results.groups.last().header)
        }

    @Test
    fun aQueryWithNothingCompatibleSaysSo() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openSearch()
            viewModel.setQuery("nothing-like-this")
            advanceUntilIdle()

            assertEquals(SpeechModelsSearch.Empty("nothing-like-this"), viewModel.state.value.search)
        }

    @Test
    fun aFailedSearchCanBeRetried() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            search.failing = true
            viewModel.openSearch()
            advanceUntilIdle()
            assertEquals(SpeechModelsSearch.Failed, viewModel.state.value.search)

            search.failing = false
            viewModel.retrySearch()
            advanceUntilIdle()

            assertTrue(viewModel.state.value.search is SpeechModelsSearch.Results)
        }

    @Test
    fun closingTheSheetDropsASearchStillWaiting() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openSearch()
            advanceUntilIdle()
            search.queries.clear()
            viewModel.setQuery("parakeet")

            viewModel.closeSheet()
            advanceUntilIdle()

            assertTrue(search.queries.isEmpty())
            assertNull(viewModel.state.value.sheet)
        }

    @Test
    fun choosingAFoundModelClosesTheSheetAndOffersItsDownload() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openSearch()
            viewModel.setQuery("parakeet")
            advanceUntilIdle()
            val results = viewModel.state.value.search as SpeechModelsSearch.Results
            val row = results.groups.flatMap { it.rows }.first { it.listedId == null && it.knowsSpoken }

            viewModel.choose(row)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertNull(state.sheet)
            assertEquals(row.model.name, state.chosen?.name)
            assertTrue(state.card is SpeechModelsCard.Offer)
            assertTrue(state.pickerRows.any { it.model.name == row.model.name && it.selected })
        }

    @Test
    fun removingTheModelInUseSaysWhatDictationSwitchesTo() =
        runTest(dispatcher) {
            engine.installed += SpeechModelCatalogue.PARAKEET_V2
            engine.installed += SpeechModelCatalogue.PARAKEET_110M
            val viewModel = viewModel()
            val active =
                viewModel.state.value.storage
                    .single { it.inUse }
                    .model

            viewModel.askRemove(active.id)
            val removal = requireNotNull(viewModel.state.value.removal)
            assertTrue(removal.inUse)
            assertTrue(removal.next != null && removal.next.id != active.id)

            viewModel.confirmRemoval()
            advanceUntilIdle()

            val state = viewModel.state.value
            assertNull(state.removal)
            assertEquals(listOf(active.id), engine.deleted)
            assertEquals(SpeechModelsSnackbar.Removed(active.name, (state.snackbar as SpeechModelsSnackbar.Removed).id), state.snackbar)
            assertEquals(1, state.storage.size)
        }

    @Test
    fun speakingAnotherLanguageSuggestsAModelThatKnowsIt() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openLanguages()
            viewModel.speak("ja")
            advanceUntilIdle()

            val state = viewModel.state.value
            assertNull(state.sheet)
            assertEquals("ja", state.spoken)
            assertEquals(SpeechModelCatalogue.WHISPER_SMALL, (state.card as SpeechModelsCard.Offer).model.id)
        }

    @Test
    fun aTryOutThatHeardNothingClosesTheCardAndSaysSo() =
        runTest(dispatcher) {
            engine.installed += SpeechModelCatalogue.PARAKEET_110M
            val viewModel = viewModel()
            viewModel.startTryOut("English")
            val take =
                requireNotNull(
                    viewModel.state.value.tryOut
                        ?.dictation
                        ?.take,
                )

            viewModel.tryOutDictation.takeFinished(take.id, "  ")

            val state = viewModel.state.value
            assertNull(state.tryOut)
            assertEquals(DictationNoticeKind.NoSpeech, state.tryOutNotice?.kind)

            viewModel.endTryOut()
            assertNull(viewModel.state.value.tryOutNotice)
        }
}
