package dev.opencode.voiceengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The bundled models.json: every downloadable model pinned by revision, size and SHA-256 on Hugging Face. */
class CatalogueTest {
    private val models = SpeechModels.parse(File("src/main/assets/lab/models.json").readText())

    @Test
    fun theStoreAppsModelsAreListed() {
        val ids = models.map { it.id }
        for (id in listOf("parakeet-110m-q8", "parakeet-v2-q8", "parakeet-ultra-q8", "whisper-small-q8", "whisper-large-v3-turbo-q8")) {
            assertTrue("$id is missing", id in ids)
        }
    }

    @Test
    fun everyDownloadIsPinned() {
        for (model in models.filter { it.engine == SpeechModels.TRANSCRIBE_CPP }) {
            assertTrue(model.id, Regex("[0-9a-f]{40}").matches(model.revision))
            for (file in model.files) {
                assertTrue(file.url, file.url.startsWith("https://huggingface.co/") && "/resolve/${model.revision}/" in file.url)
                assertTrue(file.name, file.url.endsWith("/${file.name}"))
                assertTrue(file.name, Regex("[0-9a-f]{64}").matches(file.sha256))
                assertTrue(file.name, file.bytes > 0)
            }
        }
    }

    @Test
    fun parakeetUltraKnowsTheTwentyFiveEuropeanLanguages() {
        val ultra = models.single { it.id == "parakeet-ultra-q8" }

        assertEquals(SpeechModels.PARAKEET, ultra.family)
        assertEquals(25, ultra.languages.size)
        assertEquals(740_363_168L, ultra.bytes)
        assertTrue(ultra.wifiFirst)
    }

    @Test
    fun whisperLargeTurboKnowsWhatWhisperSmallKnows() {
        val turbo = models.single { it.id == "whisper-large-v3-turbo-q8" }
        val small = models.single { it.id == "whisper-small-q8" }

        assertEquals(SpeechModels.WHISPER, turbo.family)
        assertEquals(small.languages, turbo.languages)
        assertEquals(886_381_728L, turbo.bytes)
    }
}
