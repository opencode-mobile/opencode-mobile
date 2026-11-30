package dev.opencode.mobile.ui.settings

import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.language.AppLanguageSettings
import dev.opencode.mobile.domain.text.UiText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

class LanguageSettingsViewModelTest {
    private val events = mutableListOf<Map<String, String>>()
    private var previousSink: ((String, Map<String, String>) -> Unit)? = null

    @Before
    fun setUp() {
        previousSink = ProductAnalytics.sink
        ProductAnalytics.sink = { _, params -> events += params }
    }

    @After
    fun tearDown() {
        previousSink?.let { ProductAnalytics.sink = it }
    }

    @Test
    fun `follows the device by default and shows the language it resolved to`() {
        val state = LanguageSettingsViewModel(FakeLanguageSettings(deviceResolvedTag = "de", devicePreferredTag = "de-DE")).state.value

        assertTrue(state.followsDevice)
        assertEquals("de", state.selectedTag)
        assertTrue(state.deviceLanguageShipped)
        assertEquals("Deutsch", state.deviceLanguageName)
        assertEquals(UiText.resource(R.string.language_use_device_subtitle, "Deutsch"), state.deviceSubtitle)
        assertEquals(UiText.resource(R.string.language_device_summary, "Deutsch"), state.summary)
    }

    @Test
    fun `names each language in itself and in the app's language, sorted by the latter`() {
        val english = LanguageSettingsViewModel(FakeLanguageSettings()).state.value
        assertEquals(listOf("Arabic", "English", "German", "Japanese"), english.languages.map { it.localizedName })
        assertEquals("Deutsch", english.languages.single { it.tag == "de" }.nativeName)
        assertEquals("日本語", english.languages.single { it.tag == "ja" }.nativeName)

        val german = LanguageSettingsViewModel(FakeLanguageSettings(overrideTag = "de")).state.value
        assertEquals(listOf("Arabisch", "Deutsch", "Englisch", "Japanisch"), german.languages.map { it.localizedName })
    }

    @Test
    fun `a chosen language is summarized by its own name`() {
        val state = LanguageSettingsViewModel(FakeLanguageSettings(overrideTag = "ja")).state.value

        assertFalse(state.followsDevice)
        assertEquals("ja", state.selectedTag)
        assertEquals(UiText.verbatim("日本語"), state.summary)
    }

    @Test
    fun `a device language the app is not in says English is used`() {
        val state =
            LanguageSettingsViewModel(
                FakeLanguageSettings(devicePreferredTag = "sw-KE", deviceLanguageMatched = false, deviceResolvedTag = "en"),
            ).state.value

        assertFalse(state.deviceLanguageShipped)
        assertEquals("en", state.selectedTag)
        assertEquals(
            UiText.resource(R.string.language_use_device_unavailable, state.deviceLanguageName),
            state.deviceSubtitle,
        )
        assertEquals(UiText.resource(R.string.language_use_device_unavailable, "Kiswahili"), state.deviceSubtitle)
    }

    @Test
    fun `a later preferred device language that is shipped counts as the device language`() {
        // Device [pl-PL, es-ES]: Polish isn't shipped, Spanish is, so the app shows Spanish.
        val state =
            LanguageSettingsViewModel(
                FakeLanguageSettings(
                    devicePreferredTag = "pl-PL",
                    deviceResolvedTag = "es",
                    deviceLanguageMatched = true,
                    shippedLanguageTags = listOf("en", "es"),
                ),
            ).state.value

        assertTrue(state.deviceLanguageShipped)
        assertEquals("es", state.selectedTag)
        assertEquals(UiText.resource(R.string.language_use_device_subtitle, "Español"), state.deviceSubtitle)
    }

    @Test
    fun `an unavailable device language is named without its region`() {
        val state =
            LanguageSettingsViewModel(
                FakeLanguageSettings(devicePreferredTag = "pl-PL", deviceLanguageMatched = false),
            ).state.value

        assertEquals(UiText.resource(R.string.language_use_device_unavailable, "Polski"), state.deviceSubtitle)
    }

    @Test
    fun `withoutRegion keeps an explicit script and adds none`() {
        assertEquals("pl", LanguageNames.withoutRegion("pl-PL"))
        assertEquals("zh-Hant", LanguageNames.withoutRegion("zh-Hant-TW"))
        assertEquals("zh", LanguageNames.withoutRegion("zh-TW"))
        assertEquals("pa-Arab", LanguageNames.withoutRegion("pa-Arab"))
    }

