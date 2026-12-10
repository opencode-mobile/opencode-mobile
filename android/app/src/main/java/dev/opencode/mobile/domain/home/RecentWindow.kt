package dev.opencode.mobile.domain.home

import java.util.concurrent.TimeUnit

/**
 * How long a session stays in Recent after its last update (#1217): 4 h, 12 h, 24 h or 3 days.
 * The Recents Home style and the time-ladder's Recent section share it.
 */
object RecentWindow {
    val OPTIONS_HOURS: List<Int> = listOf(4, 12, 24, 72)
    const val DEFAULT_HOURS: Int = 24

    /**
     * A saved `recentWindowHours` that is still an option is kept; anything else (an older
     * option such as 2 or 8 hours, or a corrupt value) becomes [DEFAULT_HOURS].
     */
    fun migrate(savedHours: Int): Int = if (savedHours in OPTIONS_HOURS) savedHours else DEFAULT_HOURS

    /** [hours] is the longest option, so an empty Recent offers to change the window, not widen it. */
    fun isLongest(hours: Int): Boolean = migrate(hours) == OPTIONS_HOURS.max()

    /** Updates at or after this moment are inside the window ending at [nowEpochMs]. */
    fun cutoffEpochMs(
        hours: Int,
        nowEpochMs: Long,
    ): Long = nowEpochMs - TimeUnit.HOURS.toMillis(migrate(hours).toLong())
}
