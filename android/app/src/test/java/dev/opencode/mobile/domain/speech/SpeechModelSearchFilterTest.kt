package dev.opencode.mobile.domain.speech

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Against Hugging Face API responses captured for these public repositories, trimmed to the fields the app reads. */
class SpeechModelSearchFilterTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun details(name: String): HfModelDetails =
        json.decodeFromString(requireNotNull(javaClass.getResource("/speech-models/details-$name.json")).readText())

    private fun search(name: String): List<HfModelSummary> =
        json.decodeFromString(requireNotNull(javaClass.getResource("/speech-models/search-$name.json")).readText())

    @Test
    fun aTrustedParakeetPinsItsQ8File() {
        val found = requireNotNull(SpeechModelSearchFilter.compatible(details("handy-computer_parakeet-tdt-0.6b-v3-gguf")))

        assertEquals("handy-computer/parakeet-tdt-0.6b-v3-gguf", found.repo)
        assertEquals("parakeet-tdt-0.6b-v3-Q8_0.gguf", found.file)
        assertEquals(739_508_576L, found.bytes)
        assertEquals("5859f77944efcd8eafa23a6350731960b2b55b2203df51f319665c807d802cc7", found.sha256)
        assertEquals("d8d8c32cb2017c57e5307767343e97870f8a7f53", found.revision)
        assertEquals("parakeet", found.family)
        assertEquals(SpeechModelCatalogue.EUROPEAN, found.languages.toSet())
        assertTrue(found.trusted)
        assertEquals("Parakeet TDT 0.6B v3", found.name)
        assertEquals(
            "https://huggingface.co/handy-computer/parakeet-tdt-0.6b-v3-gguf/resolve/" +
                "d8d8c32cb2017c57e5307767343e97870f8a7f53/parakeet-tdt-0.6b-v3-Q8_0.gguf",
            found.url,
        )
    }

    @Test
    fun aWhisperListsItsLanguages() {
        val found = requireNotNull(SpeechModelSearchFilter.compatible(details("handy-computer_whisper-medium-gguf")))

        assertEquals("whisper", found.family)
        assertTrue(found.languages.size > 90)
        assertTrue(found.knows("ja"))
    }

    @Test
    fun aModelWhoseSmallestUsableFileIsOverOneGigabyteIsLeftOut() {
        // Large v3's Q8_0 is 1.67 GB and its Q5 1.16 GB; the Q4 under 1 GB is below Q5.
        assertNull(SpeechModelSearchFilter.compatible(details("handy-computer_whisper-large-v3-gguf")))
    }

    @Test
    fun aGatedModelIsLeftOut() {
        assertNull(SpeechModelSearchFilter.compatible(details("gated")))
    }

    @Test
    fun aGgufForAnotherRuntimeIsLeftOut() {
        assertNull(SpeechModelSearchFilter.compatible(details("cstr_parakeet-ultra-GGUF")))
    }

    @Test
    fun aCoreMlRepositoryIsLeftOut() {
        assertNull(SpeechModelSearchFilter.compatible(details("coreml")))
    }

    @Test
    fun aSpeakerSeparationModelIsLeftOut() {
        assertNull(SpeechModelSearchFilter.compatible(details("handy-computer_multitalker-parakeet-streaming-0.6b-v1-gguf")))
    }

    @Test
    fun anotherPublishersTranscribeCppModelIsCompatibleButNotTrusted() {
        val found = requireNotNull(SpeechModelSearchFilter.compatible(details("avericaai_parakeet-tdt-0.6b-v3-gguf")))

        assertFalse(found.trusted)
        assertEquals("avericaai", found.publisher)
    }

    @Test
    fun theTrustedPublisherIsTrustedInAnyCase() {
        val found =
            FoundSpeechModel(
                repo = "Handy-Computer/parakeet-tdt_ctc-110m-gguf",
                revision = "d".repeat(40),
                file = "parakeet-tdt_ctc-110m-Q8_0.gguf",
                bytes = 135_000_000,
                sha256 = "6".repeat(64),
                family = "parakeet",
                languages = listOf("en"),
            )
        val registered =
            SpeechModelCatalogue.foundModel(
                SpeechModelCatalogue.EngineEntry(
                    id = "custom-666666666666",
                    title = found.name,
                    bytes = found.bytes,
                    family = found.family,
                    languages = found.languages,
                    custom = true,
                    url = found.url,
                ),
            )

        assertTrue(found.trusted)
        assertEquals("Parakeet TDT CTC 110M", registered.name)
        assertFalse(SpeechModelCatalogue.isTrusted("handy-computers"))
    }

    @Test
    fun searchRowsWorthADetailsRequestAreTranscribeCppSpeechModels() {
        val candidates = search("parakeet").filter(SpeechModelSearchFilter::isCandidate).map { it.id }

        assertTrue("handy-computer/parakeet-ultra-gguf" in candidates)
        assertTrue("avericaai/parakeet-tdt-0.6b-v3-gguf" in candidates)
        assertFalse("cstr/parakeet-ultra-GGUF" in candidates)
        assertFalse("nvidia/parakeet-tdt-0.6b-v3" in candidates)
        assertFalse("handy-computer/multitalker-parakeet-streaming-0.6b-v1-gguf" in candidates)
    }

    @Test
    fun withoutQ8TheSmallestFromQ5ToQ8IsPicked() {
        val siblings =
            listOf(
                HfSibling("model-Q4_K_M.gguf", lfs = HfLfs("b".repeat(64), 100)),
                HfSibling("model-Q6_K.gguf", lfs = HfLfs("c".repeat(64), 300)),
                HfSibling("model-Q5_K_M.gguf", lfs = HfLfs("d".repeat(64), 200)),
                HfSibling("model-F16.gguf", lfs = HfLfs("e".repeat(64), 50)),
            )

        assertEquals("model-Q5_K_M.gguf", SpeechModelSearchFilter.pickFile(siblings)?.rfilename)
    }

    @Test
    fun repositoryIdsAreCheckedBeforeTheyReachAUrl() {
        assertTrue(SpeechModelSearchFilter.isRepoId("handy-computer/whisper-small-gguf"))
        assertFalse(SpeechModelSearchFilter.isRepoId("../api/whoami"))
        assertFalse(SpeechModelSearchFilter.isRepoId("a/b/c"))
        assertFalse(SpeechModelSearchFilter.isRepoId("a/b?x=1"))
    }

    @Test
    fun beforeTypingTrustedModelsForTheLanguageThatAreNotListedComeFirst() {
        val found =
            listOfNotNull(
                SpeechModelSearchFilter.compatible(details("handy-computer_parakeet-tdt-0.6b-v3-gguf")),
                SpeechModelSearchFilter.compatible(details("handy-computer_parakeet-ultra-gguf")),
                SpeechModelSearchFilter.compatible(details("handy-computer_whisper-small-gguf")),
                SpeechModelSearchFilter.compatible(details("avericaai_parakeet-tdt-0.6b-v3-gguf")),
            )
        val choice = choice(spoken = "de")
        val listed =
            mapOf(
                "handy-computer/parakeet-ultra-gguf" to SpeechModelCatalogue.PARAKEET_ULTRA,
                "handy-computer/whisper-small-gguf" to SpeechModelCatalogue.WHISPER_SMALL,
            )

        val groups = SpeechModelSearchGroups.of("", found, choice, listed)

        assertEquals(1, groups.size)
        assertEquals(SpeechModelSearchGroup.Header.ForLanguage("de"), groups[0].header)
        assertEquals(listOf("handy-computer/parakeet-tdt-0.6b-v3-gguf"), groups[0].rows.map { it.model.repo })
    }

    @Test
    fun afterTypingTheTrustedPublisherComesBeforeOtherPublishers() {
        val found =
            listOfNotNull(
                SpeechModelSearchFilter.compatible(details("avericaai_parakeet-tdt-0.6b-v3-gguf")),
                SpeechModelSearchFilter.compatible(details("handy-computer_parakeet-tdt-0.6b-v3-gguf")),
            )

        val groups = SpeechModelSearchGroups.of("parakeet", found, choice(spoken = "en"), emptyMap())

        assertEquals(
            listOf(SpeechModelSearchGroup.Header.Publisher("handy-computer"), SpeechModelSearchGroup.Header.OtherPublishers),
            groups.map { it.header },
        )
        assertTrue(groups[1].rows.single().untested)
    }

    @Test
    fun aRowForALanguageTheModelDoesNotKnowSaysSo() {
        val parakeet = requireNotNull(SpeechModelSearchFilter.compatible(details("handy-computer_parakeet-tdt-0.6b-v3-gguf")))

        val row =
            SpeechModelSearchGroups
                .of("parakeet", listOf(parakeet), choice(spoken = "ja"), emptyMap())
                .single()
                .rows
                .single()

        assertFalse(row.knowsSpoken)
    }

    @Test
    fun aListedModelIsMarkedSoAndOnThePhoneWhenInstalled() {
        val small = requireNotNull(SpeechModelSearchFilter.compatible(details("handy-computer_whisper-small-gguf")))
        val listed = mapOf(small.repo to SpeechModelCatalogue.WHISPER_SMALL)
        val c = choice().withPhase(SpeechModelCatalogue.WHISPER_SMALL, SpeechModelPhase.Installed)

        val row =
            SpeechModelSearchGroups
                .of("whisper", listOf(small), c, listed)
                .single()
                .rows
                .single()

        assertNotNull(row.listedId)
        assertTrue(row.onPhone)
    }

    @Test
    fun repositoryNamesReadAsModelNames() {
        assertEquals("Parakeet TDT 0.6B v3", SpeechModelSearchFilter.displayName("handy-computer/parakeet-tdt-0.6b-v3-gguf"))
        assertEquals("Parakeet TDT CTC 110M", SpeechModelSearchFilter.displayName("handy-computer/parakeet-tdt_ctc-110m-gguf"))
        assertEquals("Parakeet Unified EN 0.6B", SpeechModelSearchFilter.displayName("handy-computer/parakeet-unified-en-0.6b-gguf"))
        assertEquals("Parakeet Ultra", SpeechModelSearchFilter.displayName("cstr/parakeet-ultra-GGUF"))
        assertEquals("Whisper Large v3", SpeechModelSearchFilter.displayName("handy-computer/whisper-large-v3-gguf"))
    }

    @Test
    fun aCatalogueModelsRepositoryShowsItsCatalogueNameAndAnotherItsReadableName() {
        val ultra = requireNotNull(SpeechModelSearchFilter.compatible(details("handy-computer_parakeet-ultra-gguf")))
        val v3 = requireNotNull(SpeechModelSearchFilter.compatible(details("handy-computer_parakeet-tdt-0.6b-v3-gguf")))
        val listed = mapOf(ultra.repo to SpeechModelCatalogue.PARAKEET_ULTRA)

        val rows =
            SpeechModelSearchGroups
                .of("parakeet", listOf(ultra, v3), choice(spoken = "de"), listed)
                .flatMap { it.rows }

        assertEquals(listOf("Parakeet Ultra", "Parakeet TDT 0.6B v3"), rows.map { it.title })
    }

    private fun choice(spoken: String = "en") =
        SpeechModelChoice(SpeechModelCatalogue.models(SpeechModelFixtures.engineEntries(), builtIn = false), spoken = spoken).settled()
}
