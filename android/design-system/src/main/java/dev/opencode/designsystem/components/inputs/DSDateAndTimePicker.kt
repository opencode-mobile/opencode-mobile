@file:OptIn(ExperimentalMaterial3Api::class)

package dev.opencode.designsystem.components.inputs

import android.text.format.DateFormat
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DateRangePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimeInputColors
import androidx.compose.material3.TimeInputDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerColors
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerLayoutType
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSMark
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.inkOnGlass
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.onOwnGround
import dev.opencode.designsystem.draw.pageGrounds
import dev.opencode.designsystem.draw.primaryInk
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.draw.settle
import dev.opencode.designsystem.draw.withNeutral
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.text.DateFormat as JavaDateFormat

enum class DSDateAndTimePickerKind { date, time, dateTime, range }

/** A day of the Gregorian calendar, with no time and no time zone. [month] is 1 to 12. */
@Immutable
data class DSDay(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<DSDay> {
    override fun compareTo(other: DSDay): Int = compareValuesBy(this, other, DSDay::year, DSDay::month, DSDay::day)
}

/** A time of the day. [hour] is 0 to 23. */
@Immutable
data class DSTime(
    val hour: Int,
    val minute: Int,
)

/** What a [DSDateAndTimePicker] holds: a day, or the first and the last of a `range`, and a time. */
@Immutable
data class DSDateAndTime(
    val value: DSDay? = null,
    val end: DSDay? = null,
    val time: DSTime? = null,
)

/**
 * Picks a day, a time, both, or the days from [value] to [end], in the page. It is the system's own picker, Material 3's, in the
 * style's colours: a day is always a filled circle, and today, which it knows itself, always has an outline.
 *
 * [min] and [max] are the first and the last day that can be chosen, and [today] is a day in the month that shows while there is
 * no [value]. The minutes land on multiples of [minuteStep]. First weekday, names and digits follow [locale], or the system's when
 * it is null, and then also the system's own setting for 12 or 24 hours. Where the clock's dial has no room for its numbers at the
 * person's text size, the time is typed instead.
 */
@Composable
fun DSDateAndTimePicker(
    accessibilityLabel: String,
    onChange: (DSDateAndTime) -> Unit,
    modifier: Modifier = Modifier,
    kind: DSDateAndTimePickerKind = DSDateAndTimePickerKind.date,
    value: DSDay? = null,
    end: DSDay? = null,
    time: DSTime? = null,
    min: DSDay? = null,
    max: DSDay? = null,
    today: DSDay? = null,
    minuteStep: Int = 1,
    locale: Locale? = null,
    enabled: Boolean = true,
) {
    val style = DSTheme.component("dateTimePicker")
    val shown = locale ?: LocalConfiguration.current.locales[0]
    val now = DSDateAndTime(value, end.takeIf { kind == DSDateAndTimePickerKind.range }, time)
    val latest by rememberUpdatedState(now)
    val report by rememberUpdatedState(onChange)
    val takesInput by rememberUpdatedState(enabled)
    val change = remember { { next: DSDateAndTime -> if (takesInput && next != latest) report(next) } }
    // A clock always stands on a time, so without one it shows midnight, and that is also what is read.
    val shownTime = time ?: DSTime(0, 0)
    val hasTime = kind == DSDateAndTimePickerKind.time || kind == DSDateAndTimePickerKind.dateTime
    val clock = if (locale == null) DateFormat.is24HourFormat(LocalContext.current) else shown.has24Hours()
    PickerTheme(style) {
        Column(
            modifier
                .fillMaxWidth()
                .then(if (enabled) Modifier else Modifier.unreachable())
                .focusShape(isControl = enabled, isWhole = false)
                .semantics(enabled, accessibilityLabel) { now.copy(time = shownTime).asWords(kind, shown, clock) }
                .dsDisabled(!enabled),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Made anew, so that nothing half done goes on in a disabled one: a number being typed, or a hand on its way to its step.
            key(enabled) {
                val days = Days(value, end, min, max, today, shown)
                when (kind) {
                    DSDateAndTimePickerKind.time -> Unit
                    DSDateAndTimePickerKind.range ->
                        RangeOfDays(days, style.dayColors()) { from, to -> change(latest.copy(value = from, end = to)) }
                    else -> OneDay(days, style.dayColors()) { change(latest.copy(value = it)) }
                }
                if (hasTime) {
                    TimeOfDay(shownTime, minuteStep, clock, style.timeColors(), fieldColors()) {
                        change(latest.copy(time = it))
                    }
                }
            }
        }
    }
}

/**
 * Enabled, a group with a [label] round the system's own elements. Disabled, one element with its [value]: what the system's parts
 * offer to a screen reader or a switch would still change it.
 */
private fun Modifier.semantics(
    enabled: Boolean,
    label: String,
    value: () -> String,
): Modifier =
    if (enabled) {
        semantics {
            contentDescription = label
            isTraversalGroup = true
        }
    } else {
        clearAndSetSemantics {
            contentDescription = label
            value().takeIf { it.isNotEmpty() }?.let { stateDescription = it }
            disabled()
        }
    }

/** The choice as [locale] writes it, such as "Saturday, 14 June 2025, 09:30". */
private fun DSDateAndTime.asWords(
    kind: DSDateAndTimePickerKind,
    locale: Locale,
    is24Hour: Boolean,
): String {
    val utc = TimeZone.getTimeZone("UTC")
    val dates = JavaDateFormat.getDateInstance(JavaDateFormat.FULL, locale).apply { timeZone = utc }
    val days = listOfNotNull(value, end).takeIf { kind != DSDateAndTimePickerKind.time }.orEmpty()
    val hours =
        time?.takeIf { kind == DSDateAndTimePickerKind.time || kind == DSDateAndTimePickerKind.dateTime }?.let {
            val pattern = DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hm")
            SimpleDateFormat(pattern, locale).apply { timeZone = utc }.format(Date((it.hour * MINUTES + it.minute) * MINUTE_MILLIS))
        }
    return listOfNotNull(days.joinToString(" – ") { dates.format(Date(it.toMillis())) }.ifEmpty { null }, hours).joinToString(", ")
}

private class Days(
    val value: DSDay?,
    val end: DSDay?,
    val min: DSDay?,
    val max: DSDay?,
    val today: DSDay?,
    val locale: Locale,
) {
    val allowed =
        object : SelectableDates {
            private val from = min?.toMillis() ?: Long.MIN_VALUE
            private val to = max?.toMillis() ?: Long.MAX_VALUE

            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in from..to

            override fun isSelectableYear(year: Int) = year in (min?.year ?: year)..(max?.year ?: year)
        }

    /** The years to choose from, and always the one of the value. */
    val years: IntRange
        get() {
            val known = value?.year
            val usual = DatePickerDefaults.YearRange
            return minOf(min?.year ?: usual.first, known ?: Int.MAX_VALUE)..maxOf(max?.year ?: usual.last, known ?: Int.MIN_VALUE)
        }

    val month: Long? get() = (value ?: today)?.toMillis()
}

@Composable
private fun OneDay(
    days: Days,
    colors: DatePickerColors,
    onChange: (DSDay?) -> Unit,
) {
    val state =
        remember(days.locale, days.min, days.max) {
            DatePickerState(days.locale, days.value?.toMillis(), days.month, days.years, selectableDates = days.allowed)
        }
    val chosen = days.value?.toMillis()
    LaunchedEffect(state, chosen) { if (state.selectedDateMillis != chosen) state.selectedDateMillis = chosen }
    LaunchedEffect(state) { snapshotFlow { state.selectedDateMillis }.drop(1).collectLatest { onChange(it?.toDay()) } }
    AsWideAs(PICKER_WIDTH) {
        DatePicker(state, Modifier.requiredWidth(PICKER_WIDTH), title = null, headline = null, showModeToggle = false, colors = colors)
    }
}

/** The system shows the months of a range under each other, in a list that scrolls by itself. */
@Composable
private fun RangeOfDays(
    days: Days,
    colors: DatePickerColors,
    onChange: (DSDay?, DSDay?) -> Unit,
) {
    val state =
        remember(days.locale, days.min, days.max) {
            DateRangePickerState(
                days.locale,
                days.value?.toMillis(),
                days.end?.toMillis(),
                days.month,
                days.years,
                selectableDates = days.allowed,
            )
        }
    val from = days.value?.toMillis()
    val to = days.end?.toMillis()
    LaunchedEffect(state, from, to) {
        if (state.selectedStartDateMillis != from || state.selectedEndDateMillis != to) state.setSelection(from, to)
    }
    LaunchedEffect(state) {
        snapshotFlow { state.selectedStartDateMillis to state.selectedEndDateMillis }
            .drop(1)
            .collectLatest { (first, last) -> onChange(first?.toDay(), last?.toDay()) }
    }
    AsWideAs(PICKER_WIDTH) {
        DateRangePicker(
            state,
            Modifier.requiredWidth(PICKER_WIDTH).height(RANGE_HEIGHT),
            title = null,
            headline = null,
            showModeToggle = false,
            colors = colors,
        )
    }
}

@Composable
private fun TimeOfDay(
    time: DSTime,
    step: Int,
    is24Hour: Boolean,
    colors: TimePickerColors,
    fields: TimeInputColors,
    onChange: (DSTime) -> Unit,
) {
    val state = remember(is24Hour) { TimePickerState(time.hour, time.minute, is24Hour) }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(state, time, typing) {
        // A number that is not typed to its end yet stays as it is.
        if (typing) return@LaunchedEffect
        if (state.hour != time.hour) state.hour = time.hour
        if (state.minute != time.minute) state.minute = time.minute
    }
    LaunchedEffect(state, step) {
        snapshotFlow { DSTime(state.hour, state.minute) }.drop(1).collectLatest { picked ->
            val landed = picked.copy(minute = picked.minute.onStep(step))
            // The hand follows the finger over every minute, and goes to the nearest one of the step once it rests.
            if (landed != picked && !typing) {
                delay(REST)
                state.minute = landed.minute
            }
            onChange(landed)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().saysItsWidth(DSTheme.size.touch * 3, CLOCK_WIDTH), Alignment.TopCenter) {
        val own = LocalDensity.current
        val dial = dialScale(maxWidth / CLOCK_WIDTH, own.fontScale)
        if (dial == null) {
            // The fields ask for the focus as soon as they show, which would open the keyboard over a page nobody has touched.
            var opened by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                settle()
                opened = true
            }
            AsWideAs(CLOCK_WIDTH) {
                TimeInput(
                    state = state,
                    modifier =
                        Modifier
                            .onFocusChanged { typing = it.hasFocus }
                            .focusProperties { onEnter = { if (!opened) cancelFocusChange() } }
                            .focusGroup(),
                    colors = fields,
                )
            }
        } else {
            CompositionLocalProvider(LocalDensity provides Density(own.density * dial, own.fontScale)) {
                TimePicker(state, Modifier.requiredWidth(CLOCK_WIDTH), colors = colors, layoutType = TimePickerLayoutType.Vertical)
            }
        }
    }
}

/**
 * How large the system's dial is drawn in a place that has [room] for it, in dials, and with text of this size, or null when its
 * numbers would run into each other and into the hand. Then the time is typed, in the system's own fields.
 */
internal fun dialScale(
    room: Float,
    text: Float,
): Float? {
    val least = maxOf(SMALLEST_DIAL, text / LARGEST_DIAL_TEXT)
    return if (room < least) null else least.coerceIn(minOf(1f, room), room)
}

/** The system's pickers have one size. In a narrower place, or with text too large for them, they are drawn smaller. */
@Composable
private fun AsWideAs(
    width: Dp,
    content: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxWidth().saysItsWidth(DSTheme.size.touch * 3, width), Alignment.TopCenter) {
    val own = LocalDensity.current
    val scale = minOf(1f, maxWidth / width)
    CompositionLocalProvider(LocalDensity provides Density(own.density * scale, own.fontScale.coerceAtMost(LARGEST_TEXT))) {
        Box(Modifier.wrapContentWidth(unbounded = true)) { content() }
    }
}

/** Material's own roles, for the parts that take no colour or text of their own. */
@Composable
private fun PickerTheme(
    style: DSComponentStyle,
    content: @Composable () -> Unit,
) {
    val colors = DSTheme.colors
    val type = DSTheme.type
    val title = style.text("titleText").text
    val scheme =
        lightColorScheme(
            primary = style.main(),
            onPrimary = style.onMain(),
            surface = colors.surface,
            onSurface = colors.text,
            onSurfaceVariant = inkOnGlass(colors.textMuted, DSMark.word),
            surfaceVariant = colors.surfaceSunken,
            surfaceContainerHigh = colors.surface,
            surfaceContainerHighest = colors.surfaceSunken,
            outline = colors.borderStrong,
            outlineVariant = colors.border,
        )
    val base = MaterialTheme.typography
    val words =
        base.copy(
            // The month over the days, over each month of a range, and the digits.
            labelLarge = title,
            titleSmall = title,
            bodyLarge = type.body.text,
            titleMedium = type.label.text,
            displayLarge = base.displayLarge.copy(fontFamily = type.display.text.fontFamily, fontWeight = type.display.text.fontWeight),
        )
    MaterialTheme(colorScheme = scheme, typography = words) {
        // Otherwise black, in the arrow beside the month.
        CompositionLocalProvider(LocalContentColor provides colors.text, content = content)
    }
}

@Composable
private fun DSComponentStyle.main(): Color = color("color")

@Composable
private fun DSComponentStyle.onMain(): Color = if (option("color") == "primary") DSTheme.colors.onPrimary else DSTheme.colors.onAccent

/** `radius`, `selection` and the ways to show `today` are the system's own. */
@Composable
private fun DSComponentStyle.dayColors(): DatePickerColors {
    val colors = DSTheme.colors
    // For words and lines. The colour of the chosen day is a fill, which may be too light for them.
    val grounds = colors.pageGrounds()
    val line = if (option("color") == "primary") colors.primaryInk(grounds + grounds.withNeutral(colors)) else colors.accentText
    val soft = option("rangeFill") == "accentSoft"
    return DatePickerDefaults.colors(
        containerColor = Color.Transparent,
        weekdayContentColor = inkOnGlass(colors.textMuted, DSMark.word),
        subheadContentColor = colors.text,
        navigationContentColor = colors.text,
        yearContentColor = colors.text,
        currentYearContentColor = inkOnGlass(line, DSMark.word),
        selectedYearContentColor = onMain(),
        selectedYearContainerColor = main(),
        dayContentColor = colors.text,
        selectedDayContentColor = onMain(),
        selectedDayContainerColor = main(),
        todayContentColor = inkOnGlass(line, DSMark.word),
        todayDateBorderColor = line,
        dayInSelectionRangeContainerColor = if (soft) colors.accentSoft else onGlass(colors.surfaceSunken),
        dayInSelectionRangeContentColor = if (soft) colors.onAccentSoft else colors.text,
        dividerColor = colors.border,
    )
}

@Composable
private fun DSComponentStyle.timeColors(): TimePickerColors {
    val colors = DSTheme.colors
    return TimePickerDefaults.colors(
        clockDialColor = onGlass(colors.surfaceSunken),
        clockDialSelectedContentColor = onMain(),
        clockDialContentColor = colors.text,
        selectorColor = main(),
        containerColor = Color.Transparent,
        periodSelectorBorderColor = colors.borderStrong,
        periodSelectorSelectedContainerColor = colors.accentSoft,
        periodSelectorContainerColor = Color.Transparent,
        periodSelectorSelectedContentColor = colors.onAccentSoft,
        periodSelectorContentColor = inkOnGlass(colors.textMuted, DSMark.word),
        timeSelectorSelectedContainerColor = colors.accentSoft,
        timeSelectorContainerColor = onGlass(colors.surfaceSunken),
        timeSelectorSelectedContentColor = colors.onAccentSoft,
        timeSelectorContentColor = colors.text,
    )
}

@Composable
private fun fieldColors(): TimeInputColors {
    val colors = DSTheme.colors
    return TimeInputDefaults.colors(
        containerColor = Color.Transparent,
        periodSelectorBorderColor = colors.borderStrong,
        periodSelectorSelectedContainerColor = colors.accentSoft,
        periodSelectorContainerColor = Color.Transparent,
        periodSelectorSelectedContentColor = colors.onAccentSoft,
        periodSelectorContentColor = inkOnGlass(colors.textMuted, DSMark.word),
        timeTextFieldColors =
            OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.onAccentSoft,
                unfocusedTextColor = colors.text,
                focusedContainerColor = colors.accentSoft,
                unfocusedContainerColor = onOwnGround(colors.surfaceSunken),
                cursorColor = colors.accentText,
                focusedBorderColor = colors.focus,
                unfocusedBorderColor = Color.Transparent,
            ),
    )
}

