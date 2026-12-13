package dev.opencode.mobile.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.model.ModelPreferences
import dev.opencode.mobile.domain.model.ModelPreferencesStore
import dev.opencode.mobile.domain.model.ModelVisibilityOverride
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

private val Context.modelPreferencesDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "model_preferences")

/** [ModelPreferencesStore] in DataStore: one JSON value per Connection Profile. */
@Singleton
class DataStoreModelPreferencesStore
    internal constructor(
        private val dataStore: DataStore<Preferences>,
        private val json: Json,
    ) : ModelPreferencesStore {
        @Inject
        constructor(
            @ApplicationContext context: Context,
            json: Json,
        ) : this(context.modelPreferencesDataStore, json)

        override fun preferences(profileId: String): Flow<ModelPreferences> =
            dataStore.data
                .map { prefs -> decode(prefs[key(profileId)]) }
                .distinctUntilChanged()

        override suspend fun update(
            profileId: String,
            transform: (ModelPreferences) -> ModelPreferences,
        ): ModelPreferences {
            var result = ModelPreferences()
            dataStore.edit { prefs ->
                val key = key(profileId)
                result = ModelPreferencesStore.bounded(transform(decode(prefs[key])))
                prefs[key] = encode(result)
            }
            return result
        }

        override suspend fun clearProfile(profileId: String) {
            dataStore.edit { it.remove(key(profileId)) }
        }

        override suspend fun clearAll() {
            dataStore.edit { it.clear() }
        }

        private fun key(profileId: String): Preferences.Key<String> =
            stringPreferencesKey("$VERSION_PREFIX|p|${Base64.getUrlEncoder().withoutPadding().encodeToString(profileId.toByteArray())}")

        private fun decode(raw: String?): ModelPreferences {
            if (raw.isNullOrBlank()) return ModelPreferences()
            val stored =
                try {
                    json.decodeFromString<StoredModelPreferences>(raw)
                } catch (error: SerializationException) {
                    // An entry this build cannot read starts over rather than failing every read.
                    DiagnosticLog.warning(DiagnosticLogArea.Chat, "model preferences read failed", error)
                    return ModelPreferences()
                } catch (error: IllegalArgumentException) {
                    DiagnosticLog.warning(DiagnosticLogArea.Chat, "model preferences read failed", error)
                    return ModelPreferences()
                }
            return ModelPreferences(
                favorites = stored.favorites.toCollection(LinkedHashSet()),
                visibility =
                    stored.visibility.entries
                        .mapNotNull { (key, value) -> ModelVisibilityOverride.fromWire(value)?.let { key to it } }
                        .toMap(LinkedHashMap()),
                speeds = stored.speeds.toMap(LinkedHashMap()),
            )
        }

        private fun encode(preferences: ModelPreferences): String =
            json.encodeToString(
                StoredModelPreferences(
                    favorites = preferences.favorites.toList(),
                    visibility = preferences.visibility.mapValues { it.value.wireValue },
                    speeds = preferences.speeds,
                ),
            )

        @Serializable
        private data class StoredModelPreferences(
            val favorites: List<String> = emptyList(),
            /** `provider/model` → `show` | `hide`. */
            val visibility: Map<String, String> = emptyMap(),
            /** `provider/model` → speed id (`fast`). */
            val speeds: Map<String, String> = emptyMap(),
        )

        private companion object {
            const val VERSION_PREFIX = "modelPreferences.v1"
        }
    }
