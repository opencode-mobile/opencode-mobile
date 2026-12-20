package dev.opencode.voiceengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomModelTest {
    private val sha = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

    @Test
    fun aCustomModelIsOneGgufCheckedByItsChecksum() {
        val model =
            SpeechModels.custom(
                "https://example.com/models/my-whisper-Q8_0.gguf",
                sha.uppercase(),
                SpeechModels.WHISPER,
                bytes = 1234,
                languages = listOf("de"),
            )
        assertEquals("custom-0123456789ab", model.id)
        assertEquals("my-whisper-Q8_0", model.title)
        assertEquals(SpeechModels.TRANSCRIBE_CPP, model.engine)
        assertEquals(listOf("de"), model.languages)
        assertTrue(model.custom)
        assertTrue(model.wifiFirst)
        val file = model.files.single()
        assertEquals("my-whisper-Q8_0.gguf", file.name)
        assertEquals(sha, file.sha256)
        assertEquals(1234L, model.bytes)
    }

    @Test
    fun parakeetIsEnglish() {
        val model = SpeechModels.custom("https://example.com/p", sha, SpeechModels.PARAKEET, bytes = 1)
        assertEquals(listOf("en"), model.languages)
        assertEquals("p.gguf", model.files.single().name)
    }

    @Test
    fun badInputIsRefused() {
        assertThrows(IllegalArgumentException::class.java) {
            SpeechModels.custom("http://example.com/m.gguf", sha, SpeechModels.WHISPER, bytes = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SpeechModels.custom("https://example.com/m.gguf", "abc", SpeechModels.WHISPER, bytes = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SpeechModels.custom("https://example.com/m.gguf", sha, SpeechModels.SILERO_VAD, bytes = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SpeechModels.custom("https://example.com/m.gguf", sha, SpeechModels.WHISPER, bytes = 0)
        }
    }
}
