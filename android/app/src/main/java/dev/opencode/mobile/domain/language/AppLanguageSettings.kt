package dev.opencode.mobile.domain.language

/**
 * The app's language (#1162): the device's language, or one the user chose in Settings › Language.
 *
 * Languages are BCP-47 tags from [shippedLanguageTags]. The platform implementation stores the
 * choice and applies it to the running app; feature code reads and changes it only through here.
 */
interface AppLanguageSettings {
    /** The languages the app is translated into, English first. */
    val shippedLanguageTags: List<String>

    /** The language the user chose, or null when the app follows the device. */
    val overrideTag: String?

    /** The device's first preferred language, shipped or not. */
    val devicePreferredTag: String

    /**
     * The shipped language the app shows while it follows the device: the platform's match of the
     * device's preferred languages against [shippedLanguageTags], or English when none matches.
     */
    val deviceResolvedTag: String

    /**
     * Whether any of the device's preferred languages matches a shipped language, so
     * [deviceResolvedTag] is that match rather than the English fallback.
     */
    val deviceLanguageMatched: Boolean

    /** Pins [tag] as the app's language, or follows the device again when [tag] is null. Applies at once. */
    fun setOverride(tag: String?)
}

/** The language the app is showing now. */
val AppLanguageSettings.currentTag: String
    get() = overrideTag ?: deviceResolvedTag
