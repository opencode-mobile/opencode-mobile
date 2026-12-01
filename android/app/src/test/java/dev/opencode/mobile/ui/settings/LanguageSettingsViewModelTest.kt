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
    fun `names each language in itself and in the app's language, sorted by its own name in every app language`() {
        val english = LanguageSettingsViewModel(FakeLanguageSettings(shippedLanguageTags = latinTags)).state.value
        assertEquals(listOf("de", "en", "es", "fr", "pl"), english.languages.map { it.tag })
        assertEquals(listOf("German", "English", "Spanish", "French", "Polish"), english.languages.map { it.localizedName })
        assertEquals("Deutsch", english.languages.single { it.tag == "de" }.nativeName)

        // The app now runs in Polish: the subtitles change, the order doesn't.
        val polish = LanguageSettingsViewModel(FakeLanguageSettings(overrideTag = "pl", shippedLanguageTags = latinTags)).state.value
        assertEquals(english.languages.map { it.tag }, polish.languages.map { it.tag })
        assertEquals("Niemiecki", polish.languages.single { it.tag == "de" }.localizedName)
    }

    @Test
    fun `only the device option is selected while following the device`() {
        val state = LanguageSettingsViewModel(FakeLanguageSettings(deviceResolvedTag = "de", devicePreferredTag = "de-DE")).state.value

        assertTrue(state.followsDevice)
        assertTrue(state.languages.none { state.isSelected(it.tag) })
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
    fun `picking a language pins it, also the one the device resolves to`() {
        val settings = FakeLanguageSettings(deviceResolvedTag = "de", devicePreferredTag = "de-DE")
        val viewModel = LanguageSettingsViewModel(settings)

        viewModel.select("de")
        assertEquals("de", settings.overrideTag)
        assertFalse(viewModel.state.value.followsDevice)
        assertTrue(viewModel.state.value.isSelected("de"))
        assertEquals(ProductAnalytics.Action.LANGUAGE_SELECT, events.single()[ProductAnalytics.Param.ACTION_ID])
        assertEquals("de", events.single()[ProductAnalytics.Param.LANGUAGE])

        viewModel.select("ar")
        assertEquals("ar", settings.overrideTag)
        assertTrue(viewModel.state.value.isSelected("ar"))
        assertFalse(viewModel.state.value.isSelected("de"))
        // Names now read in Arabic.
        assertEquals("العربية", viewModel.state.value.languages.single { it.tag == "ar" }.localizedName)

        // The selected language again, and one that isn't shipped, change nothing.
        viewModel.select("ar")
        viewModel.select("xx")
        assertEquals(2, events.size)
        assertEquals(2, settings.writes)
    }

    @Test
    fun `the device option clears the pinned language`() {
        val settings = FakeLanguageSettings(overrideTag = "ja")
        val viewModel = LanguageSettingsViewModel(settings)

        viewModel.useDeviceLanguage()
        assertNull(settings.overrideTag)
        assertTrue(viewModel.state.value.followsDevice)
        assertEquals(ProductAnalytics.Action.LANGUAGE_TOGGLE_DEVICE, events.single()[ProductAnalytics.Param.ACTION_ID])
        assertEquals("device", events.single()[ProductAnalytics.Param.MODE])
        assertEquals(ProductAnalytics.Screen.SETTINGS_LANGUAGE, events.single()[ProductAnalytics.Param.SCREEN_ID])

        viewModel.useDeviceLanguage()
        assertEquals(1, settings.writes)
    }

    @Test
    fun `search matches the own, app-language and English names and the tag, ignoring case and accents`() {
        val viewModel = LanguageSettingsViewModel(FakeLanguageSettings(overrideTag = "pl", shippedLanguageTags = latinTags))

        viewModel.setQuery("ESPANOL")
        assertEquals(listOf("es"), viewModel.state.value.visibleLanguages.map { it.tag })
        assertTrue(viewModel.state.value.searching)

        viewModel.setQuery("german")
        assertEquals(listOf("de"), viewModel.state.value.visibleLanguages.map { it.tag })

        viewModel.setQuery("niemiecki")
        assertEquals(listOf("de"), viewModel.state.value.visibleLanguages.map { it.tag })

        viewModel.setQuery(" fr ")
        assertEquals(listOf("fr"), viewModel.state.value.visibleLanguages.map { it.tag })

        viewModel.setQuery("klingon")
        assertTrue(viewModel.state.value.visibleLanguages.isEmpty())

        viewModel.setQuery("  ")
        assertFalse(viewModel.state.value.searching)
        assertEquals(latinTags.size, viewModel.state.value.visibleLanguages.size)
    }

    @Test
    fun `the search survives a pick and a refresh`() {
        val settings = FakeLanguageSettings(shippedLanguageTags = latinTags)
        val viewModel = LanguageSettingsViewModel(settings)

        viewModel.setQuery("span")
        viewModel.select("es")
        viewModel.refresh()

        assertEquals("span", viewModel.state.value.query)
        assertEquals(listOf("es"), viewModel.state.value.visibleLanguages.map { it.tag })
        assertTrue(viewModel.state.value.isSelected("es"))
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

    private val latinTags = listOf("en", "pl", "de", "fr", "es")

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
