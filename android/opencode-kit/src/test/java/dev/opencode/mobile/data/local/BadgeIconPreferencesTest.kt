package dev.opencode.mobile.data.local

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.opencode.mobile.domain.icon.ItemIcon
import dev.opencode.mobile.theme.LetterAccent
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BadgeIconPreferencesTest {
    private val badgeIcons = BadgeIconPreferences(Json { ignoreUnknownKeys = true })

    @Test
    fun projectIconsAndColorsAreReadPerProfile() {
        val prefs = mutablePreferencesOf()
        badgeIcons.writeProjectIcon(prefs, "a", "/repo", ItemIcon(emoji = "🚀", color = LetterAccent.Blue))
        badgeIcons.writeProjectColors(prefs, "a", mapOf("/repo" to "cyan"))
        badgeIcons.writeServerColors(prefs, mapOf("a" to "red"))

        val records = badgeIcons.read(prefs, listOf("a", "b"))

        assertEquals(mapOf("a" to mapOf("/repo" to ItemIcon(emoji = "🚀", color = LetterAccent.Blue))), records.projectIcons)
        assertEquals(mapOf("a" to mapOf("/repo" to "cyan")), records.projectColors)
        assertEquals(mapOf("a" to "red"), records.serverColors)
        assertEquals("""{"/repo":{"emoji":"🚀","color":"blue"}}""", prefs[stringPreferencesKey("projectIcons.a")])
    }

    @Test
    fun automaticIconRemovesTheEntry() {
        val prefs = mutablePreferencesOf()
        badgeIcons.writeProjectIcon(prefs, "a", "/repo", ItemIcon(color = LetterAccent.Rose))
        badgeIcons.writeProjectIcon(prefs, "a", "/repo", ItemIcon.Automatic)

        assertNull(prefs[stringPreferencesKey("projectIcons.a")])
    }

    @Test
    fun removingAProfileDropsItsProjectIconsAndColors() {
        val prefs = mutablePreferencesOf()
        badgeIcons.writeProjectIcon(prefs, "a", "/repo", ItemIcon(emoji = "🚀"))
        badgeIcons.writeProjectColors(prefs, "a", mapOf("/repo" to "cyan"))
        badgeIcons.writeProjectIcon(prefs, "b", "/other", ItemIcon(emoji = "🔥"))
        badgeIcons.writeServerColors(prefs, mapOf("a" to "red", "b" to "blue"))

        badgeIcons.removeProfile(prefs, "a")

        assertNull(prefs[stringPreferencesKey("projectIcons.a")])
        assertNull(prefs[stringPreferencesKey("badgeColors.projects.a")])
        val records = badgeIcons.read(prefs, listOf("a", "b"))
        assertEquals(mapOf("b" to mapOf("/other" to ItemIcon(emoji = "🔥"))), records.projectIcons)
        assertEquals(mapOf("b" to "blue"), records.serverColors)
    }
}
