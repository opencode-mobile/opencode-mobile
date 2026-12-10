package dev.opencode.mobile.domain.home

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.text.DateTimeStyle
import dev.opencode.mobile.domain.text.UiText
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class HomeSessionLadderKind {
    Recent,
    Day,
    Week,
}

data class HomeSessionLadderSection<T>(
    val id: String,
    val kind: HomeSessionLadderKind,
    /** Section header: a keyed label, or a formatted date. */
    val title: UiText,
    val hint: UiText? = null,
    val items: List<T>,
)

object HomeSessionLadder {
    /** The Recent window options, shared with the Recents Home style (#1217). */
    val ALLOWED_WINDOW_HOURS: List<Int> = RecentWindow.OPTIONS_HOURS
    const val DEFAULT_WINDOW_HOURS: Int = RecentWindow.DEFAULT_HOURS
    private const val DAY_WINDOW_COUNT: Int = 7

    /** A saved window that is still an option is kept; anything else becomes the default (#1217). */
    fun sanitizeWindowHours(hours: Int): Int = RecentWindow.migrate(hours)

    /**
     * Time-ladder sections, newest first. [includeRecent] false leaves out the Recent section and
     * dates every session (the All sessions screen of the Recents style, #1217).
     */
    fun <T> group(
        sessions: List<T>,
        updatedAtEpochMs: (T) -> Long?,
        isAttention: (T) -> Boolean,
        recentWindowHours: Int,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        includeRecent: Boolean = true,
    ): List<HomeSessionLadderSection<T>> {
        if (sessions.isEmpty()) return emptyList()

        val cutoff = RecentWindow.cutoffEpochMs(recentWindowHours, nowEpochMs)
        val sorted =
            sessions.sortedByDescending { updatedAtEpochMs(it) ?: Long.MIN_VALUE }

        val recent =
            if (!includeRecent) {
                emptyList()
            } else {
                sorted.filter { session ->
                    isAttention(session) || (updatedAtEpochMs(session) ?: Long.MIN_VALUE) >= cutoff
                }
            }
        val recentIds = recent.mapTo(mutableSetOf()) { it }
        val rest = sorted.filterNot { it in recentIds }

        val sections = mutableListOf<HomeSessionLadderSection<T>>()
        if (recent.isNotEmpty()) {
            sections +=
                HomeSessionLadderSection(
                    id = "recent",
                    kind = HomeSessionLadderKind.Recent,
                    title = UiText.resource(R.string.session_list_section_recent),
                    hint = UiText.resource(R.string.session_list_section_recent_hint),
                    items = recent,
                )
        }

        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        for (offset in 0 until DAY_WINDOW_COUNT) {
            val day = today.minusDays(offset.toLong())
            val startMs = day.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val endMs =
                day
                    .plusDays(1)
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
            val items =
                rest.filter { session ->
                    val updated = updatedAtEpochMs(session) ?: return@filter false
                    updated in startMs until endMs
                }
            if (items.isEmpty()) continue
            val title =
                when (offset) {
                    0 -> UiText.resource(R.string.session_list_section_today)
                    1 -> UiText.resource(R.string.session_list_section_yesterday)
                    // Written in the reader's locale when shown ("Monday, Aug 3"; #886).
                    else -> UiText.dateTime(middayEpochMs(day, zoneId), DateTimeStyle.WeekdayMonthDay)
                }
            sections +=
                HomeSessionLadderSection(
                    id = "day-$day",
                    kind = HomeSessionLadderKind.Day,
                    title = title,
                    items = items,
                )
        }

        val oldestDayStart =
            today
                .minusDays((DAY_WINDOW_COUNT - 1).toLong())
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
        val older =
            rest.filter { session ->
                (updatedAtEpochMs(session) ?: Long.MIN_VALUE) < oldestDayStart
            }
        if (older.isEmpty()) return sections

        val weekBuckets = linkedMapOf<LocalDate, MutableList<T>>()
        for (session in older) {
            val updated = updatedAtEpochMs(session) ?: Long.MIN_VALUE
            val localDate =
                if (updated == Long.MIN_VALUE) {
                    LocalDate.of(1970, 1, 1)
                } else {
                    Instant.ofEpochMilli(updated).atZone(zoneId).toLocalDate()
                }
            val weekStart = localDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            weekBuckets.getOrPut(weekStart) { mutableListOf() }.add(session)
        }

        weekBuckets.entries
            .sortedByDescending { it.key }
            .forEach { (weekStart, items) ->
                val weekEnd = weekStart.plusDays(6)
                val title =
                    UiText.resource(
                        R.string.session_list_section_week_of,
                        UiText.dateTime(middayEpochMs(weekStart, zoneId), DateTimeStyle.MonthDay),
                        UiText.dateTime(middayEpochMs(weekEnd, zoneId), DateTimeStyle.MonthDay),
                    )
                sections +=
                    HomeSessionLadderSection(
                        id = "week-$weekStart",
                        kind = HomeSessionLadderKind.Week,
                        title = title,
                        items = items,
                    )
            }

        return sections
    }

    /**
     * Midday of [day] in [zoneId]: the moment a section title names. Midday, so the reader's time
     * zone at display names the same day even if it is a few hours off [zoneId].
     */
    private fun middayEpochMs(
        day: LocalDate,
        zoneId: ZoneId,
    ): Long =
        day
            .atTime(12, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
}
