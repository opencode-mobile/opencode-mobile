package dev.opencode.mobile.ui.settings

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.language.AppLanguageSettings
import dev.opencode.mobile.domain.language.currentTag
import dev.opencode.mobile.domain.text.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.Collator
import java.util.Locale
import javax.inject.Inject

/** One shipped language on the Language screen (#1162). */
data class LanguageOption(
    /** BCP-47 tag. */
    val tag: String,
    /** The language named in itself ("Deutsch"): the row title. */
    val nativeName: String,
    /** The language named in the app's current language ("German"): the row subtitle and sort key. */
    val localizedName: String,
)

/** Settings › Language (#1162). */
data class LanguageSettingsUiState(
    /** "Use device language" is on: no language is pinned. */
    val followsDevice: Boolean = true,
    /**
     * The device language the app resolved to, named in itself; when none matched, the first
     * preferred language without its region.
     */
    val deviceLanguageName: String = "",
    /** One of the device's preferred languages matches a shipped language. */
    val deviceLanguageShipped: Boolean = true,
    /** The language the app shows: the pinned one, or the one it resolved from the device. */
    val selectedTag: String = "en",
    /** The shipped languages, sorted by [LanguageOption.localizedName]. */
    val languages: List<LanguageOption> = emptyList(),
) {
    private val selectedName: String
        get() = languages.firstOrNull { it.tag == selectedTag }?.nativeName ?: selectedTag

    /** The Settings row subtitle. A pinned language's own name is shown as is. */
    val summary: UiText
        get() =
            if (followsDevice) {
                UiText.resource(R.string.language_device_summary, selectedName)
            } else {
                UiText.verbatim(selectedName)
            }

    /** Under "Use device language". */
    val deviceSubtitle: UiText
        get() =
            if (deviceLanguageShipped) {
                UiText.resource(R.string.language_use_device_subtitle, deviceLanguageName)
            } else {
                UiText.resource(R.string.language_use_device_unavailable, deviceLanguageName)
            }

    companion object {
        /** Builds the state from [settings]; language names come from the locale data, never the catalog. */
        fun from(settings: AppLanguageSettings): LanguageSettingsUiState {
            val currentTag = settings.currentTag
            val appLocale = Locale.forLanguageTag(currentTag)
            val collator = Collator.getInstance(appLocale)
            val languages =
                settings.shippedLanguageTags
                    .map { tag ->
                        LanguageOption(
                            tag = tag,
                            nativeName = LanguageNames.nativeName(tag),
                            localizedName = LanguageNames.name(tag, appLocale),
                        )
                    }.sortedWith(compareBy(collator) { it.localizedName })
            val deviceShipped = settings.deviceLanguageMatched
            return LanguageSettingsUiState(
                followsDevice = settings.overrideTag == null,
                // A matched device language reads as its row does; an unmatched one by the first
                // preferred language's name, without its region.
                deviceLanguageName =
                    if (deviceShipped) {
                        LanguageNames.nativeName(settings.deviceResolvedTag)
                    } else {
                        LanguageNames.nativeName(LanguageNames.withoutRegion(settings.devicePreferredTag))
                    },
                deviceLanguageShipped = deviceShipped,
                selectedTag = currentTag,
                languages = languages,
            )
        }
    }
}

/** Language names from the platform locale data (#1162). */
object LanguageNames {
    /**
     * [tag] named in itself, only its first letter uppercased for that language
     * ("español" → "Español"; "português (Brasil)" keeps its lowercase rest).
     */
    fun nativeName(tag: String): String = name(tag, namingLocale(tag))

    /** [tag] named in [inLocale], only its first letter uppercased for [inLocale]. */
    fun name(
        tag: String,
        inLocale: Locale,
    ): String {
        val name = namingLocale(tag).getDisplayName(inLocale).ifEmpty { tag }
        return name.replaceFirstChar { if (it.isLowerCase()) it.uppercase(inLocale) else it.toString() }
    }

    /** [tag] without its region, keeping a script the tag states ("pl-PL" → "pl", "zh-Hant-TW" → "zh-Hant"). */
    fun withoutRegion(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return Locale
            .Builder()
            .setLanguage(locale.language)
            .setScript(locale.script)
            .build()
            .toLanguageTag()
    }

    /**
     * The locale a language is named by. Chinese is named by script, as iOS does
     * (zh-CN → zh-Hans "Simplified", zh-TW → zh-Hant "Traditional"); the applied tag stays as is.
     */
    private fun namingLocale(tag: String): Locale {
        val locale = Locale.forLanguageTag(tag)
        if (locale.language != "zh" || locale.script.isNotEmpty()) return locale
        val script =
            when (locale.country) {
                "CN", "SG" -> "Hans"
                "TW", "HK", "MO" -> "Hant"
                else -> return locale
            }
        return Locale
            .Builder()
            .setLanguage("zh")
            .setScript(script)
            .build()
    }
}

@HiltViewModel
class LanguageSettingsViewModel
    @Inject
    constructor(
        private val settings: AppLanguageSettings,
    ) : ViewModel() {
        private val _state = MutableStateFlow(LanguageSettingsUiState.from(settings))
        val state: StateFlow<LanguageSettingsUiState> = _state.asStateFlow()

        /** Picks up a change made elsewhere, such as the system App languages screen or a device language change. */
        fun refresh() {
            _state.value = LanguageSettingsUiState.from(settings)
        }

        /**
         * On: follow the device again. Off: pin the language the app shows now, so nothing visibly
         * changes until a language is picked.
         */
        fun setFollowsDevice(follow: Boolean) {
            if (follow == _state.value.followsDevice) return
            settings.setOverride(if (follow) null else settings.currentTag)
            ProductAnalytics.logUserAction(
                screenId = ProductAnalytics.Screen.SETTINGS_LANGUAGE,
                actionId = ProductAnalytics.Action.LANGUAGE_TOGGLE_DEVICE,
                parameters = mapOf(ProductAnalytics.Param.MODE to if (follow) MODE_DEVICE else MODE_APP),
            )
            refresh()
        }

        /** Pins [tag]. Ignored while the app follows the device: the rows are not tappable then. */
        fun select(tag: String) {
            val current = _state.value
            if (current.followsDevice || tag == current.selectedTag) return
            if (tag !in settings.shippedLanguageTags) return
            settings.setOverride(tag)
            ProductAnalytics.logUserAction(
                screenId = ProductAnalytics.Screen.SETTINGS_LANGUAGE,
                actionId = ProductAnalytics.Action.LANGUAGE_SELECT,
                parameters = mapOf(ProductAnalytics.Param.LANGUAGE to tag),
            )
            refresh()
        }

        private companion object {
            const val MODE_DEVICE = "device"
            const val MODE_APP = "app"
        }
    }
