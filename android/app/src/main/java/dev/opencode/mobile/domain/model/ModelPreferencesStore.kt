package dev.opencode.mobile.domain.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Favorites, visibility overrides and speed per model, kept on the device per Connection Profile
 * (#1278). Nothing here goes to the server.
 */
interface ModelPreferencesStore {
    /** The profile's preferences, and every later change to them. */
    fun preferences(profileId: String): Flow<ModelPreferences>

    /** Applies [transform] to the profile's stored preferences and returns the result. */
    suspend fun update(
        profileId: String,
        transform: (ModelPreferences) -> ModelPreferences,
    ): ModelPreferences

    /** Forgets one profile's preferences (profile removal). */
    suspend fun clearProfile(profileId: String)

    /** Forgets every profile's preferences (Clear all). */
    suspend fun clearAll()

    companion object {
        /** Entries kept per map; the oldest go first once a profile has more. */
        const val MAX_ENTRIES: Int = 1_000

        /** Keeps the newest [MAX_ENTRIES] of each collection; insertion order is age. */
        fun bounded(preferences: ModelPreferences): ModelPreferences =
            ModelPreferences(
                favorites = preferences.favorites.newest().toCollection(LinkedHashSet()),
                visibility = preferences.visibility.entries.newest().associate { it.key to it.value },
                speeds = preferences.speeds.entries.newest().associate { it.key to it.value },
            )

        private fun <T> Collection<T>.newest(): List<T> = toList().takeLast(MAX_ENTRIES)
    }
}

/** Process-only store for tests, previews and the playground. */
class InMemoryModelPreferencesStore : ModelPreferencesStore {
    private val state = MutableStateFlow<Map<String, ModelPreferences>>(emptyMap())

    override fun preferences(profileId: String): Flow<ModelPreferences> = state.map { it[profileId] ?: ModelPreferences() }

    override suspend fun update(
        profileId: String,
        transform: (ModelPreferences) -> ModelPreferences,
    ): ModelPreferences {
        var result = ModelPreferences()
        state.update { all ->
            result = ModelPreferencesStore.bounded(transform(all[profileId] ?: ModelPreferences()))
            all + (profileId to result)
        }
        return result
    }

    override suspend fun clearProfile(profileId: String) {
        state.update { it - profileId }
    }

    override suspend fun clearAll() {
        state.value = emptyMap()
    }
}

/** Edits of [ModelPreferences] the picker and Manage models make. */
object ModelPreferenceEdits {
    fun toggleFavorite(
        preferences: ModelPreferences,
        option: ModelSelectionOption,
    ): ModelPreferences {
        val key = option.preferenceKey
        val favorites = LinkedHashSet(preferences.favorites)
        if (!favorites.remove(key)) favorites += key
        return preferences.copy(favorites = favorites)
    }

    /**
     * Sets a model's visibility. Matching its default clears the override, so a model the user
     * shows again follows the automatic rule once more.
     */
    fun setVisible(
        preferences: ModelPreferences,
        option: ModelSelectionOption,
        visible: Boolean,
    ): ModelPreferences {
        val key = option.preferenceKey
        val visibility = LinkedHashMap(preferences.visibility)
        visibility.remove(key)
        if (visible == option.hiddenByDefault) {
            visibility[key] = if (visible) ModelVisibilityOverride.Show else ModelVisibilityOverride.Hide
        }
        return preferences.copy(visibility = visibility)
    }

    /** Show all / Hide all set every model of the provider; Reset drops its overrides. */
    fun setProvider(
        preferences: ModelPreferences,
        models: List<ModelSelectionOption>,
        action: ProviderVisibilityAction,
    ): ModelPreferences =
        when (action) {
            ProviderVisibilityAction.ShowAll -> models.fold(preferences) { acc, option -> setVisible(acc, option, true) }
            ProviderVisibilityAction.HideAll -> models.fold(preferences) { acc, option -> setVisible(acc, option, false) }
            ProviderVisibilityAction.Reset -> {
                val keys = models.map { it.preferenceKey }.toSet()
                preferences.copy(visibility = preferences.visibility.filterKeys { it !in keys })
            }
        }

    fun setSpeed(
        preferences: ModelPreferences,
        option: ModelSelectionOption,
        speed: ModelSpeed?,
    ): ModelPreferences {
        val speeds = LinkedHashMap(preferences.speeds)
        speeds.remove(option.preferenceKey)
        if (speed != null) speeds[option.preferenceKey] = speed.id
        return preferences.copy(speeds = speeds)
    }
}

enum class ProviderVisibilityAction(
    val logValue: String,
) {
    ShowAll("show-all"),
    HideAll("hide-all"),
    Reset("reset"),
}
