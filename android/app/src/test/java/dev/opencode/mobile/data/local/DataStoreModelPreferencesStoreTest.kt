package dev.opencode.mobile.data.local

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.opencode.mobile.domain.model.ModelPreferences
import dev.opencode.mobile.domain.model.ModelVisibilityOverride
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files

class DataStoreModelPreferencesStoreTest {
    @Test
    fun preferencesRoundTripThroughStorageAndStayPerProfile() =
        runTest {
            val file = Files.createTempDirectory("model-preferences").resolve("preferences.preferences_pb").toFile()
            val first = DataStoreModelPreferencesStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { file }, Json)

            first.update("profile-a") {
                it.copy(
                    favorites = setOf("openai/gpt-5.5"),
                    visibility = mapOf("anthropic/haiku" to ModelVisibilityOverride.Show, "openai/o1" to ModelVisibilityOverride.Hide),
                    speeds = mapOf("openai/gpt-5.5" to "fast"),
                )
            }
            first.update("profile-b") { it.copy(favorites = setOf("anthropic/sonnet")) }

            assertEquals(setOf("anthropic/sonnet"), first.preferences("profile-b").first().favorites)
            val restored = first.preferences("profile-a").first()
            assertEquals(setOf("openai/gpt-5.5"), restored.favorites)
            assertEquals(ModelVisibilityOverride.Show, restored.visibility["anthropic/haiku"])
            assertEquals(ModelVisibilityOverride.Hide, restored.visibility["openai/o1"])
            assertEquals("fast", restored.speeds["openai/gpt-5.5"])

            first.clearProfile("profile-a")
            assertEquals(ModelPreferences(), first.preferences("profile-a").first())
            assertEquals(setOf("anthropic/sonnet"), first.preferences("profile-b").first().favorites)
        }
}
