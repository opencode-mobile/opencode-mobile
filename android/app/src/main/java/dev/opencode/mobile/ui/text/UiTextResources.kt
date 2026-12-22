package dev.opencode.mobile.ui.text

import android.content.res.Resources
import android.text.format.DateFormat
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import dev.opencode.mobile.domain.text.DateTimeStyle
import dev.opencode.mobile.domain.text.LocalizedNumberFormat
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.text.UiTextLookup
import dev.opencode.mobile.domain.text.bidiIsolated
import dev.opencode.mobile.domain.text.resolve
import dev.opencode.mobile.domain.time.LocalizedDateTimeFormat
import java.time.ZoneId
import java.util.Locale

/** [UiTextLookup] backed by Android [Resources]; dates follow the same configuration's locale. */
class ResourcesUiTextLookup(
    private val resources: Resources,
) : UiTextLookup {
    private val dates: LocalizedDateTimeFormat by lazy {
        platformDateTimeFormat(resources.configuration.locales[0])
    }

    // In a right-to-left language each text argument (a path, a project or agent name) is
    // isolated, so its own direction can't reorder the sentence around it. iOS formatting does
    // the same; left-to-right text is left as it is.
    private val isolatesArguments = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

    private fun Array<out Any>.forText(): Array<out Any> =
        if (isolatesArguments) Array(size) { (this[it] as? String)?.bidiIsolated() ?: this[it] } else this

    override fun string(
        id: Int,
        args: Array<out Any>,
    ): String = if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args.forText())

    override fun plural(
        id: Int,
        count: Int,
        args: Array<out Any>,
    ): String = resources.getQuantityString(id, count, *args.forText())

    override fun dateTime(
        epochMs: Long,
        style: DateTimeStyle,
    ): String = dates.format(epochMs, style)

    override fun number(number: UiText.Number): String = LocalizedNumberFormat.format(number, resources.configuration.locales[0])
}

/**
 * [LocalizedDateTimeFormat] with the platform's CLDR patterns for [locale], in the device time
 * zone. [is24Hour] is the reader's clock setting (`DateFormat.is24HourFormat`), for times.
 */
fun platformDateTimeFormat(
    locale: Locale,
    zone: ZoneId = ZoneId.systemDefault(),
    is24Hour: Boolean = false,
): LocalizedDateTimeFormat =
    LocalizedDateTimeFormat(
        locale = locale,
        zone = zone,
        monthDayPattern = DateFormat.getBestDateTimePattern(locale, "MMMd"),
        weekdayMonthDayPattern = DateFormat.getBestDateTimePattern(locale, "EEEEMMMd"),
        timePattern = DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hm"),
    )

/** The current configuration's locale; recomposes when the language changes. */
@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/**
 * A [UiTextLookup] for the current configuration, kept across recompositions and replaced when
 * the resources or locale change, for code that resolves text outside a composable.
 */
@Composable
fun rememberUiTextLookup(): UiTextLookup {
    val resources = LocalResources.current
    val locale = currentLocale()
    return remember(resources, locale) { ResourcesUiTextLookup(resources) }
}

/** Resolves in the current configuration; recomposes when the locale changes, like stringResource. */
@Composable
@ReadOnlyComposable
fun UiText.resolve(): String = resolve(ResourcesUiTextLookup(LocalResources.current))
