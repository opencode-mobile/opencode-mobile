package dev.opencode.mobile.data.local

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.opencode.mobile.domain.icon.BadgeIconRecords
import dev.opencode.mobile.domain.icon.ItemIcon
import dev.opencode.mobile.domain.icon.StoredItemIcon
import dev.opencode.mobile.domain.icon.toItemIcon
import dev.opencode.mobile.domain.icon.toStored
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Badge icon keys in the Connection Profile preferences, shared with iOS:
 * `badgeColors.servers` (profile id → color id), and per profile `projectIcons.<profileId>`
 * (path → icon) and `badgeColors.projects.<profileId>` (path → color id).
 */
internal class BadgeIconPreferences(
    private val json: Json,
) {
    fun read(
        prefs: Preferences,
        profileIds: List<String>,
    ): BadgeIconRecords =
        BadgeIconRecords(
            serverColors = decodeColors(prefs[SERVER_COLORS_KEY]),
            projectIcons =
                profileIds.associateWith { id -> decodeIcons(prefs[projectIconsKey(id)]) }.filterValues { it.isNotEmpty() },
            projectColors =
                profileIds.associateWith { id -> decodeColors(prefs[projectColorsKey(id)]) }.filterValues { it.isNotEmpty() },
        )

    fun writeServerColors(
        prefs: MutablePreferences,
        colors: Map<String, String>,
    ) = writeOrRemove(prefs, SERVER_COLORS_KEY, colors.takeIf { it.isNotEmpty() }?.let(json::encodeToString))

    fun writeProjectColors(
        prefs: MutablePreferences,
        profileId: String,
        colors: Map<String, String>,
    ) = writeOrRemove(prefs, projectColorsKey(profileId), colors.takeIf { it.isNotEmpty() }?.let(json::encodeToString))

    fun writeProjectIcon(
        prefs: MutablePreferences,
        profileId: String,
        path: String,
        icon: ItemIcon?,
    ) {
        val current = decodeIcons(prefs[projectIconsKey(profileId)])
        val automatic = icon?.orNullIfAutomatic()
        val next = if (automatic == null) current - path else current + (path to automatic)
        val encoded =
            next.takeIf { it.isNotEmpty() }?.let { icons ->
                json.encodeToString(icons.mapValues { (_, value) -> value.toStored() })
            }
        writeOrRemove(prefs, projectIconsKey(profileId), encoded)
    }

    /** Drops [profileId]'s project icons, its project colors, and its server color. */
    fun removeProfile(
        prefs: MutablePreferences,
        profileId: String,
    ) {
        prefs.remove(projectIconsKey(profileId))
        prefs.remove(projectColorsKey(profileId))
        val servers = decodeColors(prefs[SERVER_COLORS_KEY])
        if (profileId in servers) writeServerColors(prefs, servers - profileId)
    }

    private fun writeOrRemove(
        prefs: MutablePreferences,
        key: Preferences.Key<String>,
        value: String?,
    ) {
        if (value == null) prefs.remove(key) else prefs[key] = value
    }

    private fun decodeColors(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    private fun decodeIcons(raw: String?): Map<String, ItemIcon> {
        if (raw.isNullOrBlank()) return emptyMap()
        val stored = runCatching { json.decodeFromString<Map<String, StoredItemIcon>>(raw) }.getOrDefault(emptyMap())
        return stored.mapNotNull { (path, icon) -> icon.toItemIcon()?.let { path to it } }.toMap()
    }

    companion object {
        val SERVER_COLORS_KEY = stringPreferencesKey("badgeColors.servers")

        fun projectIconsKey(profileId: String) = stringPreferencesKey("projectIcons.$profileId")

        fun projectColorsKey(profileId: String) = stringPreferencesKey("badgeColors.projects.$profileId")
    }
}
