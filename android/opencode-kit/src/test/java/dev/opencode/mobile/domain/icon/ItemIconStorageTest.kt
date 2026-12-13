package dev.opencode.mobile.domain.icon

import dev.opencode.mobile.data.local.StoredConnectionProfile
import dev.opencode.mobile.data.local.StoredConnectionProfiles
import dev.opencode.mobile.theme.LetterAccent
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ItemIconStorageTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    @Test
    fun iconRoundTripsWithTheSharedKeys() {
        val icon = ItemIcon(emoji = "🚀", color = LetterAccent.Blue)
        val encoded = json.encodeToString(icon.toStored())

        assertEquals("""{"emoji":"🚀","color":"blue"}""", encoded)
        assertEquals(icon, json.decodeFromString<StoredItemIcon>(encoded).toItemIcon())
    }

    @Test
    fun eitherKeyIsOptional() {
        assertEquals(ItemIcon(color = LetterAccent.Rose), json.decodeFromString<StoredItemIcon>("""{"color":"rose"}""").toItemIcon())
        assertEquals(ItemIcon(emoji = "🇺🇦"), json.decodeFromString<StoredItemIcon>("""{"emoji":"🇺🇦"}""").toItemIcon())
        assertEquals("""{"color":"lime"}""", json.encodeToString(ItemIcon(color = LetterAccent.Lime).toStored()))
    }

    @Test
    fun emptyOrUnusableIconReadsAsAutomatic() {
        assertNull(json.decodeFromString<StoredItemIcon>("{}").toItemIcon())
        assertNull(json.decodeFromString<StoredItemIcon>("""{"emoji":"AB","color":"teal"}""").toItemIcon())
    }

    @Test
    fun profileStoredBeforeIconsDecodesWithoutOne() {
        val old =
            """{"activeId":"a","profiles":[{"id":"a","name":"Studio","baseUrl":"http://192.0.2.10:4096/",""" +
                """"username":"opencode","serverProtocol":"v2","serverUrls":[]}]}"""

        val decoded = json.decodeFromString<StoredConnectionProfiles>(old)

        assertNull(decoded.profiles.single().icon)
        assertEquals("Studio", decoded.profiles.single().name)
    }

    @Test
    fun profileWithoutIconEncodesNoIconKey() {
        val encoded =
            json.encodeToString(
                StoredConnectionProfile(id = "a", baseUrl = "http://192.0.2.10:4096/", username = "opencode"),
            )

        assertEquals(false, encoded.contains("icon"))
    }
}