/** Takes no finger and no keyboard. */
private fun Modifier.unreachable(): Modifier =
    focusProperties { onEnter = { cancelFocusChange() } }
        .focusGroup()
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }

/** Whether this locale writes 21:30 and not 9:30 PM. */
private fun Locale.has24Hours(): Boolean = DateFormat.getBestDateTimePattern(this, "jm").none { it == 'h' || it == 'K' }

/** The nearest multiple of [step] within the hour. */
internal fun Int.onStep(step: Int): Int {
    if (step <= 1) return this
    val last = (MINUTES - 1) / step * step
    return ((this + step / 2) / step * step).coerceAtMost(last)
}

/** Midnight of this day in UTC, which is how the system's picker counts days. */
internal fun DSDay.toMillis(): Long {
    // The year begins in March, so that a leap day is its last.
    val y = (if (month <= 2) year - 1 else year).toLong()
    val era = Math.floorDiv(y, ERA_YEARS)
    val yearOfEra = y - era * ERA_YEARS
    val dayOfYear = (153 * (month + if (month > 2) -3 else 9) + 2) / 5 + day - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return (era * ERA_DAYS + dayOfEra - EPOCH) * DAY_MILLIS
}

internal fun Long.toDay(): DSDay {
    val days = Math.floorDiv(this, DAY_MILLIS) + EPOCH
    val era = Math.floorDiv(days, ERA_DAYS)
    val dayOfEra = days - era * ERA_DAYS
    val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36524 - dayOfEra / 146096) / 365
    val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val shifted = (5 * dayOfYear + 2) / 153
    val month = (if (shifted < 10) shifted + 3 else shifted - 9).toInt()
    val year = yearOfEra + era * ERA_YEARS + if (month <= 2) 1 else 0
    return DSDay(year.toInt(), month, (dayOfYear - (153 * shifted + 2) / 5 + 1).toInt())
}

private const val ERA_YEARS = 400L
private const val ERA_DAYS = 146_097L

/** The days from the first of March of the year 0 to the first of January 1970. */
private const val EPOCH = 719_468L
private const val DAY_MILLIS = 86_400_000L
private const val MINUTES = 60
private const val MINUTE_MILLIS = 60_000L

/** The sizes the system draws its pickers in. A range has no height of its own: this shows a month and the start of the next. */
private val PICKER_WIDTH = 360.dp
private val CLOCK_WIDTH = 288.dp
private val RANGE_HEIGHT = 420.dp

/** The largest text that the system's circles and boxes hold. */
private const val LARGEST_TEXT = 1.5f

/** The largest text that the numbers of the dial hold, in a dial of its own size, and the smallest that a dial is drawn. */
private const val LARGEST_DIAL_TEXT = 1.3f
private const val SMALLEST_DIAL = 0.9f

/** How long the hand rests before it goes to a minute of the step, in milliseconds. */
private const val REST = 350L