    @Test
    fun `Chinese is named by script in the row title and subtitle`() {
        val state =
            LanguageSettingsViewModel(FakeLanguageSettings(shippedLanguageTags = listOf("en", "zh-CN", "zh-TW"))).state.value
        val simplified = state.languages.single { it.tag == "zh-CN" }
        val traditional = state.languages.single { it.tag == "zh-TW" }

        assertEquals(Locale.forLanguageTag("zh-Hans").getDisplayName(Locale.forLanguageTag("zh-Hans")), simplified.nativeName)
        assertEquals(Locale.forLanguageTag("zh-Hant").getDisplayName(Locale.forLanguageTag("zh-Hant")), traditional.nativeName)
        assertTrue(simplified.localizedName, simplified.localizedName.contains("Simplified"))
        assertTrue(traditional.localizedName, traditional.localizedName.contains("Traditional"))
        assertFalse(simplified.nativeName.contains("中国"))
    }

    @Test
    fun `native names uppercase only their first letter`() {
        assertEquals("Español", LanguageNames.nativeName("es"))
        assertEquals("Français", LanguageNames.nativeName("fr"))
        assertEquals("Português (Brasil)", LanguageNames.nativeName("pt-BR"))
    }

    @Test
    fun `turning device language off pins the language shown, and on clears it`() {
        val settings = FakeLanguageSettings(deviceResolvedTag = "de", devicePreferredTag = "de-DE")
        val viewModel = LanguageSettingsViewModel(settings)

        viewModel.setFollowsDevice(false)
        assertEquals("de", settings.overrideTag)
        assertFalse(viewModel.state.value.followsDevice)
        assertEquals("de", viewModel.state.value.selectedTag)
        assertEquals(ProductAnalytics.Action.LANGUAGE_TOGGLE_DEVICE, events.last()[ProductAnalytics.Param.ACTION_ID])
        assertEquals("app", events.last()[ProductAnalytics.Param.MODE])

        viewModel.setFollowsDevice(true)
        assertNull(settings.overrideTag)
        assertTrue(viewModel.state.value.followsDevice)
        assertEquals("device", events.last()[ProductAnalytics.Param.MODE])
        assertEquals(ProductAnalytics.Screen.SETTINGS_LANGUAGE, events.last()[ProductAnalytics.Param.SCREEN_ID])
    }

    @Test
    fun `picking a language applies it, and is ignored while following the device`() {
        val settings = FakeLanguageSettings()
        val viewModel = LanguageSettingsViewModel(settings)

        viewModel.select("ar")
        assertNull(settings.overrideTag)
        assertTrue(events.isEmpty())

        viewModel.setFollowsDevice(false)
        events.clear()
        viewModel.select("ar")
        assertEquals("ar", settings.overrideTag)
        assertEquals("ar", viewModel.state.value.selectedTag)
        assertEquals(ProductAnalytics.Action.LANGUAGE_SELECT, events.single()[ProductAnalytics.Param.ACTION_ID])
        assertEquals("ar", events.single()[ProductAnalytics.Param.LANGUAGE])
        // Names now read in Arabic.
        val arabic = viewModel.state.value.languages.single { it.tag == "ar" }
        assertEquals("العربية", arabic.localizedName)

        viewModel.select("ar")
        viewModel.select("xx")
        assertEquals(1, events.size)
        assertEquals(2, settings.writes)
    }

    @Test
    fun `refresh picks up a change made outside the screen`() {
        val settings = FakeLanguageSettings()
        val viewModel = LanguageSettingsViewModel(settings)

        settings.overrideTag = "ja"
        viewModel.refresh()

        assertEquals("ja", viewModel.state.value.selectedTag)
        assertFalse(viewModel.state.value.followsDevice)
    }

    private class FakeLanguageSettings(
        override var overrideTag: String? = null,
        override val devicePreferredTag: String = "en-US",
        override val deviceResolvedTag: String = "en",
        override val deviceLanguageMatched: Boolean = true,
        override val shippedLanguageTags: List<String> = listOf("en", "ar", "de", "ja"),
    ) : AppLanguageSettings {
        var writes = 0

        override fun setOverride(tag: String?) {
            writes += 1
            overrideTag = tag
        }
    }
}
