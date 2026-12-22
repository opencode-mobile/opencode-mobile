package dev.opencode.mobile.platform

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.icu.util.ULocale
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.opencode.mobile.BuildConfig
import dev.opencode.mobile.domain.language.AppLanguageSettings
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [AppLanguageSettings] on Android (#1162).
 *
 * API 33+ keeps the choice in the framework's per-app language ([LocaleManager]), the same value the
 * system App languages screen shows and edits; the framework applies it and recreates activities.
 * API 24–32 has no per-app language, so the choice lives in [LegacyAppLanguage]'s preferences,
 * [LegacyAppLanguage.wrap] applies it in `attachBaseContext`, and [recreateRequests] asks the
 * running activity to recreate.
 */
@Singleton
class AndroidAppLanguageSettings
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AppLanguageSettings {
        private val recreateRequestsFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** API 24–32: the started activity recreates on each emission so it picks up the new language. */
        val recreateRequests: SharedFlow<Unit> = recreateRequestsFlow.asSharedFlow()

        override val shippedLanguageTags: List<String> = BuildConfig.APP_LANGUAGE_TAGS.toList()

        override val overrideTag: String?
            get() =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val locales = localeManager().applicationLocales
                    if (locales.isEmpty) {
                        null
                    } else {
                        // The system screen writes tags from the generated locale config; map
                        // anything else (a regional variant) to the shipped language it shows.
                        AppLanguageMatcher.bestMatch(listOf(locales[0]), shippedLanguageTags)
                            ?: locales[0].toLanguageTag()
                    }
                } else {
                    LegacyAppLanguage.storedTag(context)
                }

        override val devicePreferredTag: String
            get() = systemLocales().firstOrNull()?.toLanguageTag() ?: AppLanguageMatcher.FALLBACK_TAG

        override val deviceResolvedTag: String
            get() =
                AppLanguageMatcher.bestMatch(systemLocales(), shippedLanguageTags)
                    ?: AppLanguageMatcher.FALLBACK_TAG

        override val deviceLanguageMatched: Boolean
            get() = AppLanguageMatcher.bestMatch(systemLocales(), shippedLanguageTags) != null

        override fun setOverride(tag: String?) {
            require(tag == null || tag in shippedLanguageTags) { "Not a shipped language: $tag" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                localeManager().applicationLocales =
                    if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
            } else {
                LegacyAppLanguage.store(context, tag)
                LegacyAppLanguage.applyToResources(context.resources, tag)
                recreateRequestsFlow.tryEmit(Unit)
            }
        }

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        private fun localeManager(): LocaleManager = context.getSystemService(LocaleManager::class.java)

        /** The device's preferred languages, unaffected by the app's own choice. */
        private fun systemLocales(): List<Locale> {
            val list =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    localeManager().systemLocales
                } else {
                    Resources.getSystem().configuration.locales
                }
            return List(list.size()) { list[it] }
        }
    }

/** API 24–32 storage and application of the in-app language (#1162). No-ops from API 33. */
object LegacyAppLanguage {
    private const val PREFS_NAME = "app_language"
    private const val KEY_OVERRIDE_TAG = "override_tag"

    fun storedTag(context: Context): String? =
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_OVERRIDE_TAG, null)
            ?.takeIf { it in BuildConfig.APP_LANGUAGE_TAGS }

    fun store(
        context: Context,
        tag: String?,
    ) {
        // Committed now: the activity recreates next and reads it in attachBaseContext.
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .apply { if (tag == null) remove(KEY_OVERRIDE_TAG) else putString(KEY_OVERRIDE_TAG, tag) }
            .commit()
    }

    /** For `attachBaseContext`: [base] with the chosen language, or [base] itself when following the device. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = storedTag(base) ?: return base
        val locales = LocaleList.forLanguageTags(tag)
        LocaleList.setDefault(locales)
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocales(locales)
        return base.createConfigurationContext(configuration)
    }

    /**
     * Brings already-created resources (the application's) to [tag], or back to the device's
     * languages when [tag] is null. Activities recreate instead.
     */
    @Suppress("DEPRECATION") // No replacement for updating live resources below API 33.
    fun applyToResources(
        resources: Resources,
        tag: String?,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
        val locales = if (tag == null) Resources.getSystem().configuration.locales else LocaleList.forLanguageTags(tag)
        LocaleList.setDefault(locales)
        val configuration = Configuration(resources.configuration)
        configuration.setLocales(locales)
        resources.updateConfiguration(configuration, resources.displayMetrics)
    }
}

/**
 * Matches preferred languages against the shipped ones the way Android resources do from API 24:
 * the first preferred language with a shipped language of the same language and script wins,
 * preferring the same region (zh-HK → zh-TW, pt-PT → pt-BR, pa-IN ↛ pa-Arab).
 */
internal object AppLanguageMatcher {
    const val FALLBACK_TAG = "en"

    private val legacyLanguageCodes = mapOf("iw" to "he", "in" to "id", "ji" to "yi")

    fun bestMatch(
        preferred: List<Locale>,
        shippedTags: List<String>,
    ): String? {
        val shipped = shippedTags.map { it to maximized(Locale.forLanguageTag(it)) }
        for (locale in preferred) {
            val wanted = maximized(locale)
            val candidates = shipped.filter { (_, it) -> it.language == wanted.language && it.script == wanted.script }
            if (candidates.isEmpty()) continue
            return (candidates.firstOrNull { (_, it) -> it.country == wanted.country } ?: candidates.first()).first
        }
        return null
    }

    private data class Subtags(
        val language: String,
        val script: String,
        val country: String,
    )

    private fun maximized(locale: Locale): Subtags {
        // Legacy codes (iw, in) have no likely subtags of their own, so map them first.
        val tag = locale.toLanguageTag()
        val language = tag.substringBefore('-')
        val normalized = legacyLanguageCodes[language]?.let { it + tag.removePrefix(language) } ?: tag
        val full = ULocale.addLikelySubtags(ULocale.forLanguageTag(normalized))
        return Subtags(full.language.let { legacyLanguageCodes[it] ?: it }, full.script, full.country)
    }
}
